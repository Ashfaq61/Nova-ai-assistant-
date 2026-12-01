package com.example.background

enum class GlobalEngineMode(val label: String) {
    STOPPED("STOPPED"),
    RUNNING("RUNNING"),
    PAUSED("PAUSED");

    companion object {
        fun fromRaw(raw: String?): GlobalEngineMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: STOPPED
    }
}

enum class ReliabilityDisposition(val label: String) {
    CONTINUES("Continues"),
    PAUSES("Pauses Safely"),
    REQUIRES_USER_INTERVENTION("Requires User Intervention"),
}

data class NetworkSnapshot(
    val isOnline: Boolean = false,
    val isWifi: Boolean = false,
    val isCellular: Boolean = false,
    val isMetered: Boolean = false,
    val transportLabel: String = "Checking...",
)

data class BatterySnapshot(
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val isPowerSaveMode: Boolean = false,
    val isIgnoringBatteryOptimizations: Boolean = false,
    val isBackgroundRestricted: Boolean = false,
    val isScreenInteractive: Boolean = true,
)

data class ReliabilityScenarioReport(
    val id: String,
    val scenarioTitle: String,
    val disposition: ReliabilityDisposition,
    val details: String,
    val verifiedAtMs: Long,
)

data class BackgroundEngineConfig(
    val globalMode: GlobalEngineMode = GlobalEngineMode.STOPPED,
    val wifiOnlyResearch: Boolean = false,
    val telegramChannels: String = "remoteworkjobs,freedatalabeling",
    val backendSchedulerUrl: String = "",
    val researchIntervalHours: Int = 24,
    val failureNotificationsEnabled: Boolean = true,
    val serviceStatusLabel: String = "Idle (Stopped)",
    val currentBackgroundTask: String = "None",
    val lastSuccessfulResearchMs: Long = 0L,
    val lastSyncMs: Long = 0L,
    val nextScheduledResearchMs: Long = 0L,
    val lastGitHubMonitorSummary: String = "Not configured",
)

data class BackgroundEngineUiState(
    val config: BackgroundEngineConfig = BackgroundEngineConfig(),
    val network: NetworkSnapshot = NetworkSnapshot(),
    val battery: BatterySnapshot = BatterySnapshot(),
    val pendingTaskCount: Int = 0,
    val runningTaskCount: Int = 0,
    val completedTaskCount: Int = 0,
    val failedTaskCount: Int = 0,
    val waitingApprovalCount: Int = 0,
    val accessibilityEnabled: Boolean = false,
    val activeForegroundAppPackage: String = "",
    val accessibilityPendingAppPrompt: String? = null,
    val reliabilityReports: List<ReliabilityScenarioReport> = emptyList(),
    val isRunningReliabilityCheck: Boolean = false,
)
