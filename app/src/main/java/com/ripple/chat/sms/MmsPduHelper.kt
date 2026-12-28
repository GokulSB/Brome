package com.ripple.chat.sms

import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Telephony
import android.telephony.SmsManager
import androidx.core.content.FileProvider
import com.ripple.chat.data.ChatThread
import com.ripple.chat.data.MessageDeliveryStatus
import com.ripple.chat.data.RichAttachment
import com.ripple.chat.data.SmsCategory
import com.ripple.chat.data.SmsRepository
import com.ripple.chat.notification.MessageNotificationHelper
import com.ripple.chat.receiver.SmsReceiver
import com.ripple.chat.ui.chat.ChatMessage
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

object MmsPduHelper {

    data class MmsQueryResult(
        val messages: List<ChatMessage>,
        val attachments: Map<Long, RichAttachment>
    )

    data class DecodedMmsPart(
        val mimeType: String,
        val filename: String?,
        val data: ByteArray
    )

    data class DecodedRetrieveConf(
        val from: String?,
        val subject: String?,
        val timestampMs: Long,
        val parts: List<DecodedMmsPart>,
        val recipients: List<String> = emptyList()
    )

    fun loadMmsConversationHeaders(context: Context): List<ChatThread> {
        val result = mutableListOf<ChatThread>()
        try {
            val seenThreads = mutableSetOf<Long>()
            val validBoxes = "${Telephony.Mms.MESSAGE_BOX} IN (${Telephony.Mms.MESSAGE_BOX_INBOX}, ${Telephony.Mms.MESSAGE_BOX_SENT}, ${Telephony.Mms.MESSAGE_BOX_OUTBOX})"
            context.contentResolver.query(
                Telephony.Mms.CONTENT_URI,
                arrayOf(Telephony.Mms._ID, Telephony.Mms.THREAD_ID, Telephony.Mms.DATE, Telephony.Mms.MESSAGE_BOX, Telephony.Mms.READ),
                validBoxes,
                null,
                "${Telephony.Mms.DATE} DESC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(Telephony.Mms._ID)
                val tidIdx = cursor.getColumnIndex(Telephony.Mms.THREAD_ID)
                val dateIdx = cursor.getColumnIndex(Telephony.Mms.DATE)
                val boxIdx = cursor.getColumnIndex(Telephony.Mms.MESSAGE_BOX)
                val readIdx = cursor.getColumnIndex(Telephony.Mms.READ)

                var count = 0
                while (cursor.moveToNext() && count < 200) {
                    val mmsId = if (idIdx != -1) cursor.getLong(idIdx) else continue
                    val threadId = if (tidIdx != -1) cursor.getLong(tidIdx) else continue
                    if (threadId <= 0L || !seenThreads.add(threadId)) continue
                    count++

                    val rawDate = if (dateIdx != -1) cursor.getLong(dateIdx) else 0L
                    val msgDate = if (rawDate in 1L..99_999_999_999L) rawDate * 1000L else rawDate
                    val box = if (boxIdx != -1) cursor.getInt(boxIdx) else Telephony.Mms.MESSAGE_BOX_INBOX
                    val isFromMe = box != Telephony.Mms.MESSAGE_BOX_INBOX
                    val isRead = if (readIdx != -1) cursor.getInt(readIdx) == 1 else true

                    val address = readMmsSenderAddress(context, mmsId, isFromMe) ?: continue
                    val (textBody, mediaAtt) = readMmsParts(context, mmsId, threadId)
                    val preview = textBody.ifBlank {
                        when {
                            mediaAtt?.mimeType?.startsWith("image/") == true -> "[Photo MMS]"
                            mediaAtt?.mimeType?.startsWith("audio/") == true -> "[Audio MMS]"
                            else -> "[MMS Message]"
                        }
                    }
                    result.add(
                        ChatThread(
                            threadId = threadId,
                            address = address,
                            body = preview,
                            date = msgDate,
                            read = isRead || isFromMe,
                            type = if (isFromMe) Telephony.Sms.MESSAGE_TYPE_SENT else Telephony.Sms.MESSAGE_TYPE_INBOX,
                            category = SmsCategory.PERSONAL,
                            unreadCount = if (isRead || isFromMe) 0 else 1,
                            lastMessageIsFromMe = isFromMe,
                            hasOutgoing = isFromMe
                        )
                    )
                }
            }
        } catch (_: Exception) {}
        return result
    }

