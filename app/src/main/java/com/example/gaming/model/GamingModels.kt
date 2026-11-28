package com.example.gaming.model

import androidx.annotation.Keep
import com.example.data.model.StreamState
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class GameCategory(val label: String) {
    CHESS("Chess"),
    PUZZLE("Puzzle & Logic"),
    RACING("Racing"),
    ARCADE("Arcade"),
    QUIZ("Quiz & Knowledge"),
    CARD("Card / 21"),
    CRASH_DEMO("Crash / Aviator Demo"),
    REWARD_SKILL("Skill Reward Game");

    companion object {
        fun fromRaw(raw: String?): GameCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PUZZLE
    }
}

enum class QaSupportStatus(val label: String) {
    FULLY_SUPPORTED("Fully Supported"),
    PARTIALLY_SUPPORTED("Partially Supported"),
    ANALYSIS_ONLY("Analysis Only"),
    DEMO_ONLY("Demo Mode Only"),
    NOT_SUPPORTED("Not Supported");

    companion object {
        fun fromRaw(raw: String?): QaSupportStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ANALYSIS_ONLY
    }
}

enum class GameSessionMode(val label: String) {
    AUTONOMOUS("Autonomous"),
    DEMO("Demo"),
    TRAINING_SIM("Training Sim"),
    ANALYSIS("Analysis Only");

    companion object {
        fun fromRaw(raw: String?): GameSessionMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ANALYSIS
    }
}

enum class GameOutcome(val label: String) {
    WIN("Win"),
    LOSS("Loss"),
    DRAW("Draw"),
    COMPLETED("Completed"),
    PAUSED("Paused"),
    STOPPED("Stopped"),
    FAILED("Failed");

    companion object {
        fun fromRaw(raw: String?): GameOutcome =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: COMPLETED
    }
}

enum class VisionScreenState(val label: String) {
    MENU("Menu"),
    ACTIVE_PLAY("Active Play"),
    PAUSED("Paused"),
    WIN_SCREEN("Win Screen"),
    LOSE_SCREEN("Lose Screen"),
    UNCERTAIN("Uncertain — Hold Action");

    companion object {
        fun fromRaw(raw: String?): VisionScreenState =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: UNCERTAIN
    }
}

enum class GamingPage(val index: Int, val title: String) {
    GAMING_HOME(0, "Gaming Home"),
    DISCOVER_GAMES(1, "Discover Games"),
    ALL_GAMES(2, "All Games"),
    AI_GAME_VISION(3, "AI Game Vision"),
    AUTONOMOUS_PLAYER(4, "Autonomous Player"),
    GAME_LEARNING_LAB(5, "Learning Lab"),
    STRATEGY_RESEARCH(6, "Strategy Research"),
    PERFORMANCE_ANALYTICS(7, "Analytics"),
    REWARD_GAME_CENTER(8, "Reward Center"),
    GAME_MARKETPLACE(9, "Marketplace"),
    SESSION_HISTORY(10, "Session History"),
    GAMING_SETTINGS(11, "Gaming Settings"),
}

@Keep
@IgnoreExtraProperties
data class GameCatalogItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val gameName: String = "",
    val packageOrUrl: String = "",
    val sourceType: String = "BUILTIN_ADAPTER",
    val category: String = GameCategory.PUZZLE.name,
    val rulesSummary: String = "",
    val supportedControls: String = "",
    val androidCompatible: Boolean = true,
    val automationPermission: String = "SANDBOX_ONLY",
    val hasDemoMode: Boolean = true,
    val compatibilityScore: Long = 0L,
    val qaStatus: String = QaSupportStatus.ANALYSIS_ONLY.name,
    val qaPassedChecks: Long = 0L,
    val qaTotalChecks: Long = 9L,
    val aiEngineName: String = "",
    val moduleVersion: String = "1.0.0",
    val marketplaceInstalled: Boolean = true,
    val pakistanEligible: Boolean = true,
    val rewardConditions: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "gameName" to gameName.take(140),
        "packageOrUrl" to packageOrUrl.take(500),
        "sourceType" to sourceType.take(80),
        "category" to GameCategory.fromRaw(category).name,
        "rulesSummary" to rulesSummary.take(1500),
        "supportedControls" to supportedControls.take(500),
        "androidCompatible" to androidCompatible,
        "automationPermission" to automationPermission.take(120),
        "hasDemoMode" to hasDemoMode,
        "compatibilityScore" to compatibilityScore.coerceIn(0L, 100L),
        "qaStatus" to QaSupportStatus.fromRaw(qaStatus).name,
        "qaPassedChecks" to qaPassedChecks.coerceIn(0L, 20L),
        "qaTotalChecks" to qaTotalChecks.coerceIn(0L, 20L),
        "aiEngineName" to aiEngineName.take(120),
        "moduleVersion" to moduleVersion.take(40),
        "marketplaceInstalled" to marketplaceInstalled,
        "pakistanEligible" to pakistanEligible,
        "rewardConditions" to rewardConditions.take(1000),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )
}

