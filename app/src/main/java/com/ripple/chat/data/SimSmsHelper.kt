package com.ripple.chat.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import com.ripple.chat.sms.AddressNormalizer
import com.ripple.chat.ui.chat.ChatMessage
import com.ripple.chat.utils.MessageParser

data class SimSmsRecord(
    val uiMessageId: Long,
    val indexOnIcc: Int,
    val iccUri: Uri,
    val subId: Int?,
    val simSlot: Int?,
    val address: String,
    val canonicalKey: String,
    val body: String,
    val date: Long,
    val isSentByMe: Boolean,
    val isRead: Boolean
) {
    fun uniqueStorageKey(): String = "${iccUri}_${indexOnIcc}_${canonicalKey}_${date}_${body.hashCode()}"
}

/**
 * Reads and deletes SMS stored directly on physical SIM / ICC cards (`content://sms/icc`, `icc1`, `icc2`).
 */
object SimSmsHelper {
    private const val PREFS_DELETED_SIM = "brome_deleted_sim_sms_prefs"
    private const val KEY_DELETED_KEYS = "deleted_sim_keys"
    const val SIM_MESSAGE_ID_BASE = -3_000_000L

    private val iccUris = listOf(
        Uri.parse("content://sms/icc"),
        Uri.parse("content://sms/icc1"),
        Uri.parse("content://sms/icc2")
    )

    fun loadAllSimMessages(context: Context): List<SimSmsRecord> {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) {
            return emptyList()
        }
        val deletedKeys = getDeletedSimKeys(context)
        val seenDedupKeys = mutableSetOf<String>()
        val results = mutableListOf<SimSmsRecord>()

