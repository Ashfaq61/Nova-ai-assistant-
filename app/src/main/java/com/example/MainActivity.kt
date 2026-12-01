package com.example

import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.work.WorkManager
import com.example.background.BackgroundEngineController
import com.example.background.BackgroundEngineStateStore
import com.example.background.ReliabilityDiagnosticEngine
import com.example.crash.CrashReporter
import com.example.data.local.AppPreferencesStore
import com.example.data.local.AppThemeMode
import com.example.data.local.AppUserPreferences
import com.example.data.local.FirebaseBootstrap
import com.example.data.local.FirebaseBootstrapStatus
import com.example.ui.NovaEarningApp
import com.example.ui.theme.NovaEarningTheme
import com.example.worker.DailyResearchNotifier

class MainActivity : ComponentActivity() {

    private var navTargetState by mutableStateOf<String?>(null)
    private var pendingCrashLogState by mutableStateOf<String?>(null)
    private var firebaseStatusState by mutableStateOf(FirebaseBootstrapStatus())

    override fun onCreate(savedInstanceState: Bundle?) {
        // Ensure global crash reporter is installed even if component test launches MainActivity directly.
        CrashReporter.install(applicationContext)
        super.onCreate(savedInstanceState)

        // 1. Firebase (FirebaseApp, AppCheck, Auth, Firestore) safe initialization with Guest fallback
        firebaseStatusState = try {
            val status = FirebaseBootstrap.tryInitAll(applicationContext, intent)
            if (!status.allReady) {
                Log.w(TAG, "Firebase init incomplete (${status.failureReason}); enabling Guest/Offline fallback.")
            }
            status
        } catch (t: Throwable) {
            Log.e(TAG, "Firebase/AppCheck/Auth/Firestore init failed in MainActivity.onCreate; falling back to Guest mode", t)
            FirebaseBootstrapStatus(failureReason = t.message ?: "Firebase init error")
        }

        // 2. Local storage / DataStore warmup check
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
            val prefsStore = remember { AppPreferencesStore(applicationContext) }
            val userPrefs by prefsStore.preferencesFlow.collectAsStateWithLifecycle(initialValue = AppUserPreferences())
            val useDarkTheme = when (userPrefs.themeMode) {
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            NovaEarningTheme(darkTheme = useDarkTheme) {
                NovaEarningApp(
                    requestedNavTarget = navTargetState,
                    onNavTargetHandled = { navTargetState = null },
                    initialCrashLog = pendingCrashLogState,
                    onCrashLogCleared = { pendingCrashLogState = null },
                    firebaseBootstrapStatus = firebaseStatusState,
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
