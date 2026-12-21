package com.ripple.chat.data

import android.content.Context
import android.net.Uri
import android.provider.Telephony
import android.provider.ContactsContract
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class SmsCategory {
    PERSONAL, PROMOTIONAL, FINANCE, OTP, TICKETS, REMINDERS, SUBSCRIPTIONS, SHOPPING, IMPORTANT, SPAM, OTHERS
}

data class ChatThread(
    val threadId: Long,
    val address: String,
    val body: String,
    val date: Long,
    val read: Boolean,
    val type: Int,
    var contactName: String? = null,
    var contactPhotoUri: String? = null,
    var category: SmsCategory = SmsCategory.PERSONAL,
    var unreadCount: Int = 0,
    var deliveryStatus: MessageDeliveryStatus = MessageDeliveryStatus.SENT,
    var lastMessageIsFromMe: Boolean = false,
    var hasOutgoing: Boolean = false
)

class SmsRepository(private val context: Context) {

    private val nonSpamPrefs = context.getSharedPreferences("non_spam_prefs", Context.MODE_PRIVATE)
    private val spamOverridePrefs = context.getSharedPreferences("spam_override_prefs", Context.MODE_PRIVATE)
    private val blockedPrefs = context.getSharedPreferences("blocked_prefs", Context.MODE_PRIVATE)
    private val readStatusPrefs = context.getSharedPreferences("brome_read_status_prefs", Context.MODE_PRIVATE)

    suspend fun getConversations(filterThreadIds: Set<Long>? = null): List<ChatThread> = withContext(Dispatchers.IO) {
        val threads = mutableListOf<ChatThread>()
        
        // Find all thread IDs and canonical address keys that have outgoing messages
        val outgoingThreads = mutableSetOf<Long>()
        val outgoingCanonicalKeys = mutableSetOf<String>()
        try {
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(Telephony.Sms.THREAD_ID, Telephony.Sms.ADDRESS),
                "${Telephony.Sms.TYPE} != ?",
                arrayOf(Telephony.Sms.MESSAGE_TYPE_INBOX.toString()),
                null
            )?.use { oCursor ->
                val otIdIdx = oCursor.getColumnIndex(Telephony.Sms.THREAD_ID)
                val oAddrIdx = oCursor.getColumnIndex(Telephony.Sms.ADDRESS)
                while (oCursor.moveToNext()) {
                    if (otIdIdx != -1) {
                        val tid = oCursor.getLong(otIdIdx)
                        if (tid > 0) outgoingThreads.add(tid)
                    }
                    if (oAddrIdx != -1) {
                        val addr = oCursor.getString(oAddrIdx)
                        if (!addr.isNullOrBlank()) {
                            val cKey = com.ripple.chat.sms.AddressNormalizer.canonicalKey(addr)
                            if (cKey.isNotBlank()) outgoingCanonicalKeys.add(cKey)
                        }
                    }
                }
            }
        } catch (_: Exception) {}