    private fun readMmsSenderAddress(context: Context, mmsId: Long, isFromMe: Boolean): String? {
        try {
            val addrUri = Uri.parse("content://mms/$mmsId/addr")
            val fromAddrs = mutableListOf<String>()
            val toCcAddrs = mutableListOf<String>()
            context.contentResolver.query(addrUri, arrayOf("address", "type"), null, null, null)?.use { c ->
                val addrIdx = c.getColumnIndex("address")
                val typeIdx = c.getColumnIndex("type")
                while (c.moveToNext()) {
                    val addr = if (addrIdx != -1) c.getString(addrIdx) else null
                    val type = if (typeIdx != -1) c.getInt(typeIdx) else 0
                    if (addr.isNullOrBlank() || addr.equals("insert-address-token", ignoreCase = true)) continue
                    when (type) {
                        137 -> fromAddrs.add(addr) // FROM
                        151, 130 -> toCcAddrs.add(addr) // TO, CC
                    }
                }
            }
            val uniqueToCc = toCcAddrs.distinct()
            if (isFromMe) {
                return uniqueToCc.joinToString(", ").ifBlank { fromAddrs.firstOrNull() }
            }
            val sender = fromAddrs.firstOrNull()
            val otherParticipants = uniqueToCc.filter { sender == null || !it.equals(sender, ignoreCase = true) }.distinct()
            return if (otherParticipants.size > 1) {
                (listOfNotNull(sender) + otherParticipants).distinct().joinToString(", ")
            } else {
                sender ?: uniqueToCc.firstOrNull()
            }
        } catch (_: Exception) {}
        return null
    }

    fun extractContentLocation(pdu: ByteArray): String? {
        val raw = String(pdu, Charsets.ISO_8859_1)
        val idxHttp = raw.indexOf("http://")
        val idxHttps = raw.indexOf("https://")
        val start = when {
            idxHttp >= 0 && idxHttps >= 0 -> minOf(idxHttp, idxHttps)
            idxHttp >= 0 -> idxHttp
            idxHttps >= 0 -> idxHttps
            else -> -1
        }
        if (start < 0) return null
        val sb = StringBuilder()
        for (i in start until pdu.size) {
            val b = pdu[i].toInt() and 0xFF
            if (b == 0 || b < 0x20 || b >= 0x7F) break
            sb.append(b.toChar())
        }
        return sb.toString().takeIf { it.startsWith("http") }
    }

