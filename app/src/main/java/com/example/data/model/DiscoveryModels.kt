package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class PlatformCategory(val label: String) {
    AI_EVALUATION("AI Evaluation & Training"),
    DATA_LABELING("Data Annotation & Labeling"),
    FREELANCE("Freelancing"),
    MICROTASK("Microtasks"),
    SURVEY("Legitimate Surveys"),
    TRANSCRIPTION("Transcription"),
    TRANSLATION("Translation"),
    WRITING("Writing & Editing"),
    DESIGN("Design Opportunities"),
    VIDEO_EDITING("Video Editing"),
    DEVELOPER_BOUNTY("Developer & Bug Bounties"),
    CONTENT_CREATION("Content Creation"),
    AFFILIATE("Affiliate Programs"),
    COMPETITION("Skill Competition"),
    REWARD("Reward Platform");

    companion object {
        fun fromRaw(raw: String?): PlatformCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MICROTASK
    }
}

enum class FreeStatus(val label: String) {
    FREE("Free"),
    PAID_OR_DEPOSIT("Paid / Deposit"),
    UNVERIFIED("Unverified");

    companion object {
        fun fromRaw(raw: String?): FreeStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: UNVERIFIED
    }
}

enum class ApprovalStatus(val label: String) {
    PENDING_REVIEW("Pending Review"),
    APPROVED("Approved Free"),
    REJECTED_SCAM("Rejected / Risk"),
    NEEDS_USER_ACTION("Needs User Action");

    companion object {
        fun fromRaw(raw: String?): ApprovalStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PENDING_REVIEW
    }
}

enum class RiskClassification(val label: String) {
    VERIFIED("VERIFIED"),
    NEEDS_REVIEW("NEEDS REVIEW"),
    HIGH_RISK("HIGH RISK"),
    SUSPICIOUS("SUSPICIOUS"),
    UNAVAILABLE("UNAVAILABLE");

    companion object {
        fun fromRaw(raw: String?): RiskClassification =
            entries.firstOrNull {
                it.name.equals(raw, ignoreCase = true) || it.label.equals(raw, ignoreCase = true)
            } ?: NEEDS_REVIEW
    }
}

enum class PlatformLifecycleStatus(val label: String) {
    NEW_NEEDS_REVIEW("NEW — NEEDS REVIEW"),
    VERIFIED("VERIFIED"),
    NEEDS_REVIEW("NEEDS REVIEW"),
    HIGH_RISK("HIGH RISK"),
    SUSPICIOUS("SUSPICIOUS"),
    ARCHIVED("ARCHIVED");

    companion object {
        fun fromRaw(raw: String?): PlatformLifecycleStatus =
            entries.firstOrNull {
                it.name.equals(raw, ignoreCase = true) || it.label.equals(raw, ignoreCase = true)
            } ?: NEW_NEEDS_REVIEW
    }
}

enum class AutomationCapability(val label: String) {
    MANUAL_ONLY("Manual Only"),
    API_SUPPORTED("API Supported"),
    BROWSER_AUTOMATION_SUPPORTED("Browser Automation Supported"),
    APP_INTEGRATION_SUPPORTED("App Integration Supported"),
    UNSUPPORTED("Unsupported"),
    REQUIRES_HUMAN_APPROVAL("Requires Human Approval");

    companion object {
        fun fromRaw(raw: String?): AutomationCapability =
            entries.firstOrNull {
                it.name.equals(raw, ignoreCase = true) || it.label.equals(raw, ignoreCase = true)
            } ?: REQUIRES_HUMAN_APPROVAL
    }
}

enum class TelegramSourceType(val label: String) {
    PUBLIC("Public Channel"),
    BOT_ADMIN("Authorized Bot Channel"),
    PRIVATE("Private / Restricted Channel");

    companion object {
        fun fromRaw(raw: String?): TelegramSourceType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PUBLIC
    }
}

enum class TelegramConnectionState(val label: String) {
    CONNECTED_LIVE("Connected — Live updates working"),
    PUBLIC_PREVIEW("Public Preview — Reading accessible public posts"),
    WAITING_BOT_ADMIN("Waiting for Bot Admin Access"),
    PRIVATE_AUTH_REQUIRED("Private Channel — Authorization Required"),
    CONNECTION_FAILED("Connection Failed"),
    LAST_SYNC_FAILED("Last Sync Failed");

