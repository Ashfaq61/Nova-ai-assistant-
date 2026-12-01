package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.background.BackgroundEngineConfig
import com.example.background.BackgroundEngineStateStore
import com.example.data.local.AppPreferencesStore
import com.example.data.local.AppThemeMode
import com.example.data.local.AppUserPreferences
import com.example.data.local.DatabaseBackupManager
import com.example.data.local.GitHubPreferencesStore
import com.example.data.local.PreferredAiLanguage
import com.example.data.local.ResearchCredentialsConfig
import com.example.data.local.ResearchCredentialsStore
import com.example.data.local.StoredGitHubConfig
import com.example.data.local.db.AgentHandoffLogEntity
import com.example.data.local.db.AgentTaskEntity
import com.example.data.local.db.AiMemoryEntity
import com.example.data.local.db.ChatMessageEntity
import com.example.data.local.db.NovaDatabase
import com.example.data.remote.AppUpdateCheckResult
import com.example.data.remote.ConnectionProbeResult
import com.example.data.remote.LiveConnectionTester
import com.example.data.repository.ResearchFirestoreRepository
import com.example.domain.AiBackendStatus
import com.example.domain.AiProviderMode
import com.example.domain.LaunchableAppInfo
import com.example.domain.ManagedToolItem
import com.example.domain.NovaAiGateway
import com.example.domain.NovaChatAndAgentService
import com.example.domain.ToolMarketplaceManager
import com.example.voice.NovaVoiceAssistant
import com.example.voice.VoiceUiStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class AssistantHubUiState(
    val messages: List<ChatMessageEntity> = emptyList(),
    val memories: List<AiMemoryEntity> = emptyList(),
    val agentTasks: List<AgentTaskEntity> = emptyList(),
    val handoffLogs: List<AgentHandoffLogEntity> = emptyList(),
    val preferences: AppUserPreferences = AppUserPreferences(),
    val credentialsConfig: ResearchCredentialsConfig = ResearchCredentialsConfig(),
    val githubConfig: StoredGitHubConfig = StoredGitHubConfig(),
    val backgroundConfig: BackgroundEngineConfig = BackgroundEngineConfig(),
    val voiceStatus: VoiceUiStatus = VoiceUiStatus(),
    val tools: List<ManagedToolItem> = emptyList(),
    val launchableApps: List<LaunchableAppInfo> = emptyList(),
    val probeResults: Map<String, ConnectionProbeResult> = emptyMap(),
    val probingServiceId: String? = null,
    val aiBackendStatus: AiBackendStatus = AiBackendStatus(
        mode = AiProviderMode.BLOCKED_MISSING_CREDENTIALS,
        firebaseAppInitialized = false,
        hasUserGeminiKey = false,
        details = "Checking AI backend...",
    ),
    val updateCheckResult: AppUpdateCheckResult? = null,
    val isCheckingUpdates: Boolean = false,
    val isSendingChat: Boolean = false,
    val isRunningAgents: Boolean = false,
    val isLoadingApps: Boolean = false,
    val hasInternalBackup: Boolean = false,
    val lastBackupNote: String? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
)

