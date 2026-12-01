package com.example.background

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import com.example.accessibility.NovaAssistAccessibilityService
import com.example.data.local.AppSessionIdentity
import com.example.data.local.AuthSessionStore
import com.example.data.local.FirebaseBootstrap
import com.example.data.local.GitHubPreferencesStore
import com.example.data.model.ApprovalStatus
import com.example.data.model.WorkTaskStatus
import com.example.data.remote.BackgroundChannelAndSecurityService
import com.example.data.remote.InternetResearchService
import com.example.data.repository.ResearchFirestoreRepository
import com.example.domain.AutonomousCycleOrchestrator
import com.example.domain.NovaAiResearchEngine
import com.example.gaming.data.GamingFirestoreRepository
import com.example.gaming.data.GamingSettingsStore
import com.example.gaming.domain.GameDiscoveryService
import com.example.gaming.domain.GameSelfLearningEngine
import com.example.worker.DailyResearchNotifier
import com.example.worker.NovaAutonomousWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject

class NovaBackgroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var engineJob: Job? = null
    private var connectivityJob: Job? = null
    private lateinit var stateStore: BackgroundEngineStateStore

    override fun onCreate() {
        super.onCreate()
        try {
            FirebaseBootstrap.tryInitAll(applicationContext, null)
        } catch (t: Throwable) {
            Log.e(TAG, "Firebase bootstrap failed in NovaBackgroundService.onCreate", t)
        }
        stateStore = BackgroundEngineStateStore(applicationContext)
        try {
            DailyResearchNotifier.ensureChannels(applicationContext)
        } catch (t: Throwable) {
            Log.e(TAG, "Notification channel setup failed in NovaBackgroundService.onCreate", t)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_START_ENGINE
        val mode = when (action) {
            ACTION_PAUSE_ENGINE -> GlobalEngineMode.PAUSED
            ACTION_STOP_ENGINE -> {
                serviceScope.launch {
                    stateStore.setGlobalMode(GlobalEngineMode.STOPPED, "Stopped by user")
                }
                stopSelf()
                return START_NOT_STICKY
            }
            else -> GlobalEngineMode.RUNNING
        }

        val notifTitle = if (mode == GlobalEngineMode.PAUSED) {
            "NOVA Engine Paused"
        } else {
            "NOVA is researching earning platforms"
        }
        val notifBody = if (mode == GlobalEngineMode.PAUSED) {
            "Background automation paused. Tap Resume when ready."
        } else {
            "Monitoring tasks, network, Telegram, YouTube & sync in background."
        }
        val notification = DailyResearchNotifier.buildForegroundEngineNotification(
            context = applicationContext,
            mode = mode,
            title = notifTitle,
            body = notifBody,
        )

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(
                    this,
                    DailyResearchNotifier.FOREGROUND_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
                )
            } else {
                startForeground(DailyResearchNotifier.FOREGROUND_NOTIFICATION_ID, notification)
            }
        } catch (t: Throwable) {
            Log.e(TAG, "startForeground failed; stopping service safely", t)
            stopSelf()
            return START_NOT_STICKY
        }

        if (mode == GlobalEngineMode.PAUSED) {
            engineJob?.cancel()
            serviceScope.launch {
                stateStore.setGlobalMode(GlobalEngineMode.PAUSED, "Paused (Waiting for Resume)")
            }
            return START_STICKY
        }

        startMonitoringLoops()
        return START_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        // Android 15+ (API 35+) 6-hour dataSync timeout handler: stop cleanly and hand off to WorkManager.
        Log.w(TAG, "dataSync ForegroundService timeout reached; handing off to WorkManager.")
        serviceScope.launch {
            stateStore.updateCurrentActivity(
                statusLabel = "Handed off to WorkManager (OS FGS Limit)",
                currentTask = "Scheduled WorkManager continuation",
            )
            NovaAutonomousWorker.scheduleDailyPipeline(applicationContext, enabled = true)
            NovaAutonomousWorker.enqueueImmediateRun(applicationContext)
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        engineJob?.cancel()
        connectivityJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startMonitoringLoops() {
        connectivityJob?.cancel()
        connectivityJob = serviceScope.launch {
            ConnectivityMonitor.observeNetwork(applicationContext).collect { net ->
                val cfg = stateStore.getConfig()
                if (cfg.globalMode != GlobalEngineMode.RUNNING) return@collect
                val blockedByWifiOnly = cfg.wifiOnlyResearch && !net.isWifi
                if (!net.isOnline || blockedByWifiOnly) {
                    val reason = if (!net.isOnline) "Paused (Offline)" else "Paused (Waiting for Wi-Fi)"
                    stateStore.updateCurrentActivity(reason, "Network-dependent jobs suspended")
                    updateForegroundNotification(
                        mode = GlobalEngineMode.PAUSED,
                        title = "NOVA Paused ($reason)",
                        body = "Jobs will auto-resume when ${if (blockedByWifiOnly) "Wi-Fi" else "internet"} returns.",
                    )
                } else if (cfg.serviceStatusLabel.startsWith("Paused")) {
                    stateStore.updateCurrentActivity("Running (Foreground Service)", "Resuming queued tasks...")
                    updateForegroundNotification(
                        mode = GlobalEngineMode.RUNNING,
                        title = "NOVA is researching earning platforms",
                        body = "Connectivity restored (${net.transportLabel}). Resuming tasks...",
                    )
                }
            }
        }

        engineJob?.cancel()
        engineJob = serviceScope.launch {
            stateStore.setGlobalMode(GlobalEngineMode.RUNNING, "Running (Foreground Service)")
            while (isActive) {
                val cfg = stateStore.getConfig()
                if (cfg.globalMode != GlobalEngineMode.RUNNING) {
                    delay(10_000L)
                    continue
                }

                val battery = BatteryMonitor.currentSnapshot(applicationContext)
                if (battery.isPowerSaveMode && !battery.isCharging && !battery.isIgnoringBatteryOptimizations) {
                    stateStore.updateCurrentActivity(
                        statusLabel = "Deferred (Battery Saver Active)",
                        currentTask = "Yielding to WorkManager while Battery Saver is active",
                    )
                    delay(MONITOR_LOOP_INTERVAL_MS)
                    continue
                }

                if (!ConnectivityMonitor.canRunNetworkWork(applicationContext, cfg.wifiOnlyResearch)) {
                    delay(30_000L)
                    continue
                }

                runSingleBackgroundPass(cfg)
                delay(MONITOR_LOOP_INTERVAL_MS)
            }
        }
    }

    private suspend fun runSingleBackgroundPass(cfg: BackgroundEngineConfig) {
        val fbStatus = FirebaseBootstrap.tryInitAll(applicationContext, null)
        val user = runCatching { FirebaseBootstrap.safeAuthOrNull(applicationContext)?.currentUser }.getOrNull()
        val isGuest = AuthSessionStore(applicationContext).isGuestMode() || !fbStatus.allReady || user == null
        val activeUid = user?.uid ?: AppSessionIdentity.GUEST_UID

        val bgService = BackgroundChannelAndSecurityService()
        val gitHubStore = GitHubPreferencesStore(applicationContext)

        try {
            // Activity #12: GitHub Actions build monitoring when configured
            stateStore.updateCurrentActivity("Running (Foreground Service)", "Checking GitHub build status...")
            val ghStatus = bgService.checkGitHubBuildStatus(gitHubStore)
            stateStore.updateGitHubMonitorSummary(ghStatus)

            val repo = ResearchFirestoreRepository(applicationContext, forceGuestMode = isGuest)
            val internetService = InternetResearchService()
            val telegramService = com.example.data.remote.TelegramIngestionService()
            val aiEngine = NovaAiResearchEngine()
            val extractor = com.example.domain.PlatformExtractionEngine()
            val verifier = com.example.domain.PlatformVerificationEngine()
            val credsStore = com.example.data.local.ResearchCredentialsStore(applicationContext)

            val orchestrator = AutonomousCycleOrchestrator(
                context = applicationContext,
                repository = repo,
                internetService = internetService,
                telegramService = telegramService,
                aiEngine = aiEngine,
                extractionEngine = extractor,
                verificationEngine = verifier,
                credentialsStore = credsStore,
                bgStateStore = stateStore,
            )

            // Recover any task interrupted by crash / process kill
            val interruptedId = stateStore.consumeInterruptedTaskId()
            val existingTasks = repo.getExistingTasksOnce().getOrDefault(emptyList())
            existingTasks.filter {
                it.id == interruptedId || it.status == WorkTaskStatus.RUNNING.name || it.status == WorkTaskStatus.SUSPENDED.name
            }.forEach { staleTask ->
                repo.updateWorkTaskStatus(
                    taskId = staleTask.id,
                    status = WorkTaskStatus.READY,
                    retryCount = staleTask.retryCount + 1L,
                    errorDetails = "Recovered automatically after interruption or connectivity change",
                )
            }

            // Activity #1: Monitor configured Telegram channels (Public + Bot API)
            stateStore.updateCurrentActivity("Running (Foreground Service)", "Monitoring Telegram channels...")
            val tgSources = repo.getTelegramSourcesOnce()
            val botToken = runCatching { credsStore.getTelegramBotToken() }.getOrNull()
            val tgOutcome = telegramService.syncConfiguredSources(tgSources, botToken)
            tgOutcome.updatedSources.forEach { src -> runCatching { repo.saveTelegramSource(src) } }
            if (tgOutcome.posts.isNotEmpty()) {
                runCatching { repo.saveTelegramPosts(tgOutcome.posts) }
                extractor.extractCandidates(tgOutcome.rawDiscoveries, "Pakistan").forEach { cand ->
                    val verified = verifier.verifyPlatform(cand)
                    repo.saveOrUpdatePlatformWithResult(verified).onSuccess { (_, isNew) ->
                        if (isNew && verified.approvalStatus == ApprovalStatus.APPROVED.name && verified.zeroJoiningFee) {
                            DailyResearchNotifier.notifyNewOpportunityDiscovered(
                                applicationContext,
                                verified.platformName,
                                "Free verified lead via Telegram monitoring",
                            )
                        }
                    }
                }
            }

            // Activity #2-4, 7-11: Configurable interval autonomous discovery
            val intervalMs = cfg.researchIntervalHours.coerceIn(1, 168) * 3_600_000L
            val lastResearchAgeMs = System.currentTimeMillis() - cfg.lastSuccessfulResearchMs
            if (cfg.lastSuccessfulResearchMs == 0L || lastResearchAgeMs >= intervalMs) {
                DailyResearchNotifier.notifyResearching(
                    applicationContext,
                    "Scanning web APIs, Telegram, GitHub, Hugging Face & YouTube...",
                )
                stateStore.updateCurrentActivity("Running (Foreground Service)", "Autonomous Internet & YouTube Research")
                updateForegroundNotification(
                    mode = GlobalEngineMode.RUNNING,
                    title = "NOVA is researching earning platforms",
                    body = "Analyzing free platforms, Telegram posts, YouTube & Urdu summary...",
                )
                orchestrator.executeCycle(
                    cyclePhase = "BACKGROUND_AUTO_CYCLE",
                    customFocus = "",
                    targetRegion = "Pakistan",
                ).onSuccess { log ->
                    val now = System.currentTimeMillis()
                    stateStore.recordSuccessfulResearch(now, now + intervalMs)
                    if (log.availableTasksCount > 0) {
                        DailyResearchNotifier.notifyNewTasksAvailable(applicationContext, log.availableTasksCount.toInt())
                    }
                }.onFailure { err ->
                    if (cfg.failureNotificationsEnabled) {
                        DailyResearchNotifier.notifyResearchFailed(
                            applicationContext,
                            "BACKGROUND_AUTO_CYCLE",
                            err.message ?: "Background research failure",
                        )
                    }
                }
            }

            // Activity #5 & #6: Website & APK Security Analysis on tracked platforms
            stateStore.updateCurrentActivity("Running (Foreground Service)", "Auditing APK & website security...")
            val platforms = repo.getExistingPlatformsOnce().getOrDefault(emptyList())
            val apkReports = bgService.analyzePlatformApkSecurity(platforms)
            val riskyApk = apkReports.firstOrNull { it.isHighRiskSideloadApk }
            if (riskyApk != null) {
                DailyResearchNotifier.notifyApkAnalysisCompleted(
                    applicationContext,
                    riskyApk.platformName,
                    riskyApk.summary,
                )
            } else if (apkReports.isNotEmpty()) {
                DailyResearchNotifier.notifyApkAnalysisCompleted(
                    applicationContext,
                    "${apkReports.size} platforms",
                    "Checked Play Store & HTTPS URL safety; no unsafe APK links queued.",
                )
            }

            // Activity #8: Prepare 1 ready AI-permitted task per pass (prevent duplicate execution)
            val tasks = repo.getExistingTasksOnce().getOrDefault(emptyList())
            val readyAiTask = tasks.firstOrNull {
                it.status == WorkTaskStatus.READY.name &&
                    it.executionMode == "AI_AUTOMATED_PREP" &&
                    it.aiPrepOutput.isBlank()
            }
            if (readyAiTask != null) {
                stateStore.markTaskRunningCheckpoint(readyAiTask.id)
                stateStore.updateCurrentActivity("Running (Foreground Service)", "Preparing: ${readyAiTask.taskTitle.take(40)}")
                repo.updateWorkTaskStatus(
                    taskId = readyAiTask.id,
                    status = WorkTaskStatus.RUNNING,
                    startTimeMs = System.currentTimeMillis(),
                )
                val platform = platforms.firstOrNull { it.id == readyAiTask.platformId }
                aiEngine.preparePermittedWorkTask(platform, readyAiTask).fold(
                    onSuccess = { prep ->
                        repo.updateWorkTaskStatus(
                            taskId = readyAiTask.id,
                            status = WorkTaskStatus.WAITING_FOR_APPROVAL,
                            aiPrepOutput = prep,
                            verificationResult = "Prepared autonomously; awaiting user approval.",
                        )
                        DailyResearchNotifier.notifyApprovalRequired(
                            applicationContext,
                            readyAiTask.platformName,
                            "AI preparation ready for your review & submission.",
                        )
                    },
                    onFailure = { err ->
                        repo.updateWorkTaskStatus(
                            taskId = readyAiTask.id,
                            status = WorkTaskStatus.FAILED,
                            retryCount = readyAiTask.retryCount + 1L,
                            errorDetails = err.message ?: "Background prep error",
                            failureReason = err.message ?: "Background prep error",
                        )
                        DailyResearchNotifier.notifyTaskFailed(
                            applicationContext,
                            readyAiTask.taskTitle,
                            err.message ?: "Execution failed",
                        )
                    },
                )
                stateStore.markTaskRunningCheckpoint(null)
            }

            // Section E: Accessibility foreground session check if external app interaction is queued
            val accessState = NovaAssistAccessibilityService.runtimeState.value
            val needsHumanApp = tasks.any { it.status == WorkTaskStatus.WAITING_FOR_APPROVAL.name }
            if (needsHumanApp && !accessState.screenInteractive) {
                DailyResearchNotifier.notifyApprovalRequired(
                    applicationContext,
                    "Foreground Session Needed",
                    "Screen is off or target app inactive. Unlock device to review pending tasks.",
                )
            }

            // Module 10: Background Gaming AI (Offline Self-Learning + Compliant Discovery)
            val gamingSettings = GamingSettingsStore(applicationContext).getSettings()
            if (gamingSettings.backgroundOfflineLearningEnabled) {
                stateStore.updateCurrentActivity("Running (Gaming Lab)", "Running offline self-learning simulation...")
                val gamingRepo = GamingFirestoreRepository(applicationContext, forceGuestMode = isGuest)
                val builtInTarget = GameDiscoveryService().builtInAdapterCatalog().first()
                val existingMem = gamingRepo.getGameMemoryOnce(builtInTarget.id).getOrNull()
                val learningOutcome = GameSelfLearningEngine().runControlledOfflineTraining(builtInTarget, existingMem)
                gamingRepo.upsertGameMemory(learningOutcome.updatedMemory)
                gamingRepo.recordGameSession(learningOutcome.trainingSession)
            }

            // Activity #9: Optional Backend Sync + timestamp update
            if (!isGuest) {
                val syncSummary = JSONObject().apply {
                    put("platformsTracked", platforms.size)
                    put("tasksTracked", tasks.size)
                    put("githubStatus", ghStatus)
                }
                bgService.syncWithOptionalBackend(cfg.backendSchedulerUrl, activeUid, syncSummary)
            }
            stateStore.recordSyncCompleted(System.currentTimeMillis())
            stateStore.updateCurrentActivity("Running (Monitoring)", "Idle between cycles • Next check ready")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Background pass failed", e)
            stateStore.updateCurrentActivity("Running (Retry Scheduled)", "Last error: ${e.message?.take(60)}")
        }
    }

    private fun updateForegroundNotification(
        mode: GlobalEngineMode,
        title: String,
        body: String,
    ) {
        val notification = DailyResearchNotifier.buildForegroundEngineNotification(
            context = applicationContext,
            mode = mode,
            title = title,
            body = body,
        )
        runCatching {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager
            nm?.notify(DailyResearchNotifier.FOREGROUND_NOTIFICATION_ID, notification)
        }
    }

    companion object {
        private const val TAG = "NovaBackgroundService"
        private const val MONITOR_LOOP_INTERVAL_MS = 15 * 60 * 1000L // 15 minutes battery-friendly interval
        const val ACTION_START_ENGINE = "com.example.nova.START_ENGINE"
        const val ACTION_PAUSE_ENGINE = "com.example.nova.PAUSE_ENGINE"
        const val ACTION_STOP_ENGINE = "com.example.nova.STOP_ENGINE"
    }
}