    companion object {
        fun fromRaw(raw: String?): TelegramConnectionState =
            entries.firstOrNull {
                it.name.equals(raw, ignoreCase = true) || it.label.equals(raw, ignoreCase = true)
            } ?: PUBLIC_PREVIEW
    }
}

enum class DiagnosticStatus(val label: String) {
    PASS("PASS"),
    FAIL("FAIL"),
    NOT_CONFIGURED("NOT CONFIGURED"),
    PERMISSION_REQUIRED("PERMISSION REQUIRED"),
}

enum class YouTubeVerificationStatus(val label: String) {
    UNVERIFIED_CLAIM("Claims Need Verification"),
    VERIFIED_FREE("Verified Free Terms"),
    FLAGGED_MISLEADING("Flagged Misleading");

    companion object {
        fun fromRaw(raw: String?): YouTubeVerificationStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: UNVERIFIED_CLAIM
    }
}

enum class TaskExecutionMode(val label: String) {
    AI_AUTOMATED_PREP("AI Permitted Prep"),
    USER_HUMAN_REQUIRED("Human Input / KYC Required");

    companion object {
        fun fromRaw(raw: String?): TaskExecutionMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: USER_HUMAN_REQUIRED
    }
}

enum class TaskPriority(val label: String) {
    HIGH("High"),
    MEDIUM("Medium"),
    LOW("Low");

    companion object {
        fun fromRaw(raw: String?): TaskPriority =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MEDIUM
    }
}

enum class WorkTaskStatus(val label: String) {
    DISCOVERED("Discovered"),
    ANALYZING("Analyzing"),
    READY("Ready"),
    RUNNING("Running"),
    WAITING_FOR_APPROVAL("Waiting for Approval"),
    COMPLETED("Completed"),
    FAILED("Failed"),
    SUSPENDED("Suspended");

    fun isAwaitingApproval(): Boolean = this == WAITING_FOR_APPROVAL

    companion object {
        fun fromRaw(raw: String?): WorkTaskStatus = when (raw?.uppercase()) {
            "QUEUED" -> READY
            "IN_PROGRESS" -> RUNNING
            "AWAITING_USER" -> WAITING_FOR_APPROVAL
            else -> entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: READY
        }
    }
}

