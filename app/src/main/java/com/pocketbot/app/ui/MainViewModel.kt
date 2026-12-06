package com.pocketbot.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pocketbot.app.data.local.AuditLogEntity
import com.pocketbot.app.data.local.BotEntity
import com.pocketbot.app.data.local.BotPageEntity
import com.pocketbot.app.data.local.BotToolEntity
import com.pocketbot.app.data.local.GroupMessageEntity
import com.pocketbot.app.data.local.GroupThreadEntity
import com.pocketbot.app.data.local.MemoryFactEntity
import com.pocketbot.app.data.local.MessageEntity
import com.pocketbot.app.data.local.RoutineEntity
import com.pocketbot.app.domain.BotRepository
import com.pocketbot.app.domain.EntitlementRepository
import com.pocketbot.app.domain.LocalByokEntitlementRepository
import com.pocketbot.app.domain.ParallelBotResponse
import com.pocketbot.app.domain.ProviderPreset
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

    val groupThreads: StateFlow<List<GroupThreadEntity>> = repo.observeGroupThreads()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isSending = MutableStateFlow(false)
    val isSending: StateFlow<Boolean> = _isSending.asStateFlow()

    private val _streamingText = MutableStateFlow("")
    val streamingText: StateFlow<String> = _streamingText.asStateFlow()

    private val _parallelResults = MutableStateFlow<List<ParallelBotResponse>>(emptyList())
    val parallelResults: StateFlow<List<ParallelBotResponse>> = _parallelResults.asStateFlow()

    fun observeBot(botId: Long): Flow<BotEntity?> = repo.observeBot(botId)
    fun observeMessages(botId: Long): Flow<List<MessageEntity>> = repo.observeMessages(botId)
    fun observeMemories(botId: Long): Flow<List<MemoryFactEntity>> = repo.observeMemories(botId)
    fun observeRoutines(botId: Long): Flow<List<RoutineEntity>> = repo.observeRoutines(botId)
    fun observePages(botId: Long): Flow<List<BotPageEntity>> = repo.observePages(botId)
    fun observeTools(botId: Long): Flow<List<BotToolEntity>> = repo.observeTools(botId)
    fun observeAuditLogs(botId: Long): Flow<List<AuditLogEntity>> = repo.observeAuditLogs(botId)

    fun observeGroupThread(threadId: Long): Flow<GroupThreadEntity?> = repo.observeGroupThread(threadId)
    fun observeGroupMessages(threadId: Long): Flow<List<GroupMessageEntity>> = repo.observeGroupMessages(threadId)

    fun getApiKey(providerId: String): String = repo.getApiKey(providerId)
    fun saveApiKey(providerId: String, key: String) = repo.saveApiKey(providerId, key)
    fun hasAnyKey(): Boolean = ProviderPresets.ALL.any { repo.hasApiKey(it.id) }

    suspend fun testConnection(
        providerId: String,
        baseUrl: String,
        apiKey: String,
        model: String
    ): Pair<Boolean, String> = repo.testProviderConnection(providerId, baseUrl, apiKey, model)

    suspend fun fetchModels(providerId: String, baseUrl: String): List<String> {
        return repo.fetchModelsForProvider(providerId, baseUrl, repo.getApiKey(providerId))
    }

    fun applyProviderToAllBots(preset: ProviderPreset, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repo.applyProviderToAllBots(preset)
            onDone()
        }
    }

    fun completeOnboarding(preset: ProviderPreset, apiKey: String, onDone: () -> Unit) {
        viewModelScope.launch {
            repo.completeOnboardingWithProvider(preset, apiKey)
            onDone()
        }
    }

    fun createConversationalBot(onCreated: (Long) -> Unit) {
        viewModelScope.launch {
            val id = repo.createConversationalBot(ProviderPresets.OPENAI.id)
            onCreated(id)
        }
    }

    fun sendMessage(botId: Long, text: String) {
        if (_isSending.value) return
        viewModelScope.launch {
            _isSending.value = true
            _streamingText.value = ""
            try {
                repo.sendMessage(botId, text) { partial -> _streamingText.value = partial }
            } finally {
                _streamingText.value = ""
                _isSending.value = false
            }
        }
    }

    fun resolveApproval(message: MessageEntity, approved: Boolean) {
        viewModelScope.launch {
            _isSending.value = true
            _streamingText.value = ""
            try {
                repo.resolveApproval(message, approved) { partial -> _streamingText.value = partial }
            } finally {
                _streamingText.value = ""
                _isSending.value = false
            }
        }
    }

    fun sendBrowserSnapshot(botId: Long, url: String, pageText: String) {
        viewModelScope.launch {
            _isSending.value = true
            try {
                repo.sendBrowserContextToBot(botId, url, pageText)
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

    fun saveTool(tool: BotToolEntity) {
        viewModelScope.launch { repo.saveTool(tool) }
    }

    fun deleteTool(tool: BotToolEntity) {
        viewModelScope.launch { repo.deleteTool(tool) }
    }

    fun saveRoutine(routine: RoutineEntity) {
        viewModelScope.launch { repo.saveRoutine(routine) }
    }

    fun toggleRoutine(routine: RoutineEntity, enabled: Boolean) {
        viewModelScope.launch { repo.toggleRoutine(routine, enabled) }
    }

    fun runRoutineNow(routine: RoutineEntity) {
        viewModelScope.launch { repo.runRoutineNow(routine) }
    }

    fun deleteRoutine(routine: RoutineEntity) {
        viewModelScope.launch { repo.deleteRoutine(routine) }
    }

    suspend fun getPage(pageId: Long): BotPageEntity? = repo.getPage(pageId)
    fun deletePage(page: BotPageEntity) {
        viewModelScope.launch { repo.deletePage(page) }
    }

    fun runParallelScenario(botIds: List<Long>, prompt: String) {
        if (_isSending.value) return
        viewModelScope.launch {
            _isSending.value = true
            _parallelResults.value = emptyList()
            try {
                _parallelResults.value = repo.runParallelScenario(botIds, prompt)
            } finally {
                _isSending.value = false
            }
        }
    }

    fun sendGroupMessage(threadId: Long, text: String) {
        if (_isSending.value) return
        viewModelScope.launch {
            _isSending.value = true
            try {
                repo.sendGroupMessage(threadId, text)
            } finally {
                _isSending.value = false
            }
        }
    }
}
