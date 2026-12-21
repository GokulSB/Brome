package com.ripple.chat.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object DraftsManager {
    private const val PREFS_NAME = "brome_drafts_prefs"
    private const val KEY_BY_THREAD = "draft_thread_"
    private const val KEY_BY_ADDR = "draft_addr_"

    private val _draftsByThread = MutableStateFlow<Map<Long, String>>(emptyMap())
    val draftsByThread: StateFlow<Map<Long, String>> = _draftsByThread.asStateFlow()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun refreshCache(context: Context) {
        val all = prefs(context).all
        val map = mutableMapOf<Long, String>()
        all.forEach { (k, v) ->
            if (k.startsWith(KEY_BY_THREAD) && v is String && v.isNotBlank()) {
                k.removePrefix(KEY_BY_THREAD).toLongOrNull()?.let { tid ->
                    map[tid] = v
                }
            }
        }
        _draftsByThread.value = map
    }

    fun getDraft(context: Context, threadId: Long, address: String?): String {
        val p = prefs(context)
        if (threadId > 0L) {
            val byTid = p.getString("$KEY_BY_THREAD$threadId", null)
            if (!byTid.isNullOrBlank()) return byTid
        }
        if (!address.isNullOrBlank()) {
            val clean = com.ripple.chat.utils.MessageParser.cleanAddress(address) ?: address
            return p.getString("$KEY_BY_ADDR$clean", "").orEmpty()
        }
        return ""
    }

    fun saveDraft(context: Context, threadId: Long, address: String?, text: String) {
        val p = prefs(context)
        val trimmed = text
        val editor = p.edit()
        if (threadId > 0L) {
            if (trimmed.isBlank()) editor.remove("$KEY_BY_THREAD$threadId")
            else editor.putString("$KEY_BY_THREAD$threadId", trimmed)
        }
        if (!address.isNullOrBlank()) {
            val clean = com.ripple.chat.utils.MessageParser.cleanAddress(address) ?: address
            if (trimmed.isBlank()) editor.remove("$KEY_BY_ADDR$clean")
            else editor.putString("$KEY_BY_ADDR$clean", trimmed)
        }
        editor.apply()
        refreshCache(context)
    }

    fun clearDraft(context: Context, threadId: Long, address: String?) {
        saveDraft(context, threadId, address, "")
    }
}
