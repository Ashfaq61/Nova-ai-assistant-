package com.example.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.accessibility.NovaAssistAccessibilityService
import com.example.background.BackgroundEngineController
import com.example.background.BackgroundEngineStateStore
import com.example.background.BackgroundEngineUiState
import com.example.background.BatteryMonitor
import com.example.background.ConnectivityMonitor
import com.example.background.GlobalEngineMode
import com.example.background.ReliabilityDiagnosticEngine
import com.example.data.local.ResearchCredentialsStore
import com.example.data.model.AutonomousTaskItem
import com.example.data.model.WorkTaskStatus
import com.example.data.repository.ResearchFirestoreRepository
import com.example.worker.NovaAutonomousWorker
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class BackgroundEngineViewModel(
    private val appContext: Context,
    private val repository: ResearchFirestoreRepository,
    private val stateStore: BackgroundEngineStateStore,
    private val currentUserId: String,
    private val credentialsStore: ResearchCredentialsStore = ResearchCredentialsStore(appContext),
) : ViewModel() {

    private val networkFlow = ConnectivityMonitor.observeNetwork(appContext)
    private val batteryTickerFlow = flow {
        while (true) {
            emit(BatteryMonitor.currentSnapshot(appContext))
            delay(15_000L)
        }
    }
    private val tasksFlow = repository.observeWorkTasks(currentUserId)
        .catch { emit(emptyList()) }

    private val diagnosticState = MutableStateFlow<Pair<Boolean, List<com.example.background.ReliabilityScenarioReport>>>(
        false to emptyList(),
    )

    val uiState: StateFlow<BackgroundEngineUiState> = combine(
        stateStore.configFlow,
        networkFlow,
        batteryTickerFlow,
        tasksFlow,
        NovaAssistAccessibilityService.runtimeState,
        diagnosticState,
    ) { values ->
        val config = values[0] as com.example.background.BackgroundEngineConfig
        val network = values[1] as com.example.background.NetworkSnapshot
        val battery = values[2] as com.example.background.BatterySnapshot
        @Suppress("UNCHECKED_CAST")
        val tasks = values[3] as List<AutonomousTaskItem>
        val accessState = values[4] as com.example.accessibility.AccessibilityRuntimeState
        @Suppress("UNCHECKED_CAST")
        val diag = values[5] as Pair<Boolean, List<com.example.background.ReliabilityScenarioReport>>

        val pending = tasks.count {
            val st = WorkTaskStatus.fromRaw(it.status)
            st == WorkTaskStatus.DISCOVERED || st == WorkTaskStatus.ANALYZING ||
                st == WorkTaskStatus.READY || st == WorkTaskStatus.SUSPENDED
        }
        val running = tasks.count { WorkTaskStatus.fromRaw(it.status) == WorkTaskStatus.RUNNING }
        val completed = tasks.count { WorkTaskStatus.fromRaw(it.status) == WorkTaskStatus.COMPLETED }
        val failed = tasks.count { WorkTaskStatus.fromRaw(it.status) == WorkTaskStatus.FAILED }
        val waiting = tasks.count { WorkTaskStatus.fromRaw(it.status) == WorkTaskStatus.WAITING_FOR_APPROVAL }
        val accessEnabled = accessState.serviceConnected || ReliabilityDiagnosticEngine.isAccessibilityServiceEnabled(appContext)

        val promptMsg = if (waiting > 0 && !accessState.screenInteractive) {
            "Screen off: foreground automation paused until device is unlocked and resumed."
        } else if (waiting > 0 && !accessEnabled) {
            "Enable NOVA Accessibility Assistant in Android Settings for optional foreground app assistance."
        } else {
            null
        }

        BackgroundEngineUiState(
            config = config,
            network = network,
            battery = battery,
            pendingTaskCount = pending,
            runningTaskCount = running,
            completedTaskCount = completed,
            failedTaskCount = failed,
            waitingApprovalCount = waiting,
            accessibilityEnabled = accessEnabled,
            activeForegroundAppPackage = accessState.currentForegroundPackage,
            accessibilityPendingAppPrompt = promptMsg,
            reliabilityReports = diag.second,
            isRunningReliabilityCheck = diag.first,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = BackgroundEngineUiState(),
    )

    init {
        runReliabilityDiagnostics()
    }

    fun startAll() {
        viewModelScope.launch {
            val cfg = stateStore.getConfig()
            BackgroundEngineController.startAll(
                context = appContext,
                wifiOnly = cfg.wifiOnlyResearch,
                intervalHours = cfg.researchIntervalHours,
            )
            runReliabilityDiagnostics()
        }
    }

    fun pauseAll() {
        BackgroundEngineController.pauseAll(appContext)
        runReliabilityDiagnostics()
    }

    fun resumeAll() {
        BackgroundEngineController.resumeAll(appContext)
        runReliabilityDiagnostics()
    }

    fun stopAll() {
        BackgroundEngineController.stopAll(appContext)
        runReliabilityDiagnostics()
    }

    fun saveBackgroundSettings(
        wifiOnly: Boolean,
        telegramChannels: String,
        backendSchedulerUrl: String,
        researchIntervalHours: Int = 24,
        failureNotificationsEnabled: Boolean = true,
    ) {
        viewModelScope.launch {
            stateStore.saveSettings(
                wifiOnly = wifiOnly,
                telegramChannels = telegramChannels,
                backendSchedulerUrl = backendSchedulerUrl,
                researchIntervalHours = researchIntervalHours,
                failureNotificationsEnabled = failureNotificationsEnabled,
            )
            credentialsStore.setResearchIntervalHours(researchIntervalHours)
            val cfg = stateStore.getConfig()
            if (cfg.globalMode == GlobalEngineMode.RUNNING) {
                NovaAutonomousWorker.scheduleDailyPipeline(
                    context = appContext,
                    enabled = true,
                    wifiOnly = wifiOnly,
                    intervalHours = researchIntervalHours,
                )
            }
            runReliabilityDiagnostics()
        }
    }

    fun runReliabilityDiagnostics() {
        viewModelScope.launch {
            diagnosticState.update { true to it.second }
            val cfg = stateStore.getConfig()
            val tasks = repository.getExistingTasksOnce().getOrDefault(emptyList())
            val reports = ReliabilityDiagnosticEngine.runFullDiagnostic(appContext, cfg, tasks)
            diagnosticState.value = false to reports
        }
    }
}