        iccUris.forEachIndexed { uriIdx, uri ->
            val slotHint = when (uriIdx) {
                1 -> 1
                2 -> 2
                else -> null
            }
            try {
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val addrIdx = cursor.getColumnIndex("address").takeIf { it >= 0 }
                        ?: cursor.getColumnIndex(Telephony.Sms.ADDRESS)
                    val bodyIdx = cursor.getColumnIndex("body").takeIf { it >= 0 }
                        ?: cursor.getColumnIndex(Telephony.Sms.BODY)
                    val dateIdx = cursor.getColumnIndex("date").takeIf { it >= 0 }
                        ?: cursor.getColumnIndex(Telephony.Sms.DATE)
                    val iccIdxCol = cursor.getColumnIndex("index_on_icc")
                    val idIdx = cursor.getColumnIndex("_id")
                    val statusIdx = cursor.getColumnIndex("status")
                    val subIdx = cursor.getColumnIndex("sub_id")

                    var rowCounter = 0
                    while (cursor.moveToNext()) {
                        rowCounter++
                        val rawAddr = if (addrIdx >= 0) cursor.getString(addrIdx).orEmpty() else ""
                        val body = if (bodyIdx >= 0) cursor.getString(bodyIdx).orEmpty() else ""
                        if (rawAddr.isBlank() || body.isBlank()) continue

                        val cleanAddr = MessageParser.cleanAddress(rawAddr) ?: rawAddr.trim()
                        val canonical = AddressNormalizer.canonicalKey(cleanAddr)
                        val rawDate = if (dateIdx >= 0) cursor.getLong(dateIdx) else 0L
                        val dateMs = when {
                            rawDate <= 0L -> System.currentTimeMillis()
                            rawDate in 1L..99_999_999_999L -> rawDate * 1000L
                            else -> rawDate
                        }
                        val indexOnIcc = when {
                            iccIdxCol >= 0 && !cursor.isNull(iccIdxCol) -> cursor.getInt(iccIdxCol)
                            idIdx >= 0 && !cursor.isNull(idIdx) -> cursor.getInt(idIdx)
                            else -> rowCounter
                        }
                        val statusOnIcc = if (statusIdx >= 0 && !cursor.isNull(statusIdx)) cursor.getInt(statusIdx) else 1
                        val isSent = statusOnIcc == SmsManager.STATUS_ON_ICC_SENT || statusOnIcc == SmsManager.STATUS_ON_ICC_UNSENT
                        val isRead = isSent || statusOnIcc == SmsManager.STATUS_ON_ICC_READ
                        val subId = if (subIdx >= 0 && !cursor.isNull(subIdx)) cursor.getInt(subIdx) else null

                        val dedup = "${canonical}_${body.hashCode()}_$indexOnIcc"
                        if (!seenDedupKeys.add(dedup)) continue

                        val stableUiId = SIM_MESSAGE_ID_BASE - ((uriIdx * 10_000L) + indexOnIcc.coerceAtLeast(rowCounter))
                        val record = SimSmsRecord(
                            uiMessageId = stableUiId,
                            indexOnIcc = indexOnIcc,
                            iccUri = uri,
                            subId = subId,
                            simSlot = slotHint,
                            address = cleanAddr,
                            canonicalKey = canonical,
                            body = body,
                            date = dateMs,
                            isSentByMe = isSent,
                            isRead = isRead
                        )
                        if (record.uniqueStorageKey() !in deletedKeys) {
                            results.add(record)
                        }
                    }
                }
            } catch (_: Exception) {}
        }

        return results
    }

    fun deleteSimMessagesForAddress(context: Context, address: String) {
        deleteSimMessagesForAddresses(context, listOf(address))
    }

    fun deleteSimMessagesForAddresses(context: Context, addresses: Collection<String>) {
        val canonicalKeys = addresses.mapNotNull { addr ->
            AddressNormalizer.canonicalKey(MessageParser.cleanAddress(addr) ?: addr).takeIf { it.isNotBlank() }
        }.toSet()
        if (canonicalKeys.isEmpty()) return
        val allSim = loadAllSimMessages(context)
        allSim.filter { it.canonicalKey in canonicalKeys }.forEach { deleteSimRecord(context, it) }
    }

    fun deleteSimMessageByUiId(context: Context, uiMessageId: Long) {
        val record = loadAllSimMessages(context).firstOrNull { it.uiMessageId == uiMessageId } ?: return
        deleteSimRecord(context, record)
    }

    fun deleteAllSimMessages(context: Context) {
        loadAllSimMessages(context).forEach { deleteSimRecord(context, it) }
        iccUris.forEach { uri ->
            try {
                context.contentResolver.delete(uri, null, null)
            } catch (_: Exception) {}
        }
    }

    fun clearDeletedMarkerPrefs(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS_DELETED_SIM, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .apply()
    }

    private fun deleteSimRecord(context: Context, record: SimSmsRecord) {
        var deleted = false
        try {
            val rowUri = Uri.withAppendedPath(record.iccUri, record.indexOnIcc.toString())
            if (context.contentResolver.delete(rowUri, null, null) > 0) deleted = true
        } catch (_: Exception) {}

        if (!deleted) {
            try {
                val where = "index_on_icc = ?"
                if (context.contentResolver.delete(record.iccUri, where, arrayOf(record.indexOnIcc.toString())) > 0) {
                    deleted = true
                }
            } catch (_: Exception) {}
        }

        if (!deleted) {
            try {
                val sm = resolveSmsManager(context, record.subId)
                // Reflection fallback for deleteMessageFromIcc hidden/system API on OEM builds if permitted
                val method = sm.javaClass.methods.firstOrNull { it.name == "deleteMessageFromIcc" && it.parameterCount == 1 }
                val ok = method?.invoke(sm, record.indexOnIcc) as? Boolean
                if (ok == true) deleted = true
            } catch (_: Exception) {}
        }

        // Always persist local suppression key so read-only carrier SIM slots do not resurrect deleted ICC entries
        markSimKeyDeleted(context, record.uniqueStorageKey())
    }

    @Suppress("DEPRECATION")
    private fun resolveSmsManager(context: Context, subId: Int?): SmsManager {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val base = context.getSystemService(SmsManager::class.java)
            if (subId != null && subId >= 0) base.createForSubscriptionId(subId) else base
        } else if (subId != null && subId >= 0) {
            SmsManager.getSmsManagerForSubscriptionId(subId)
        } else {
            SmsManager.getDefault()
        }
    }

    fun getSimMessagesForAddress(context: Context, addresses: List<String>): List<ChatMessage> {
        if (addresses.isEmpty()) return emptyList()
        val keys = addresses.mapNotNull { AddressNormalizer.canonicalKey(MessageParser.cleanAddress(it) ?: it).takeIf { k -> k.isNotBlank() } }.toSet()
        if (keys.isEmpty()) return emptyList()
        return loadAllSimMessages(context)
            .filter { it.canonicalKey in keys }
            .map { rec ->
                ChatMessage(
                    id = rec.uiMessageId,
                    body = rec.body,
                    date = rec.date,
                    isSentByMe = rec.isSentByMe,
                    simSlot = rec.simSlot,
                    deliveryStatus = if (rec.isSentByMe) MessageDeliveryStatus.SENT else MessageDeliveryStatus.DELIVERED,
                    isRead = rec.isRead
                )
            }
    }

    private fun getDeletedSimKeys(context: Context): Set<String> {
        return context.applicationContext
            .getSharedPreferences(PREFS_DELETED_SIM, Context.MODE_PRIVATE)
            .getStringSet(KEY_DELETED_KEYS, emptySet())
            ?: emptySet()
    }

    private fun markSimKeyDeleted(context: Context, key: String) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_DELETED_SIM, Context.MODE_PRIVATE)
        val cur = prefs.getStringSet(KEY_DELETED_KEYS, emptySet())?.toMutableSet() ?: mutableSetOf()
        cur.add(key)
        prefs.edit().putStringSet(KEY_DELETED_KEYS, cur).apply()
    }
}
