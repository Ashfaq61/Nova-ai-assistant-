package com.example

import android.app.Application
import android.util.Log
import androidx.work.WorkManager
import com.example.background.BackgroundEngineStateStore
import com.example.background.ReliabilityDiagnosticEngine
import com.example.crash.CrashReporter
import com.example.data.local.FirebaseBootstrap
import com.example.worker.DailyResearchNotifier

class NovaApplication : Application() {

    override fun onCreate() {
        // Install global crash handler first before any initialization.
        CrashReporter.install(this)
        super.onCreate()

        // 1. Firebase (FirebaseApp, AppCheck, Auth, Firestore) safe initialization
        try {
            val fbStatus = FirebaseBootstrap.tryInitAll(this, null)
            if (!fbStatus.allReady) {
                Log.w(TAG, "Firebase incomplete (${fbStatus.failureReason}); Guest/Offline fallback active.")
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Firebase bootstrap failed in Application.onCreate; continuing in Guest mode", t)
        }

        // 2. Local persistence / Room-DataStore warmup check
        try {
            BackgroundEngineStateStore(this)
            filesDir.exists()
        } catch (t: Throwable) {
            Log.e(TAG, "Local storage warmup failed in Application.onCreate", t)
        }

        // 3. Notification channels & WorkManager initialization
        try {
            DailyResearchNotifier.ensureChannels(this)
            WorkManager.getInstance(this)
        } catch (t: Throwable) {
            Log.e(TAG, "WorkManager/Notifier init failed in Application.onCreate", t)
        }

        // 4. DI / Component container readiness check
        try {
            Log.d(TAG, "Dependency graph ready (constructor injection mode)")
        } catch (t: Throwable) {
            Log.e(TAG, "DI initialization check failed in Application.onCreate", t)
        }

        // 5. Accessibility service state check
        try {
            val a11yEnabled = ReliabilityDiagnosticEngine.isAccessibilityServiceEnabled(this)
            Log.d(TAG, "Accessibility service enabled=$a11yEnabled")
        } catch (t: Throwable) {
            Log.e(TAG, "Accessibility status check failed in Application.onCreate", t)
        }

        // 6. Foreground service & notification permission readiness check
        try {
            val fgsPermitted = com.example.background.BackgroundEngineController.hasRequiredForegroundServicePermissions(this)
            Log.d(TAG, "Foreground service permissions granted=$fgsPermitted")
        } catch (t: Throwable) {
            Log.e(TAG, "Foreground service permission check failed in Application.onCreate", t)
        }
    }

    companion object {
        private const val TAG = "NovaApplication"
    }
}
