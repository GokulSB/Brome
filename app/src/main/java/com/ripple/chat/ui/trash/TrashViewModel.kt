package com.ripple.chat.ui.trash

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ripple.chat.data.ChatThread
import com.ripple.chat.data.SmsRepository
import com.ripple.chat.data.TrashManager
import com.ripple.chat.data.finance.FinanceStateManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class TrashViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = SmsRepository(application)
    private val trashManager = TrashManager(application)

    private val _deletedThreads = MutableStateFlow<List<ChatThread>>(emptyList())
    val deletedThreads: StateFlow<List<ChatThread>> = _deletedThreads

    private var loadJob: Job? = null

    init {
        loadTrash()
    }

    fun loadTrash() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val deletedIds = trashManager.deletedThreads.value.keys
            if (deletedIds.isEmpty()) {
                _deletedThreads.value = emptyList()
            } else {
                val allThreads = repository.getConversations(deletedIds)
                _deletedThreads.value = allThreads
            }
        }
    }

    fun restoreThread(threadId: Long) {
        trashManager.restore(threadId)
        _deletedThreads.value = _deletedThreads.value.filterNot { it.threadId == threadId }
        FinanceStateManager.notifyChanged()
        getApplication<Application>().sendBroadcast(
            Intent("com.ripple.chat.NEW_SMS").apply { setPackage(getApplication<Application>().packageName) }
        )
    }

    fun permanentlyDeleteThread(threadId: Long) {
        loadJob?.cancel()
        trashManager.permanentlyDelete(threadId)
        _deletedThreads.value = _deletedThreads.value.filterNot { it.threadId == threadId }
        viewModelScope.launch {
            repository.deleteConversationsBatch(listOf(threadId))
            FinanceStateManager.notifyChanged()
            getApplication<Application>().sendBroadcast(
                Intent("com.ripple.chat.NEW_SMS").apply { setPackage(getApplication<Application>().packageName) }
            )
        }
    }

    fun emptyTrash() {
        loadJob?.cancel()
        val ids = (trashManager.deletedThreads.value.keys + _deletedThreads.value.map { it.threadId }).distinct()
        if (ids.isEmpty()) {
            _deletedThreads.value = emptyList()
            return
        }
        // Mark permanently deleted and clear UI list immediately on first tap
        trashManager.permanentlyDelete(ids)
        _deletedThreads.value = emptyList()
        viewModelScope.launch {
            repository.deleteConversationsBatch(ids)
            FinanceStateManager.notifyChanged()
            getApplication<Application>().sendBroadcast(
                Intent("com.ripple.chat.NEW_SMS").apply { setPackage(getApplication<Application>().packageName) }
            )
        }
    }
}
