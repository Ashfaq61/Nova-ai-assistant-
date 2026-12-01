package com.example.data.local.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.model.AutonomousTaskItem
import com.example.data.model.EarningPlatform
import com.example.data.model.ResearchCycleLog
import com.example.data.model.SearchHistoryRecord
import com.example.data.model.TelegramPostRecord
import com.example.data.model.TelegramSourceRecord
import com.example.data.model.YouTubeResearchItem
import com.example.domain.UrlNormalizer

@Entity(
    tableName = "platform_registry",
    indices = [
        Index(value = ["normalizedUrl"]),
        Index(value = ["normalizedName"]),
        Index(value = ["platformStatus"]),
    ],
)
data class PlatformRegistryEntity(
    @PrimaryKey val platformId: String,
    val userId: String,
    val platformName: String,
    val normalizedName: String,
    val officialUrl: String,
    val normalizedUrl: String,
    val category: String,
    val description: String,
    val earningMethod: String,
    val supportedCountries: String,
    val pakistanAvailable: Boolean,
    val registrationUrl: String,
    val paymentMethods: String,
    val minimumWithdrawal: String,
    val requiredSkills: String,
    val registrationRequirements: String,
    val fees: String,
    val automationPolicy: String,
    val automationCapability: String,
    val apiAvailable: Boolean,
    val automatedWorkAllowed: Boolean,
    val sourceType: String,
    val sourceUrl: String,
    val discoveryDate: String,
    val lastVerified: String,
    val verificationStatus: String,
    val riskLevel: String,
    val platformStatus: String,
    val androidAppLink: String?,
    val availableTasks: String,
    val freeStatus: String,
    val zeroJoiningFee: Boolean,
    val noDepositRequired: Boolean,
    val estimatedTaskTime: String,
    val advertisedReward: String,
    val actualPaymentEvidence: String,
    val accountRestrictions: String,
    val riskScore: Long,
    val opportunityScore: Long,
    val approvalStatus: String,
    val rejectionReason: String?,
    val researchSourceLinks: String,
    val urduSummary: String,
    val updatedAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val cycleId: String,
    val query: String,
    val source: String,
    val searchDateMs: Long,
    val resultUrl: String,
    val extractedInfo: String,
    val verificationStatus: String,
    val error: String,
)

@Entity(tableName = "telegram_sources")
data class TelegramSourceEntity(
    @PrimaryKey val sourceId: String,
    val channelHandleOrId: String,
    val displayName: String,
    val sourceType: String,
    val connectionState: String,
    val lastSyncMs: Long,
    val lastMessageDate: String,
    val lastMessageExcerpt: String,
    val lastError: String,
    val postsFetchedCount: Int,
)

@Entity(
    tableName = "telegram_posts",
    indices = [Index(value = ["sourceHandle"]), Index(value = ["fetchedAtMs"])],
)
data class TelegramPostEntity(
    @PrimaryKey val postId: String,
    val sourceHandle: String,
    val originalPostUrl: String,
    val messageDate: String,
    val textContent: String,
    val extractedLinks: String,
    val mediaInfo: String,
    val documentInfo: String,
    val extractedPlatformName: String,
    val processed: Boolean,
    val fetchedAtMs: Long,
)

@Entity(tableName = "youtube_findings")
data class YouTubeFindingEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val videoTitle: String,
    val channelName: String,
    val videoUrl: String,
    val publishDate: String,
    val descriptionLinks: String,
    val mentionedPlatforms: String,
    val platformName: String,
    val officialWebsite: String,
    val registrationRequirements: String,
    val tasksAndPaymentConditions: String,
    val claimsNeedingVerification: String,
    val urduExplanation: String,
    val verificationStatus: String,
    val transcriptAnalyzed: Boolean,
    val createdAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "work_tasks")
data class WorkTaskEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val platformId: String,
    val platformName: String,
    val taskTitle: String,
    val taskType: String,
    val priority: String,
    val taskInstructions: String,
    val executionMode: String,
    val status: String,
    val aiPrepOutput: String,
    val verifiedRewardUsd: Double,
    val startTimeMs: Long,
    val completionTimeMs: Long,
    val retryCount: Long,
    val errorDetails: String?,
    val verificationResult: String?,
    val failureReason: String?,
    val updatedAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "research_logs")
data class ResearchLogEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val cyclePhase: String,
    val queriesUsed: String,
    val newPlatformsCount: Long,
    val freePlatformsCount: Long,
    val rejectedScamsCount: Long,
    val availableTasksCount: Long,
    val completedTasksCount: Long,
    val verifiedEarningsUsd: Double,
    val pendingApprovalsCount: Long,
    val searchJobsCompleted: Long,
    val searchFailuresCount: Long,
    val telegramPostsProcessed: Long,
    val executedAtMs: Long,
    val errorNotes: String,
    val urduDailySummary: String,
    val selfImprovementNotes: String,
)

