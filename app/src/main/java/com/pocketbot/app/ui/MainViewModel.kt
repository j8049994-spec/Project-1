package com.pocketbot.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pocketbot.app.data.local.BotEntity
import com.pocketbot.app.data.local.MemoryFactEntity
import com.pocketbot.app.data.local.MessageEntity
import com.pocketbot.app.data.local.RoutineEntity
import com.pocketbot.app.domain.BotRepository
import com.pocketbot.app.domain.EntitlementRepository
import com.pocketbot.app.domain.LocalByokEntitlementRepository
import com.pocketbot.app.domain.ProviderPresets
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = BotRepository(application)
    val entitlements: EntitlementRepository = LocalByokEntitlementRepository()

    val bots: StateFlow<List<BotEntity>> = repo.observeBots()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isSending = MutableStateFlow(false)
    val isSending: StateFlow<Boolean> = _isSending.asStateFlow()

    fun observeBot(botId: Long): Flow<BotEntity?> = repo.observeBot(botId)
    fun observeMessages(botId: Long): Flow<List<MessageEntity>> = repo.observeMessages(botId)
    fun observeMemories(botId: Long): Flow<List<MemoryFactEntity>> = repo.observeMemories(botId)
    fun observeRoutines(botId: Long): Flow<List<RoutineEntity>> = repo.observeRoutines(botId)

    fun getApiKey(providerId: String): String = repo.getApiKey(providerId)
    fun saveApiKey(providerId: String, key: String) = repo.saveApiKey(providerId, key)
    fun hasAnyKey(): Boolean = ProviderPresets.ALL.any { repo.hasApiKey(it.id) }

    fun sendMessage(botId: Long, text: String) {
        if (_isSending.value) return
        viewModelScope.launch {
            _isSending.value = true
            try {
                repo.sendMessage(botId, text)
            } finally {
                _isSending.value = false
            }
        }
    }

    fun resolveApproval(message: MessageEntity, approved: Boolean) {
        viewModelScope.launch {
            _isSending.value = true
            try {
                repo.resolveApproval(message, approved)
            } finally {
                _isSending.value = false
            }
        }
    }

    fun saveBot(bot: BotEntity, onSaved: (Long) -> Unit = {}) {
        viewModelScope.launch {
            val id = repo.saveBot(bot)
            onSaved(id)
        }
    }

    fun deleteBot(bot: BotEntity, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            repo.deleteBot(bot)
            onDeleted()
        }
    }

    fun clearChat(botId: Long) {
        viewModelScope.launch { repo.clearChat(botId) }
    }

    fun addMemory(botId: Long, fact: String) {
        viewModelScope.launch { repo.addMemory(botId, fact) }
    }

    fun deleteMemory(fact: MemoryFactEntity) {
        viewModelScope.launch { repo.deleteMemory(fact) }
    }

    fun saveRoutine(routine: RoutineEntity) {
        viewModelScope.launch { repo.saveRoutine(routine) }
    }

    fun toggleRoutine(routine: RoutineEntity, enabled: Boolean) {
        viewModelScope.launch { repo.toggleRoutine(routine, enabled) }
    }

    fun deleteRoutine(routine: RoutineEntity) {
        viewModelScope.launch { repo.deleteRoutine(routine) }
    }
}
