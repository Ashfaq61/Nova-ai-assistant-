package com.example.background

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.example.worker.NovaAutonomousWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object BackgroundEngineController {

    private val controllerScope = CoroutineScope(Dispatchers.IO)

    fun startAll(context: Context, wifiOnly: Boolean = false) {
        val appContext = context.applicationContext
        val store = BackgroundEngineStateStore(appContext)
        controllerScope.launch {
            store.setGlobalMode(GlobalEngineMode.RUNNING, "Starting 24/7 Engine...")
            store.updateNextScheduled(System.currentTimeMillis() + 15 * 60 * 1000L)
        }
        NovaAutonomousWorker.scheduleDailyPipeline(appContext, enabled = true, wifiOnly = wifiOnly)
        val intent = Intent(appContext, NovaBackgroundService::class.java).apply {
            action = NovaBackgroundService.ACTION_START_ENGINE
        }
        runCatching { ContextCompat.startForegroundService(appContext, intent) }
    }

    fun pauseAll(context: Context) {
        val appContext = context.applicationContext
        val store = BackgroundEngineStateStore(appContext)
        controllerScope.launch {
            store.setGlobalMode(GlobalEngineMode.PAUSED, "Paused by user")
        }
        val intent = Intent(appContext, NovaBackgroundService::class.java).apply {
            action = NovaBackgroundService.ACTION_PAUSE_ENGINE
        }
        runCatching { ContextCompat.startForegroundService(appContext, intent) }
    }

    fun resumeAll(context: Context) {
        val appContext = context.applicationContext
        controllerScope.launch {
            val cfg = BackgroundEngineStateStore(appContext).getConfig()
            startAll(appContext, wifiOnly = cfg.wifiOnlyResearch)
        }
    }

    fun stopAll(context: Context) {
        val appContext = context.applicationContext
        val store = BackgroundEngineStateStore(appContext)
        controllerScope.launch {
            store.setGlobalMode(GlobalEngineMode.STOPPED, "Stopped by user")
        }
        NovaAutonomousWorker.scheduleDailyPipeline(appContext, enabled = false)
        val intent = Intent(appContext, NovaBackgroundService::class.java).apply {
            action = NovaBackgroundService.ACTION_STOP_ENGINE
        }
        runCatching { appContext.stopService(intent) }
    }
}