    fun downloadIncomingMms(context: Context, pdu: ByteArray?): Boolean {
        if (pdu == null || pdu.isEmpty()) return false
        val location = extractContentLocation(pdu) ?: return false
        return try {
            val dir = File(context.cacheDir, "mms_in").apply { mkdirs() }
            val destFile = File(dir, "in_${System.currentTimeMillis()}.pdu")
            destFile.createNewFile()
            val contentUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", destFile)
            val sm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            } ?: return false

            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val downloadedIntent = PendingIntent.getBroadcast(
                context,
                ("mms_dl_${System.currentTimeMillis()}".hashCode() and 0x7FFFFFFF),
                Intent("com.ripple.chat.ACTION_MMS_DOWNLOADED").apply {
                    setPackage(context.packageName)
                    putExtra("mms_file_path", destFile.absolutePath)
                },
                flags
            )
            sm.downloadMultimediaMessage(context, location, contentUri, null, downloadedIntent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun parseRetrieveConf(pdu: ByteArray): DecodedRetrieveConf? {
        if (pdu.size < 6) return null
        return try {
            var pos = 0
            var from: String? = null
            var subject: String? = null
            var timestampMs = System.currentTimeMillis()
            var isMultipart = false
            val recipients = mutableListOf<String>()

            fun readUintVarAt(): Int {
                var value = 0
                while (pos < pdu.size) {
                    val b = pdu[pos++].toInt() and 0xFF
                    value = (value shl 7) or (b and 0x7F)
                    if ((b and 0x80) == 0) break
                }
                return value
            }

            fun readValueLength(): Int {
                if (pos >= pdu.size) return 0
                val b = pdu[pos++].toInt() and 0xFF
                return if (b <= 30) b else if (b == 31) readUintVarAt() else 0
            }

            fun readCStringEnd(limit: Int = pdu.size): String {
                val start = pos
                while (pos < limit && (pdu[pos].toInt() and 0xFF) != 0) pos++
                val str = String(pdu, start, (pos - start).coerceAtLeast(0), Charsets.UTF_8)
                if (pos < limit && (pdu[pos].toInt() and 0xFF) == 0) pos++
                return str
            }

            fun readLongInt(len: Int): Long {
                var v = 0L
                val end = (pos + len).coerceAtMost(pdu.size)
                while (pos < end) {
                    v = (v shl 8) or (pdu[pos++].toInt() and 0xFF).toLong()
                }
                return v
            }

            fun readEncodedString(limit: Int = pdu.size): String {
                if (pos >= limit) return ""
                val first = pdu[pos].toInt() and 0xFF
                return if (first <= 31) {
                    val len = readValueLength()
                    val end = (pos + len).coerceAtMost(pdu.size)
                    if (pos < end && (pdu[pos].toInt() and 0xFF) >= 0x80) pos++ // skip charset short-int
                    val s = readCStringEnd(end)
                    pos = end
                    s
                } else {
                    readCStringEnd(limit)
                }
            }

            // Parse header sequence until Content-Type (0x84)
            while (pos < pdu.size) {
                val tag = pdu[pos++].toInt() and 0xFF
                when (tag) {
                    0x8C, 0x8D, 0x91 -> if (pos < pdu.size) pos++ // short byte values (MessageType, Version, Priority)
                    0x98, 0x8B -> readCStringEnd() // TransactionId, Message-ID
                    0x85 -> { // Date
                        val len = readValueLength()
                        val sec = readLongInt(len)
                        if (sec > 0L) timestampMs = sec * 1000L
                    }
                    0x89 -> { // From
                        val len = readValueLength()
                        val end = (pos + len).coerceAtMost(pdu.size)
                        if (pos < end) {
                            val token = pdu[pos++].toInt() and 0xFF
                            if (token == 0x80) {
                                val rawFrom = readEncodedString(end)
                                from = rawFrom.substringBefore("/TYPE=").ifBlank { rawFrom }
                            }
                        }
                        pos = end
                    }
                    0x96 -> subject = readEncodedString()
                    0x97, 0x82 -> { // To, Cc
                        val rawRec = readEncodedString()
                        val cleaned = rawRec.substringBefore("/TYPE=").trim()
                        if (cleaned.isNotBlank() && !cleaned.equals("insert-address-token", ignoreCase = true)) {
                            recipients.add(cleaned)
                        }
                    }
                    0x81 -> readEncodedString() // Bcc
                    0x84 -> { // Content-Type (always precedes multipart entries in M-Retrieve.conf)
                        val ctByte = if (pos < pdu.size) pdu[pos].toInt() and 0xFF else 0
                        if (ctByte >= 0x80) {
                            pos++
                            isMultipart = ctByte in setOf(0xA2, 0xA3, 0xB3)
                        } else if (ctByte <= 31) {
                            val len = readValueLength()
                            val end = (pos + len).coerceAtMost(pdu.size)
                            val mediaByte = if (pos < end) pdu[pos].toInt() and 0xFF else 0
                            isMultipart = mediaByte >= 0x80 || String(pdu, pos, (end - pos).coerceAtLeast(0), Charsets.ISO_8859_1).contains("multipart", true)
                            pos = end
                        } else {
                            val ctStr = readCStringEnd()
                            isMultipart = ctStr.contains("multipart", true)
                        }
                        break
                    }
                    else -> {
                        if (tag < 0x80) readCStringEnd()
                        else if (pos < pdu.size) {
                            val next = pdu[pos].toInt() and 0xFF
                            if (next <= 31) {
                                val l = readValueLength()
                                pos = (pos + l).coerceAtMost(pdu.size)
                            } else if (next >= 0x80) {
                                pos++
                            } else {
                                readCStringEnd()
                            }
                        }
                    }
                }
            }

            val parts = mutableListOf<DecodedMmsPart>()
            if (isMultipart && pos < pdu.size) {
                val nEntries = readUintVarAt().coerceIn(0, 32)
                for (i in 0 until nEntries) {
                    if (pos >= pdu.size) break
                    val headersLen = readUintVarAt()
                    val dataLen = readUintVarAt()
                    val headersStart = pos
                    val headersEnd = (headersStart + headersLen).coerceAtMost(pdu.size)

                    var mimeType = "application/octet-stream"
                    if (pos < headersEnd) {
                        val ctByte = pdu[pos].toInt() and 0xFF
                        mimeType = when {
                            ctByte in 0x80..0xFF -> {
                                pos++
                                mapWspContentType(ctByte and 0x7F)
                            }
                            ctByte <= 31 -> {
                                val len = readValueLength()
                                val ctEnd = (pos + len).coerceAtMost(headersEnd)
                                val firstVal = if (pos < ctEnd) pdu[pos].toInt() and 0xFF else 0
                                val resolved = if (firstVal >= 0x80) mapWspContentType(firstVal and 0x7F) else readCStringEnd(ctEnd).substringBefore(';')
                                pos = ctEnd
                                resolved
                            }
                            else -> readCStringEnd(headersEnd).substringBefore(';')
                        }
                    }
                    pos = headersEnd

                    val dataEnd = (pos + dataLen).coerceAtMost(pdu.size)
                    val dataBytes = pdu.copyOfRange(pos, dataEnd)
                    pos = dataEnd
                    if (mimeType.isNotBlank()) {
                        val ext = when {
                            mimeType.startsWith("image/png") -> "png"
                            mimeType.startsWith("image/") -> "jpg"
                            mimeType.startsWith("audio/") -> "m4a"
                            mimeType.startsWith("text/") -> "txt"
                            else -> "dat"
                        }
                        parts.add(DecodedMmsPart(mimeType = mimeType, filename = "part_${i + 1}.$ext", data = dataBytes))
                    }
                }
            }

            DecodedRetrieveConf(
                from = from,
                subject = subject,
                timestampMs = timestampMs,
                parts = parts,
                recipients = recipients.distinct()
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun mapWspContentType(wellKnown: Int): String = when (wellKnown) {
        0x03 -> "text/plain"
        0x1D -> "image/gif"
        0x1E -> "image/jpeg"
        0x1F -> "image/tiff"
        0x20 -> "image/png"
        0x33 -> "application/smil"
        0x40 -> "audio/mp4"
        0x41 -> "audio/mpeg"
        else -> "application/octet-stream"
    }

    suspend fun ingestDownloadedMmsFile(context: Context, filePath: String) {
        val file = File(filePath)
        if (!file.exists()) return
        try {
            val bytes = file.readBytes()
            val decoded = parseRetrieveConf(bytes) ?: return
            val sender = decoded.from?.takeIf { it.isNotBlank() } ?: return
            val allParticipants = (listOf(sender) + decoded.recipients)
                .filter { it.isNotBlank() && !it.equals("insert-address-token", ignoreCase = true) }
                .distinct()
            val threadId = try {
                Telephony.Threads.getOrCreateThreadId(context, allParticipants.toSet())
            } catch (_: Exception) {
                0L
            }
            val smsRepo = SmsRepository(context)
            val isBlocked = smsRepo.isBlocked(sender) || threadId in smsRepo.getSpamOverrideThreadIds()

            val mmsValues = ContentValues().apply {
                if (threadId > 0L) put(Telephony.Mms.THREAD_ID, threadId)
                put(Telephony.Mms.DATE, decoded.timestampMs / 1000L)
                put(Telephony.Mms.MESSAGE_BOX, Telephony.Mms.MESSAGE_BOX_INBOX)
                put(Telephony.Mms.MESSAGE_TYPE, 132) // M-Retrieve.conf
                put(Telephony.Mms.READ, if (isBlocked) 1 else 0)
                put(Telephony.Mms.SEEN, if (isBlocked) 1 else 0)
                if (!decoded.subject.isNullOrBlank()) put(Telephony.Mms.SUBJECT, decoded.subject)
                put(Telephony.Mms.CONTENT_TYPE, "application/vnd.wap.multipart.mixed")
            }
            val insertedMms = context.contentResolver.insert(Telephony.Mms.Inbox.CONTENT_URI, mmsValues)
            val mmsId = insertedMms?.lastPathSegment?.toLongOrNull()

            if (mmsId != null && mmsId > 0L) {
                // Insert FROM and TO addresses for 1:1 & Group MMS resolution
                try {
                    val addrValues = ContentValues().apply {
                        put("address", sender)
                        put("type", 137) // FROM
                        put("charset", 106) // UTF-8
                    }
                    context.contentResolver.insert(Uri.parse("content://mms/$mmsId/addr"), addrValues)
                    decoded.recipients.forEach { rcpt ->
                        if (!rcpt.equals(sender, ignoreCase = true)) {
                            context.contentResolver.insert(
                                Uri.parse("content://mms/$mmsId/addr"),
                                ContentValues().apply {
                                    put("address", rcpt)
                                    put("type", 151) // TO
                                    put("charset", 106)
                                }
                            )
                        }
                    }
                } catch (_: Exception) {}

                // Insert parts
                decoded.parts.forEachIndexed { idx, part ->
                    try {
                        val pValues = ContentValues().apply {
                            put("seq", idx)
                            put("ct", part.mimeType)
                            if (part.mimeType.startsWith("text/")) {
                                put("text", String(part.data, Charsets.UTF_8))
                            } else {
                                put("name", part.filename ?: "media")
                                put("fn", part.filename ?: "media")
                            }
                        }
                        val partUri = context.contentResolver.insert(Uri.parse("content://mms/$mmsId/part"), pValues)
                        if (partUri != null && !part.mimeType.startsWith("text/")) {
                            context.contentResolver.openOutputStream(partUri)?.use { out ->
                                out.write(part.data)
                            }
                        }
                    } catch (_: Exception) {}
                }
            }

            val isMuted = com.ripple.chat.data.ContactMuteManager.isMuted(context, sender)
            if (!isBlocked && !isMuted) {
                val preview = decoded.parts.firstOrNull { it.mimeType.startsWith("text/") }
                    ?.let { String(it.data, Charsets.UTF_8) }
                    ?.ifBlank { "[MMS Message]" } ?: "[MMS Media]"
                val name = SmsReceiver.getContactName(context, sender)
                val mmsMsgId = "mms_${decoded.timestampMs}"
                val detectedTx = com.ripple.chat.notification.FinanceNotificationTrigger.detectForIncomingContext(
                    context = context,
                    address = sender,
                    senderName = name,
                    body = preview,
                    messageDate = decoded.timestampMs,
                    messageIdKey = mmsMsgId
                )
                val shouldPromptCat = if (detectedTx != null) {
                    val txSig = com.ripple.chat.notification.FinanceNotificationTrigger.transactionSignature(
                        address = sender,
                        body = preview,
                        tx = detectedTx
                    )
                    com.ripple.chat.notification.FinanceNotificationTrigger.shouldPostTransactionNotification(
                        signature = txSig,
                        nowMs = System.currentTimeMillis(),
                        context = context
                    )
                } else false
                val catNotifId = com.ripple.chat.notification.FinanceNotificationTrigger.categorizeNotificationIdFor(mmsMsgId)
                val catIntent = if (detectedTx != null && shouldPromptCat) {
                    com.ripple.chat.notification.FinanceNotificationTrigger.buildCategorizeIntent(
                        context = context,
                        address = sender,
                        senderName = name,
                        body = preview,
                        messageDate = decoded.timestampMs,
                        msgIdKey = mmsMsgId,
                        categorizeNotificationId = catNotifId
                    )
                } else null
                MessageNotificationHelper.showIncomingNotification(
                    context = context,
                    address = sender,
                    senderName = name,
                    body = preview,
                    otpCode = null,
                    notificationId = (sender.hashCode() and 0x7FFFFFFF),
                    categorizeIntent = null
                )
                if (detectedTx != null && shouldPromptCat && catIntent != null) {
                    MessageNotificationHelper.showTransactionCategorizeNotification(
                        context = context,
                        senderName = name,
                        body = preview,
                        parsedTx = detectedTx,
                        categorizeIntent = catIntent,
                        notificationId = catNotifId
                    )
                }
            }
            context.sendBroadcast(Intent("com.ripple.chat.NEW_SMS").apply { setPackage(context.packageName) })
        } catch (_: Exception) {
        } finally {
            try { file.delete() } catch (_: Exception) {}
        }
    }

    fun loadMmsForThread(context: Context, threadId: Long): MmsQueryResult {
        if (threadId <= 0L) return MmsQueryResult(emptyList(), emptyMap())
        val messages = mutableListOf<ChatMessage>()
        val attachments = mutableMapOf<Long, RichAttachment>()

        try {
            val uri = Telephony.Mms.CONTENT_URI
            val projection = arrayOf(
                Telephony.Mms._ID,
                Telephony.Mms.DATE,
                Telephony.Mms.MESSAGE_BOX,
                Telephony.Mms.READ
            )
            context.contentResolver.query(
                uri,
                projection,
                "${Telephony.Mms.THREAD_ID} = ? AND ${Telephony.Mms.MESSAGE_BOX} IN (${Telephony.Mms.MESSAGE_BOX_INBOX}, ${Telephony.Mms.MESSAGE_BOX_SENT}, ${Telephony.Mms.MESSAGE_BOX_OUTBOX})",
                arrayOf(threadId.toString()),
                "${Telephony.Mms.DATE} ASC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(Telephony.Mms._ID)
                val dateIdx = cursor.getColumnIndex(Telephony.Mms.DATE)
                val boxIdx = cursor.getColumnIndex(Telephony.Mms.MESSAGE_BOX)
                val readIdx = cursor.getColumnIndex(Telephony.Mms.READ)

                while (cursor.moveToNext()) {
                    val mmsId = if (idIdx != -1) cursor.getLong(idIdx) else continue
                    val rawDate = if (dateIdx != -1) cursor.getLong(dateIdx) else 0L
                    val msgDate = if (rawDate in 1L..99_999_999_999L) rawDate * 1000L else rawDate
                    val msgBox = if (boxIdx != -1) cursor.getInt(boxIdx) else Telephony.Mms.MESSAGE_BOX_INBOX
                    val isRead = if (readIdx != -1) cursor.getInt(readIdx) == 1 else true
                    val isFromMe = msgBox != Telephony.Mms.MESSAGE_BOX_INBOX

                    val (textBody, mediaAtt) = readMmsParts(context, mmsId, threadId)
                    val stableUiId = -mmsId - 10_000_000L // negative namespace avoids colliding with SMS _ID
                    val resolvedBody = textBody.ifBlank {
                        when {
                            mediaAtt?.mimeType?.startsWith("image/") == true -> "[Photo MMS]"
                            mediaAtt?.mimeType?.startsWith("audio/") == true -> "[Audio MMS]"
                            mediaAtt != null -> "[${mediaAtt.displayName}]"
                            else -> "[MMS Message]"
                        }
                    }
                    messages.add(
                        ChatMessage(
                            id = stableUiId,
                            body = resolvedBody,
                            date = msgDate,
                            isSentByMe = isFromMe,
                            deliveryStatus = if (isFromMe) MessageDeliveryStatus.SENT else MessageDeliveryStatus.DELIVERED,
                            isRead = isRead
                        )
                    )
                    if (mediaAtt != null) {
                        attachments[stableUiId] = mediaAtt.copy(msgId = stableUiId)
                    }
                }
            }
        } catch (_: Exception) {}

        return MmsQueryResult(messages, attachments)
    }

    private fun readMmsParts(context: Context, mmsId: Long, threadId: Long): Pair<String, RichAttachment?> {
        var textBody = ""
        var mediaAttachment: RichAttachment? = null
        try {
            val partUri = Uri.parse("content://mms/part")
            context.contentResolver.query(
                partUri,
                arrayOf("_id", "ct", "text", "name", "fn"),
                "mid = ?",
                arrayOf(mmsId.toString()),
                null
            )?.use { pCursor ->
                val pIdIdx = pCursor.getColumnIndex("_id")
                val ctIdx = pCursor.getColumnIndex("ct")
                val textIdx = pCursor.getColumnIndex("text")
                val nameIdx = pCursor.getColumnIndex("name")
                val fnIdx = pCursor.getColumnIndex("fn")
                while (pCursor.moveToNext()) {
                    val partId = if (pIdIdx != -1) pCursor.getLong(pIdIdx) else continue
                    val ct = if (ctIdx != -1) pCursor.getString(ctIdx).orEmpty() else ""
                    if (ct == "text/plain") {
                        val txt = if (textIdx != -1) pCursor.getString(textIdx).orEmpty() else ""
                        if (txt.isNotBlank()) {
                            textBody = if (textBody.isBlank()) txt else "$textBody\n$txt"
                        }
                    } else if (ct.startsWith("image/") || ct.startsWith("audio/") || ct.startsWith("video/") || (ct.startsWith("application/") && ct != "application/smil")) {
                        val name = (if (nameIdx != -1) pCursor.getString(nameIdx) else null)
                            ?: (if (fnIdx != -1) pCursor.getString(fnIdx) else null)
                            ?: "MMS Media"
                        val contentUriStr = "content://mms/part/$partId"
                        mediaAttachment = RichAttachment(
                            msgId = -mmsId - 10_000_000L,
                            threadId = threadId,
                            localPath = contentUriStr,
                            mimeType = ct,
                            displayName = name
                        )
                    }
                }
            }
        } catch (_: Exception) {}
        return textBody to mediaAttachment
    }

    /**
     * Builds a compact OMA MMS M-Send.req binary PDU containing optional text and/or attachment bytes,
     * writes it to cacheDir/mms_out, and returns a File for FileProvider dispatch via SmsManager.sendMultimediaMessage.
     */
    fun writeSendReqPduFile(
        context: Context,
        recipient: String,
        bodyText: String,
        mediaFile: File?,
        mediaMimeType: String
    ): File? {
        return try {
            val pdu = buildMinimalSendReqPdu(recipient, bodyText, mediaFile, mediaMimeType)
            val dir = File(context.cacheDir, "mms_out").apply { mkdirs() }
            val out = File(dir, "sendreq_${System.currentTimeMillis()}.pdu")
            FileOutputStream(out).use { it.write(pdu) }
            out
        } catch (_: Exception) {
            null
        }
    }

    private fun buildMinimalSendReqPdu(
        recipient: String,
        bodyText: String,
        mediaFile: File?,
        mediaMimeType: String
    ): ByteArray {
        val baos = ByteArrayOutputStream()
        // X-Mms-Message-Type (0x8C): m-send-req (0x80)
        baos.write(0x8C); baos.write(0x80)
        // X-Mms-Transaction-ID (0x98): ASCII + 0x00
        baos.write(0x98)
        baos.write("BR${System.currentTimeMillis()}".toByteArray(Charsets.US_ASCII)); baos.write(0x00)
        // X-Mms-MMS-Version (0x8D): 1.2 (0x92)
        baos.write(0x8D); baos.write(0x92)
        // To (0x97): Encoded-string-value
        val toBytes = "$recipient/TYPE=PLMN".toByteArray(Charsets.UTF_8)
        baos.write(0x97)
        if (toBytes.size + 1 < 31) {
            baos.write(toBytes.size + 2)
        } else {
            baos.write(31)
            writeUintVar(baos, toBytes.size + 2)
        }
        baos.write(0xEA) // UTF-8
        baos.write(toBytes); baos.write(0x00)
        // Content-Type (0x84): application/vnd.wap.multipart.mixed (0x23 -> 0xA3)
        baos.write(0x84); baos.write(0xA3)

        // Multipart parts
        val parts = mutableListOf<Pair<String, ByteArray>>()
        if (bodyText.isNotBlank()) {
            parts.add("text/plain; charset=utf-8" to bodyText.toByteArray(Charsets.UTF_8))
        }
        if (mediaFile != null && mediaFile.exists() && mediaFile.length() in 1L..1_500_000L) {
            parts.add(mediaMimeType to mediaFile.readBytes())
        }

        writeUintVar(baos, parts.size)
        parts.forEach { (ct, data) ->
            val ctBytes = (ct + "\u0000").toByteArray(Charsets.US_ASCII)
            writeUintVar(baos, ctBytes.size)
            writeUintVar(baos, data.size)
            baos.write(ctBytes)
            baos.write(data)
        }
        return baos.toByteArray()
    }

    private fun writeUintVar(out: ByteArrayOutputStream, value: Int) {
        var v = value
        val bytes = mutableListOf<Int>()
        bytes.add(v and 0x7F)
        v = v ushr 7
        while (v > 0) {
            bytes.add((v and 0x7F) or 0x80)
            v = v ushr 7
        }
        for (i in bytes.size - 1 downTo 0) {
            out.write(bytes[i])
        }
    }
}
