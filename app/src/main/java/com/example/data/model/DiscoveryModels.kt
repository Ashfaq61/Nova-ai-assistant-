package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class PlatformCategory(val label: String) {
    AI_EVALUATION("AI Evaluation"),
    DATA_LABELING("Data Labeling"),
    FREELANCE("Freelancing"),
    MICROTASK("Microtasks"),
    SURVEY("Legitimate Surveys"),
    TRANSCRIPTION("Transcription"),
    TRANSLATION("Translation"),
    CONTENT_CREATION("Content Creation"),
    AFFILIATE("Zero-Fee Affiliate"),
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
        put("category", PlatformCategory.fromRaw(category).name)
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
}

@Keep
@IgnoreExtraProperties
data class YouTubeResearchItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val videoTitle: String = "",
    val channelName: String = "",
    val videoUrl: String = "",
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

data class ScheduleSlot(
    val hour24: Int,
    val timeLabel: String,
    val phaseId: String,
    val title: String,
    val description: String,
)

val DefaultDailySchedule: List<ScheduleSlot> = listOf(
    ScheduleSlot(6, "06:00", "06:00_INTERNET_SEARCH", "Internet Search", "Google, Bing, Reddit, GitHub, Hugging Face & Remotive discovery"),
    ScheduleSlot(7, "07:00", "07:00_YOUTUBE_RESEARCH", "YouTube Research", "Extract tutorials, official links, transcripts & Urdu summary"),
    ScheduleSlot(8, "08:00", "08:00_PLATFORM_ANALYSIS", "Platform Filter & Scoring", "Check free terms, Pakistan support & reject scam schemes"),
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
    val isRunningCycle: Boolean = false,
    val activePhaseLabel: String = "",
    val runningTaskId: String? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
)