@Keep
@IgnoreExtraProperties
data class GameMemoryProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val gameId: String = "",
    val gameName: String = "",
    val rulesNotes: String = "",
    val controlMapping: String = "",
    val activeStrategyName: String = "",
    val successfulStrategies: String = "",
    val failedStrategies: String = "",
    val modelVersion: String = "v1.0",
    val gamesPlayed: Long = 0L,
    val gamesCompleted: Long = 0L,
    val bestScore: Double = 0.0,
    val averageScore: Double = 0.0,
    val totalDurationMs: Long = 0L,
    val mistakeCount: Long = 0L,
    val learningStatus: String = "Initialized",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "gameId" to gameId.take(128),
        "gameName" to gameName.take(140),
        "rulesNotes" to rulesNotes.take(1500),
        "controlMapping" to controlMapping.take(500),
        "activeStrategyName" to activeStrategyName.take(160),
        "successfulStrategies" to successfulStrategies.take(2000),
        "failedStrategies" to failedStrategies.take(2000),
        "modelVersion" to modelVersion.take(64),
        "gamesPlayed" to gamesPlayed.coerceAtLeast(0L),
        "gamesCompleted" to gamesCompleted.coerceAtLeast(0L),
        "bestScore" to bestScore.coerceAtLeast(0.0),
        "averageScore" to averageScore.coerceAtLeast(0.0),
        "totalDurationMs" to totalDurationMs.coerceAtLeast(0L),
        "mistakeCount" to mistakeCount.coerceAtLeast(0L),
        "learningStatus" to learningStatus.take(80),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )
}

@Keep
@IgnoreExtraProperties
data class GameSessionRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val gameId: String = "",
    val gameName: String = "",
    val category: String = GameCategory.PUZZLE.name,
    val mode: String = GameSessionMode.AUTONOMOUS.name,
    val strategyUsed: String = "",
    val outcome: String = GameOutcome.COMPLETED.name,
    val score: Double = 0.0,
    val actionsTaken: Long = 0L,
    val mistakesCount: Long = 0L,
    val durationMs: Long = 0L,
    val verificationNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "gameId" to gameId.take(128),
        "gameName" to gameName.take(140),
        "category" to category.take(80),
        "mode" to GameSessionMode.fromRaw(mode).name,
        "strategyUsed" to strategyUsed.take(160),
        "outcome" to GameOutcome.fromRaw(outcome).name,
        "score" to score.coerceAtLeast(0.0),
        "actionsTaken" to actionsTaken.coerceAtLeast(0L),
        "mistakesCount" to mistakesCount.coerceAtLeast(0L),
        "durationMs" to durationMs.coerceAtLeast(0L),
        "verificationNote" to verificationNote.take(1200),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )
}

data class VisionAnalysisResult(
    val screenState: VisionScreenState = VisionScreenState.UNCERTAIN,
    val detectedButtons: List<String> = emptyList(),
    val detectedObjects: List<String> = emptyList(),
    val obstacles: List<String> = emptyList(),
    val scoreText: String = "",
    val timerText: String = "",
    val ocrSummary: String = "",
    val winOrLoseCondition: String = "",
    val confidencePercent: Int = 0,
    val safeToAct: Boolean = false,
    val uncertaintyReason: String = "",
    val pixelDiffPercent: Double = 0.0,
    val frameChanged: Boolean = false,
    val accessibilityNodeCount: Int = 0,
    val analyzedAtMs: Long = 0L,
)

data class AgentStepLog(
    val stepNumber: Int,
    val phase: String,
    val detail: String,
    val verified: Boolean,
    val timestampMs: Long,
)

data class QaCheckItem(
    val checkName: String,
    val passed: Boolean,
    val detail: String,
)

data class QaReport(
    val gameId: String,
    val gameName: String,
    val checks: List<QaCheckItem>,
    val passedCount: Int,
    val totalCount: Int,
    val assignedStatus: QaSupportStatus,
    val compatibilityScore: Int,
    val executedAtMs: Long,
)

data class MarketplaceAdapterListing(
    val moduleId: String,
    val gameName: String,
    val category: GameCategory,
    val adapterVersion: String,
    val sha256Checksum: String,
    val description: String,
    val capabilities: List<String>,
    val requiresDemoOnly: Boolean = false,
)

data class GamingSettingsConfig(
    val fairPlayModeEnforced: Boolean = true,
    val blockAntiCheatBypass: Boolean = true,
    val demoOnlyForCrashGames: Boolean = true,
    val realMoneyBettingUnlocked: Boolean = false,
    val backgroundOfflineLearningEnabled: Boolean = true,
    val backgroundGameDiscoveryEnabled: Boolean = true,
    val wifiOnlyExternalApis: Boolean = false,
    val maxActionsPerEpisode: Int = 60,
    val minVisionConfidencePercent: Int = 75,
)

data class LiveSandboxBoardSnapshot(
    val gameName: String = "",
    val category: GameCategory = GameCategory.CHESS,
    val stepIndex: Int = 0,
    val score: Double = 0.0,
    val summaryText: String = "",
    val asciiBoardOrTelemetry: String = "",
    val statusText: String = "",
)

data class GamingUiState(
    val selectedPage: GamingPage = GamingPage.GAMING_HOME,
    val gamesState: StreamState<List<GameCatalogItem>> = StreamState.Loading,
    val memoriesState: StreamState<List<GameMemoryProfile>> = StreamState.Loading,
    val sessionsState: StreamState<List<GameSessionRecord>> = StreamState.Loading,
    val selectedGameId: String? = null,
    val activePlayingGameId: String? = null,
    val isAgentRunning: Boolean = false,
    val isAgentPaused: Boolean = false,
    val isDiscovering: Boolean = false,
    val isLearning: Boolean = false,
    val isRunningQa: Boolean = false,
    val isAnalyzingVision: Boolean = false,
    val queuedGameIds: List<String> = emptyList(),
    val liveStepLogs: List<AgentStepLog> = emptyList(),
    val liveSnapshot: LiveSandboxBoardSnapshot? = null,
    val latestVisionResult: VisionAnalysisResult? = null,
    val latestQaReports: Map<String, QaReport> = emptyMap(),
    val strategyResearchOutput: String = "",
    val marketplaceListings: List<MarketplaceAdapterListing> = emptyList(),
    val settings: GamingSettingsConfig = GamingSettingsConfig(),
    val statusMessage: String? = null,
    val errorMessage: String? = null,
)
