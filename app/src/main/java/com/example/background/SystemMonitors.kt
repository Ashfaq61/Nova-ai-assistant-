package com.example.background

import android.Manifest
import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.view.accessibility.AccessibilityManager
import androidx.core.content.ContextCompat
import androidx.work.WorkManager
import com.example.accessibility.NovaAssistAccessibilityService
import com.example.data.model.AutonomousTaskItem
import com.example.data.model.WorkTaskStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext

object ConnectivityMonitor {

    fun currentSnapshot(context: Context): NetworkSnapshot {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return NetworkSnapshot(transportLabel = "Unavailable")
        val network = cm.activeNetwork ?: return NetworkSnapshot(
            isOnline = false,
            transportLabel = "Offline",
        )
        val caps = cm.getNetworkCapabilities(network) ?: return NetworkSnapshot(
            isOnline = false,
            transportLabel = "Offline",
        )
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val isWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        val isCellular = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
        val isMetered = cm.isActiveNetworkMetered

        val label = when {
            !hasInternet && (isWifi || isCellular) -> "Limited / Unvalidated"
            !hasInternet -> "Offline"
            isWifi -> "Wi-Fi (Connected)"
            isCellular -> "Mobile Data"
            else -> "Online (Other)"
        }
        return NetworkSnapshot(
            isOnline = hasInternet,
            isWifi = isWifi,
            isCellular = isCellular,
            isMetered = isMetered,
            transportLabel = label,
        )
    }

    fun observeNetwork(context: Context): Flow<NetworkSnapshot> = callbackFlow {
        val appContext = context.applicationContext
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        trySend(currentSnapshot(appContext))

        if (cm == null) {
            close()
            return@callbackFlow
        }

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(currentSnapshot(appContext))
            }

            override fun onLost(network: Network) {
                trySend(currentSnapshot(appContext))
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                trySend(currentSnapshot(appContext))
            }
        }

        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        runCatching { cm.registerNetworkCallback(request, callback) }

        awaitClose {
            runCatching { cm.unregisterNetworkCallback(callback) }
        }
    }.distinctUntilChanged()

    fun canRunNetworkWork(context: Context, wifiOnlyRequired: Boolean): Boolean {
        val snap = currentSnapshot(context)
        if (!snap.isOnline) return false
        if (wifiOnlyRequired && !snap.isWifi) return false
        return true
    }
}

object BatteryMonitor {

    fun currentSnapshot(context: Context): BatterySnapshot {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager

        val pct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            ?.takeIf { it in 0..100 } ?: 100
        val charging = bm?.isCharging ?: false
        val powerSave = pm?.isPowerSaveMode ?: false
        val ignoringOptimizations = pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false
        val bgRestricted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            am?.isBackgroundRestricted ?: false
        } else {
            false
        }
        val interactive = pm?.isInteractive ?: true

        return BatterySnapshot(
            batteryPercent = pct,
            isCharging = charging,
            isPowerSaveMode = powerSave,
            isIgnoringBatteryOptimizations = ignoringOptimizations,
            isBackgroundRestricted = bgRestricted,
            isScreenInteractive = interactive,
        )
    }
}

object ReliabilityDiagnosticEngine {

    suspend fun runFullDiagnostic(
        context: Context,
        config: BackgroundEngineConfig,
        tasks: List<AutonomousTaskItem>,
    ): List<ReliabilityScenarioReport> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val net = ConnectivityMonitor.currentSnapshot(context)
        val bat = BatteryMonitor.currentSnapshot(context)
        val pm = context.packageName

        val bootReceiverEnabled = context.packageManager.getComponentEnabledSetting(
            ComponentName(context, BootAndPackageReceiver::class.java)
        ) != PackageManager.COMPONENT_ENABLED_STATE_DISABLED

        val notificationsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val accessibilityActive = isAccessibilityServiceEnabled(context)

        val workInfosCount = runCatching {
            WorkManager.getInstance(context)
                .getWorkInfosByTag(NOVA_WORK_TAG)
                .get()
                .count { !it.state.isFinished }
        }.getOrDefault(0)

        val recoverableTasks = tasks.count {
            val st = WorkTaskStatus.fromRaw(it.status)
            st == WorkTaskStatus.READY || st == WorkTaskStatus.SUSPENDED || st == WorkTaskStatus.RUNNING
        }

