package com.example.worker

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.background.BackgroundEngineStateStore
import com.example.background.ConnectivityMonitor
import com.example.background.GlobalEngineMode
import com.example.background.ReliabilityDiagnosticEngine
import com.example.data.local.AppSessionIdentity
import com.example.data.local.AuthSessionStore
import com.example.data.local.FirebaseBootstrap
import com.example.data.local.GitHubPreferencesStore
import com.example.data.model.DefaultDailySchedule
import com.example.data.model.WorkTaskStatus
import com.example.data.remote.BackgroundChannelAndSecurityService
import com.example.data.repository.ResearchFirestoreRepository
import com.example.domain.AutonomousCycleOrchestrator
import com.example.gaming.data.GamingFirestoreRepository
import com.example.gaming.data.GamingSettingsStore
import com.example.gaming.domain.GameDiscoveryService
import com.example.gaming.domain.GameSelfLearningEngine
import org.json.JSONObject
import java.util.Calendar
import java.util.concurrent.TimeUnit

class NovaAutonomousWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val fbStatus = FirebaseBootstrap.tryInitAll(applicationContext, null)
        val appPrefs = runCatching { com.example.data.local.AppPreferencesStore(applicationContext).getPreferences() }.getOrNull()
        if (appPrefs?.emergencyStopActive == true) {
            return Result.success()
        }
        val store = BackgroundEngineStateStore(applicationContext)
        val cfg = store.getConfig()
        val phase = inputData.getString(KEY_CYCLE_PHASE) ?: "MANUAL_RUN_NOW"

        if (cfg.globalMode == GlobalEngineMode.PAUSED || cfg.globalMode == GlobalEngineMode.STOPPED) {
            if (phase != "MANUAL_RUN_NOW" && !phase.startsWith("PERIODIC_TEST")) {
                return Result.success()
            }
        }

        if (!ConnectivityMonitor.canRunNetworkWork(applicationContext, cfg.wifiOnlyResearch)) {
            store.updateCurrentActivity(
                statusLabel = if (cfg.wifiOnlyResearch) "Paused (Waiting for Wi-Fi)" else "Paused (Offline)",
                currentTask = "WorkManager retrying when network returns",
            )
            return Result.retry()
        }

        val bgService = BackgroundChannelAndSecurityService()
        val ghStatus = bgService.checkGitHubBuildStatus(GitHubPreferencesStore(applicationContext))
        store.updateGitHubMonitorSummary(ghStatus)

        val user = runCatching { FirebaseBootstrap.safeAuthOrNull(applicationContext)?.currentUser }.getOrNull()
        val isGuest = AuthSessionStore(applicationContext).isGuestMode() || !fbStatus.allReady || user == null
        val activeUid = user?.uid ?: AppSessionIdentity.GUEST_UID
        val focus = inputData.getString(KEY_CUSTOM_FOCUS).orEmpty()

        val repository = ResearchFirestoreRepository(applicationContext, forceGuestMode = isGuest)
        // Recover interrupted tasks before launching cycle
        repository.getExistingTasksOnce().getOrNull()?.filter {
            it.status == WorkTaskStatus.RUNNING.name || it.status == WorkTaskStatus.SUSPENDED.name
        }?.forEach { interrupted ->
            repository.updateWorkTaskStatus(
                taskId = interrupted.id,
                status = WorkTaskStatus.READY,
                retryCount = interrupted.retryCount + 1L,
                errorDetails = "Recovered by WorkManager after process stop/restart",
            )
        }

        val orchestrator = AutonomousCycleOrchestrator(
            context = applicationContext,
            repository = repository,
            bgStateStore = store,
        )

        store.updateCurrentActivity("Running (WorkManager)", "Executing $phase...")
        return orchestrator.executeCycle(
            cyclePhase = phase,
            customFocus = focus,
            targetRegion = "Pakistan",
        ).fold(
            onSuccess = { log ->
                val gamingSettings = GamingSettingsStore(applicationContext).getSettings()
                if (gamingSettings.backgroundOfflineLearningEnabled) {
                    val gamingRepo = GamingFirestoreRepository(applicationContext, forceGuestMode = isGuest)
                    val target = GameDiscoveryService().builtInAdapterCatalog().first()
                    val existingMem = gamingRepo.getGameMemoryOnce(target.id).getOrNull()
                    val outcome = GameSelfLearningEngine().runControlledOfflineTraining(target, existingMem)
                    gamingRepo.upsertGameMemory(outcome.updatedMemory)
                    gamingRepo.recordGameSession(outcome.trainingSession)
                }
                if (appPrefs?.globalAutonomousEnabled != false) {
                    runCatching {
                        val db = com.example.data.local.db.NovaDatabase.getInstance(applicationContext)
                        com.example.domain.GlobalMarketplaceCatalogEngine(applicationContext, db).syncCatalogForOwnerProfile()
                        com.example.domain.GlobalCurrencyAndPricingEngine(applicationContext, db).refreshLiveExchangeRates()
                        com.example.domain.GlobalComplianceAndSupportEngine(applicationContext, db).seedAndDiscoverWorldwideMarkets(focus.ifBlank { "ai automation" })
                    }
                }
                val now = System.currentTimeMillis()
                val intervalMs = cfg.researchIntervalHours.coerceIn(1, 168) * 3_600_000L
                store.recordSuccessfulResearch(now, now + intervalMs)
                if (!isGuest) {
                    bgService.syncWithOptionalBackend(
                        cfg.backendSchedulerUrl,
                        activeUid,
                        JSONObject().apply {
                            put("phase", phase)
                            put("freePlatforms", log.freePlatformsCount)
                            put("telegramPosts", log.telegramPostsProcessed)
                            put("github", ghStatus)
                        },
                    )
                }
                if (log.errorNotes.isNotBlank() && log.newPlatformsCount == 0L && log.searchJobsCompleted == 0L && cfg.failureNotificationsEnabled) {
                    DailyResearchNotifier.notifyResearchFailed(
                        applicationContext,
                        phase,
                        log.errorNotes.take(180),
                    )
                }
                store.updateCurrentActivity("Running (Scheduled)", "Last run: $phase complete")
                Result.success()
            },
            onFailure = { err ->
                val errMsg = err.message ?: "Worker error"
                store.updateCurrentActivity("Retry Queued", errMsg)
                if (runAttemptCount >= 3) {
                    if (cfg.failureNotificationsEnabled) {
                        DailyResearchNotifier.notifyResearchFailed(applicationContext, phase, errMsg)
                    }
                    Result.failure()
                } else {
                    Result.retry()
                }
            },
        )
    }

    companion object {
        const val KEY_CYCLE_PHASE = "cycle_phase"
        const val KEY_CUSTOM_FOCUS = "custom_focus"
        const val PERIODIC_INTERVAL_WORK_NAME = "nova_interval_research"

        fun scheduleDailyPipeline(
            context: Context,
            enabled: Boolean,
            wifiOnly: Boolean = false,
            intervalHours: Int = 24,
        ) {
            val workManager = WorkManager.getInstance(context)
            val scheduledPhases = DefaultDailySchedule.filter { it.hour24 in listOf(6, 7, 8, 9, 21) }

            if (!enabled) {
                scheduledPhases.forEach { slot ->
                    workManager.cancelUniqueWork("nova_daily_${slot.phaseId}")
                }
                workManager.cancelUniqueWork("nova_recovery_heartbeat")
                workManager.cancelUniqueWork(PERIODIC_INTERVAL_WORK_NAME)
                return
            }

            val networkType = if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(networkType)
                .setRequiresBatteryNotLow(true)
                .build()

            scheduledPhases.forEach { slot ->
                val initialDelayMinutes = calculateDelayMinutesUntilHour(slot.hour24)
                val inputData = Data.Builder()
                    .putString(KEY_CYCLE_PHASE, slot.phaseId)
                    .build()

                val request = PeriodicWorkRequestBuilder<NovaAutonomousWorker>(24, TimeUnit.HOURS)
                    .setInitialDelay(initialDelayMinutes, TimeUnit.MINUTES)
                    .setConstraints(constraints)
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.MINUTES)
                    .addTag(ReliabilityDiagnosticEngine.NOVA_WORK_TAG)
                    .setInputData(inputData)
                    .build()

                workManager.enqueueUniquePeriodicWork(
                    "nova_daily_${slot.phaseId}",
                    ExistingPeriodicWorkPolicy.UPDATE,
                    request,
                )
            }

            val safeInterval = intervalHours.coerceIn(1, 168).toLong()
            val intervalRequest = PeriodicWorkRequestBuilder<NovaAutonomousWorker>(safeInterval, TimeUnit.HOURS)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.MINUTES)
                .addTag(ReliabilityDiagnosticEngine.NOVA_WORK_TAG)
                .setInputData(Data.Builder().putString(KEY_CYCLE_PHASE, "BACKGROUND_AUTO_CYCLE").build())
                .build()

            workManager.enqueueUniquePeriodicWork(
                PERIODIC_INTERVAL_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                intervalRequest,
            )

            // Periodic task-queue recovery & sync watchdog (every 2 hours)
            val heartbeatRequest = PeriodicWorkRequestBuilder<NovaAutonomousWorker>(2, TimeUnit.HOURS)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.MINUTES)
                .addTag(ReliabilityDiagnosticEngine.NOVA_WORK_TAG)
                .setInputData(Data.Builder().putString(KEY_CYCLE_PHASE, "ACTIVE_TASK_QUEUE").build())
                .build()

            workManager.enqueueUniquePeriodicWork(
                "nova_recovery_heartbeat",
                ExistingPeriodicWorkPolicy.UPDATE,
                heartbeatRequest,
            )
        }

        fun enqueueImmediateRun(
            context: Context,
            customFocus: String = "",
            wifiOnly: Boolean = false,
        ) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<NovaAutonomousWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 5, TimeUnit.MINUTES)
                .addTag(ReliabilityDiagnosticEngine.NOVA_WORK_TAG)
                .setInputData(
                    Data.Builder()
                        .putString(KEY_CYCLE_PHASE, "MANUAL_RUN_NOW")
                        .putString(KEY_CUSTOM_FOCUS, customFocus)
                        .build(),
                )
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "nova_manual_run_now",
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }

        private fun calculateDelayMinutesUntilHour(targetHour: Int): Long {
            val now = Calendar.getInstance()
            val next = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, targetHour)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (before(now)) add(Calendar.DAY_OF_YEAR, 1)
            }
            return ((next.timeInMillis - now.timeInMillis) / 60_000L).coerceAtLeast(1L)
        }
    }
}
