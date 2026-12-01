package com.example.ui

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.background.BackgroundEngineStateStore
import com.example.background.ResearchHealthDiagnosticEngine
import com.example.data.local.ResearchCredentialsConfig
import com.example.data.local.ResearchCredentialsStore
import com.example.data.model.AutonomousTaskItem
import com.example.data.model.DashboardDatabaseMetrics
import com.example.data.model.DiagnosticCheckResult
import com.example.data.model.DiscoveryUiState
import com.example.data.model.EarningPlatform
import com.example.data.model.PlatformLifecycleStatus
import com.example.data.model.ResearchCycleLog
import com.example.data.model.SearchHistoryRecord
import com.example.data.model.StreamState
import com.example.data.model.TelegramPostRecord
import com.example.data.model.TelegramSourceRecord
import com.example.data.model.TelegramSourceType
import com.example.data.model.UserResearchProfile
import com.example.data.model.WorkTaskStatus
import com.example.data.model.YouTubeResearchItem
import com.example.data.remote.TelegramIngestionService
import com.example.data.repository.ResearchFirestoreRepository
import com.example.domain.AutonomousCycleOrchestrator
import com.example.domain.NovaAiResearchEngine
import com.example.domain.PlatformVerificationEngine
import com.example.worker.NovaAutonomousWorker
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

