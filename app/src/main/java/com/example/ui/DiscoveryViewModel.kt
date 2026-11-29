package com.example.ui

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AutonomousTaskItem
import com.example.data.model.DiscoveryUiState
import com.example.data.model.EarningPlatform
import com.example.data.model.ResearchCycleLog
import com.example.data.model.StreamState
import com.example.data.model.UserResearchProfile
import com.example.data.model.WorkTaskStatus
import com.example.data.model.YouTubeResearchItem
import com.example.data.repository.ResearchFirestoreRepository
import com.example.domain.AutonomousCycleOrchestrator
import com.example.domain.NovaAiResearchEngine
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

class DiscoveryViewModel(
    private val repository: ResearchFirestoreRepository,
    private val orchestrator: AutonomousCycleOrchestrator,
    private val aiEngine: NovaAiResearchEngine,
    private val appContext: Context,
    private val currentUserId: String,
    private val userDisplayName: String,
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

    private data class ActionState(
        val isRunningCycle: Boolean = false,
        val activePhaseLabel: String = "",
        val runningTaskId: String? = null,
        val statusMessage: String? = null,
        val errorMessage: String? = null,
    )

    private val actionState = MutableStateFlow(ActionState())

    private val streamsTuple = combine(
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

    val uiState: StateFlow<DiscoveryUiState> = combine(streamsTuple, actionState) { base, action ->
        base.copy(
            isRunningCycle = action.isRunningCycle,
            activePhaseLabel = action.activePhaseLabel,
            runningTaskId = action.runningTaskId,
            statusMessage = action.statusMessage,
            errorMessage = action.errorMessage,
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
                NovaAutonomousWorker.scheduleDailyPipeline(appContext, enabled = true)
            } catch (t: Throwable) {
                Log.e(TAG, "WorkManager scheduleDailyPipeline failed during DiscoveryViewModel init", t)
            }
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
                            statusMessage = "Cycle complete: ${log.newPlatformsCount} new platforms, ${log.freePlatformsCount} free, ${log.rejectedScamsCount} risky filtered.",
                        )
                    }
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
                    NovaAutonomousWorker.scheduleDailyPipeline(appContext, autoScheduleEnabled)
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

    fun clearMessages() {
        actionState.update { it.copy(statusMessage = null, errorMessage = null) }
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