@Entity(
    tableName = "chat_messages",
    indices = [Index(value = ["threadId"]), Index(value = ["createdAtMs"])],
)
data class ChatMessageEntity(
    @PrimaryKey val id: String,
    val threadId: String,
    val role: String,
    val content: String,
    val language: String,
    val toolUsed: String,
    val requiresApproval: Boolean,
    val approvalStatus: String,
    val proposedActionJson: String,
    val createdAtMs: Long,
)

@Entity(
    tableName = "ai_memories",
    indices = [Index(value = ["memoryKey"])],
)
data class AiMemoryEntity(
    @PrimaryKey val id: String,
    val category: String,
    val memoryKey: String,
    val memoryValue: String,
    val isPinned: Boolean,
    val isActive: Boolean,
    val source: String,
    val updatedAtMs: Long,
)

@Entity(
    tableName = "agent_tasks",
    indices = [Index(value = ["goalId"]), Index(value = ["status"])],
)
data class AgentTaskEntity(
    @PrimaryKey val taskId: String,
    val goalId: String,
    val assignedAgent: String,
    val delegatedBy: String,
    val title: String,
    val inputPayload: String,
    val status: String,
    val retryCount: Int,
    val resultSummary: String,
    val verificationPassed: Boolean,
    val verificationNotes: String,
    val requiresApproval: Boolean,
    val approvedByUser: Boolean,
    val errorDetails: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

@Entity(
    tableName = "agent_handoff_logs",
    indices = [Index(value = ["goalId"])],
)
data class AgentHandoffLogEntity(
    @PrimaryKey val id: String,
    val goalId: String,
    val fromAgent: String,
    val toAgent: String,
    val message: String,
    val status: String,
    val createdAtMs: Long,
)

@Entity(tableName = "installed_tools")
data class InstalledToolEntity(
    @PrimaryKey val toolId: String,
    val displayName: String,
    val category: String,
    val installed: Boolean,
    val installedVersion: String,
    val lastCheckStatus: String,
    val lastCheckDetails: String,
    val updatedAtMs: Long,
)

fun PlatformRegistryEntity.toModel(): EarningPlatform = EarningPlatform(
    id = platformId,
    userId = userId,
    platformName = platformName,
    officialWebsite = officialUrl,
    normalizedUrl = normalizedUrl,
    description = description,
    earningMethod = earningMethod,
    requiredSkills = requiredSkills,
    registrationUrl = registrationUrl,
    fees = fees,
    apiAvailable = apiAvailable,
    automatedWorkAllowed = automatedWorkAllowed,
    automationCapability = automationCapability,
    sourceType = sourceType,
    sourceUrl = sourceUrl,
    discoveryDate = discoveryDate,
    verificationStatus = verificationStatus,
    riskLevel = riskLevel,
    platformStatus = platformStatus,
    androidAppLink = androidAppLink,
    category = category,
    countryAvailability = supportedCountries,
    availableInPakistan = pakistanAvailable,
    registrationRequirements = registrationRequirements,
    availableTasks = availableTasks,
    freeStatus = freeStatus,
    zeroJoiningFee = zeroJoiningFee,
    noDepositRequired = noDepositRequired,
    estimatedTaskTime = estimatedTaskTime,
    advertisedReward = advertisedReward,
    actualPaymentEvidence = actualPaymentEvidence,
    minimumWithdrawal = minimumWithdrawal,
    supportedPaymentMethods = paymentMethods,
    accountRestrictions = accountRestrictions,
    automationPolicy = automationPolicy,
    riskScore = riskScore,
    opportunityScore = opportunityScore,
    approvalStatus = approvalStatus,
    rejectionReason = rejectionReason,
    researchSourceLinks = researchSourceLinks,
    lastVerificationDate = lastVerified,
    urduSummary = urduSummary,
)

fun EarningPlatform.toEntity(docId: String, uid: String): PlatformRegistryEntity {
    val normUrl = normalizedUrl.ifBlank { UrlNormalizer.normalizeUrl(officialWebsite) }
    val normName = UrlNormalizer.normalizePlatformName(platformName)
    return PlatformRegistryEntity(
        platformId = docId,
        userId = uid,
        platformName = platformName,
        normalizedName = normName,
        officialUrl = officialWebsite,
        normalizedUrl = normUrl,
        category = category,
        description = description.ifBlank { availableTasks },
        earningMethod = earningMethod.ifBlank { availableTasks },
        supportedCountries = countryAvailability,
        pakistanAvailable = availableInPakistan,
        registrationUrl = registrationUrl.ifBlank { officialWebsite },
        paymentMethods = supportedPaymentMethods,
        minimumWithdrawal = minimumWithdrawal,
        requiredSkills = requiredSkills.ifBlank { registrationRequirements },
        registrationRequirements = registrationRequirements,
        fees = fees.ifBlank { if (zeroJoiningFee && noDepositRequired) "Zero joining fee / No deposit" else freeStatus },
        automationPolicy = automationPolicy,
        automationCapability = automationCapability,
        apiAvailable = apiAvailable,
        automatedWorkAllowed = automatedWorkAllowed,
        sourceType = sourceType,
        sourceUrl = sourceUrl.ifBlank { researchSourceLinks },
        discoveryDate = discoveryDate.ifBlank { lastVerificationDate },
        lastVerified = lastVerificationDate,
        verificationStatus = verificationStatus,
        riskLevel = riskLevel,
        platformStatus = platformStatus,
        androidAppLink = androidAppLink,
        availableTasks = availableTasks,
        freeStatus = freeStatus,
        zeroJoiningFee = zeroJoiningFee,
        noDepositRequired = noDepositRequired,
        estimatedTaskTime = estimatedTaskTime,
        advertisedReward = advertisedReward,
        actualPaymentEvidence = actualPaymentEvidence,
        accountRestrictions = accountRestrictions,
        riskScore = riskScore.coerceIn(0L, 100L),
        opportunityScore = opportunityScore.coerceIn(0L, 100L),
        approvalStatus = approvalStatus,
        rejectionReason = rejectionReason,
        researchSourceLinks = researchSourceLinks,
        urduSummary = urduSummary,
    )
}

fun SearchHistoryEntity.toModel(): SearchHistoryRecord = SearchHistoryRecord(
    id = id,
    cycleId = cycleId,
    query = query,
    source = source,
    searchDateMs = searchDateMs,
    resultUrl = resultUrl,
    extractedInfo = extractedInfo,
    verificationStatus = verificationStatus,
    error = error,
)

fun SearchHistoryRecord.toEntity(): SearchHistoryEntity = SearchHistoryEntity(
    id = id,
    cycleId = cycleId,
    query = query,
    source = source,
    searchDateMs = searchDateMs,
    resultUrl = resultUrl,
    extractedInfo = extractedInfo,
    verificationStatus = verificationStatus,
    error = error,
)

fun TelegramSourceEntity.toModel(): TelegramSourceRecord = TelegramSourceRecord(
    sourceId = sourceId,
    channelHandleOrId = channelHandleOrId,
    displayName = displayName,
    sourceType = sourceType,
    connectionState = connectionState,
    lastSyncMs = lastSyncMs,
    lastMessageDate = lastMessageDate,
    lastMessageExcerpt = lastMessageExcerpt,
    lastError = lastError,
    postsFetchedCount = postsFetchedCount,
)

fun TelegramSourceRecord.toEntity(): TelegramSourceEntity = TelegramSourceEntity(
    sourceId = sourceId,
    channelHandleOrId = channelHandleOrId,
    displayName = displayName,
    sourceType = sourceType,
    connectionState = connectionState,
    lastSyncMs = lastSyncMs,
    lastMessageDate = lastMessageDate,
    lastMessageExcerpt = lastMessageExcerpt,
    lastError = lastError,
    postsFetchedCount = postsFetchedCount,
)

fun TelegramPostEntity.toModel(): TelegramPostRecord = TelegramPostRecord(
    postId = postId,
    sourceHandle = sourceHandle,
    originalPostUrl = originalPostUrl,
    messageDate = messageDate,
    textContent = textContent,
    extractedLinks = extractedLinks,
    mediaInfo = mediaInfo,
    documentInfo = documentInfo,
    extractedPlatformName = extractedPlatformName,
    processed = processed,
    fetchedAtMs = fetchedAtMs,
)

fun TelegramPostRecord.toEntity(): TelegramPostEntity = TelegramPostEntity(
    postId = postId,
    sourceHandle = sourceHandle,
    originalPostUrl = originalPostUrl,
    messageDate = messageDate,
    textContent = textContent,
    extractedLinks = extractedLinks,
    mediaInfo = mediaInfo,
    documentInfo = documentInfo,
    extractedPlatformName = extractedPlatformName,
    processed = processed,
    fetchedAtMs = fetchedAtMs,
)

fun YouTubeFindingEntity.toModel(): YouTubeResearchItem = YouTubeResearchItem(
    id = id,
    userId = userId,
    videoTitle = videoTitle,
    channelName = channelName,
    videoUrl = videoUrl,
    publishDate = publishDate,
    descriptionLinks = descriptionLinks,
    mentionedPlatforms = mentionedPlatforms,
    platformName = platformName,
    officialWebsite = officialWebsite,
    registrationRequirements = registrationRequirements,
    tasksAndPaymentConditions = tasksAndPaymentConditions,
    claimsNeedingVerification = claimsNeedingVerification,
    urduExplanation = urduExplanation,
    verificationStatus = verificationStatus,
    transcriptAnalyzed = transcriptAnalyzed,
)

fun YouTubeResearchItem.toEntity(docId: String, uid: String): YouTubeFindingEntity = YouTubeFindingEntity(
    id = docId,
    userId = uid,
    videoTitle = videoTitle,
    channelName = channelName,
    videoUrl = videoUrl,
    publishDate = publishDate,
    descriptionLinks = descriptionLinks,
    mentionedPlatforms = mentionedPlatforms,
    platformName = platformName,
    officialWebsite = officialWebsite,
    registrationRequirements = registrationRequirements,
    tasksAndPaymentConditions = tasksAndPaymentConditions,
    claimsNeedingVerification = claimsNeedingVerification,
    urduExplanation = urduExplanation,
    verificationStatus = verificationStatus,
    transcriptAnalyzed = transcriptAnalyzed,
)

fun WorkTaskEntity.toModel(): AutonomousTaskItem = AutonomousTaskItem(
    id = id,
    userId = userId,
    platformId = platformId,
    platformName = platformName,
    taskTitle = taskTitle,
    taskType = taskType,
    priority = priority,
    taskInstructions = taskInstructions,
    executionMode = executionMode,
    status = status,
    aiPrepOutput = aiPrepOutput,
    verifiedRewardUsd = verifiedRewardUsd,
    startTimeMs = startTimeMs,
    completionTimeMs = completionTimeMs,
    retryCount = retryCount,
    errorDetails = errorDetails,
    verificationResult = verificationResult,
    failureReason = failureReason,
)

fun AutonomousTaskItem.toEntity(docId: String, uid: String): WorkTaskEntity = WorkTaskEntity(
    id = docId,
    userId = uid,
    platformId = platformId,
    platformName = platformName,
    taskTitle = taskTitle,
    taskType = taskType,
    priority = priority,
    taskInstructions = taskInstructions,
    executionMode = executionMode,
    status = status,
    aiPrepOutput = aiPrepOutput,
    verifiedRewardUsd = verifiedRewardUsd,
    startTimeMs = startTimeMs,
    completionTimeMs = completionTimeMs,
    retryCount = retryCount,
    errorDetails = errorDetails,
    verificationResult = verificationResult,
    failureReason = failureReason,
)

fun ResearchLogEntity.toModel(): ResearchCycleLog = ResearchCycleLog(
    id = id,
    userId = userId,
    cyclePhase = cyclePhase,
    queriesUsed = queriesUsed,
    newPlatformsCount = newPlatformsCount,
    freePlatformsCount = freePlatformsCount,
    rejectedScamsCount = rejectedScamsCount,
    availableTasksCount = availableTasksCount,
    completedTasksCount = completedTasksCount,
    verifiedEarningsUsd = verifiedEarningsUsd,
    pendingApprovalsCount = pendingApprovalsCount,
    searchJobsCompleted = searchJobsCompleted,
    searchFailuresCount = searchFailuresCount,
    telegramPostsProcessed = telegramPostsProcessed,
    executedAtMs = executedAtMs,
    errorNotes = errorNotes,
    urduDailySummary = urduDailySummary,
    selfImprovementNotes = selfImprovementNotes,
)

fun ResearchCycleLog.toEntity(docId: String, uid: String): ResearchLogEntity = ResearchLogEntity(
    id = docId,
    userId = uid,
    cyclePhase = cyclePhase,
    queriesUsed = queriesUsed,
    newPlatformsCount = newPlatformsCount,
    freePlatformsCount = freePlatformsCount,
    rejectedScamsCount = rejectedScamsCount,
    availableTasksCount = availableTasksCount,
    completedTasksCount = completedTasksCount,
    verifiedEarningsUsd = verifiedEarningsUsd,
    pendingApprovalsCount = pendingApprovalsCount,
    searchJobsCompleted = searchJobsCompleted,
    searchFailuresCount = searchFailuresCount,
    telegramPostsProcessed = telegramPostsProcessed,
    executedAtMs = if (executedAtMs > 0L) executedAtMs else System.currentTimeMillis(),
    errorNotes = errorNotes,
    urduDailySummary = urduDailySummary,
    selfImprovementNotes = selfImprovementNotes,
)
