package com.example.background

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.local.AppPreferencesStore
import com.example.worker.NovaAutonomousWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

object BackgroundEngineController {

    private const val TAG = "BackgroundEngineCtrl"
    private val controllerScope = CoroutineScope(Dispatchers.IO)

    fun hasRequiredForegroundServicePermissions(context: Context): Boolean {
        val internetGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.INTERNET,
        ) == PackageManager.PERMISSION_GRANTED
        val networkStateGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_NETWORK_STATE,
        ) == PackageManager.PERMISSION_GRANTED

        val fgsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.FOREGROUND_SERVICE,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val fgsDataSyncGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.FOREGROUND_SERVICE_DATA_SYNC,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val notificationsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        return internetGranted &&
            networkStateGranted &&
            fgsGranted &&
            fgsDataSyncGranted &&
            notificationsGranted
    }

    fun startIfRunningAndPermitted(context: Context) {
        val appContext = context.applicationContext
        controllerScope.launch {
            try {
                val emergencyActive = runCatching {
                    AppPreferencesStore(appContext).getPreferences().emergencyStopActive
                }.getOrDefault(false)
                if (emergencyActive) {
                    Log.w(TAG, "Skipping ForegroundService start: Emergency STOP active.")
                    return@launch
                }
                val cfg = BackgroundEngineStateStore(appContext).getConfig()
                if (cfg.globalMode == GlobalEngineMode.RUNNING) {
                    if (hasRequiredForegroundServicePermissions(appContext)) {
                        val intent = Intent(appContext, NovaBackgroundService::class.java).apply {
                            action = NovaBackgroundService.ACTION_START_ENGINE
                        }
                        try {
                            ContextCompat.startForegroundService(appContext, intent)
                        } catch (t: Throwable) {
                            Log.e(TAG, "Unable to resume NovaBackgroundService", t)
                        }
                    } else {
                        Log.w(TAG, "Skipping ForegroundService start: required permissions not granted.")
                    }
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Failed checking background engine state on startup", t)
            }
        }
    }

    fun startAll(context: Context, wifiOnly: Boolean = false, intervalHours: Int = 24) {
        val appContext = context.applicationContext
        val emergencyActive = runCatching {
            runBlocking(Dispatchers.IO) { AppPreferencesStore(appContext).getPreferences().emergencyStopActive }
        }.getOrDefault(false)
        if (emergencyActive) {
            Log.w(TAG, "Refusing startAll: Global Emergency STOP is active.")
            return
        }
        val store = BackgroundEngineStateStore(appContext)
        controllerScope.launch {
            try {
                store.setGlobalMode(GlobalEngineMode.RUNNING, "Starting 24/7 Engine...")
                store.updateNextScheduled(System.currentTimeMillis() + intervalHours.coerceIn(1, 168) * 3_600_000L)
            } catch (t: Throwable) {
                Log.e(TAG, "Failed updating BackgroundEngineStateStore on startAll", t)
            }
        }
        try {
            NovaAutonomousWorker.scheduleDailyPipeline(
                context = appContext,
                enabled = true,
                wifiOnly = wifiOnly,
                intervalHours = intervalHours,
            )
        } catch (t: Throwable) {
            Log.e(TAG, "Failed scheduling WorkManager pipeline", t)
        }

        if (!hasRequiredForegroundServicePermissions(appContext)) {
            Log.w(TAG, "Skipping ForegroundService start: missing POST_NOTIFICATIONS or FGS dataSync permission.")
            return
        }

        val intent = Intent(appContext, NovaBackgroundService::class.java).apply {
            action = NovaBackgroundService.ACTION_START_ENGINE
        }
        try {
            ContextCompat.startForegroundService(appContext, intent)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed starting NovaBackgroundService", t)
        }
    }

    fun pauseAll(context: Context) {
        val appContext = context.applicationContext
        val store = BackgroundEngineStateStore(appContext)
        controllerScope.launch {
            try {
                store.setGlobalMode(GlobalEngineMode.PAUSED, "Paused by user")
            } catch (t: Throwable) {
                Log.e(TAG, "Failed updating BackgroundEngineStateStore on pauseAll", t)
            }
        }
        if (!hasRequiredForegroundServicePermissions(appContext)) {
            Log.w(TAG, "Skipping pause foreground intent: missing required FGS permissions.")
            return
        }
        val intent = Intent(appContext, NovaBackgroundService::class.java).apply {
            action = NovaBackgroundService.ACTION_PAUSE_ENGINE
        }
        try {
            ContextCompat.startForegroundService(appContext, intent)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed sending pause action to NovaBackgroundService", t)
        }
    }

    fun resumeAll(context: Context) {
        val appContext = context.applicationContext
        controllerScope.launch {
            try {
                val cfg = BackgroundEngineStateStore(appContext).getConfig()
                startAll(appContext, wifiOnly = cfg.wifiOnlyResearch, intervalHours = cfg.researchIntervalHours)
            } catch (t: Throwable) {
                Log.e(TAG, "Failed resuming background engine", t)
            }
        }
    }

    fun stopAll(context: Context) {
        val appContext = context.applicationContext
        val store = BackgroundEngineStateStore(appContext)
        controllerScope.launch {
            try {
                store.setGlobalMode(GlobalEngineMode.STOPPED, "Stopped by user")
            } catch (t: Throwable) {
                Log.e(TAG, "Failed updating BackgroundEngineStateStore on stopAll", t)
            }
        }
        try {
            NovaAutonomousWorker.scheduleDailyPipeline(appContext, enabled = false)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed cancelling WorkManager pipeline", t)
        }
        val intent = Intent(appContext, NovaBackgroundService::class.java).apply {
            action = NovaBackgroundService.ACTION_STOP_ENGINE
        }
        try {
            appContext.stopService(intent)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed stopping NovaBackgroundService", t)
        }
    }
}
