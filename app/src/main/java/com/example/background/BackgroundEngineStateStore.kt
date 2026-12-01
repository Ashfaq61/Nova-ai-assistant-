package com.example.background

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.backgroundEngineDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "nova_background_engine_prefs",
)

class BackgroundEngineStateStore(private val context: Context) {

    private object Keys {
        val GLOBAL_MODE = stringPreferencesKey("global_mode")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only_research")
        val TELEGRAM_CHANNELS = stringPreferencesKey("telegram_channels")
        val BACKEND_URL = stringPreferencesKey("backend_scheduler_url")
        val SERVICE_STATUS = stringPreferencesKey("service_status_label")
        val CURRENT_TASK = stringPreferencesKey("current_background_task")
        val LAST_RESEARCH_MS = longPreferencesKey("last_successful_research_ms")
        val LAST_SYNC_MS = longPreferencesKey("last_sync_ms")
        val NEXT_RESEARCH_MS = longPreferencesKey("next_scheduled_research_ms")
        val GITHUB_MONITOR_SUMMARY = stringPreferencesKey("github_monitor_summary")
        val INTERRUPTED_TASK_IDS = stringPreferencesKey("interrupted_task_ids")
        val RESEARCH_INTERVAL_HOURS = androidx.datastore.preferences.core.intPreferencesKey("research_interval_hours")
        val FAILURE_NOTIFICATIONS = booleanPreferencesKey("failure_notifications_enabled")
    }

    val configFlow: Flow<BackgroundEngineConfig> = context.backgroundEngineDataStore.data.map { prefs ->
        BackgroundEngineConfig(
            globalMode = GlobalEngineMode.fromRaw(prefs[Keys.GLOBAL_MODE]),
            wifiOnlyResearch = prefs[Keys.WIFI_ONLY] ?: false,
            telegramChannels = prefs[Keys.TELEGRAM_CHANNELS] ?: "remoteworkjobs,freedatalabeling",
            backendSchedulerUrl = prefs[Keys.BACKEND_URL] ?: "",
            researchIntervalHours = (prefs[Keys.RESEARCH_INTERVAL_HOURS] ?: 24).coerceIn(1, 168),
            failureNotificationsEnabled = prefs[Keys.FAILURE_NOTIFICATIONS] ?: true,
            serviceStatusLabel = prefs[Keys.SERVICE_STATUS] ?: "Idle (Stopped)",
            currentBackgroundTask = prefs[Keys.CURRENT_TASK] ?: "None",
            lastSuccessfulResearchMs = prefs[Keys.LAST_RESEARCH_MS] ?: 0L,
            lastSyncMs = prefs[Keys.LAST_SYNC_MS] ?: 0L,
            nextScheduledResearchMs = prefs[Keys.NEXT_RESEARCH_MS] ?: 0L,
            lastGitHubMonitorSummary = prefs[Keys.GITHUB_MONITOR_SUMMARY] ?: "Not configured",
        )
    }

    suspend fun getConfig(): BackgroundEngineConfig = configFlow.first()

    suspend fun setGlobalMode(mode: GlobalEngineMode, statusLabel: String) {
        context.backgroundEngineDataStore.edit { prefs ->
            prefs[Keys.GLOBAL_MODE] = mode.name
            prefs[Keys.SERVICE_STATUS] = statusLabel
            if (mode == GlobalEngineMode.STOPPED) {
                prefs[Keys.CURRENT_TASK] = "None"
            }
        }
    }

    suspend fun updateCurrentActivity(statusLabel: String, currentTask: String) {
        context.backgroundEngineDataStore.edit { prefs ->
            prefs[Keys.SERVICE_STATUS] = statusLabel
            prefs[Keys.CURRENT_TASK] = currentTask.take(180)
        }
    }

    suspend fun recordSuccessfulResearch(timestampMs: Long, nextScheduledMs: Long) {
        context.backgroundEngineDataStore.edit { prefs ->
            prefs[Keys.LAST_RESEARCH_MS] = timestampMs
            prefs[Keys.LAST_SYNC_MS] = timestampMs
            if (nextScheduledMs > 0L) {
                prefs[Keys.NEXT_RESEARCH_MS] = nextScheduledMs
            }
        }
    }

    suspend fun recordSyncCompleted(timestampMs: Long) {
        context.backgroundEngineDataStore.edit { prefs ->
            prefs[Keys.LAST_SYNC_MS] = timestampMs
        }
    }

    suspend fun updateNextScheduled(nextScheduledMs: Long) {
        context.backgroundEngineDataStore.edit { prefs ->
            prefs[Keys.NEXT_RESEARCH_MS] = nextScheduledMs
        }
    }

    suspend fun updateGitHubMonitorSummary(summary: String) {
        context.backgroundEngineDataStore.edit { prefs ->
            prefs[Keys.GITHUB_MONITOR_SUMMARY] = summary.take(200)
        }
    }

    suspend fun saveSettings(
        wifiOnly: Boolean,
        telegramChannels: String,
        backendSchedulerUrl: String,
        researchIntervalHours: Int = 24,
        failureNotificationsEnabled: Boolean = true,
    ) {
        context.backgroundEngineDataStore.edit { prefs ->
            prefs[Keys.WIFI_ONLY] = wifiOnly
            prefs[Keys.TELEGRAM_CHANNELS] = telegramChannels.take(300)
            prefs[Keys.BACKEND_URL] = backendSchedulerUrl.trim().take(300)
            prefs[Keys.RESEARCH_INTERVAL_HOURS] = researchIntervalHours.coerceIn(1, 168)
            prefs[Keys.FAILURE_NOTIFICATIONS] = failureNotificationsEnabled
        }
    }

    suspend fun markTaskRunningCheckpoint(taskId: String?) {
        context.backgroundEngineDataStore.edit { prefs ->
            if (taskId.isNullOrBlank()) {
                prefs.remove(Keys.INTERRUPTED_TASK_IDS)
            } else {
                prefs[Keys.INTERRUPTED_TASK_IDS] = taskId
            }
        }
    }

    suspend fun consumeInterruptedTaskId(): String? {
        val current = context.backgroundEngineDataStore.data.first()[Keys.INTERRUPTED_TASK_IDS]
        if (!current.isNullOrBlank()) {
            context.backgroundEngineDataStore.edit { it.remove(Keys.INTERRUPTED_TASK_IDS) }
        }
        return current
    }
}