@Keep
@IgnoreExtraProperties
data class UserResearchProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val targetRegion: String = "Pakistan",
    val autoScheduleEnabled: Boolean = true,
    val preferredPaymentMethods: String = "Payoneer, Wise, Direct Bank, Freelance Escrow",
    val customSearchFocus: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class EarningPlatform(
    @DocumentId val id: String = "",
    val userId: String = "",
    val platformName: String = "",
    val officialWebsite: String = "",
    val normalizedUrl: String = "",
    val description: String = "",
    val earningMethod: String = "",
    val requiredSkills: String = "",
    val registrationUrl: String = "",
    val fees: String = "",
    val apiAvailable: Boolean = false,
    val automatedWorkAllowed: Boolean = false,
    val automationCapability: String = AutomationCapability.REQUIRES_HUMAN_APPROVAL.name,
    val sourceType: String = "WEB_SEARCH",
    val sourceUrl: String = "",
    val discoveryDate: String = "",
    val verificationStatus: String = RiskClassification.NEEDS_REVIEW.name,
    val riskLevel: String = RiskClassification.NEEDS_REVIEW.name,
    val platformStatus: String = PlatformLifecycleStatus.NEW_NEEDS_REVIEW.label,
    val androidAppLink: String? = null,
    val category: String = PlatformCategory.MICROTASK.name,
    val countryAvailability: String = "",
    val availableInPakistan: Boolean = false,
    val registrationRequirements: String = "",
    val availableTasks: String = "",
    val freeStatus: String = FreeStatus.UNVERIFIED.name,
    val zeroJoiningFee: Boolean = false,
    val noDepositRequired: Boolean = false,
    val estimatedTaskTime: String = "",
    val advertisedReward: String = "",
    val actualPaymentEvidence: String = "",
    val minimumWithdrawal: String = "",
    val supportedPaymentMethods: String = "",
    val accountRestrictions: String = "",
    val automationPolicy: String = "",
    val riskScore: Long = 50L,
    val opportunityScore: Long = 0L,
    val approvalStatus: String = ApprovalStatus.PENDING_REVIEW.name,
    val rejectionReason: String? = null,
    val researchSourceLinks: String = "",
    val lastVerificationDate: String = "",
    val urduSummary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toCreateMap(uid: String): Map<String, Any> = buildMap<String, Any?> {
        put("userId", uid)
        put("platformName", platformName.take(140))
        put("officialWebsite", officialWebsite.take(500))
        put("androidAppLink", androidAppLink?.take(500))
        put("category", firestoreSafeCategory(category))
        put("countryAvailability", countryAvailability.take(300))
        put("availableInPakistan", availableInPakistan)
        put("registrationRequirements", registrationRequirements.take(1000))
        put("availableTasks", availableTasks.take(1000))
        put("freeStatus", FreeStatus.fromRaw(freeStatus).name)
        put("zeroJoiningFee", zeroJoiningFee)
        put("noDepositRequired", noDepositRequired)
        put("estimatedTaskTime", estimatedTaskTime.take(200))
        put("advertisedReward", advertisedReward.take(300))
        put("actualPaymentEvidence", actualPaymentEvidence.take(1000))
        put("minimumWithdrawal", minimumWithdrawal.take(200))
        put("supportedPaymentMethods", supportedPaymentMethods.take(400))
        put("accountRestrictions", accountRestrictions.take(500))
        put("automationPolicy", automationPolicy.take(500))
        put("riskScore", riskScore.coerceIn(0L, 100L))
        put("opportunityScore", opportunityScore.coerceIn(0L, 100L))
        put("approvalStatus", ApprovalStatus.fromRaw(approvalStatus).name)
        put("rejectionReason", rejectionReason?.take(600))
        put("researchSourceLinks", researchSourceLinks.take(1200))
        put("lastVerificationDate", lastVerificationDate.take(64))
        put("urduSummary", urduSummary.take(2000))
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }.filterValues { it != null }.mapValues { it.value!! }

    companion object {
        private val firestoreAllowedCategories = setOf(
            "AI_EVALUATION", "DATA_LABELING", "FREELANCE", "MICROTASK",
            "SURVEY", "TRANSCRIPTION", "TRANSLATION", "CONTENT_CREATION",
            "AFFILIATE", "COMPETITION", "REWARD",
        )

        fun firestoreSafeCategory(raw: String?): String {
            val cat = PlatformCategory.fromRaw(raw)
            if (cat.name in firestoreAllowedCategories) return cat.name
            return when (cat) {
                PlatformCategory.WRITING, PlatformCategory.DESIGN,
                PlatformCategory.VIDEO_EDITING, PlatformCategory.DEVELOPER_BOUNTY -> "FREELANCE"
                else -> "MICROTASK"
            }
        }
    }
}

@Keep
@IgnoreExtraProperties
data class YouTubeResearchItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val videoTitle: String = "",
    val channelName: String = "",
    val videoUrl: String = "",
    val publishDate: String = "",
    val descriptionLinks: String = "",
    val mentionedPlatforms: String = "",
    val platformName: String = "",
    val officialWebsite: String = "",
    val registrationRequirements: String = "",
    val tasksAndPaymentConditions: String = "",
    val claimsNeedingVerification: String = "",
    val urduExplanation: String = "",
    val verificationStatus: String = YouTubeVerificationStatus.UNVERIFIED_CLAIM.name,
    val transcriptAnalyzed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "videoTitle" to videoTitle.take(300),
        "channelName" to channelName.take(160),
        "videoUrl" to videoUrl.take(500),
        "platformName" to platformName.take(140),
        "officialWebsite" to officialWebsite.take(500),
        "registrationRequirements" to registrationRequirements.take(1000),
        "tasksAndPaymentConditions" to tasksAndPaymentConditions.take(1200),
        "claimsNeedingVerification" to claimsNeedingVerification.take(1200),
        "urduExplanation" to urduExplanation.take(2500),
        "verificationStatus" to YouTubeVerificationStatus.fromRaw(verificationStatus).name,
        "transcriptAnalyzed" to transcriptAnalyzed,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )
}

