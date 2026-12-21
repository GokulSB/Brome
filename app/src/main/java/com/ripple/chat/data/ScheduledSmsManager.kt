package com.ripple.chat.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.ripple.chat.receiver.ScheduledSmsReceiver
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class ScheduledMessage(
    val id: String,
    val threadId: Long,
    val address: String,
    val body: String,
    val sendAtMs: Long,
    val subId: Int?
)

data class RichAttachment(
    val msgId: Long,
    val threadId: Long,
    val localPath: String,
    val mimeType: String,
    val displayName: String,
    val durationSec: Int = 0
)

class ScheduledSmsManager(private val context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val attPrefs = context.applicationContext.getSharedPreferences(ATT_PREFS_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val PREFS_NAME = "brome_scheduled_sms_prefs"
        private const val KEY_ITEMS = "scheduled_items"
        private const val ATT_PREFS_NAME = "brome_rich_attachments_prefs"
        private const val KEY_ATT_ITEMS = "attachment_items"

        private val _scheduledVersion = MutableStateFlow(0)
        val scheduledVersion: StateFlow<Int> = _scheduledVersion.asStateFlow()
    }

    fun getScheduledForThread(threadId: Long, address: String?): List<ScheduledMessage> {
        return getAllScheduled().filter {
            (threadId > 0L && it.threadId == threadId) ||
                (!address.isNullOrBlank() && it.address.equals(address, ignoreCase = true))
        }.sortedBy { it.sendAtMs }
    }

    fun getAllScheduled(): List<ScheduledMessage> {
        val raw = prefs.getString(KEY_ITEMS, "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val subVal = if (obj.has("subId") && !obj.isNull("subId")) obj.getInt("subId") else null
                    add(
                        ScheduledMessage(
                            id = obj.getString("id"),
                            threadId = obj.getLong("threadId"),
                            address = obj.getString("address"),
                            body = obj.getString("body"),
                            sendAtMs = obj.getLong("sendAtMs"),
                            subId = subVal
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun getById(id: String): ScheduledMessage? = getAllScheduled().firstOrNull { it.id == id }

    fun schedule(
        threadId: Long,
        address: String,
        body: String,
        sendAtMs: Long,
        subId: Int?
    ): ScheduledMessage {
        val id = "sched_${System.currentTimeMillis()}_${(100..999).random()}"
        val item = ScheduledMessage(
            id = id,
            threadId = threadId,
            address = address,
            body = body,
            sendAtMs = sendAtMs,
            subId = subId
        )
        val updated = getAllScheduled().toMutableList().apply { add(item) }
        saveAll(updated)
        scheduleAlarm(item)
        return item
    }

    fun cancel(id: String) {
        val updated = getAllScheduled().filterNot { it.id == id }
        saveAll(updated)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, ScheduledSmsReceiver::class.java).apply {
            action = ScheduledSmsReceiver.ACTION_SEND_SCHEDULED
            putExtra(ScheduledSmsReceiver.EXTRA_SCHEDULE_ID, id)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            id.hashCode(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }

    fun rearmAllAlarms() {
        val now = System.currentTimeMillis()
        val items = getAllScheduled()
        val kept = mutableListOf<ScheduledMessage>()
        items.forEach { item ->
            if (item.sendAtMs + 24 * 60 * 60 * 1000L < now) {
                // Expired more than 24h ago
            } else {
                val adjusted = if (item.sendAtMs <= now) item.copy(sendAtMs = now + 10_000L) else item
                kept.add(adjusted)
                scheduleAlarm(adjusted)
            }
        }
        if (kept.size != items.size) {
            saveAll(kept)
        }
    }

    private fun saveAll(list: List<ScheduledMessage>) {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("threadId", item.threadId)
                    put("address", item.address)
                    put("body", item.body)
                    put("sendAtMs", item.sendAtMs)
                    if (item.subId != null) put("subId", item.subId)
                }
            )
        }
        prefs.edit().putString(KEY_ITEMS, arr.toString()).apply()
        _scheduledVersion.value += 1
    }

    private fun scheduleAlarm(item: ScheduledMessage) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, ScheduledSmsReceiver::class.java).apply {
            action = ScheduledSmsReceiver.ACTION_SEND_SCHEDULED
            putExtra(ScheduledSmsReceiver.EXTRA_SCHEDULE_ID, item.id)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            item.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, item.sendAtMs, pi)
                } else {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, item.sendAtMs, pi)
                }
            } else {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, item.sendAtMs, pi)
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, item.sendAtMs, pi)
        }
    }

    fun saveAttachment(attachment: RichAttachment) {
        val current = getAttachmentsList().filterNot { it.msgId == attachment.msgId }.toMutableList()
        current.add(attachment)
        val arr = JSONArray()
        current.takeLast(200).forEach { att ->
            arr.put(
                JSONObject().apply {
                    put("msgId", att.msgId)
                    put("threadId", att.threadId)
                    put("localPath", att.localPath)
                    put("mimeType", att.mimeType)
                    put("displayName", att.displayName)
                    put("durationSec", att.durationSec)
                }
            )
        }
        attPrefs.edit().putString(KEY_ATT_ITEMS, arr.toString()).apply()
    }

    fun getAttachmentsMap(): Map<Long, RichAttachment> = getAttachmentsList().associateBy { it.msgId }

    private fun getAttachmentsList(): List<RichAttachment> {
        val raw = attPrefs.getString(KEY_ATT_ITEMS, "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        RichAttachment(
                            msgId = obj.getLong("msgId"),
                            threadId = obj.getLong("threadId"),
                            localPath = obj.getString("localPath"),
                            mimeType = obj.getString("mimeType"),
                            displayName = obj.optString("displayName", "Attachment"),
                            durationSec = obj.optInt("durationSec", 0)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
