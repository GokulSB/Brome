package com.ripple.chat.data

import android.content.Context
import com.ripple.chat.sms.AddressNormalizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Persists per-contact notification mute state keyed by canonical phone/sender address.
 * Muted senders still receive & store SMS normally, while alert notifications are silenced.
 */
object ContactMuteManager {
    private const val PREFS_NAME = "brome_muted_contacts_prefs"
    private const val KEY_MUTED_SET = "muted_canonical_keys"

    private val _mutedKeys = MutableStateFlow<Set<String>>(emptySet())
    val mutedKeys: StateFlow<Set<String>> = _mutedKeys.asStateFlow()

    @Volatile
    private var loaded = false

    internal fun canonicalKey(address: String): String {
        val clean = AddressNormalizer.cleanAndSanitize(address)
        if (clean.isBlank()) return ""
        return if (clean.any { it.isLetter() }) {
            clean.lowercase()
        } else {
            val digits = clean.filter { it.isDigit() }
            if (digits.length >= 10) digits.takeLast(10) else digits
        }
    }

    internal fun matchesMutedKeys(address: String?, keys: Set<String>): Boolean {
        if (address.isNullOrBlank() || keys.isEmpty()) return false
        return address.split(Regex("[,;]+")).any { part ->
            val k = canonicalKey(part.trim())
            k.isNotEmpty() && k in keys
        }
    }

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            _mutedKeys.value = prefs.getStringSet(KEY_MUTED_SET, emptySet())?.toSet() ?: emptySet()
            loaded = true
        }
    }

    fun isMuted(context: Context, address: String?): Boolean {
        if (address.isNullOrBlank()) return false
        ensureLoaded(context)
        return matchesMutedKeys(address, _mutedKeys.value)
    }

    fun setMuted(context: Context, address: String, muted: Boolean) {
        val parts = address.split(Regex("[,;]+")).mapNotNull { part ->
            canonicalKey(part.trim()).takeIf { it.isNotEmpty() }
        }
        if (parts.isEmpty()) return
        ensureLoaded(context)
        val next = _mutedKeys.value.toMutableSet()
        if (muted) next.addAll(parts) else next.removeAll(parts.toSet())
        _mutedKeys.value = next.toSet()
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_MUTED_SET, _mutedKeys.value)
            .apply()
    }

    fun toggleMuted(context: Context, address: String): Boolean {
        val nowMuted = !isMuted(context, address)
        setMuted(context, address, nowMuted)
        return nowMuted
    }
}
