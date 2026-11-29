package com.example

import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.work.WorkManager
import com.example.background.BackgroundEngineController
import com.example.background.BackgroundEngineStateStore
import com.example.background.ReliabilityDiagnosticEngine
import com.example.crash.CrashReporter
import com.example.security.configureAppCheck
import com.example.ui.NovaEarningApp
import com.example.ui.theme.NovaEarningTheme
import com.example.worker.DailyResearchNotifier
import com.google.firebase.FirebaseApp

class MainActivity : ComponentActivity() {

    private var navTargetState by mutableStateOf<String?>(null)
    private var pendingCrashLogState by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        // Ensure global crash reporter is installed even if component test launches MainActivity directly.
        CrashReporter.install(applicationContext)
        super.onCreate(savedInstanceState)

        // 1. Firebase & App Check initialization
        try {
            if (FirebaseApp.getApps(applicationContext).isEmpty()) {
                FirebaseApp.initializeApp(applicationContext)
            }
            configureAppCheck(this, intent)
        } catch (t: Throwable) {
            Log.e(TAG, "Firebase/AppCheck init failed in MainActivity.onCreate", t)
        }

        // 2. Local storage / Room-DataStore warmup check
        try {
            BackgroundEngineStateStore(applicationContext)
        } catch (t: Throwable) {
            Log.e(TAG, "Local storage init failed in MainActivity.onCreate", t)
        }

        // 3. WorkManager & notification channels check
        try {
            DailyResearchNotifier.ensureChannels(applicationContext)
            WorkManager.getInstance(applicationContext)
        } catch (t: Throwable) {
            Log.e(TAG, "WorkManager/Notifier init failed in MainActivity.onCreate", t)
        }

        // 4. Accessibility service status check
        try {
            val a11yEnabled = ReliabilityDiagnosticEngine.isAccessibilityServiceEnabled(applicationContext)
            Log.d(TAG, "Accessibility active=$a11yEnabled")
        } catch (t: Throwable) {
            Log.e(TAG, "Accessibility check failed in MainActivity.onCreate", t)
        }

        // 5. Permission-gated Foreground Service resume check (never starts without permissions)
        try {
            BackgroundEngineController.startIfRunningAndPermitted(applicationContext)
        } catch (t: Throwable) {
            Log.e(TAG, "Foreground service startup check failed in MainActivity.onCreate", t)
        }

        // 6. Read previous crash_log.txt safely without letting dialog prep crash startup
        try {
            pendingCrashLogState = CrashReporter.readCrashLog(applicationContext)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed reading crash_log.txt in MainActivity.onCreate", t)
            pendingCrashLogState = null
        }

        try {
            navTargetState = intent?.getStringExtra(DailyResearchNotifier.EXTRA_NAV_TARGET)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed reading launch intent extras", t)
        }

        try {
            enableEdgeToEdge()
        } catch (t: Throwable) {
            Log.e(TAG, "enableEdgeToEdge failed", t)
        }

        setContent {
            NovaEarningTheme {
                NovaEarningApp(
                    requestedNavTarget = navTargetState,
                    onNavTargetHandled = { navTargetState = null },
                    initialCrashLog = pendingCrashLogState,
                    onCrashLogCleared = { pendingCrashLogState = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        try {
            setIntent(intent)
            navTargetState = intent.getStringExtra(DailyResearchNotifier.EXTRA_NAV_TARGET)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed handling new intent", t)
        }
    }

    companion object {
        private const val TAG = "MainActivity"
    }
}
