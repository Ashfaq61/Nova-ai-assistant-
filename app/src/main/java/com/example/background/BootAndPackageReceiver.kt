package com.example.background

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.worker.NovaAutonomousWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Resumes WorkManager schedules and eligible interrupted background tasks after device reboot or app update.
 * Respects Android 14/15 background start limits by scheduling via WorkManager instead of restricted direct FGS boot launch.
 */
class BootAndPackageReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val store = BackgroundEngineStateStore(appContext)
                val cfg = store.getConfig()
                if (cfg.globalMode == GlobalEngineMode.RUNNING) {
                    store.updateCurrentActivity(
                        statusLabel = "Recovered after device restart",
                        currentTask = "Re-queued scheduled research via WorkManager",
                    )
                    NovaAutonomousWorker.scheduleDailyPipeline(
                        context = appContext,
                        enabled = true,
                        wifiOnly = cfg.wifiOnlyResearch,
                    )
                    NovaAutonomousWorker.enqueueImmediateRun(appContext)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
