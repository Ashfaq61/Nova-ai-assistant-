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
        val store = BackgroundEngineStateStore(applicationContext)
        val cfg = store.getConfig()

        if (cfg.globalMode == GlobalEngineMode.PAUSED || cfg.globalMode == GlobalEngineMode.STOPPED) {
            // Respect explicit global Pause/Stop controls unless triggered manually from UI
            val phase = inputData.getString(KEY_CYCLE_PHASE) ?: "MANUAL_RUN_NOW"
            if (phase != "MANUAL_RUN_NOW") {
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
        val isGuest = AuthSessionStore(applicationContext).isGuestMode() || !fbStatus.allReady
        val useGuestLocalOnly = isGuest || user == null
        if (user == null && !isGuest) return Result.success()

        val activeUid = user?.uid ?: AppSessionIdentity.GUEST_UID
        val phase = inputData.getString(KEY_CYCLE_PHASE) ?: "MANUAL_RUN_NOW"
        val focus = inputData.getString(KEY_CUSTOM_FOCUS).orEmpty()

        val repository = ResearchFirestoreRepository(applicationContext, forceGuestMode = useGuestLocalOnly)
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
                    val gamingRepo = GamingFirestoreRepository(applicationContext, forceGuestMode = useGuestLocalOnly)
                    val target = GameDiscoveryService().builtInAdapterCatalog().first()
                    val existingMem = gamingRepo.getGameMemoryOnce(target.id).getOrNull()
                    val outcome = GameSelfLearningEngine().runControlledOfflineTraining(target, existingMem)
                    gamingRepo.upsertGameMemory(outcome.updatedMemory)
                    gamingRepo.recordGameSession(outcome.trainingSession)
                }
                val now = System.currentTimeMillis()
                store.recordSuccessfulResearch(now, now + 6 * 60 * 60 * 1000L)
                if (!useGuestLocalOnly) {
                    bgService.syncWithOptionalBackend(
                        cfg.backendSchedulerUrl,
                        activeUid,
                        JSONObject().apply {
                            put("phase", phase)
                            put("freePlatforms", log.freePlatformsCount)
                            put("github", ghStatus)
                        },
                    )
                }
                store.updateCurrentActivity("Running (Scheduled)", "Last run: $phase complete")
                Result.success()
            },
            onFailure = { err ->
                store.updateCurrentActivity("Retry Queued", err.message ?: "Worker error")
                if (runAttemptCount < 3) Result.retry() else Result.failure()
            },
        )
    }

    companion object {
        const val KEY_CYCLE_PHASE = "cycle_phase"
        const val KEY_CUSTOM_FOCUS = "custom_focus"

        fun scheduleDailyPipeline(
            context: Context,
            enabled: Boolean,
            wifiOnly: Boolean = false,
        ) {
            val workManager = WorkManager.getInstance(context)
            val scheduledPhases = DefaultDailySchedule.filter { it.hour24 in listOf(6, 7, 8, 9, 21) }

            if (!enabled) {
                scheduledPhases.forEach { slot ->
                    workManager.cancelUniqueWork("nova_daily_${slot.phaseId}")
                }
                workManager.cancelUniqueWork("nova_recovery_heartbeat")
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

            // Periodic task-queue recovery & sync watchdog (every 2 hours within Android WorkManager limits)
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
                        .build()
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