        // Query all SMS ordered by date DESC so the first row per thread is the latest message
        val uri = Telephony.Sms.CONTENT_URI
        val projection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.THREAD_ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
            Telephony.Sms.READ,
            Telephony.Sms.TYPE,
            Telephony.Sms.STATUS
        )
        
        val customKeywords = CategoryKeywordManager.getAllKeywords(context)
        val nonSpamThreadIds = nonSpamPrefs.getStringSet("non_spam_threads", emptySet())?.mapNotNull { it.toLongOrNull() }?.toSet() ?: emptySet()
        val nonSpamAddresses = nonSpamPrefs.getStringSet("non_spam_addresses", emptySet()) ?: emptySet()

        val unreadCountsByThread = mutableMapOf<Long, Int>()
        try {
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(Telephony.Sms.THREAD_ID),
                "${Telephony.Sms.READ} = 0",
                null,
                null
            )?.use { uCursor ->
                val tidIdx = uCursor.getColumnIndex(Telephony.Sms.THREAD_ID)
                if (tidIdx != -1) {
                    while (uCursor.moveToNext()) {
                        val tId = uCursor.getLong(tidIdx)
                        unreadCountsByThread[tId] = (unreadCountsByThread[tId] ?: 0) + 1
                    }
                }
            }
        } catch (e: Exception) {
            // Non-fatal, unread counts will fallback to 1 if unread
        }

        val seenThreadIds = mutableSetOf<Long>()
        val threadsByCanonicalKey = mutableMapOf<String, ChatThread>()

        try {
            context.contentResolver.query(
                uri,
                projection,
                null,
                null,
                Telephony.Sms.DEFAULT_SORT_ORDER
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(Telephony.Sms._ID)
                val threadIdIdx = cursor.getColumnIndex(Telephony.Sms.THREAD_ID)
                val addressIdx = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
                val bodyIdx = cursor.getColumnIndex(Telephony.Sms.BODY)
                val dateIdx = cursor.getColumnIndex(Telephony.Sms.DATE)
                val readIdx = cursor.getColumnIndex(Telephony.Sms.READ)
                val typeIdx = cursor.getColumnIndex(Telephony.Sms.TYPE)
                val statusIdx = cursor.getColumnIndex(Telephony.Sms.STATUS)

                while (cursor.moveToNext()) {
                    var threadId = if (threadIdIdx != -1) cursor.getLong(threadIdIdx) else 0L
                    var rawAddress = if (addressIdx != -1) cursor.getString(addressIdx) else null
                    if (rawAddress.isNullOrBlank() && threadId > 0L) {
                        rawAddress = resolveThreadAddressFallback(threadId)
                    }
                    if (rawAddress.isNullOrBlank()) continue
                    val cleanAddress = com.ripple.chat.utils.MessageParser.cleanAddress(rawAddress) ?: rawAddress
                    val canonicalKey = com.ripple.chat.sms.AddressNormalizer.canonicalKey(cleanAddress)

                    if (threadId <= 0L) {
                        threadId = try {
                            Telephony.Threads.getOrCreateThreadId(context, setOf(cleanAddress))
                        } catch (_: Exception) {
                            if (idIdx != -1) cursor.getLong(idIdx) else 0L
                        }
                    }

                    if (filterThreadIds != null && threadId !in filterThreadIds) continue

                    val typeVal = if (typeIdx != -1) cursor.getInt(typeIdx) else Telephony.Sms.MESSAGE_TYPE_INBOX
                    val isSent = typeVal != Telephony.Sms.MESSAGE_TYPE_INBOX
                    val statusVal = if (statusIdx != -1 && !cursor.isNull(statusIdx)) cursor.getInt(statusIdx) else -1
                    val deliveryStatus = when {
                        !isSent -> MessageDeliveryStatus.DELIVERED
                        statusVal == Telephony.Sms.STATUS_COMPLETE -> MessageDeliveryStatus.DELIVERED
                        statusVal == Telephony.Sms.STATUS_PENDING || typeVal == Telephony.Sms.MESSAGE_TYPE_OUTBOX -> MessageDeliveryStatus.PENDING
                        statusVal == Telephony.Sms.STATUS_FAILED || typeVal == Telephony.Sms.MESSAGE_TYPE_FAILED -> MessageDeliveryStatus.FAILED
                        else -> MessageDeliveryStatus.SENT
                    }

                    val hasOutgoing = isSent || threadId in outgoingThreads || (canonicalKey.isNotBlank() && canonicalKey in outgoingCanonicalKeys)

                    // Merge threads with matching canonicalKey (e.g. +91 98765... vs 98765...)
                    if (canonicalKey.isNotBlank() && threadsByCanonicalKey.containsKey(canonicalKey)) {
                        val existing = threadsByCanonicalKey[canonicalKey]!!
                        val rowUnread = if (typeVal == Telephony.Sms.MESSAGE_TYPE_INBOX) {
                            val dbRead = if (readIdx != -1) cursor.getInt(readIdx) == 1 else true
                            if (!dbRead) 1 else 0
                        } else 0
                        if (rowUnread > 0 && !existing.read) {
                            existing.unreadCount += rowUnread
                        }
                        if (hasOutgoing) {
                            existing.hasOutgoing = true
                        }
                        continue
                    }

                    if (!seenThreadIds.add(threadId)) continue

                    val body = if (bodyIdx != -1) cursor.getString(bodyIdx) ?: "" else ""
                    val rawDate = if (dateIdx != -1) cursor.getLong(dateIdx) else 0L
                    val threadDate = if (rawDate in 1L..99_999_999_999L) rawDate * 1000L else rawDate
                    val dbRead = if (readIdx != -1) cursor.getInt(readIdx) == 1 else true

                    val isNonSpam = threadId in nonSpamThreadIds || cleanAddress in nonSpamAddresses || rawAddress in nonSpamAddresses
                    val category = com.ripple.chat.utils.CategoryClassifier.classify(
                        cleanAddress,
                        body,
                        null,
                        customKeywords,
                        isExplicitlyNotSpam = isNonSpam
                    )

                    // Evaluate persistent read override: sent messages are always read, never counted towards unread badge
                    var isRead = if (isSent) true else dbRead
                    if (!isSent && readStatusPrefs.contains("read_state_$threadId")) {
                        val overrideRead = readStatusPrefs.getBoolean("read_state_$threadId", dbRead)
                        val readTime = readStatusPrefs.getLong("read_time_$threadId", 0L)
                        if (overrideRead) {
                            if (readTime > 0L && threadDate > readTime) {
                                isRead = false
                            } else {
                                isRead = true
                            }
                        } else {
                            isRead = false
                        }
                    }

                    val unreadCount = if (isRead || isSent) {
                        0
                    } else {
                        val count = unreadCountsByThread[threadId] ?: 0
                        if (count > 0) count else 1
                    }

                    val newThread = ChatThread(
                        threadId = threadId,
                        address = cleanAddress,
                        body = body,
                        date = threadDate,
                        read = isRead,
                        type = typeVal,
                        category = category,
                        unreadCount = unreadCount,
                        deliveryStatus = deliveryStatus,
                        lastMessageIsFromMe = isSent,
                        hasOutgoing = hasOutgoing
                    )
                    threads.add(newThread)
                    if (canonicalKey.isNotBlank()) {
                        threadsByCanonicalKey[canonicalKey] = newThread
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // Merge MMS conversations so MMS-only threads appear in Inbox and newer MMS previews update SMS threads
        try {
            val mmsHeaders = com.ripple.chat.sms.MmsPduHelper.loadMmsConversationHeaders(context)
            mmsHeaders.forEach { mmsThread ->
                if (filterThreadIds != null && mmsThread.threadId !in filterThreadIds) return@forEach
                val cleanAddr = com.ripple.chat.utils.MessageParser.cleanAddress(mmsThread.address) ?: mmsThread.address
                val cKey = com.ripple.chat.sms.AddressNormalizer.canonicalKey(cleanAddr)
                val existing = threads.find { it.threadId == mmsThread.threadId }
                    ?: if (cKey.isNotBlank()) threadsByCanonicalKey[cKey] else null
                if (existing == null) {
                    threads.add(mmsThread)
                    seenThreadIds.add(mmsThread.threadId)
                    if (cKey.isNotBlank()) threadsByCanonicalKey[cKey] = mmsThread
                } else if (mmsThread.date > existing.date) {
                    val idx = threads.indexOf(existing)
                    if (idx >= 0) {
                        val updated = existing.copy(
                            body = mmsThread.body,
                            date = mmsThread.date,
                            lastMessageIsFromMe = mmsThread.lastMessageIsFromMe,
                            read = existing.read && mmsThread.read
                        )
                        threads[idx] = updated
                        if (cKey.isNotBlank()) threadsByCanonicalKey[cKey] = updated
                    }
                }
            }
        } catch (_: Exception) {}

        // Merge SIM/ICC card SMS so SIM-stored messages also appear in the app
        try {
            val simRecords = SimSmsHelper.loadAllSimMessages(context)
            simRecords.forEach { rec ->
                if (filterThreadIds != null && rec.uiMessageId !in filterThreadIds) return@forEach
                val existing = if (rec.canonicalKey.isNotBlank()) threadsByCanonicalKey[rec.canonicalKey] else null
                if (existing == null) {
                    val simThreadId = try {
                        Telephony.Threads.getOrCreateThreadId(context, setOf(rec.address)).takeIf { it > 0L } ?: rec.uiMessageId
                    } catch (_: Exception) {
                        rec.uiMessageId
                    }
                    if (filterThreadIds != null && simThreadId !in filterThreadIds && rec.uiMessageId !in filterThreadIds) return@forEach
                    if (!seenThreadIds.add(simThreadId)) return@forEach
                    val simThread = ChatThread(
                        threadId = simThreadId,
                        address = rec.address,
                        body = rec.body,
                        date = rec.date,
                        read = rec.isRead,
                        type = if (rec.isSentByMe) Telephony.Sms.MESSAGE_TYPE_SENT else Telephony.Sms.MESSAGE_TYPE_INBOX,
                        category = com.ripple.chat.utils.CategoryClassifier.classify(rec.address, rec.body, null, customKeywords),
                        unreadCount = if (rec.isRead || rec.isSentByMe) 0 else 1,
                        deliveryStatus = if (rec.isSentByMe) MessageDeliveryStatus.SENT else MessageDeliveryStatus.DELIVERED,
                        lastMessageIsFromMe = rec.isSentByMe,
                        hasOutgoing = rec.isSentByMe
                    )
                    threads.add(simThread)
                    if (rec.canonicalKey.isNotBlank()) threadsByCanonicalKey[rec.canonicalKey] = simThread
                } else if (rec.date > existing.date) {
                    val idx = threads.indexOf(existing)
                    if (idx >= 0) {
                        val updated = existing.copy(
                            body = rec.body,
                            date = rec.date,
                            lastMessageIsFromMe = rec.isSentByMe,
                            read = existing.read && rec.isRead
                        )
                        threads[idx] = updated
                        if (rec.canonicalKey.isNotBlank()) threadsByCanonicalKey[rec.canonicalKey] = updated
                    }
                }
            }
        } catch (_: Exception) {}

        // Attempt to fetch contact names and photos via single fast batch query
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
            val numberCache = mutableMapOf<String, Pair<String, String?>>()
            
            try {
                val phoneUri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
                val phoneProj = arrayOf(
                    ContactsContract.CommonDataKinds.Phone.NUMBER,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.PHOTO_URI,
                    ContactsContract.CommonDataKinds.Phone.NORMALIZED_NUMBER
                )
                context.contentResolver.query(phoneUri, phoneProj, null, null, null)?.use { cursor ->
                    val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                    val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                    val photoIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.PHOTO_URI)
                    val normIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NORMALIZED_NUMBER)

                    while (cursor.moveToNext()) {
                        val rawNumber = if (numIdx != -1) cursor.getString(numIdx) else null
                        val name = if (nameIdx != -1) cursor.getString(nameIdx) else null
                        val photo = if (photoIdx != -1) cursor.getString(photoIdx) else null
                        val normalized = if (normIdx != -1) cursor.getString(normIdx) else null

                        if (rawNumber.isNullOrBlank() || name.isNullOrBlank()) continue
                        val pair = Pair(name, photo)

                        val clean = com.ripple.chat.utils.MessageParser.cleanAddress(rawNumber) ?: rawNumber.trim()
                        val digits = clean.filter { it.isDigit() }
                        val last10 = if (digits.length >= 10) digits.takeLast(10) else digits

                        numberCache[rawNumber] = pair
                        numberCache[rawNumber.trim()] = pair
                        numberCache[clean] = pair
                        if (digits.isNotBlank()) {
                            numberCache[digits] = pair
                        }
                        if (last10.length >= 7) {
                            numberCache[last10] = pair
                        }
                        if (!normalized.isNullOrBlank()) {
                            numberCache[normalized] = pair
                            val normDigits = normalized.filter { it.isDigit() }
                            if (normDigits.isNotBlank()) {
                                numberCache[normDigits] = pair
                            }
                        }
                        if (digits.length == 10) {
                            numberCache["+91$digits"] = pair
                            numberCache["91$digits"] = pair
                            numberCache["0$digits"] = pair
                        } else if (digits.length == 12 && digits.startsWith("91")) {
                            numberCache["+$digits"] = pair
                            numberCache[digits.substring(2)] = pair
                        } else if (digits.length == 11 && digits.startsWith("0")) {
                            numberCache[digits.substring(1)] = pair
                            numberCache["+91${digits.substring(1)}"] = pair
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
            
            threads.forEach { thread ->
                val cleanAddr = com.ripple.chat.utils.MessageParser.cleanAddress(thread.address) ?: thread.address
                val parts = cleanAddr.split(Regex("[,;]+")).map { it.trim() }.filter { it.isNotEmpty() }
                if (parts.size > 1) {
                    // Group/multi-recipient thread: resolve each number and join names
                    val resolvedNames = parts.map { number ->
                        val cleanPart = com.ripple.chat.utils.MessageParser.cleanAddress(number) ?: number
                        val pDigits = cleanPart.filter { it.isDigit() }
                        val pLast10 = if (pDigits.length >= 10) pDigits.takeLast(10) else pDigits
                        numberCache[number]?.first 
                            ?: numberCache[cleanPart]?.first 
                            ?: numberCache[pDigits]?.first 
                            ?: (if (pLast10.length >= 7) numberCache[pLast10]?.first else null) 
                            ?: number
                    }
                    thread.contactName = resolvedNames.joinToString(", ")
                    // Use the first contact's photo as the thread avatar
                    thread.contactPhotoUri = parts.firstNotNullOfOrNull {
                        val cleanPart = com.ripple.chat.utils.MessageParser.cleanAddress(it) ?: it
                        val pDigits = cleanPart.filter { it.isDigit() }
                        val pLast10 = if (pDigits.length >= 10) pDigits.takeLast(10) else pDigits
                        numberCache[it]?.second 
                            ?: numberCache[cleanPart]?.second 
                            ?: numberCache[pDigits]?.second 
                            ?: (if (pLast10.length >= 7) numberCache[pLast10]?.second else null)
                    }
                } else {
                    // Single-address thread
                    val pureDigits = cleanAddr.filter { it.isDigit() }
                    val last10 = if (pureDigits.length >= 10) pureDigits.takeLast(10) else pureDigits
                    val digitsWithPlus = if (cleanAddr.startsWith("+")) "+$pureDigits" else pureDigits

                    val match = numberCache[thread.address] 
                        ?: numberCache[cleanAddr] 
                        ?: numberCache[digitsWithPlus] 
                        ?: numberCache[pureDigits] 
                        ?: (if (last10.length >= 7) numberCache[last10] else null)
                        ?: (if (pureDigits.length == 10) numberCache["+91$pureDigits"] ?: numberCache["91$pureDigits"] else null)
                        ?: (if (pureDigits.length == 12 && pureDigits.startsWith("91")) numberCache["+$pureDigits"] ?: numberCache[pureDigits.substring(2)] else null)

                    match?.let { (name, photoUri) ->
                        thread.contactName = name
                        thread.contactPhotoUri = photoUri
                    }
                }
            }
        }
        
        // Re-evaluate category for all threads with resolved contactName and phone number heuristics
        val spamOverrideIds = getSpamOverrideThreadIds()
        val spamOverrideAddrs = getSpamOverrideAddresses()
        val blockedAddrs = getBlockedAddresses()
        threads.forEach { thread ->
            val cleanAddr = com.ripple.chat.utils.MessageParser.cleanAddress(thread.address) ?: thread.address
            val canonical = com.ripple.chat.sms.AddressNormalizer.canonicalKey(cleanAddr)
            val isBlockedOrSpam = thread.threadId in spamOverrideIds ||
                cleanAddr in spamOverrideAddrs ||
                thread.address in spamOverrideAddrs ||
                cleanAddr in blockedAddrs ||
                thread.address in blockedAddrs ||
                (canonical.isNotBlank() && canonical in blockedAddrs)
            val isNonSpam = thread.threadId in nonSpamThreadIds || cleanAddr in nonSpamAddresses || thread.address in nonSpamAddresses
            val isPhoneNum = !thread.address.any { it.isLetter() } && thread.address.filter { it.isDigit() }.length >= 7
            val hasResolvedContact = !thread.contactName.isNullOrBlank() && thread.contactName != thread.address && thread.contactName != cleanAddr
            val isAlphanumeric = com.ripple.chat.sms.AddressNormalizer.isAlphanumericSender(thread.address)

            // Rule: Explicit spam/block overrides win; otherwise outgoing personal/contact threads are PERSONAL.
            thread.category = if (isBlockedOrSpam) {
                SmsCategory.SPAM
            } else if ((thread.hasOutgoing || thread.lastMessageIsFromMe) && !isAlphanumeric) {
                SmsCategory.PERSONAL
            } else if (hasResolvedContact) {
                SmsCategory.PERSONAL
            } else {
                val classified = com.ripple.chat.utils.CategoryClassifier.classify(
                    thread.address,
                    thread.body,
                    thread.contactName,
                    customKeywords,
                    isExplicitlyNotSpam = isNonSpam
                )
                if (classified == SmsCategory.OTHERS && isPhoneNum) {
                    SmsCategory.PERSONAL
                } else {
                    classified
                }
            }
        }
        
        return@withContext threads
    }

    suspend fun getAllFinanceMessages(maxRows: Int = 3000): List<ChatThread> =
        getAllFinanceEntries(maxRows = maxRows, clearedBeforeMs = 0L).map { it.second }

    suspend fun getAllFinanceEntries(
        maxRows: Int = 3000,
        clearedBeforeMs: Long = 0L,
        defaultCurrency: com.ripple.chat.data.finance.AppCurrency = com.ripple.chat.data.finance.AppCurrency.INR
    ): List<Pair<String, ChatThread>> = withContext(Dispatchers.IO) {
        val result = mutableListOf<Pair<String, ChatThread>>()
        val customKeywords = CategoryKeywordManager.getAllKeywords(context)
        val nonSpamThreadIds = getNonSpamThreadIds()
        val nonSpamAddresses = getNonSpamAddresses()
        val deletedThreadIds = TrashManager(context).getDeletedThreadIds()
        val blockedAddresses = getBlockedAddresses()
        val spamOverrideIds = getSpamOverrideThreadIds()
        val spamOverrideAddrs = getSpamOverrideAddresses()

        val projection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.THREAD_ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
            Telephony.Sms.READ,
            Telephony.Sms.TYPE
        )
        try {
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                projection,
                null,
                null,
                Telephony.Sms.DEFAULT_SORT_ORDER
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(Telephony.Sms._ID)
                val tidIdx = cursor.getColumnIndex(Telephony.Sms.THREAD_ID)
                val addrIdx = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
                val bodyIdx = cursor.getColumnIndex(Telephony.Sms.BODY)
                val dateIdx = cursor.getColumnIndex(Telephony.Sms.DATE)
                val readIdx = cursor.getColumnIndex(Telephony.Sms.READ)
                val typeIdx = cursor.getColumnIndex(Telephony.Sms.TYPE)
                var count = 0
                while (cursor.moveToNext() && count < maxRows) {
                    count++
                    val smsId = if (idIdx != -1) cursor.getLong(idIdx) else count.toLong()
                    val rawAddr = if (addrIdx != -1) cursor.getString(addrIdx) else null
                    if (rawAddr.isNullOrBlank()) continue
                    val body = if (bodyIdx != -1) cursor.getString(bodyIdx) ?: "" else continue
                    if (body.isBlank()) continue
                    val cleanAddr = com.ripple.chat.utils.MessageParser.cleanAddress(rawAddr) ?: rawAddr
                    val tid = if (tidIdx != -1) cursor.getLong(tidIdx) else 0L
                    if (tid in deletedThreadIds || tid in spamOverrideIds) continue
                    val cKey = com.ripple.chat.sms.AddressNormalizer.canonicalKey(cleanAddr)
                    if (cleanAddr in blockedAddresses || rawAddr in blockedAddresses || (cKey.isNotBlank() && cKey in blockedAddresses)) continue
                    if (cleanAddr in spamOverrideAddrs || rawAddr in spamOverrideAddrs) continue

                    val rawDate = if (dateIdx != -1) cursor.getLong(dateIdx) else 0L
                    val msgDate = if (rawDate in 1L..99_999_999_999L) rawDate * 1000L else rawDate
                    if (clearedBeforeMs > 0L && msgDate <= clearedBeforeMs) continue

                    val isRead = if (readIdx != -1) cursor.getInt(readIdx) == 1 else true
                    val typeVal = if (typeIdx != -1) cursor.getInt(typeIdx) else Telephony.Sms.MESSAGE_TYPE_INBOX
                    if (typeVal != Telephony.Sms.MESSAGE_TYPE_INBOX) continue
                    val isNonSpam = tid in nonSpamThreadIds || cleanAddr in nonSpamAddresses || rawAddr in nonSpamAddresses
                    val category = com.ripple.chat.utils.CategoryClassifier.classify(
                        cleanAddr,
                        body,
                        null,
                        customKeywords,
                        isExplicitlyNotSpam = isNonSpam
                    )
                    if (category == SmsCategory.SPAM || category == SmsCategory.OTP) continue
                    val syntheticThread = ChatThread(tid, cleanAddr, body, msgDate, isRead, typeVal, category = SmsCategory.FINANCE)
                    val previewParsed = com.ripple.chat.data.finance.FinanceParser.parse(syntheticThread, defaultCurrency, context)
                    val isFinancialSenderOrCat = category == SmsCategory.FINANCE ||
                        com.ripple.chat.sms.AddressNormalizer.isAlphanumericSender(rawAddr)
                    if (previewParsed.amount > 0.0 &&
                        previewParsed.direction != com.ripple.chat.data.finance.TransactionDirection.UNKNOWN &&
                        isFinancialSenderOrCat
                    ) {
                        result.add("sms_$smsId" to syntheticThread)
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // Also scan SIM ICC inbox messages for financial transactions
        try {
            SimSmsHelper.loadAllSimMessages(context).forEach { sim ->
                if (sim.isSentByMe) return@forEach
                if (clearedBeforeMs > 0L && sim.date <= clearedBeforeMs) return@forEach
                if (isBlocked(sim.address)) return@forEach
                val category = com.ripple.chat.utils.CategoryClassifier.classify(sim.address, sim.body, null, customKeywords)
                if (category == SmsCategory.SPAM || category == SmsCategory.OTP) return@forEach
                val synthetic = ChatThread(sim.uiMessageId, sim.address, sim.body, sim.date, sim.isRead, Telephony.Sms.MESSAGE_TYPE_INBOX, category = SmsCategory.FINANCE)
                val preview = com.ripple.chat.data.finance.FinanceParser.parse(synthetic, defaultCurrency, context)
                if (preview.amount > 0.0 &&
                    preview.direction != com.ripple.chat.data.finance.TransactionDirection.UNKNOWN &&
                    (category == SmsCategory.FINANCE || com.ripple.chat.sms.AddressNormalizer.isAlphanumericSender(sim.address))
                ) {
                    result.add("sim_${sim.uiMessageId}" to synthetic)
                }
            }
        } catch (_: Exception) {}

        result
    }

    fun getSpamOverrideThreadIds(): Set<Long> {
        return spamOverridePrefs.getStringSet("spam_threads", emptySet())?.mapNotNull { it.toLongOrNull() }?.toSet() ?: emptySet()
    }

    fun getSpamOverrideAddresses(): Set<String> {
        return spamOverridePrefs.getStringSet("spam_addresses", emptySet()) ?: emptySet()
    }

    fun markAsSpam(threadIds: Set<Long>, addresses: Set<String> = emptySet()) {
        unmarkAsNonSpam(threadIds, addresses)
        val curIds = getSpamOverrideThreadIds().toMutableSet().apply { addAll(threadIds) }
        val curAddrs = getSpamOverrideAddresses().toMutableSet().apply { addAll(addresses.filter { it.isNotBlank() }) }
        spamOverridePrefs.edit()
            .putStringSet("spam_threads", curIds.map { it.toString() }.toSet())
            .putStringSet("spam_addresses", curAddrs)
            .apply()
    }

    fun unmarkAsSpam(threadIds: Set<Long>, addresses: Set<String> = emptySet()) {
        val curIds = getSpamOverrideThreadIds().toMutableSet().apply { removeAll(threadIds) }
        val curAddrs = getSpamOverrideAddresses().toMutableSet().apply { removeAll(addresses) }
        spamOverridePrefs.edit()
            .putStringSet("spam_threads", curIds.map { it.toString() }.toSet())
            .putStringSet("spam_addresses", curAddrs)
            .apply()
    }

    fun getBlockedAddresses(): Set<String> {
        return blockedPrefs.getStringSet("blocked_addresses", emptySet()) ?: emptySet()
    }

    fun isBlocked(address: String?): Boolean {
        if (address.isNullOrBlank()) return false
        val clean = com.ripple.chat.utils.MessageParser.cleanAddress(address) ?: address
        val canonical = com.ripple.chat.sms.AddressNormalizer.canonicalKey(clean)
        val blocked = getBlockedAddresses()
        return address in blocked || clean in blocked || (canonical.isNotBlank() && canonical in blocked)
    }

    fun blockAddress(address: String) {
        if (address.isBlank()) return
        val clean = com.ripple.chat.utils.MessageParser.cleanAddress(address) ?: address
        val canonical = com.ripple.chat.sms.AddressNormalizer.canonicalKey(clean)
        val cur = getBlockedAddresses().toMutableSet()
        cur.add(address)
        cur.add(clean)
        if (canonical.isNotBlank()) cur.add(canonical)
        blockedPrefs.edit().putStringSet("blocked_addresses", cur).apply()
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
            try {
                if (android.provider.BlockedNumberContract.canCurrentUserBlockNumbers(context)) {
                    val values = android.content.ContentValues().apply {
                        put(android.provider.BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER, clean)
                    }
                    context.contentResolver.insert(android.provider.BlockedNumberContract.BlockedNumbers.CONTENT_URI, values)
                }
            } catch (_: Exception) {}
        }
    }

    fun unblockAddress(address: String) {
        if (address.isBlank()) return
        val clean = com.ripple.chat.utils.MessageParser.cleanAddress(address) ?: address
        val canonical = com.ripple.chat.sms.AddressNormalizer.canonicalKey(clean)
        val cur = getBlockedAddresses().toMutableSet()
        cur.remove(address)
        cur.remove(clean)
        if (canonical.isNotBlank()) cur.remove(canonical)
        blockedPrefs.edit().putStringSet("blocked_addresses", cur).apply()
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
            try {
                if (android.provider.BlockedNumberContract.canCurrentUserBlockNumbers(context)) {
                    android.provider.BlockedNumberContract.unblock(context, clean)
                }
            } catch (_: Exception) {}
        }
    }

    fun getNonSpamThreadIds(): Set<Long> {
        return nonSpamPrefs.getStringSet("non_spam_threads", emptySet())?.mapNotNull { it.toLongOrNull() }?.toSet() ?: emptySet()
    }

    fun getNonSpamAddresses(): Set<String> {
        return nonSpamPrefs.getStringSet("non_spam_addresses", emptySet()) ?: emptySet()
    }

    fun markAsNonSpam(threadIds: Set<Long>, addresses: Set<String> = emptySet()) {
        unmarkAsSpam(threadIds, addresses)
        val currentIds = getNonSpamThreadIds().toMutableSet()
        currentIds.addAll(threadIds)
        val currentAddrs = getNonSpamAddresses().toMutableSet()
        currentAddrs.addAll(addresses.filter { it.isNotBlank() })
        nonSpamPrefs.edit()
            .putStringSet("non_spam_threads", currentIds.map { it.toString() }.toSet())
            .putStringSet("non_spam_addresses", currentAddrs)
            .apply()
    }

    fun unmarkAsNonSpam(threadIds: Set<Long>, addresses: Set<String> = emptySet()) {
        val currentIds = getNonSpamThreadIds().toMutableSet()
        currentIds.removeAll(threadIds)
        val currentAddrs = getNonSpamAddresses().toMutableSet()
        currentAddrs.removeAll(addresses)
        nonSpamPrefs.edit()
            .putStringSet("non_spam_threads", currentIds.map { it.toString() }.toSet())
            .putStringSet("non_spam_addresses", currentAddrs)
            .apply()
    }

    suspend fun deleteConversation(threadId: Long) = deleteConversationsBatch(listOf(threadId))

    suspend fun deleteConversationsBatch(threadIds: Collection<Long>) = withContext(Dispatchers.IO) {
        if (threadIds.isEmpty()) return@withContext
        try {
            val simIds = threadIds.filter { it <= SimSmsHelper.SIM_MESSAGE_ID_BASE }
            simIds.forEach { SimSmsHelper.deleteSimMessageByUiId(context, it) }

            val deviceThreadIds = threadIds.filter { it > 0L }.distinct()
            val addresses = mutableSetOf<String>()

            // 1. Collect all addresses belonging to these threads in chunked queries
            deviceThreadIds.chunked(100).forEach { chunk ->
                val placeholders = chunk.joinToString(",") { "?" }
                val args = chunk.map { it.toString() }.toTypedArray()
                try {
                    context.contentResolver.query(
                        Telephony.Sms.CONTENT_URI,
                        arrayOf(Telephony.Sms.ADDRESS),
                        "${Telephony.Sms.THREAD_ID} IN ($placeholders)",
                        args,
                        null
                    )?.use { c ->
                        while (c.moveToNext()) {
                            c.getString(0)?.takeIf { it.isNotBlank() }?.let { addresses.add(it) }
                        }
                    }
                } catch (_: Exception) {}
            }

            // 2. Find any canonical-merged secondary thread IDs in ONE scan
            val allTargetThreadIds = deviceThreadIds.toMutableSet()
            val canonicalKeys = addresses.mapNotNull {
                com.ripple.chat.sms.AddressNormalizer.canonicalKey(
                    com.ripple.chat.utils.MessageParser.cleanAddress(it) ?: it
                ).takeIf { k -> k.isNotBlank() }
            }.toSet()
            if (canonicalKeys.isNotEmpty()) {
                try {
                    context.contentResolver.query(
                        Telephony.Sms.CONTENT_URI,
                        arrayOf(Telephony.Sms.THREAD_ID, Telephony.Sms.ADDRESS),
                        null,
                        null,
                        null
                    )?.use { c ->
                        val tidCol = c.getColumnIndex(Telephony.Sms.THREAD_ID)
                        val addrCol = c.getColumnIndex(Telephony.Sms.ADDRESS)
                        while (c.moveToNext()) {
                            val tid = if (tidCol >= 0) c.getLong(tidCol) else 0L
                            val addr = if (addrCol >= 0) c.getString(addrCol).orEmpty() else ""
                            val ck = com.ripple.chat.sms.AddressNormalizer.canonicalKey(
                                com.ripple.chat.utils.MessageParser.cleanAddress(addr) ?: addr
                            )
                            if (tid > 0L && ck in canonicalKeys) {
                                allTargetThreadIds.add(tid)
                            }
                        }
                    }
                } catch (_: Exception) {}
            }

            // 3. Batch delete SMS, MMS & conversation URIs in chunks of 100
            allTargetThreadIds.toList().chunked(100).forEach { chunk ->
                val placeholders = chunk.joinToString(",") { "?" }
                val args = chunk.map { it.toString() }.toTypedArray()
                try {
                    context.contentResolver.delete(
                        Telephony.Sms.CONTENT_URI,
                        "${Telephony.Sms.THREAD_ID} IN ($placeholders)",
                        args
                    )
                } catch (_: Exception) {}
                try {
                    context.contentResolver.delete(
                        Telephony.Mms.CONTENT_URI,
                        "${Telephony.Mms.THREAD_ID} IN ($placeholders)",
                        args
                    )
                } catch (_: Exception) {}
            }
            allTargetThreadIds.forEach { tid ->
                try {
                    context.contentResolver.delete(Uri.parse("content://sms/conversations/$tid"), null, null)
                } catch (_: Exception) {}
            }

            // 4. Clean scheduled SMS, drafts, read prefs, and SIM ICC records in batch
            val schedMgr = ScheduledSmsManager(context)
            schedMgr.getAllScheduled()
                .filter { it.threadId in allTargetThreadIds || it.address in addresses }
                .forEach { schedMgr.cancel(it.id) }

            val readEditor = readStatusPrefs.edit()
            allTargetThreadIds.forEach { tid ->
                DraftsManager.clearDraft(context, tid, null)
                readEditor.remove("read_state_$tid").remove("read_time_$tid")
            }
            readEditor.apply()

            if (addresses.isNotEmpty()) {
                SimSmsHelper.deleteSimMessagesForAddresses(context, addresses)
                addresses.forEach { addr -> DraftsManager.clearDraft(context, 0L, addr) }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun deleteSpecificMessagesAndSim(
        smsIds: Collection<Long>,
        simUiIds: Collection<Long>,
        mmsIds: Collection<Long> = emptyList()
    ) = withContext(Dispatchers.IO) {
        try {
            smsIds.filter { it > 0L }.distinct().chunked(100).forEach { chunk ->
                val placeholders = chunk.joinToString(",") { "?" }
                val args = chunk.map { it.toString() }.toTypedArray()
                try {
                    context.contentResolver.delete(
                        Telephony.Sms.CONTENT_URI,
                        "${Telephony.Sms._ID} IN ($placeholders)",
                        args
                    )
                } catch (_: Exception) {}
            }
            mmsIds.filter { it > 0L }.distinct().chunked(100).forEach { chunk ->
                val placeholders = chunk.joinToString(",") { "?" }
                val args = chunk.map { it.toString() }.toTypedArray()
                try {
                    context.contentResolver.delete(
                        Telephony.Mms.CONTENT_URI,
                        "${Telephony.Mms._ID} IN ($placeholders)",
                        args
                    )
                } catch (_: Exception) {}
            }
            simUiIds.forEach { SimSmsHelper.deleteSimMessageByUiId(context, it) }
            context.sendBroadcast(android.content.Intent("com.ripple.chat.NEW_SMS").apply { setPackage(context.packageName) })
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun deleteAllMessagesAndSim(resetFinance: Boolean): Boolean = withContext(Dispatchers.IO) {
        try {
            try { context.contentResolver.delete(Telephony.Sms.CONTENT_URI, null, null) } catch (_: Exception) {}
            try { context.contentResolver.delete(Telephony.Sms.CONTENT_URI, "1 = 1", null) } catch (_: Exception) {}
            // Fallback chunk delete by _id in case OEM provider forbids un-where'd delete
            val remainingSmsIds = mutableListOf<Long>()
            try {
                context.contentResolver.query(Telephony.Sms.CONTENT_URI, arrayOf(Telephony.Sms._ID), null, null, null)?.use { c ->
                    while (c.moveToNext()) remainingSmsIds.add(c.getLong(0))
                }
            } catch (_: Exception) {}
            remainingSmsIds.chunked(150).forEach { chunk ->
                val ph = chunk.joinToString(",") { "?" }
                try {
                    context.contentResolver.delete(Telephony.Sms.CONTENT_URI, "${Telephony.Sms._ID} IN ($ph)", chunk.map { it.toString() }.toTypedArray())
                } catch (_: Exception) {}
            }

            try { context.contentResolver.delete(Telephony.Mms.CONTENT_URI, null, null) } catch (_: Exception) {}
            try { context.contentResolver.delete(Telephony.Mms.CONTENT_URI, "1 = 1", null) } catch (_: Exception) {}
            val remainingMmsIds = mutableListOf<Long>()
            try {
                context.contentResolver.query(Telephony.Mms.CONTENT_URI, arrayOf(Telephony.Mms._ID), null, null, null)?.use { c ->
                    while (c.moveToNext()) remainingMmsIds.add(c.getLong(0))
                }
            } catch (_: Exception) {}
            remainingMmsIds.chunked(150).forEach { chunk ->
                val ph = chunk.joinToString(",") { "?" }
                try {
                    context.contentResolver.delete(Telephony.Mms.CONTENT_URI, "${Telephony.Mms._ID} IN ($ph)", chunk.map { it.toString() }.toTypedArray())
                } catch (_: Exception) {}
            }

            try { context.contentResolver.delete(Uri.parse("content://sms/conversations"), null, null) } catch (_: Exception) {}
            SimSmsHelper.deleteAllSimMessages(context)

            context.getSharedPreferences("trash_prefs", Context.MODE_PRIVATE).edit().clear().apply()
            context.getSharedPreferences("permanently_deleted_prefs", Context.MODE_PRIVATE).edit().clear().apply()
            context.getSharedPreferences("starred_prefs", Context.MODE_PRIVATE).edit().clear().apply()
            context.getSharedPreferences("archived_prefs", Context.MODE_PRIVATE).edit().clear().apply()
            context.getSharedPreferences("brome_read_status_prefs", Context.MODE_PRIVATE).edit().clear().apply()
            context.getSharedPreferences("brome_drafts_prefs", Context.MODE_PRIVATE).edit().clear().apply()
            context.getSharedPreferences("brome_scheduled_sms_prefs", Context.MODE_PRIVATE).edit().clear().apply()
            context.getSharedPreferences("brome_rich_attachments_prefs", Context.MODE_PRIVATE).edit().clear().apply()
            context.getSharedPreferences("otp_banner_prefs", Context.MODE_PRIVATE).edit().clear().apply()
            TrashManager(context).restore(TrashManager(context).getDeletedThreadIds())

            if (resetFinance) {
                com.ripple.chat.data.finance.FinanceStateManager.clearFinanceData(context, clearCategoryOverrides = true)
            } else {
                com.ripple.chat.data.finance.FinanceStateManager.notifyChanged()
            }
            context.sendBroadcast(android.content.Intent("com.ripple.chat.NEW_SMS").apply { setPackage(context.packageName) })
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    private fun resolveThreadAddressFallback(threadId: Long): String? {
        try {
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(Telephony.Sms.ADDRESS),
                "${Telephony.Sms.THREAD_ID} = ? AND ${Telephony.Sms.ADDRESS} IS NOT NULL",
                arrayOf(threadId.toString()),
                null
            )?.use { c ->
                while (c.moveToNext()) {
                    val addr = c.getString(0)
                    if (!addr.isNullOrBlank()) return addr
                }
            }
        } catch (_: Exception) {}
        return null
    }

    suspend fun markAsRead(threadId: Long) = withContext(Dispatchers.IO) {
        try {
            readStatusPrefs.edit()
                .putBoolean("read_state_$threadId", true)
                .putLong("read_time_$threadId", System.currentTimeMillis())
                .apply()

            val values = android.content.ContentValues().apply {
                put(Telephony.Sms.READ, 1)
                put(Telephony.Sms.SEEN, 1)
            }
            context.contentResolver.update(
                Telephony.Sms.CONTENT_URI,
                values,
                "${Telephony.Sms.THREAD_ID} = ? AND ${Telephony.Sms.READ} = 0",
                arrayOf(threadId.toString())
            )
            val uri = Uri.parse("content://sms/conversations/$threadId")
            context.contentResolver.update(uri, values, "${Telephony.Sms.READ} = 0", null)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun markAllAsRead(threadIds: List<Long>) = withContext(Dispatchers.IO) {
        try {
            val editor = readStatusPrefs.edit()
            val now = System.currentTimeMillis()
            threadIds.forEach { tid ->
                editor.putBoolean("read_state_$tid", true)
                editor.putLong("read_time_$tid", now)
            }
            editor.apply()

            val values = android.content.ContentValues().apply {
                put(Telephony.Sms.READ, 1)
                put(Telephony.Sms.SEEN, 1)
            }
            threadIds.forEach { threadId ->
                context.contentResolver.update(
                    Telephony.Sms.CONTENT_URI,
                    values,
                    "${Telephony.Sms.THREAD_ID} = ? AND ${Telephony.Sms.READ} = 0",
                    arrayOf(threadId.toString())
                )
                val uri = Uri.parse("content://sms/conversations/$threadId")
                context.contentResolver.update(uri, values, "${Telephony.Sms.READ} = 0", null)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun markAsUnread(threadId: Long) = withContext(Dispatchers.IO) {
        try {
            readStatusPrefs.edit()
                .putBoolean("read_state_$threadId", false)
                .remove("read_time_$threadId")
                .apply()

            val values = android.content.ContentValues().apply {
                put(Telephony.Sms.READ, 0)
                put(Telephony.Sms.SEEN, 0)
            }
            context.contentResolver.update(
                Telephony.Sms.CONTENT_URI,
                values,
                "${Telephony.Sms.THREAD_ID} = ? AND ${Telephony.Sms.READ} = 1",
                arrayOf(threadId.toString())
            )
            val uri = Uri.parse("content://sms/conversations/$threadId")
            context.contentResolver.update(uri, values, "${Telephony.Sms.READ} = 1", null)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun markAllAsUnread(threadIds: List<Long>) = withContext(Dispatchers.IO) {
        try {
            val editor = readStatusPrefs.edit()
            threadIds.forEach { tid ->
                editor.putBoolean("read_state_$tid", false)
                editor.remove("read_time_$tid")
            }
            editor.apply()

            val values = android.content.ContentValues().apply {
                put(Telephony.Sms.READ, 0)
                put(Telephony.Sms.SEEN, 0)
            }
            threadIds.forEach { threadId ->
                context.contentResolver.update(
                    Telephony.Sms.CONTENT_URI,
                    values,
                    "${Telephony.Sms.THREAD_ID} = ? AND ${Telephony.Sms.READ} = 1",
                    arrayOf(threadId.toString())
                )
                val uri = Uri.parse("content://sms/conversations/$threadId")
                context.contentResolver.update(uri, values, "${Telephony.Sms.READ} = 1", null)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}