        listOf(
            ReliabilityScenarioReport(
                id = "app_minimized",
                scenarioTitle = "1. App Minimized",
                disposition = if (notificationsGranted) {
                    ReliabilityDisposition.CONTINUES
                } else {
                    ReliabilityDisposition.REQUIRES_USER_INTERVENTION
                },
                details = if (notificationsGranted) {
                    "Foreground Service (dataSync) + WorkManager ($workInfosCount scheduled jobs) continue running with persistent notification."
                } else {
                    "Foreground Service can run, but POST_NOTIFICATIONS is denied—grant notifications so user can see status & controls."
                },
                verifiedAtMs = now,
            ),
            ReliabilityScenarioReport(
                id = "removed_from_recents",
                scenarioTitle = "2. Removed from Recent Apps",
                disposition = if (bat.isBackgroundRestricted) {
                    ReliabilityDisposition.REQUIRES_USER_INTERVENTION
                } else {
                    ReliabilityDisposition.CONTINUES
                },
                details = if (bat.isBackgroundRestricted) {
                    "Android reports Background Restricted for this app; WorkManager periodic triggers may be deferred by OEM until user lifts restriction."
                } else {
                    "WorkManager ($workInfosCount active jobs) & DataStore state survive task swipe; interrupted tasks resume in background."
                },
                verifiedAtMs = now,
            ),
            ReliabilityScenarioReport(
                id = "screen_locked",
                scenarioTitle = "3. Device Screen Locked",
                disposition = if (config.globalMode == GlobalEngineMode.RUNNING) {
                    ReliabilityDisposition.PAUSES
                } else {
                    ReliabilityDisposition.REQUIRES_USER_INTERVENTION
                },
                details = "Network research, AI scoring, Telegram public monitoring, and Firestore sync continue (screen interactive=${bat.isScreenInteractive}). Third-party app UI automation via AccessibilityService pauses safely until screen unlocks & user resumes.",
                verifiedAtMs = now,
            ),
            ReliabilityScenarioReport(
                id = "offline_reconnect",
                scenarioTitle = "4. Internet Disconnected & Reconnected",
                disposition = if (net.isOnline && (!config.wifiOnlyResearch || net.isWifi)) {
                    ReliabilityDisposition.CONTINUES
                } else {
                    ReliabilityDisposition.PAUSES
                },
                details = "Current network: ${net.transportLabel} (Wi-Fi-only=${config.wifiOnlyResearch}). Network jobs pause/suspend offline without failing permanently and auto-resume via ConnectivityCallback + WorkManager NetworkType.CONNECTED.",
                verifiedAtMs = now,
            ),
            ReliabilityScenarioReport(
                id = "device_restarted",
                scenarioTitle = "5. Device Restarted",
                disposition = if (bootReceiverEnabled) {
                    ReliabilityDisposition.CONTINUES
                } else {
                    ReliabilityDisposition.REQUIRES_USER_INTERVENTION
                },
                details = "BootAndPackageReceiver (enabled=$bootReceiverEnabled) & WorkManager reschedule periodic discovery and recover $recoverableTasks persistent queued tasks after reboot (until user unlocks credential-encrypted storage if Direct Boot applies).",
                verifiedAtMs = now,
            ),
            ReliabilityScenarioReport(
                id = "process_killed",
                scenarioTitle = "6. Android Process Killed",
                disposition = ReliabilityDisposition.CONTINUES,
                details = "DataStore checkpoint + Firestore workTasks preserve state ($recoverableTasks recoverable tasks). Interrupted RUNNING tasks roll back to READY on restart without duplicating completed tasks.",
                verifiedAtMs = now,
            ),
            ReliabilityScenarioReport(
                id = "battery_saver",
                scenarioTitle = "7. Battery Saver Enabled",
                disposition = if (bat.isPowerSaveMode && !bat.isIgnoringBatteryOptimizations) {
                    ReliabilityDisposition.PAUSES
                } else {
                    ReliabilityDisposition.CONTINUES
                },
                details = "Battery ${bat.batteryPercent}% (charging=${bat.isCharging}, saver=${bat.isPowerSaveMode}, unrestricted=${bat.isIgnoringBatteryOptimizations}). Battery Saver defers WorkManager/Doze background windows; optional GitHub Actions server scheduler continues off-device.",
                verifiedAtMs = now,
            ),
            ReliabilityScenarioReport(
                id = "permissions_restricted",
                scenarioTitle = "8. Background / Accessibility Restricted",
                disposition = if (bat.isBackgroundRestricted || !accessibilityActive || !notificationsGranted) {
                    ReliabilityDisposition.REQUIRES_USER_INTERVENTION
                } else {
                    ReliabilityDisposition.CONTINUES
                },
                details = "Checks: Notifications=$notificationsGranted, AccessibilityService=$accessibilityActive, BackgroundRestricted=${bat.isBackgroundRestricted} ($pm). App never bypasses OS restrictions; user intervention prompts stay honest.",
                verifiedAtMs = now,
            ),
        )
    }

    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            ?: return false
        val expected = "${context.packageName}/${NovaAssistAccessibilityService::class.java.name}"
        val shortExpected = "${context.packageName}/.accessibility.NovaAssistAccessibilityService"
        return am.getEnabledAccessibilityServiceList(
            android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK
        ).any { info ->
            info.id.equals(expected, ignoreCase = true) ||
                info.id.equals(shortExpected, ignoreCase = true) ||
                info.resolveInfo?.serviceInfo?.name == NovaAssistAccessibilityService::class.java.name
        }
    }

    const val NOVA_WORK_TAG = "nova_autonomous_work"
}