class DiscoveryViewModel(
    private val repository: ResearchFirestoreRepository,
    private val orchestrator: AutonomousCycleOrchestrator,
    private val aiEngine: NovaAiResearchEngine,
    private val appContext: Context,
    private val currentUserId: String,
    private val userDisplayName: String,
    private val telegramService: TelegramIngestionService = TelegramIngestionService(),
    private val credentialsStore: ResearchCredentialsStore = ResearchCredentialsStore(appContext),
    private val bgStateStore: BackgroundEngineStateStore = BackgroundEngineStateStore(appContext),
) : ViewModel() {

    private companion object {
        const val TAG = "DiscoveryVM"
        const val STOP_TIMEOUT_MS = 5000L
    }

    private val profileStream: StateFlow<UserResearchProfile> = repository.observeProfile(currentUserId)
        .map { it ?: UserResearchProfile(userId = currentUserId, displayName = userDisplayName) }
        .catch { error ->
            unwrapStreamError(error)
            emit(UserResearchProfile(userId = currentUserId, displayName = userDisplayName))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UserResearchProfile(userId = currentUserId, displayName = userDisplayName),
        )

    private val platformsStream: StateFlow<StreamState<List<EarningPlatform>>> = repository.observePlatforms(currentUserId)
        .map<List<EarningPlatform>, StreamState<List<EarningPlatform>>> { StreamState.Success(it) }
        .catch { error ->
            val root = unwrapStreamError(error)
            emit(StreamState.Error(root.message ?: "Failed to load platforms."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = StreamState.Loading,
        )

    private val youtubeStream: StateFlow<StreamState<List<YouTubeResearchItem>>> = repository.observeYouTubeFindings(currentUserId)
        .map<List<YouTubeResearchItem>, StreamState<List<YouTubeResearchItem>>> { StreamState.Success(it) }
        .catch { error ->
            val root = unwrapStreamError(error)
            emit(StreamState.Error(root.message ?: "Failed to load YouTube findings."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = StreamState.Loading,
        )

    private val tasksStream: StateFlow<StreamState<List<AutonomousTaskItem>>> = repository.observeWorkTasks(currentUserId)
        .map<List<AutonomousTaskItem>, StreamState<List<AutonomousTaskItem>>> { StreamState.Success(it) }
        .catch { error ->
            val root = unwrapStreamError(error)
            emit(StreamState.Error(root.message ?: "Failed to load tasks."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = StreamState.Loading,
        )

    private val runsStream: StateFlow<StreamState<List<ResearchCycleLog>>> = repository.observeResearchRuns(currentUserId)
        .map<List<ResearchCycleLog>, StreamState<List<ResearchCycleLog>>> { StreamState.Success(it) }
        .catch { error ->
            val root = unwrapStreamError(error)
            emit(StreamState.Error(root.message ?: "Failed to load research history."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = StreamState.Loading,
        )

    private val searchHistoryStream: StateFlow<List<SearchHistoryRecord>> = repository.observeSearchHistory()
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private val telegramSourcesStream: StateFlow<List<TelegramSourceRecord>> = repository.observeTelegramSources()
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private val telegramPostsStream: StateFlow<List<TelegramPostRecord>> = repository.observeTelegramPosts()
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private val dashboardMetricsStream: StateFlow<DashboardDatabaseMetrics> = repository.observeDashboardMetrics()
        .catch { emit(DashboardDatabaseMetrics()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), DashboardDatabaseMetrics())

    val credentialsConfigStream: StateFlow<ResearchCredentialsConfig> = credentialsStore.configFlow
        .catch { emit(ResearchCredentialsConfig()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), ResearchCredentialsConfig())

    private data class ActionState(
        val diagnostics: List<DiagnosticCheckResult> = emptyList(),
        val featureAuditSummary: com.example.background.SystemFeatureAuditSummary = com.example.background.SystemFeatureAuditSummary(),
        val isRunningDiagnostics: Boolean = false,
        val isTestingTelegram: Boolean = false,
        val telegramTestResultMessage: String? = null,
        val isRunningCycle: Boolean = false,
        val activePhaseLabel: String = "",
        val runningTaskId: String? = null,
        val statusMessage: String? = null,
        val errorMessage: String? = null,
    )

    private val actionState = MutableStateFlow(ActionState())

    private val coreTuple = combine(
        profileStream,
        platformsStream,
        youtubeStream,
        tasksStream,
        runsStream,
    ) { profile, platforms, youtube, tasks, runs ->
        DiscoveryUiState(
            profile = profile,
            platformsState = platforms,
            youtubeState = youtube,
            tasksState = tasks,
            runsState = runs,
        )
    }

    private val secondaryTuple = combine(
        searchHistoryStream,
        telegramSourcesStream,
        telegramPostsStream,
        dashboardMetricsStream,
        actionState,
    ) { history, tgSources, tgPosts, metrics, action ->
        SecondarySlice(history, tgSources, tgPosts, metrics, action)
    }

    private data class SecondarySlice(
        val history: List<SearchHistoryRecord>,
        val tgSources: List<TelegramSourceRecord>,
        val tgPosts: List<TelegramPostRecord>,
        val metrics: DashboardDatabaseMetrics,
        val action: ActionState,
    )

    val uiState: StateFlow<DiscoveryUiState> = combine(coreTuple, secondaryTuple) { base, sec ->
        base.copy(
            searchHistory = sec.history,
            telegramSources = sec.tgSources,
            telegramPosts = sec.tgPosts,
            dashboardMetrics = sec.metrics,
            diagnostics = sec.action.diagnostics,
            featureAuditSummary = sec.action.featureAuditSummary,
            isRunningDiagnostics = sec.action.isRunningDiagnostics,
            isTestingTelegram = sec.action.isTestingTelegram,
            telegramTestResultMessage = sec.action.telegramTestResultMessage,
            isRunningCycle = sec.action.isRunningCycle,
            activePhaseLabel = sec.action.activePhaseLabel,
            runningTaskId = sec.action.runningTaskId,
            statusMessage = sec.action.statusMessage,
            errorMessage = sec.action.errorMessage,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = DiscoveryUiState(),
    )

    init {
        viewModelScope.launch {
            try {
                repository.ensureUserProfile(displayName = userDisplayName)
            } catch (t: Throwable) {
                Log.e(TAG, "ensureUserProfile failed during DiscoveryViewModel init", t)
            }
            try {
                val cfg = bgStateStore.getConfig()
                NovaAutonomousWorker.scheduleDailyPipeline(
                    context = appContext,
                    enabled = true,
                    wifiOnly = cfg.wifiOnlyResearch,
                    intervalHours = cfg.researchIntervalHours,
                )
            } catch (t: Throwable) {
                Log.e(TAG, "WorkManager scheduleDailyPipeline failed during DiscoveryViewModel init", t)
            }
            runFullHealthDiagnostics()
        }
    }

    fun runCycleNow(phase: String = "MANUAL_RUN_NOW", customFocus: String = "") {
        if (actionState.value.isRunningCycle) return
        viewModelScope.launch {
            actionState.update {
                it.copy(
                    isRunningCycle = true,
                    activePhaseLabel = "Initializing autonomous research...",
                    errorMessage = null,
                    statusMessage = null,
                )
            }
            val profile = profileStream.value
            val focus = customFocus.ifBlank { profile.customSearchFocus }

            orchestrator.executeCycle(
                cyclePhase = phase,
                customFocus = focus,
                targetRegion = profile.targetRegion.ifBlank { "Pakistan" },
                onPhaseProgress = { step ->
                    actionState.update { it.copy(activePhaseLabel = step) }
                },
            ).fold(
                onSuccess = { log ->
                    actionState.update {
                        it.copy(
                            isRunningCycle = false,
                            activePhaseLabel = "",
                            statusMessage = "Cycle complete: ${log.newPlatformsCount} new saved, ${log.telegramPostsProcessed} Telegram posts, ${log.searchJobsCompleted} search jobs OK.",
                        )
                    }
                    runFullHealthDiagnostics()
                },
                onFailure = { err ->
                    actionState.update {
                        it.copy(
                            isRunningCycle = false,
                            activePhaseLabel = "",
                            errorMessage = err.message ?: "Autonomous research cycle failed.",
                        )
                    }
                },
            )
        }
    }

    fun runFullHealthDiagnostics() {
        viewModelScope.launch {
            actionState.update { it.copy(isRunningDiagnostics = true) }
            val cfg = bgStateStore.getConfig()
            val results = ResearchHealthDiagnosticEngine.runFullPipelineDiagnostics(appContext, repository, cfg)
            val liveAudit = com.example.background.FeatureHealthAuditEngine.computeLiveAudit(appContext)
            actionState.update {
                it.copy(
                    isRunningDiagnostics = false,
                    diagnostics = results,
                    featureAuditSummary = liveAudit,
                )
            }
        }
    }

    fun addTelegramSource(rawHandleOrId: String, displayName: String, sourceType: TelegramSourceType) {
        val clean = TelegramIngestionService.normalizeHandleOrId(rawHandleOrId)
        if (clean.isBlank()) {
            actionState.update { it.copy(errorMessage = "Enter a valid Telegram @handle, t.me link, or channel ID.") }
            return
        }
        viewModelScope.launch {
            val source = TelegramSourceRecord(
                sourceId = "tg_${clean.lowercase(Locale.US)}",
                channelHandleOrId = clean,
                displayName = displayName.ifBlank { "@$clean" },
                sourceType = sourceType.name,
            )
            repository.saveTelegramSource(source)
            testTelegramSource(source)
        }
    }

    fun deleteTelegramSource(sourceId: String) {
        viewModelScope.launch {
            repository.deleteTelegramSource(sourceId)
            actionState.update { it.copy(statusMessage = "Telegram source removed.") }
        }
    }

    fun testTelegramSource(source: TelegramSourceRecord) {
        viewModelScope.launch {
            actionState.update { it.copy(isTestingTelegram = true, telegramTestResultMessage = null) }
            val botToken = credentialsStore.getTelegramBotToken()
            val outcome = telegramService.testTelegramSource(source, botToken)
            repository.saveTelegramSource(outcome.updatedSource)
            if (outcome.samplePosts.isNotEmpty()) {
                repository.saveTelegramPosts(outcome.samplePosts)
            }
            actionState.update {
                it.copy(
                    isTestingTelegram = false,
                    telegramTestResultMessage = outcome.statusMessage,
                    statusMessage = if (outcome.success) outcome.statusMessage else null,
                    errorMessage = if (!outcome.success) outcome.statusMessage else null,
                )
            }
            runFullHealthDiagnostics()
        }
    }

    fun saveTelegramBotToken(token: String) {
        viewModelScope.launch {
            credentialsStore.saveTelegramBotToken(token)
            actionState.update {
                it.copy(
                    statusMessage = if (token.isBlank()) {
                        "Telegram Bot token cleared."
                    } else {
                        "Telegram Bot token encrypted & saved."
                    },
                )
            }
            runFullHealthDiagnostics()
        }
    }

    fun saveSearchCredentials(googleKey: String, cx: String, youtubeKey: String) {
        viewModelScope.launch {
            credentialsStore.saveSearchCredentials(googleKey, cx, youtubeKey)
            actionState.update { it.copy(statusMessage = "Research API credentials encrypted & saved.") }
            runFullHealthDiagnostics()
        }
    }

    fun updatePlatformStatus(platformId: String, newStatus: PlatformLifecycleStatus) {
        viewModelScope.launch {
            repository.updatePlatformStatus(platformId, newStatus).fold(
                onSuccess = {
                    actionState.update { it.copy(statusMessage = "Platform updated to ${newStatus.label}.") }
                    runFullHealthDiagnostics()
                },
                onFailure = { err ->
                    actionState.update { it.copy(errorMessage = err.message) }
                },
            )
        }
    }

    fun reverifyPlatform(platform: EarningPlatform) {
        viewModelScope.launch {
            val verified = PlatformVerificationEngine().verifyPlatform(
                candidate = platform,
                rawSource = null,
                isExistingPlatform = true,
            )
            repository.saveOrUpdatePlatformWithResult(verified).fold(
                onSuccess = {
                    actionState.update { it.copy(statusMessage = "Re-verified ${platform.platformName}: ${verified.verificationStatus}") }
                },
                onFailure = { err ->
                    actionState.update { it.copy(errorMessage = err.message) }
                },
            )
        }
    }

    fun updateSchedulePreferences(
        autoScheduleEnabled: Boolean,
        customFocus: String,
        preferredMethods: String,
    ) {
        viewModelScope.launch {
            repository.updateProfilePreferences(
                autoScheduleEnabled = autoScheduleEnabled,
                customSearchFocus = customFocus,
                preferredPaymentMethods = preferredMethods,
            ).fold(
                onSuccess = {
                    val cfg = bgStateStore.getConfig()
                    NovaAutonomousWorker.scheduleDailyPipeline(
                        context = appContext,
                        enabled = autoScheduleEnabled,
                        wifiOnly = cfg.wifiOnlyResearch,
                        intervalHours = cfg.researchIntervalHours,
                    )
                    actionState.update {
                        it.copy(statusMessage = "Schedule & preferences saved.")
                    }
                },
                onFailure = { err ->
                    actionState.update {
                        it.copy(errorMessage = err.message ?: "Failed to save preferences.")
                    }
                },
            )
        }
    }

    fun executeAiTaskPrep(task: AutonomousTaskItem) {
        if (actionState.value.runningTaskId != null) return
        viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            actionState.update { it.copy(runningTaskId = task.id, errorMessage = null) }
            repository.updateWorkTaskStatus(
                taskId = task.id,
                status = WorkTaskStatus.RUNNING,
                startTimeMs = startedAt,
            )
            val platforms = (platformsStream.value as? StreamState.Success)?.data.orEmpty()
            val platform = platforms.firstOrNull { it.id == task.platformId }

            aiEngine.preparePermittedWorkTask(platform, task).fold(
                onSuccess = { prepOutput ->
                    repository.updateWorkTaskStatus(
                        taskId = task.id,
                        status = WorkTaskStatus.WAITING_FOR_APPROVAL,
                        aiPrepOutput = prepOutput,
                        verificationResult = "AI prep checklist verified; awaiting user review.",
                    ).fold(
                        onSuccess = {
                            actionState.update {
                                it.copy(
                                    runningTaskId = null,
                                    statusMessage = "AI preparation ready for review & approval.",
                                )
                            }
                        },
                        onFailure = { err ->
                            actionState.update {
                                it.copy(runningTaskId = null, errorMessage = err.message)
                            }
                        },
                    )
                },
                onFailure = { err ->
                    repository.updateWorkTaskStatus(
                        taskId = task.id,
                        status = WorkTaskStatus.FAILED,
                        retryCount = task.retryCount + 1L,
                        errorDetails = err.message ?: "AI preparation failed",
                        failureReason = err.message ?: "Could not prepare task.",
                    )
                    actionState.update {
                        it.copy(
                            runningTaskId = null,
                            errorMessage = err.message ?: "Could not prepare task.",
                        )
                    }
                },
            )
        }
    }

    fun completeTaskWithVerifiedReward(task: AutonomousTaskItem, rewardUsd: Double) {
        viewModelScope.launch {
            repository.updateWorkTaskStatus(
                taskId = task.id,
                status = WorkTaskStatus.COMPLETED,
                verifiedRewardUsd = rewardUsd.coerceAtLeast(0.0),
                completionTimeMs = System.currentTimeMillis(),
                verificationResult = "Verified by user confirmation ($rewardUsd USD)",
            ).fold(
                onSuccess = {
                    actionState.update {
                        it.copy(statusMessage = "Recorded verified reward ($rewardUsd USD) for ${task.platformName}.")
                    }
                },
                onFailure = { err ->
                    actionState.update { it.copy(errorMessage = err.message) }
                },
            )
        }
    }

    fun markTaskFailed(task: AutonomousTaskItem, reason: String) {
        viewModelScope.launch {
            val note = reason.ifBlank { "Marked failed by user or expired task." }
            repository.updateWorkTaskStatus(
                taskId = task.id,
                status = WorkTaskStatus.FAILED,
                retryCount = task.retryCount + 1L,
                errorDetails = note,
                failureReason = note,
                completionTimeMs = System.currentTimeMillis(),
            ).onFailure { err ->
                actionState.update { it.copy(errorMessage = err.message) }
            }
        }
    }

    fun retryFailedTask(task: AutonomousTaskItem) {
        viewModelScope.launch {
            repository.updateWorkTaskStatus(
                taskId = task.id,
                status = WorkTaskStatus.READY,
                errorDetails = "",
                failureReason = "",
                verificationResult = "Queued for retry by user",
            ).fold(
                onSuccess = {
                    actionState.update {
                        it.copy(statusMessage = "Re-queued failed task for ${task.platformName}.")
                    }
                },
                onFailure = { err ->
                    actionState.update { it.copy(errorMessage = err.message) }
                },
            )
        }
    }

    fun clearMessages() {
        actionState.update { it.copy(statusMessage = null, errorMessage = null, telegramTestResultMessage = null) }
    }

    private fun unwrapStreamError(error: Throwable): Throwable {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: error
        Log.w(TAG, "Stream error observed", root)
        return root
    }
}
