package com.ripple.chat.data

import android.Manifest
import android.app.role.RoleManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Telephony
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject

data class BackupRestoreResult(
    val metaCount: Int,
    val smsCount: Int,
    val skippedSmsNotDefault: Boolean
)

object BackupExportManager {

    fun exportBackupJson(context: Context): String {
        val app = context.applicationContext
        val starredPrefs = app.getSharedPreferences("starred_prefs", Context.MODE_PRIVATE)
        val archivedPrefs = app.getSharedPreferences("archived_prefs", Context.MODE_PRIVATE)
        val blockedPrefs = app.getSharedPreferences("blocked_prefs", Context.MODE_PRIVATE)
        val spamPrefs = app.getSharedPreferences("spam_override_prefs", Context.MODE_PRIVATE)
        val draftsPrefs = app.getSharedPreferences("brome_drafts_prefs", Context.MODE_PRIVATE)

        val root = JSONObject()
        root.put("version", 1)
        root.put("exportedAt", System.currentTimeMillis())

        root.put("starredIds", JSONArray(starredPrefs.getStringSet("starred_ids", emptySet())?.toList().orEmpty()))
        root.put("archivedIds", JSONArray(archivedPrefs.getStringSet("archived_ids", emptySet())?.toList().orEmpty()))
        root.put("blockedAddresses", JSONArray(blockedPrefs.getStringSet("blocked_addresses", emptySet())?.toList().orEmpty()))
        root.put("spamThreads", JSONArray(spamPrefs.getStringSet("spam_threads", emptySet())?.toList().orEmpty()))
        root.put("spamAddresses", JSONArray(spamPrefs.getStringSet("spam_addresses", emptySet())?.toList().orEmpty()))

        val draftsObj = JSONObject()
        draftsPrefs.all.forEach { (k, v) ->
            if (v is String) draftsObj.put(k, v)
        }
        root.put("drafts", draftsObj)

        val schedArr = JSONArray()
        ScheduledSmsManager(app).getAllScheduled().forEach { s ->
            schedArr.put(
                JSONObject().apply {
                    put("address", s.address)
                    put("body", s.body)
                    put("sendAtMs", s.sendAtMs)
                }
            )
        }
        root.put("scheduledSms", schedArr)

        val smsArr = JSONArray()
        if (ContextCompat.checkSelfPermission(app, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED) {
            try {
                app.contentResolver.query(
                    Telephony.Sms.CONTENT_URI,
                    arrayOf(
                        Telephony.Sms.ADDRESS,
                        Telephony.Sms.BODY,
                        Telephony.Sms.DATE,
                        Telephony.Sms.TYPE,
                        Telephony.Sms.READ
                    ),
                    null,
                    null,
                    Telephony.Sms.DEFAULT_SORT_ORDER
                )?.use { cursor ->
                    val aIdx = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
                    val bIdx = cursor.getColumnIndex(Telephony.Sms.BODY)
                    val dIdx = cursor.getColumnIndex(Telephony.Sms.DATE)
                    val tIdx = cursor.getColumnIndex(Telephony.Sms.TYPE)
                    val rIdx = cursor.getColumnIndex(Telephony.Sms.READ)
                    var count = 0
                    while (cursor.moveToNext() && count < 5000) {
                        val addr = if (aIdx != -1) cursor.getString(aIdx) else null
                        val body = if (bIdx != -1) cursor.getString(bIdx) else null
                        if (addr.isNullOrBlank() || body == null) continue
                        count++
                        smsArr.put(
                            JSONObject().apply {
                                put("address", addr)
                                put("body", body)
                                put("date", if (dIdx != -1) cursor.getLong(dIdx) else System.currentTimeMillis())
                                put("type", if (tIdx != -1) cursor.getInt(tIdx) else Telephony.Sms.MESSAGE_TYPE_INBOX)
                                put("read", if (rIdx != -1) cursor.getInt(rIdx) else 1)
                            }
                        )
                    }
                }
            } catch (_: Exception) {}
        }
        root.put("smsMessages", smsArr)

        return root.toString(2)
    }

    private fun isDefaultSmsApp(context: Context): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val roleManager = context.getSystemService(Context.ROLE_SERVICE) as? RoleManager
                roleManager?.isRoleHeld(RoleManager.ROLE_SMS) == true
            } else {
                Telephony.Sms.getDefaultSmsPackage(context) == context.packageName
            }
        } catch (_: Exception) {
            false
        }
    }

    fun importBackupJson(context: Context, jsonStr: String): BackupRestoreResult {
        val app = context.applicationContext
        val root = JSONObject(jsonStr)
        var metaCount = 0
        var smsCount = 0
        var skippedSmsNotDefault = false

        fun readSet(key: String): Set<String> {
            val arr = root.optJSONArray(key) ?: return emptySet()
            return buildSet {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i)
                    if (v.isNotBlank()) add(v)
                }
            }
        }

        val starred = readSet("starredIds")
        if (starred.isNotEmpty()) {
            val prefs = app.getSharedPreferences("starred_prefs", Context.MODE_PRIVATE)
            val merged = (prefs.getStringSet("starred_ids", emptySet()) ?: emptySet()) + starred
            prefs.edit().putStringSet("starred_ids", merged).apply()
            metaCount += starred.size
        }

        val archived = readSet("archivedIds")
        if (archived.isNotEmpty()) {
            val prefs = app.getSharedPreferences("archived_prefs", Context.MODE_PRIVATE)
            val merged = (prefs.getStringSet("archived_ids", emptySet()) ?: emptySet()) + archived
            prefs.edit().putStringSet("archived_ids", merged).apply()
            metaCount += archived.size
        }

        val blocked = readSet("blockedAddresses")
        if (blocked.isNotEmpty()) {
            val prefs = app.getSharedPreferences("blocked_prefs", Context.MODE_PRIVATE)
            val merged = (prefs.getStringSet("blocked_addresses", emptySet()) ?: emptySet()) + blocked
            prefs.edit().putStringSet("blocked_addresses", merged).apply()
            metaCount += blocked.size
        }

        val spamThreads = readSet("spamThreads")
        val spamAddrs = readSet("spamAddresses")
        if (spamThreads.isNotEmpty() || spamAddrs.isNotEmpty()) {
            val prefs = app.getSharedPreferences("spam_override_prefs", Context.MODE_PRIVATE)
            val mIds = (prefs.getStringSet("spam_threads", emptySet()) ?: emptySet()) + spamThreads
            val mAddrs = (prefs.getStringSet("spam_addresses", emptySet()) ?: emptySet()) + spamAddrs
            prefs.edit()
                .putStringSet("spam_threads", mIds)
                .putStringSet("spam_addresses", mAddrs)
                .apply()
            metaCount += spamThreads.size + spamAddrs.size
        }

        val draftsObj = root.optJSONObject("drafts")
        if (draftsObj != null) {
            val draftsPrefs = app.getSharedPreferences("brome_drafts_prefs", Context.MODE_PRIVATE).edit()
            draftsObj.keys().forEach { k ->
                val v = draftsObj.optString(k)
                if (v.isNotBlank()) {
                    draftsPrefs.putString(k, v)
                    metaCount++
                }
            }
            draftsPrefs.apply()
            DraftsManager.refreshCache(app)
        }

        val smsArr = root.optJSONArray("smsMessages")
        if (smsArr != null && smsArr.length() > 0) {
            if (!isDefaultSmsApp(app) ||
                ContextCompat.checkSelfPermission(app, Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED
            ) {
                skippedSmsNotDefault = true
            } else {
                try {
                    val existingKeys = mutableSetOf<String>()
                    app.contentResolver.query(
                        Telephony.Sms.CONTENT_URI,
                        arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.DATE, Telephony.Sms.BODY),
                        null, null, null
                    )?.use { cur ->
                        val aIdx = cur.getColumnIndex(Telephony.Sms.ADDRESS)
                        val dIdx = cur.getColumnIndex(Telephony.Sms.DATE)
                        val bIdx = cur.getColumnIndex(Telephony.Sms.BODY)
                        while (cur.moveToNext()) {
                            val a = if (aIdx != -1) cur.getString(aIdx).orEmpty() else ""
                            val d = if (dIdx != -1) cur.getLong(dIdx) else 0L
                            val b = if (bIdx != -1) cur.getString(bIdx).orEmpty() else ""
                            existingKeys.add("${a}_${d}_${b.hashCode()}")
                        }
                    }
                    for (i in 0 until smsArr.length()) {
                        val obj = smsArr.getJSONObject(i)
                        val addr = obj.optString("address")
                        val body = obj.optString("body")
                        val date = obj.optLong("date")
                        val type = obj.optInt("type", Telephony.Sms.MESSAGE_TYPE_INBOX)
                        val read = obj.optInt("read", 1)
                        if (addr.isBlank() || date <= 0L) continue
                        val key = "${addr}_${date}_${body.hashCode()}"
                        if (key in existingKeys) continue
                        val threadId = try {
                            Telephony.Threads.getOrCreateThreadId(app, setOf(addr))
                        } catch (_: Exception) {
                            0L
                        }
                        val cv = ContentValues().apply {
                            if (threadId > 0L) put(Telephony.Sms.THREAD_ID, threadId)
                            put(Telephony.Sms.ADDRESS, addr)
                            put(Telephony.Sms.BODY, body)
                            put(Telephony.Sms.DATE, date)
                            put(Telephony.Sms.TYPE, type)
                            put(Telephony.Sms.READ, read)
                            put(Telephony.Sms.SEEN, read)
                        }
                        val inserted = app.contentResolver.insert(Telephony.Sms.CONTENT_URI, cv)
                        if (inserted != null) {
                            existingKeys.add(key)
                            smsCount++
                        }
                    }
                } catch (_: Exception) {}
            }
        }

        app.sendBroadcast(Intent("com.ripple.chat.NEW_SMS").apply { setPackage(app.packageName) })
        return BackupRestoreResult(
            metaCount = metaCount,
            smsCount = smsCount,
            skippedSmsNotDefault = skippedSmsNotDefault
        )
    }
}