class AssistantHubViewModel(
    appContext: Context,
    private val forceGuestMode: Boolean = false,
) : ViewModel() {

    private val context = appContext.applicationContext
    private val database = NovaDatabase.getInstance(context)
    private val preferencesStore = AppPreferencesStore(context)
    private val credentialsStore = ResearchCredentialsStore(context)
    private val githubStore = GitHubPreferencesStore(context)
    private val bgStateStore = BackgroundEngineStateStore(context)
    private val aiGateway = NovaAiGateway(context)
    private val connectionTester = LiveConnectionTester()
    private val voiceAssistant = NovaVoiceAssistant(context)
    private val repository = ResearchFirestoreRepository(
        context = context,
        database = database,
        forceGuestMode = forceGuestMode,
    )
    private val chatAndAgentService = NovaChatAndAgentService(
        context = context,
        database = database,
        repository = repository,
        preferencesStore = preferencesStore,
        aiGateway = aiGateway,
    )
    private val toolManager = ToolMarketplaceManager(context, database, credentialsStore)
    private val backupManager = DatabaseBackupManager(context, database, preferencesStore)

    private data class HubActionSlice(
        val tools: List<ManagedToolItem> = emptyList(),
        val launchableApps: List<LaunchableAppInfo> = emptyList(),
        val probeResults: Map<String, ConnectionProbeResult> = emptyMap(),
        val probingServiceId: String? = null,
        val aiBackendStatus: AiBackendStatus = AiBackendStatus(
            mode = AiProviderMode.BLOCKED_MISSING_CREDENTIALS,
            firebaseAppInitialized = false,
            hasUserGeminiKey = false,
            details = "Checking AI backend...",
        ),
        val updateCheckResult: AppUpdateCheckResult? = null,
        val isCheckingUpdates: Boolean = false,
        val isSendingChat: Boolean = false,
        val isRunningAgents: Boolean = false,
        val isLoadingApps: Boolean = false,
        val hasInternalBackup: Boolean = false,
        val lastBackupNote: String? = null,
        val statusMessage: String? = null,
        val errorMessage: String? = null,
    )

    private val actionState = MutableStateFlow(HubActionSlice())

    private val dbSliceFlow = combine(
        database.chatMessageDao().observeThread(NovaChatAndAgentService.DEFAULT_THREAD_ID).catch { emit(emptyList()) },
        database.aiMemoryDao().observeMemories().catch { emit(emptyList()) },
        database.agentOrchestrationDao().observeAgentTasks().catch { emit(emptyList()) },
        database.agentOrchestrationDao().observeHandoffLogs().catch { emit(emptyList()) },
        toolManager.let { database.installedToolDao().observeInstalledTools().catch { emit(emptyList()) } },
    ) { msgs, mems, aTasks, handoffs, _ ->
        DbSlice(msgs, mems, aTasks, handoffs)
    }

    private data class DbSlice(
        val messages: List<ChatMessageEntity>,
        val memories: List<AiMemoryEntity>,
        val agentTasks: List<AgentTaskEntity>,
        val handoffLogs: List<AgentHandoffLogEntity>,
    )

    private val settingsSliceFlow = combine(
        preferencesStore.preferencesFlow.catch { emit(AppUserPreferences()) },
        credentialsStore.configFlow.catch { emit(ResearchCredentialsConfig()) },
        githubStore.configFlow.catch { emit(StoredGitHubConfig()) },
        bgStateStore.configFlow.catch { emit(BackgroundEngineConfig()) },
        voiceAssistant.status,
    ) { prefs, creds, gh, bg, voice ->
        SettingsSlice(prefs, creds, gh, bg, voice)
    }

    private data class SettingsSlice(
        val preferences: AppUserPreferences,
        val credentialsConfig: ResearchCredentialsConfig,
        val githubConfig: StoredGitHubConfig,
        val backgroundConfig: BackgroundEngineConfig,
        val voiceStatus: VoiceUiStatus,
    )

    val uiState: StateFlow<AssistantHubUiState> = combine(
        dbSliceFlow,
        settingsSliceFlow,
        actionState,
    ) { db, cfg, act ->
        AssistantHubUiState(
            messages = db.messages,
            memories = db.memories,
            agentTasks = db.agentTasks,
            handoffLogs = db.handoffLogs,
            preferences = cfg.preferences,
            credentialsConfig = cfg.credentialsConfig,
            githubConfig = cfg.githubConfig,
            backgroundConfig = cfg.backgroundConfig,
            voiceStatus = cfg.voiceStatus,
            tools = act.tools,
            launchableApps = act.launchableApps,
            probeResults = act.probeResults,
            probingServiceId = act.probingServiceId,
            aiBackendStatus = act.aiBackendStatus,
            updateCheckResult = act.updateCheckResult,
            isCheckingUpdates = act.isCheckingUpdates,
            isSendingChat = act.isSendingChat,
            isRunningAgents = act.isRunningAgents,
            isLoadingApps = act.isLoadingApps,
            hasInternalBackup = act.hasInternalBackup,
            lastBackupNote = act.lastBackupNote,
            statusMessage = act.statusMessage,
            errorMessage = act.errorMessage,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = AssistantHubUiState(),
    )

    init {
        refreshToolsAndStatuses()
    }

    fun refreshToolsAndStatuses() {
        viewModelScope.launch {
            val aiStatus = aiGateway.getBackendStatus()
            val tools = toolManager.getResolvedTools()
            val hasInternal = backupManager.hasInternalSnapshot()
            actionState.update {
                it.copy(
                    aiBackendStatus = aiStatus,
                    tools = tools,
                    hasInternalBackup = hasInternal,
                )
            }
        }
    }

    fun sendChatMessage(text: String, attachedImage: Bitmap? = null) {
        if (actionState.value.isSendingChat) return
        val clean = text.trim()
        if (clean.isBlank() && attachedImage == null) return

        viewModelScope.launch {
            actionState.update { it.copy(isSendingChat = true, errorMessage = null, statusMessage = null) }
            val result = chatAndAgentService.sendChatMessage(
                userText = clean,
                attachedImage = attachedImage,
            )
            result.fold(
                onSuccess = { replyMsg ->
                    actionState.update { it.copy(isSendingChat = false) }
                    val prefs = preferencesStore.getPreferences()
                    if (prefs.ttsAutoSpeakReplies && replyMsg.role == "ASSISTANT") {
                        voiceAssistant.speak(replyMsg.content, prefs.aiLanguage)
                    }
                },
                onFailure = { err ->
                    actionState.update {
                        it.copy(
                            isSendingChat = false,
                            errorMessage = err.message ?: "AI message could not be processed.",
                        )
                    }
                },
            )
            refreshToolsAndStatuses()
        }
    }

    fun resolveChatApproval(messageId: String, approve: Boolean) {
        viewModelScope.launch {
            actionState.update { it.copy(isSendingChat = true) }
            chatAndAgentService.resolveChatApproval(messageId, approve).fold(
                onSuccess = { note ->
                    actionState.update { it.copy(isSendingChat = false, statusMessage = note) }
                },
                onFailure = { err ->
                    actionState.update { it.copy(isSendingChat = false, errorMessage = err.message) }
                },
            )
        }
    }

    fun clearChatThread() {
        viewModelScope.launch {
            database.chatMessageDao().clearThread(NovaChatAndAgentService.DEFAULT_THREAD_ID)
            actionState.update { it.copy(statusMessage = "Chat thread cleared.") }
        }
    }

    fun speakText(text: String) {
        viewModelScope.launch {
            val lang = preferencesStore.getPreferences().aiLanguage
            voiceAssistant.speak(text, lang)
        }
    }

    fun stopSpeaking() {
        voiceAssistant.stopSpeaking()
    }

    fun startVoiceInput(onTranscript: (String) -> Unit) {
        viewModelScope.launch {
            val lang = preferencesStore.getPreferences().aiLanguage
            voiceAssistant.startListening(lang, onTranscript)
        }
    }

    fun stopVoiceInput() {
        voiceAssistant.stopListening()
    }

    fun setAiLanguage(language: PreferredAiLanguage) {
        viewModelScope.launch {
            preferencesStore.setAiLanguage(language)
            actionState.update { it.copy(statusMessage = "Assistant language switched to ${language.label}.") }
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch {
            preferencesStore.setThemeMode(mode)
            actionState.update { it.copy(statusMessage = "Theme updated to ${mode.label}.") }
        }
    }

    fun setAutoSaveMemories(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setAutoSaveMemories(enabled) }
    }

    fun setTtsAutoSpeak(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setTtsAutoSpeakReplies(enabled) }
    }

    fun setUpdateRepoSlug(slug: String) {
        viewModelScope.launch {
            preferencesStore.setUpdateRepoSlug(slug)
            actionState.update { it.copy(statusMessage = "Saved release update repository.") }
        }
    }

    fun saveMemory(
        id: String? = null,
        category: String,
        key: String,
        value: String,
        isPinned: Boolean = false,
    ) {
        if (key.isBlank() || value.isBlank()) {
            actionState.update { it.copy(errorMessage = "Memory key and value must not be empty.") }
            return
        }
        viewModelScope.launch {
            database.aiMemoryDao().upsertMemory(
                AiMemoryEntity(
                    id = id ?: "mem_${UUID.randomUUID().toString().take(10)}",
                    category = category.ifBlank { "USER_NOTE" },
                    memoryKey = key.trim(),
                    memoryValue = value.trim(),
                    isPinned = isPinned,
                    isActive = true,
                    source = "USER",
                    updatedAtMs = System.currentTimeMillis(),
                ),
            )
            actionState.update { it.copy(statusMessage = "Memory '$key' saved to database.") }
        }
    }

    fun toggleMemoryActive(memory: AiMemoryEntity) {
        viewModelScope.launch {
            database.aiMemoryDao().upsertMemory(
                memory.copy(isActive = !memory.isActive, updatedAtMs = System.currentTimeMillis()),
            )
        }
    }

    fun toggleMemoryPinned(memory: AiMemoryEntity) {
        viewModelScope.launch {
            database.aiMemoryDao().upsertMemory(
                memory.copy(isPinned = !memory.isPinned, updatedAtMs = System.currentTimeMillis()),
            )
        }
    }

    fun deleteMemory(id: String) {
        viewModelScope.launch {
            database.aiMemoryDao().deleteMemory(id)
            actionState.update { it.copy(statusMessage = "Memory deleted.") }
        }
    }

    fun runMultiAgentGoal(goal: String, requireApprovalBeforePersist: Boolean) {
        val clean = goal.trim()
        if (clean.isBlank()) {
            actionState.update { it.copy(errorMessage = "Enter a goal for the agent coordinator.") }
            return
        }
        if (actionState.value.isRunningAgents) return
        viewModelScope.launch {
            actionState.update { it.copy(isRunningAgents = true, errorMessage = null, statusMessage = null) }
            chatAndAgentService.runMultiAgentGoal(
                goal = clean,
                approveSensitiveActions = !requireApprovalBeforePersist,
            ).fold(
                onSuccess = { tasks ->
                    val verified = tasks.count { it.verificationPassed }
                    val pending = tasks.count { it.status == "AWAITING_APPROVAL" }
                    actionState.update {
                        it.copy(
                            isRunningAgents = false,
                            statusMessage = "Multi-agent run: $verified verified, $pending awaiting approval.",
                        )
                    }
                },
                onFailure = { err ->
                    actionState.update {
                        it.copy(isRunningAgents = false, errorMessage = err.message ?: "Agent run failed.")
                    }
                },
            )
        }
    }

    fun resolveAgentTaskApproval(taskId: String, approve: Boolean) {
        viewModelScope.launch {
            actionState.update { it.copy(isRunningAgents = true) }
            chatAndAgentService.approveAndExecuteAgentTask(taskId, approve).fold(
                onSuccess = { task ->
                    actionState.update {
                        it.copy(
                            isRunningAgents = false,
                            statusMessage = "${task.assignedAgent}: ${task.status} — ${task.resultSummary.ifBlank { task.verificationNotes }}",
                        )
                    }
                },
                onFailure = { err ->
                    actionState.update { it.copy(isRunningAgents = false, errorMessage = err.message) }
                },
            )
        }
    }

    fun retryAgentTask(taskId: String) {
        viewModelScope.launch {
            actionState.update { it.copy(isRunningAgents = true) }
            chatAndAgentService.retryAgentTask(taskId).fold(
                onSuccess = { task ->
                    actionState.update {
                        it.copy(
                            isRunningAgents = false,
                            statusMessage = "Retried ${task.title}: ${task.status}",
                        )
                    }
                },
                onFailure = { err ->
                    actionState.update { it.copy(isRunningAgents = false, errorMessage = err.message) }
                },
            )
        }
    }

    fun installTool(toolId: String) {
        viewModelScope.launch {
            toolManager.installTool(toolId).fold(
                onSuccess = { item ->
                    refreshToolsAndStatuses()
                    actionState.update {
                        it.copy(statusMessage = "${item.spec.displayName}: ${item.status.label}")
                    }
                },
                onFailure = { err ->
                    actionState.update { it.copy(errorMessage = err.message) }
                },
            )
        }
    }

    fun uninstallTool(toolId: String) {
        viewModelScope.launch {
            toolManager.uninstallTool(toolId).fold(
                onSuccess = { item ->
                    refreshToolsAndStatuses()
                    actionState.update {
                        it.copy(statusMessage = "${item.spec.displayName} uninstalled.")
                    }
                },
                onFailure = { err ->
                    actionState.update { it.copy(errorMessage = err.message) }
                },
            )
        }
    }

    fun loadLaunchableApps() {
        viewModelScope.launch {
            actionState.update { it.copy(isLoadingApps = true) }
            val apps = toolManager.queryLaunchableDeviceApps(limit = 60)
            actionState.update { it.copy(isLoadingApps = false, launchableApps = apps) }
        }
    }

    fun launchDeviceApp(packageName: String) {
        toolManager.launchInstalledApp(packageName).onFailure { err ->
            actionState.update { it.copy(errorMessage = err.message ?: "Unable to launch app.") }
        }
    }

    fun saveCredentialField(
        geminiKey: String? = null,
        googleKey: String? = null,
        googleCx: String? = null,
        youtubeKey: String? = null,
        youtubeOAuthClientId: String? = null,
        telegramBotToken: String? = null,
        backendUrl: String? = null,
        backendToken: String? = null,
    ) {
        viewModelScope.launch {
            credentialsStore.saveExtendedCredentials(
                geminiApiKey = geminiKey,
                googleApiKey = googleKey,
                googleCx = googleCx,
                youtubeApiKey = youtubeKey,
                youtubeOAuthClientId = youtubeOAuthClientId,
                telegramBotToken = telegramBotToken,
                backendBearerToken = backendToken,
            )
            if (backendUrl != null) {
                val cleanUrl = backendUrl.trim()
                val current = bgStateStore.getConfig()
                bgStateStore.saveSettings(
                    wifiOnly = current.wifiOnlyResearch,
                    telegramChannels = current.telegramChannels,
                    backendSchedulerUrl = cleanUrl,
                    researchIntervalHours = current.researchIntervalHours,
                    failureNotificationsEnabled = current.failureNotificationsEnabled,
                )
            }
            refreshToolsAndStatuses()
            actionState.update { it.copy(statusMessage = "Credentials saved & encrypted locally.") }
        }
    }

    fun testLiveConnection(
        serviceId: String,
        enteredGeminiKey: String = "",
        enteredGoogleKey: String = "",
        enteredGoogleCx: String = "",
        enteredYouTubeKey: String = "",
        enteredYouTubeOAuth: String = "",
        enteredTelegramToken: String = "",
        enteredGitHubToken: String = "",
        enteredBackendUrl: String = "",
        enteredBackendToken: String = "",
    ) {
        viewModelScope.launch {
            actionState.update { it.copy(probingServiceId = serviceId, errorMessage = null) }
            val result: ConnectionProbeResult = when (serviceId) {
                "ai_service" -> {
                    val keyToUse = enteredGeminiKey.trim().ifBlank { credentialsStore.getGeminiApiKey().orEmpty() }
                    connectionTester.testAiService(context, overrideGeminiKey = keyToUse.ifBlank { null })
                }

                "telegram_bot" -> {
                    val token = enteredTelegramToken.trim().ifBlank { credentialsStore.getTelegramBotToken().orEmpty() }
                    connectionTester.testTelegramBot(token)
                }

                "google_search" -> {
                    val saved = credentialsStore.getGoogleSearchCredentials()
                    val key = enteredGoogleKey.trim().ifBlank { saved?.first.orEmpty() }
                    val cx = enteredGoogleCx.trim().ifBlank { saved?.second.orEmpty() }
                    connectionTester.testGoogleSearch(key, cx)
                }

                "youtube_api" -> {
                    val key = enteredYouTubeKey.trim().ifBlank { credentialsStore.getYouTubeApiKey().orEmpty() }
                    val oauth = enteredYouTubeOAuth.trim().ifBlank { credentialsStore.getYouTubeOAuthClientId() }
                    connectionTester.testYouTubeApi(key, oauth)
                }

                "github_pat" -> {
                    val token = enteredGitHubToken.trim().ifBlank { githubStore.getDecryptedToken().orEmpty() }
                    connectionTester.testGitHubToken(token)
                }

                "backend_scheduler" -> {
                    val url = enteredBackendUrl.trim().ifBlank { bgStateStore.getConfig().backendSchedulerUrl }
                    val tok = enteredBackendToken.trim().ifBlank { credentialsStore.getBackendBearerToken().orEmpty() }
                    connectionTester.testBackendScheduler(url, tok)
                }

                else -> ConnectionProbeResult(
                    serviceId = serviceId,
                    serviceName = serviceId,
                    connected = false,
                    statusLabel = "UNKNOWN SERVICE",
                    latencyMs = 0L,
                    details = "Unsupported probe target.",
                )
            }

            actionState.update { slice ->
                slice.copy(
                    probingServiceId = null,
                    probeResults = slice.probeResults + (serviceId to result),
                    statusMessage = "${result.serviceName}: ${result.statusLabel} (${result.latencyMs}ms)",
                )
            }
        }
    }

    fun exportBackupToUri(uri: Uri) {
        viewModelScope.launch {
            backupManager.exportToUri(uri).fold(
                onSuccess = { stats ->
                    val note = "Exported ${stats.totalRecords} records (${stats.breakdown})."
                    actionState.update {
                        it.copy(hasInternalBackup = true, lastBackupNote = note, statusMessage = note)
                    }
                },
                onFailure = { err ->
                    actionState.update { it.copy(errorMessage = err.message ?: "Backup export failed.") }
                },
            )
        }
    }

    fun saveInternalBackupSnapshot() {
        viewModelScope.launch {
            backupManager.exportToJson().fold(
                onSuccess = { (_, stats) ->
                    val note = "Saved local snapshot (${stats.totalRecords} records: ${stats.breakdown})."
                    actionState.update {
                        it.copy(hasInternalBackup = true, lastBackupNote = note, statusMessage = note)
                    }
                },
                onFailure = { err ->
                    actionState.update { it.copy(errorMessage = err.message ?: "Local snapshot failed.") }
                },
            )
        }
    }

    fun importBackupFromUri(uri: Uri) {
        viewModelScope.launch {
            backupManager.importFromUri(uri).fold(
                onSuccess = { res ->
                    refreshToolsAndStatuses()
                    actionState.update {
                        it.copy(lastBackupNote = res.summary, statusMessage = res.summary)
                    }
                },
                onFailure = { err ->
                    actionState.update { it.copy(errorMessage = err.message ?: "Backup restore failed.") }
                },
            )
        }
    }

    fun restoreInternalSnapshot() {
        viewModelScope.launch {
            backupManager.restoreLatestInternalSnapshot().fold(
                onSuccess = { res ->
                    refreshToolsAndStatuses()
                    actionState.update {
                        it.copy(lastBackupNote = res.summary, statusMessage = res.summary)
                    }
                },
                onFailure = { err ->
                    actionState.update { it.copy(errorMessage = err.message ?: "Internal restore failed.") }
                },
            )
        }
    }

    fun checkForAppUpdates(repoSlugOverride: String? = null) {
        viewModelScope.launch {
            actionState.update { it.copy(isCheckingUpdates = true, errorMessage = null) }
            val prefs = preferencesStore.getPreferences()
            val gh = githubStore.configFlow
            val ghToken = githubStore.getDecryptedToken()
            val configuredGh = uiState.value.githubConfig
            val slug = repoSlugOverride?.trim()?.takeIf { it.contains('/') }
                ?: prefs.updateRepoSlug.takeIf { it.contains('/') }
                ?: if (configuredGh.ownerLogin.isNotBlank() && configuredGh.repoName.isNotBlank()) {
                    "${configuredGh.ownerLogin}/${configuredGh.repoName}"
                } else {
                    ""
                }

            val res = connectionTester.checkGitHubLatestRelease(repoSlug = slug, token = ghToken)
            actionState.update {
                it.copy(
                    isCheckingUpdates = false,
                    updateCheckResult = res,
                    statusMessage = res.notes.lineSequence().firstOrNull(),
                )
            }
        }
    }

    fun clearMessages() {
        actionState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    override fun onCleared() {
        voiceAssistant.release()
        super.onCleared()
    }
}
