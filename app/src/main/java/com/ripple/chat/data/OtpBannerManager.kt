package com.ripple.chat.data

import android.content.Context
import android.content.SharedPreferences
import com.ripple.chat.utils.OtpParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class OtpBannerItem(
    val id: String,
    val threadId: Long,
    val sender: String,
    val code: String,
    val expiresAt: Long,
    val durationMs: Long,
    val usedDefaultExpiry: Boolean,
    val receivedAt: Long,
    val fullText: String
)

class OtpBannerManager(context: Context? = null) {
    private val prefs: SharedPreferences? =
        context?.applicationContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _items = MutableStateFlow<List<OtpBannerItem>>(emptyList())
    val items: StateFlow<List<OtpBannerItem>> = _items.asStateFlow()

    private val _dismissedIds = MutableStateFlow<Set<String>>(
        prefs?.getStringSet(KEY_DISMISSED_IDS, emptySet())?.toSet() ?: emptySet()
    )
    val dismissedIds: StateFlow<Set<String>> = _dismissedIds.asStateFlow()

    companion object {
        private const val PREFS_NAME = "otp_banner_prefs"
        private const val KEY_DISMISSED_IDS = "dismissed_otp_ids"
        private const val MAX_STORED_IDS = 150
        private const val MAX_SCAN_AGE_MS = 60 * 60 * 1000L

        fun buildItemId(threadId: Long, receivedAtMs: Long, code: String): String {
            return "${threadId}_${receivedAtMs}_${code}"
        }

        fun normalizeTimestampMs(rawTimestamp: Long): Long {
            return if (rawTimestamp in 1L..99_999_999_999L) rawTimestamp * 1000L else rawTimestamp
        }
    }

    fun processMessage(
        threadId: Long,
        sender: String,
        fullText: String,
        receivedAt: Long,
        now: Long = System.currentTimeMillis()
    ) {
        val receivedAtMs = normalizeTimestampMs(receivedAt)
        val parseResult = OtpParser.parseOtp(fullText, receivedAtMs) ?: return
        val id = buildItemId(threadId, receivedAtMs, parseResult.code)

        if (id in _dismissedIds.value) return
        if (now >= parseResult.expiresAt) {
            markHandled(id)
            return
        }
        if (now - receivedAtMs > MAX_SCAN_AGE_MS) return

        val currentList = _items.value.toMutableList()
        if (currentList.any { it.id == id }) {
            return
        }

        // Replace any earlier OTP from the same sender if a newer code just arrived
        val existingSameSender = currentList.indexOfFirst {
            it.sender.equals(sender, ignoreCase = true) && it.receivedAt <= receivedAtMs
        }
        if (existingSameSender != -1 && currentList[existingSameSender].code != parseResult.code) {
            markHandled(currentList[existingSameSender].id)
            currentList.removeAt(existingSameSender)
        }

        val newItem = OtpBannerItem(
            id = id,
            threadId = threadId,
            sender = sender,
            code = parseResult.code,
            expiresAt = parseResult.expiresAt,
            durationMs = parseResult.durationMs,
            usedDefaultExpiry = parseResult.usedDefaultExpiry,
            receivedAt = receivedAtMs,
            fullText = fullText
        )

        currentList.add(0, newItem)
        _items.value = currentList
            .filter { it.expiresAt > now && it.id !in _dismissedIds.value }
            .sortedByDescending { it.receivedAt }
    }

    fun dismissItem(id: String) {
        markHandled(id)
        _items.value = _items.value.filter { it.id != id }
    }

    fun pruneExpired(now: Long = System.currentTimeMillis()) {
        val current = _items.value
        if (current.isEmpty()) return

        val expired = current.filter { now >= it.expiresAt }
        if (expired.isNotEmpty()) {
            expired.forEach { markHandled(it.id) }
            _items.value = current.filter { now < it.expiresAt && it.id !in _dismissedIds.value }
        }
    }

    fun scanThreads(threads: List<ChatThread>, now: Long = System.currentTimeMillis()) {
        pruneExpired(now)

        val validUnreadThreadIds = threads
            .filter { !it.read && !it.lastMessageIsFromMe }
            .map { it.threadId }
            .toSet()

        _items.value = _items.value.filter {
            it.threadId in validUnreadThreadIds && now < it.expiresAt && it.id !in _dismissedIds.value
        }

        threads.forEach { thread ->
            if (thread.read || thread.lastMessageIsFromMe) return@forEach
            val receivedAtMs = normalizeTimestampMs(thread.date)
            if (receivedAtMs <= now && now - receivedAtMs <= MAX_SCAN_AGE_MS) {
                val sender = thread.contactName ?: thread.address
                processMessage(thread.threadId, sender, thread.body, receivedAtMs, now)
            }
        }
    }

    private fun markHandled(id: String) {
        if (id in _dismissedIds.value) return
        val updated = (_dismissedIds.value + id).let { set ->
            if (set.size > MAX_STORED_IDS) set.toList().takeLast(MAX_STORED_IDS).toSet() else set
        }
        _dismissedIds.value = updated
        prefs?.edit()?.putStringSet(KEY_DISMISSED_IDS, updated)?.apply()
    }
}