@Keep
@IgnoreExtraProperties
data class AutonomousTaskItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val platformId: String = "",
    val platformName: String = "",
    val taskTitle: String = "",
    val taskType: String = "TASK_QUEUE_PREP",
    val priority: String = TaskPriority.MEDIUM.name,
    val taskInstructions: String = "",
    val executionMode: String = TaskExecutionMode.USER_HUMAN_REQUIRED.name,
    val status: String = WorkTaskStatus.READY.name,
    val aiPrepOutput: String = "",
    val verifiedRewardUsd: Double = 0.0,
    val startTimeMs: Long = 0L,
    val completionTimeMs: Long = 0L,
    val retryCount: Long = 0L,
    val errorDetails: String? = null,
    val verificationResult: String? = null,
    val failureReason: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toCreateMap(uid: String): Map<String, Any> = buildMap<String, Any?> {
        put("userId", uid)
        put("platformId", platformId.take(128))
        put("platformName", platformName.take(140))
        put("taskTitle", taskTitle.take(300))
        put("taskType", taskType.take(80))
        put("priority", TaskPriority.fromRaw(priority).name)
        put("taskInstructions", taskInstructions.take(2000))
        put("executionMode", TaskExecutionMode.fromRaw(executionMode).name)
        put("status", WorkTaskStatus.fromRaw(status).name)
        put("aiPrepOutput", aiPrepOutput.take(4000))
        put("verifiedRewardUsd", verifiedRewardUsd.coerceIn(0.0, 100000.0))
        put("startTimeMs", startTimeMs.coerceAtLeast(0L))
        put("completionTimeMs", completionTimeMs.coerceAtLeast(0L))
        put("retryCount", retryCount.coerceIn(0L, 50L))
        put("errorDetails", errorDetails?.take(800))
        put("verificationResult", verificationResult?.take(800))
        put("failureReason", failureReason?.take(500))
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }.filterValues { it != null }.mapValues { it.value!! }
}

@Keep
@IgnoreExtraProperties
data class ResearchCycleLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val cyclePhase: String = "",
    val queriesUsed: String = "",
    val newPlatformsCount: Long = 0L,
    val freePlatformsCount: Long = 0L,
    val rejectedScamsCount: Long = 0L,
    val availableTasksCount: Long = 0L,
    val completedTasksCount: Long = 0L,
    val verifiedEarningsUsd: Double = 0.0,
    val pendingApprovalsCount: Long = 0L,
    val searchJobsCompleted: Long = 0L,
    val searchFailuresCount: Long = 0L,
    val telegramPostsProcessed: Long = 0L,
    val executedAtMs: Long = 0L,
    val errorNotes: String = "",
    val urduDailySummary: String = "",
    val selfImprovementNotes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "cyclePhase" to cyclePhase.take(80),
        "queriesUsed" to queriesUsed.take(1500),
        "newPlatformsCount" to newPlatformsCount.coerceIn(0L, 500L),
        "freePlatformsCount" to freePlatformsCount.coerceIn(0L, 500L),
        "rejectedScamsCount" to rejectedScamsCount.coerceIn(0L, 500L),
        "availableTasksCount" to availableTasksCount.coerceAtLeast(0L),
        "completedTasksCount" to completedTasksCount.coerceAtLeast(0L),
        "verifiedEarningsUsd" to verifiedEarningsUsd.coerceAtLeast(0.0),
        "pendingApprovalsCount" to pendingApprovalsCount.coerceAtLeast(0L),
        "errorNotes" to errorNotes.take(1500),
        "urduDailySummary" to urduDailySummary.take(3000),
        "selfImprovementNotes" to selfImprovementNotes.take(3000),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )
}

data class SearchHistoryRecord(
    val id: Long = 0L,
    val cycleId: String = "",
    val query: String = "",
    val source: String = "",
    val searchDateMs: Long = 0L,
    val resultUrl: String = "",
    val extractedInfo: String = "",
    val verificationStatus: String = RiskClassification.NEEDS_REVIEW.label,
    val error: String = "",
)

data class TelegramSourceRecord(
    val sourceId: String = "",
    val channelHandleOrId: String = "",
    val displayName: String = "",
    val sourceType: String = TelegramSourceType.PUBLIC.name,
    val connectionState: String = TelegramConnectionState.PUBLIC_PREVIEW.label,
    val lastSyncMs: Long = 0L,
    val lastMessageDate: String = "",
    val lastMessageExcerpt: String = "",
    val lastError: String = "",
    val postsFetchedCount: Int = 0,
)

