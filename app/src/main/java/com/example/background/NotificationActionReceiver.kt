package com.example.background

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val appContext = context.applicationContext
        when (intent?.action) {
            ACTION_PAUSE_ALL -> BackgroundEngineController.pauseAll(appContext)
            ACTION_RESUME_ALL -> BackgroundEngineController.resumeAll(appContext)
            ACTION_STOP_ALL -> BackgroundEngineController.stopAll(appContext)
        }
    }

    companion object {
        const val ACTION_PAUSE_ALL = "com.example.nova.ACTION_PAUSE_ALL"
        const val ACTION_RESUME_ALL = "com.example.nova.ACTION_RESUME_ALL"
        const val ACTION_STOP_ALL = "com.example.nova.ACTION_STOP_ALL"
    }
}