data class TelegramPostRecord(
    val postId: String = "",
    val sourceHandle: String = "",
    val originalPostUrl: String = "",
    val messageDate: String = "",
    val textContent: String = "",
    val extractedLinks: String = "",
    val mediaInfo: String = "",
    val documentInfo: String = "",
    val extractedPlatformName: String = "",
    val processed: Boolean = false,
    val fetchedAtMs: Long = 0L,
)

data class DiagnosticCheckResult(
    val id: String,
    val componentName: String,
    val status: DiagnosticStatus,
    val details: String,
    val errorMessage: String? = null,
    val repairInstruction: String = "",
    val checkedAtMs: Long = System.currentTimeMillis(),
)

data class DashboardDatabaseMetrics(
    val platformsDiscovered: Int = 0,
    val platformsSaved: Int = 0,
    val verifiedPlatforms: Int = 0,
    val needsReviewPlatforms: Int = 0,
    val highRiskPlatforms: Int = 0,
    val telegramPostsProcessed: Int = 0,
    val searchJobsCompleted: Int = 0,
    val searchFailures: Int = 0,
    val lastSuccessfulSyncMs: Long = 0L,
    val nextScheduledSyncMs: Long = 0L,
)

data class ScheduleSlot(
    val hour24: Int,
    val timeLabel: String,
    val phaseId: String,
    val title: String,
    val description: String,
)

val DefaultDailySchedule: List<ScheduleSlot> = listOf(
    ScheduleSlot(6, "06:00", "06:00_INTERNET_SEARCH", "Internet Search", "RemoteOK, Remotive, Arbeitnow, Jobicy, HN, GitHub, Reddit & Web"),
    ScheduleSlot(7, "07:00", "07:00_YOUTUBE_RESEARCH", "YouTube Research", "Extract tutorials, official links, transcripts & Urdu summary"),
    ScheduleSlot(8, "08:00", "08:00_PLATFORM_ANALYSIS", "Telegram & Platform Verification", "Ingest Telegram channels, score legitimacy & filter scams"),
    ScheduleSlot(9, "09:00", "09:00_TASK_CHECK", "Task Queue Scan", "Prepare eligible work & isolate human-only approvals"),
    ScheduleSlot(14, "Active Hours", "ACTIVE_TASK_QUEUE", "Task Execution Queue", "Process AI-permitted prep tasks & track verified rewards"),
    ScheduleSlot(21, "21:00", "21:00_DAILY_REPORT", "Daily Report & Self-Improve", "Generate Urdu daily summary, notifications & query tuning"),
)

sealed interface StreamState<out T> {
    data object Loading : StreamState<Nothing>
    data class Success<T>(val data: T) : StreamState<T>
    data class Error(val message: String) : StreamState<Nothing>
}

data class DiscoveryUiState(
    val profile: UserResearchProfile = UserResearchProfile(),
    val platformsState: StreamState<List<EarningPlatform>> = StreamState.Loading,
    val youtubeState: StreamState<List<YouTubeResearchItem>> = StreamState.Loading,
    val tasksState: StreamState<List<AutonomousTaskItem>> = StreamState.Loading,
    val runsState: StreamState<List<ResearchCycleLog>> = StreamState.Loading,
    val searchHistory: List<SearchHistoryRecord> = emptyList(),
    val telegramSources: List<TelegramSourceRecord> = emptyList(),
    val telegramPosts: List<TelegramPostRecord> = emptyList(),
    val dashboardMetrics: DashboardDatabaseMetrics = DashboardDatabaseMetrics(),
    val diagnostics: List<DiagnosticCheckResult> = emptyList(),
    val isRunningDiagnostics: Boolean = false,
    val isTestingTelegram: Boolean = false,
    val telegramTestResultMessage: String? = null,
    val isRunningCycle: Boolean = false,
    val activePhaseLabel: String = "",
    val runningTaskId: String? = null,
    val featureAuditSummary: com.example.background.SystemFeatureAuditSummary = com.example.background.SystemFeatureAuditSummary(),
    val statusMessage: String? = null,
    val errorMessage: String? = null,
)
