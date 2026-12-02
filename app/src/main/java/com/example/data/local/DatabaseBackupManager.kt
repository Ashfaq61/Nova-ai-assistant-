package com.example.data.local

import android.content.Context
import android.net.Uri
import com.example.data.local.db.AgentHandoffLogEntity
import com.example.data.local.db.AgentTaskEntity
import com.example.data.local.db.AiMemoryEntity
import com.example.data.local.db.ChatMessageEntity
import com.example.data.local.db.InstalledToolEntity
import com.example.data.local.db.NovaDatabase
import com.example.data.local.db.PlatformRegistryEntity
import com.example.data.local.db.ResearchLogEntity
import com.example.data.local.db.SearchHistoryEntity
import com.example.data.local.db.TelegramPostEntity
import com.example.data.local.db.TelegramSourceEntity
import com.example.data.local.db.WorkTaskEntity
import com.example.data.local.db.YouTubeFindingEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class BackupExportStats(
    val schemaVersion: Int,
    val exportedAtMs: Long,
    val totalRecords: Int,
    val breakdown: String,
)

data class BackupRestoreResult(
    val restoredTables: Int,
    val restoredRecords: Int,
    val summary: String,
)

class DatabaseBackupManager(
    private val context: Context,
    private val database: NovaDatabase = NovaDatabase.getInstance(context),
    private val preferencesStore: AppPreferencesStore = AppPreferencesStore(context),
) {
    private val appContext = context.applicationContext

    suspend fun exportToJson(): Result<Pair<String, BackupExportStats>> = withContext(Dispatchers.IO) {
        runCatching {
            val now = System.currentTimeMillis()
            val prefs = preferencesStore.getPreferences()
            val platforms = database.platformDao().getAllPlatformsOnce()
            val searchHistory = database.searchHistoryDao().getSearchHistoryOnce()
            val tgSources = database.telegramDao().getSourcesOnce()
            val tgPosts = database.telegramDao().getPostsOnce()
            val ytFindings = database.youTubeDao().getFindingsOnce()
            val workTasks = database.workTaskDao().getTasksOnce()
            val logs = database.researchLogDao().getLogsOnce()
            val chatMessages = database.chatMessageDao().getAllMessagesOnce()
            val memories = database.aiMemoryDao().getMemoriesOnce()
            val agentTasks = database.agentOrchestrationDao().getAgentTasksOnce()
            val handoffs = database.agentOrchestrationDao().getHandoffLogsOnce()
            val tools = database.installedToolDao().getInstalledToolsOnce()

            val root = JSONObject().apply {
                put("app", "NOVA EARNING AI")
                put("schemaVersion", 3)
                put("exportedAtMs", now)
                put(
                    "preferences",
                    JSONObject().apply {
                        put("themeMode", prefs.themeMode.name)
                        put("aiLanguage", prefs.aiLanguage.name)
                        put("autoSaveMemories", prefs.autoSaveMemories)
                        put("ttsAutoSpeakReplies", prefs.ttsAutoSpeakReplies)
                        put("updateRepoSlug", prefs.updateRepoSlug)
                        put("autonomyLevel", prefs.autonomyLevel.name)
                        put("selectedAiProviderId", prefs.selectedAiProviderId)
                        put("fallbackProvidersEnabled", prefs.fallbackProvidersEnabled)
                        put("monthlyAiSpendLimitUsd", prefs.monthlyAiSpendLimitUsd)
                    },
                )
                put("platforms", JSONArray().apply { platforms.forEach { put(it.toJson()) } })
                put("searchHistory", JSONArray().apply { searchHistory.forEach { put(it.toJson()) } })
                put("telegramSources", JSONArray().apply { tgSources.forEach { put(it.toJson()) } })
                put("telegramPosts", JSONArray().apply { tgPosts.forEach { put(it.toJson()) } })
                put("youtubeFindings", JSONArray().apply { ytFindings.forEach { put(it.toJson()) } })
                put("workTasks", JSONArray().apply { workTasks.forEach { put(it.toJson()) } })
                put("researchLogs", JSONArray().apply { logs.forEach { put(it.toJson()) } })
                put("chatMessages", JSONArray().apply { chatMessages.forEach { put(it.toJson()) } })
                put("aiMemories", JSONArray().apply { memories.forEach { put(it.toJson()) } })
                put("agentTasks", JSONArray().apply { agentTasks.forEach { put(it.toJson()) } })
                put("agentHandoffs", JSONArray().apply { handoffs.forEach { put(it.toJson()) } })
                put("installedTools", JSONArray().apply { tools.forEach { put(it.toJson()) } })
            }
            val v3Count = BusinessV3BackupCodec.appendV3ToRoot(root, database.businessV3Dao())

            val total = platforms.size + searchHistory.size + tgSources.size + tgPosts.size +
                ytFindings.size + workTasks.size + logs.size + chatMessages.size +
                memories.size + agentTasks.size + handoffs.size + tools.size + v3Count

            val breakdown = "Platforms=${platforms.size}, Memories=${memories.size}, Chats=${chatMessages.size}, Agents=${agentTasks.size}, Tools=${tools.size}, V3=$v3Count"
            val json = root.toString(2)
            saveInternalSnapshot(json)
            json to BackupExportStats(
                schemaVersion = 3,
                exportedAtMs = now,
                totalRecords = total,
                breakdown = breakdown,
            )
        }
    }

    suspend fun exportToUri(uri: Uri): Result<BackupExportStats> = withContext(Dispatchers.IO) {
        exportToJson().mapCatching { (json, stats) ->
            appContext.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(json.toByteArray(Charsets.UTF_8))
                stream.flush()
            } ?: error("Unable to open destination file for backup.")
            stats
        }
    }

    suspend fun importFromUri(uri: Uri): Result<BackupRestoreResult> = withContext(Dispatchers.IO) {
        runCatching {
            val json = appContext.contentResolver.openInputStream(uri)?.use { stream ->
                stream.readBytes().toString(Charsets.UTF_8)
            } ?: error("Unable to read selected backup file.")
            importFromJson(json).getOrThrow()
        }
    }

    suspend fun restoreLatestInternalSnapshot(): Result<BackupRestoreResult> = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(appContext.filesDir, INTERNAL_SNAPSHOT_NAME)
            if (!file.exists()) error("No internal backup snapshot found yet.")
            importFromJson(file.readText(Charsets.UTF_8)).getOrThrow()
        }
    }

    suspend fun importFromJson(jsonString: String): Result<BackupRestoreResult> = withContext(Dispatchers.IO) {
        runCatching {
            val root = JSONObject(jsonString)
            val version = root.optInt("schemaVersion", 0)
            require(version in 1..3) { "Unsupported backup schemaVersion=$version." }

            root.optJSONObject("preferences")?.let { p ->
                preferencesStore.setThemeMode(AppThemeMode.fromRaw(p.optString("themeMode")))
                preferencesStore.setAiLanguage(PreferredAiLanguage.fromRaw(p.optString("aiLanguage")))
                preferencesStore.setAutoSaveMemories(p.optBoolean("autoSaveMemories", true))
                preferencesStore.setTtsAutoSpeakReplies(p.optBoolean("ttsAutoSpeakReplies", false))
                val slug = p.optString("updateRepoSlug")
                if (slug.isNotBlank()) preferencesStore.setUpdateRepoSlug(slug)
                if (p.has("autonomyLevel")) {
                    preferencesStore.setAutonomyLevel(AutonomyLevel.fromRaw(p.optString("autonomyLevel")))
                }
                if (p.has("selectedAiProviderId")) {
                    preferencesStore.setSelectedAiProviderId(p.optString("selectedAiProviderId"))
                }
                if (p.has("fallbackProvidersEnabled")) {
                    preferencesStore.setFallbackProvidersEnabled(p.optBoolean("fallbackProvidersEnabled", true))
                }
                if (p.has("monthlyAiSpendLimitUsd")) {
                    preferencesStore.setMonthlyAiSpendLimitUsd(p.optDouble("monthlyAiSpendLimitUsd", 25.0))
                }
            }

            var count = 0
            var tables = 0

            root.optJSONArray("platforms")?.let { arr ->
                tables++
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.toPlatformEntity()?.let {
                        database.platformDao().upsertPlatform(it)
                        count++
                    }
                }
            }
            root.optJSONArray("searchHistory")?.let { arr ->
                tables++
                val list = buildList {
                    for (i in 0 until arr.length()) {
                        arr.optJSONObject(i)?.toSearchHistoryEntity()?.let { add(it) }
                    }
                }
                if (list.isNotEmpty()) database.searchHistoryDao().insertAll(list)
                count += list.size
            }
            root.optJSONArray("telegramSources")?.let { arr ->
                tables++
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.toTelegramSourceEntity()?.let {
                        database.telegramDao().upsertSource(it)
                        count++
                    }
                }
            }
            root.optJSONArray("telegramPosts")?.let { arr ->
                tables++
                val list = buildList {
                    for (i in 0 until arr.length()) {
                        arr.optJSONObject(i)?.toTelegramPostEntity()?.let { add(it) }
                    }
                }
                if (list.isNotEmpty()) database.telegramDao().upsertPosts(list)
                count += list.size
            }
            root.optJSONArray("youtubeFindings")?.let { arr ->
                tables++
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.toYouTubeEntity()?.let {
                        database.youTubeDao().upsertFinding(it)
                        count++
                    }
                }
            }
            root.optJSONArray("workTasks")?.let { arr ->
                tables++
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.toWorkTaskEntity()?.let {
                        database.workTaskDao().upsertTask(it)
                        count++
                    }
                }
            }
            root.optJSONArray("researchLogs")?.let { arr ->
                tables++
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.toResearchLogEntity()?.let {
                        database.researchLogDao().insertLog(it)
                        count++
                    }
                }
            }
            root.optJSONArray("chatMessages")?.let { arr ->
                tables++
                val list = buildList {
                    for (i in 0 until arr.length()) {
                        arr.optJSONObject(i)?.toChatMessageEntity()?.let { add(it) }
                    }
                }
                if (list.isNotEmpty()) database.chatMessageDao().upsertAll(list)
                count += list.size
            }
            root.optJSONArray("aiMemories")?.let { arr ->
                tables++
                val list = buildList {
                    for (i in 0 until arr.length()) {
                        arr.optJSONObject(i)?.toAiMemoryEntity()?.let { add(it) }
                    }
                }
                if (list.isNotEmpty()) database.aiMemoryDao().upsertAll(list)
                count += list.size
            }
            root.optJSONArray("agentTasks")?.let { arr ->
                tables++
                val list = buildList {
                    for (i in 0 until arr.length()) {
                        arr.optJSONObject(i)?.toAgentTaskEntity()?.let { add(it) }
                    }
                }
                if (list.isNotEmpty()) database.agentOrchestrationDao().upsertTasks(list)
                count += list.size
            }
            root.optJSONArray("agentHandoffs")?.let { arr ->
                tables++
                val list = buildList {
                    for (i in 0 until arr.length()) {
                        arr.optJSONObject(i)?.toAgentHandoffEntity()?.let { add(it) }
                    }
                }
                if (list.isNotEmpty()) database.agentOrchestrationDao().insertHandoffs(list)
                count += list.size
            }
            root.optJSONArray("installedTools")?.let { arr ->
                tables++
                val list = buildList {
                    for (i in 0 until arr.length()) {
                        arr.optJSONObject(i)?.toInstalledToolEntity()?.let { add(it) }
                    }
                }
                if (list.isNotEmpty()) database.installedToolDao().upsertAll(list)
                count += list.size
            }
            val (v3Tables, v3Records) = BusinessV3BackupCodec.restoreV3FromRoot(root, database.businessV3Dao())
            tables += v3Tables
            count += v3Records

            BackupRestoreResult(
                restoredTables = tables,
                restoredRecords = count,
                summary = "Restored $count record(s) across $tables tables safely (secrets preserved locally).",
            )
        }
    }

    fun hasInternalSnapshot(): Boolean = File(appContext.filesDir, INTERNAL_SNAPSHOT_NAME).exists()

    private fun saveInternalSnapshot(json: String) {
        runCatching {
            File(appContext.filesDir, INTERNAL_SNAPSHOT_NAME).writeText(json, Charsets.UTF_8)
        }
    }

    companion object {
        private const val INTERNAL_SNAPSHOT_NAME = "nova_backup_latest.json"
    }
}

private fun PlatformRegistryEntity.toJson() = JSONObject().apply {
    put("platformId", platformId)
    put("userId", userId)
    put("platformName", platformName)
    put("normalizedName", normalizedName)
    put("officialUrl", officialUrl)
    put("normalizedUrl", normalizedUrl)
    put("category", category)
    put("description", description)
    put("earningMethod", earningMethod)
    put("supportedCountries", supportedCountries)
    put("pakistanAvailable", pakistanAvailable)
    put("registrationUrl", registrationUrl)
    put("paymentMethods", paymentMethods)
    put("minimumWithdrawal", minimumWithdrawal)
    put("requiredSkills", requiredSkills)
    put("registrationRequirements", registrationRequirements)
    put("fees", fees)
    put("automationPolicy", automationPolicy)
    put("automationCapability", automationCapability)
    put("apiAvailable", apiAvailable)
    put("automatedWorkAllowed", automatedWorkAllowed)
    put("sourceType", sourceType)
    put("sourceUrl", sourceUrl)
    put("discoveryDate", discoveryDate)
    put("lastVerified", lastVerified)
    put("verificationStatus", verificationStatus)
    put("riskLevel", riskLevel)
    put("platformStatus", platformStatus)
    put("androidAppLink", androidAppLink)
    put("availableTasks", availableTasks)
    put("freeStatus", freeStatus)
    put("zeroJoiningFee", zeroJoiningFee)
    put("noDepositRequired", noDepositRequired)
    put("estimatedTaskTime", estimatedTaskTime)
    put("advertisedReward", advertisedReward)
    put("actualPaymentEvidence", actualPaymentEvidence)
    put("accountRestrictions", accountRestrictions)
    put("riskScore", riskScore)
    put("opportunityScore", opportunityScore)
    put("approvalStatus", approvalStatus)
    put("rejectionReason", rejectionReason)
    put("researchSourceLinks", researchSourceLinks)
    put("urduSummary", urduSummary)
    put("updatedAtMs", updatedAtMs)
}

private fun JSONObject.toPlatformEntity(): PlatformRegistryEntity? {
    val id = optString("platformId")
    val name = optString("platformName")
    if (id.isBlank() || name.isBlank()) return null
    return PlatformRegistryEntity(
        platformId = id,
        userId = optString("userId", AppSessionIdentity.GUEST_UID),
        platformName = name,
        normalizedName = optString("normalizedName"),
        officialUrl = optString("officialUrl"),
        normalizedUrl = optString("normalizedUrl"),
        category = optString("category", "MICROTASK"),
        description = optString("description"),
        earningMethod = optString("earningMethod"),
        supportedCountries = optString("supportedCountries"),
        pakistanAvailable = optBoolean("pakistanAvailable", false),
        registrationUrl = optString("registrationUrl"),
        paymentMethods = optString("paymentMethods"),
        minimumWithdrawal = optString("minimumWithdrawal"),
        requiredSkills = optString("requiredSkills"),
        registrationRequirements = optString("registrationRequirements"),
        fees = optString("fees"),
        automationPolicy = optString("automationPolicy"),
        automationCapability = optString("automationCapability", "REQUIRES_HUMAN_APPROVAL"),
        apiAvailable = optBoolean("apiAvailable", false),
        automatedWorkAllowed = optBoolean("automatedWorkAllowed", false),
        sourceType = optString("sourceType", "WEB_SEARCH"),
        sourceUrl = optString("sourceUrl"),
        discoveryDate = optString("discoveryDate"),
        lastVerified = optString("lastVerified"),
        verificationStatus = optString("verificationStatus", "NEEDS_REVIEW"),
        riskLevel = optString("riskLevel", "NEEDS_REVIEW"),
        platformStatus = optString("platformStatus", "NEW — NEEDS REVIEW"),
        androidAppLink = optString("androidAppLink").takeIf { it.isNotBlank() && it != "null" },
        availableTasks = optString("availableTasks"),
        freeStatus = optString("freeStatus", "UNVERIFIED"),
        zeroJoiningFee = optBoolean("zeroJoiningFee", false),
        noDepositRequired = optBoolean("noDepositRequired", false),
        estimatedTaskTime = optString("estimatedTaskTime"),
        advertisedReward = optString("advertisedReward"),
        actualPaymentEvidence = optString("actualPaymentEvidence"),
        accountRestrictions = optString("accountRestrictions"),
        riskScore = optLong("riskScore", 50L),
        opportunityScore = optLong("opportunityScore", 0L),
        approvalStatus = optString("approvalStatus", "PENDING_REVIEW"),
        rejectionReason = optString("rejectionReason").takeIf { it.isNotBlank() && it != "null" },
        researchSourceLinks = optString("researchSourceLinks"),
        urduSummary = optString("urduSummary"),
        updatedAtMs = optLong("updatedAtMs", System.currentTimeMillis()),
    )
}

private fun SearchHistoryEntity.toJson() = JSONObject().apply {
    put("id", id)
    put("cycleId", cycleId)
    put("query", query)
    put("source", source)
    put("searchDateMs", searchDateMs)
    put("resultUrl", resultUrl)
    put("extractedInfo", extractedInfo)
    put("verificationStatus", verificationStatus)
    put("error", error)
}

private fun JSONObject.toSearchHistoryEntity() = SearchHistoryEntity(
    id = optLong("id", 0L),
    cycleId = optString("cycleId"),
    query = optString("query"),
    source = optString("source"),
    searchDateMs = optLong("searchDateMs", 0L),
    resultUrl = optString("resultUrl"),
    extractedInfo = optString("extractedInfo"),
    verificationStatus = optString("verificationStatus"),
    error = optString("error"),
)

private fun TelegramSourceEntity.toJson() = JSONObject().apply {
    put("sourceId", sourceId)
    put("channelHandleOrId", channelHandleOrId)
    put("displayName", displayName)
    put("sourceType", sourceType)
    put("connectionState", connectionState)
    put("lastSyncMs", lastSyncMs)
    put("lastMessageDate", lastMessageDate)
    put("lastMessageExcerpt", lastMessageExcerpt)
    put("lastError", lastError)
    put("postsFetchedCount", postsFetchedCount)
}

private fun JSONObject.toTelegramSourceEntity(): TelegramSourceEntity? {
    val id = optString("sourceId")
    val handle = optString("channelHandleOrId")
    if (id.isBlank() || handle.isBlank()) return null
    return TelegramSourceEntity(
        sourceId = id,
        channelHandleOrId = handle,
        displayName = optString("displayName", "@$handle"),
        sourceType = optString("sourceType", "PUBLIC"),
        connectionState = optString("connectionState"),
        lastSyncMs = optLong("lastSyncMs", 0L),
        lastMessageDate = optString("lastMessageDate"),
        lastMessageExcerpt = optString("lastMessageExcerpt"),
        lastError = optString("lastError"),
        postsFetchedCount = optInt("postsFetchedCount", 0),
    )
}

private fun TelegramPostEntity.toJson() = JSONObject().apply {
    put("postId", postId)
    put("sourceHandle", sourceHandle)
    put("originalPostUrl", originalPostUrl)
    put("messageDate", messageDate)
    put("textContent", textContent)
    put("extractedLinks", extractedLinks)
    put("mediaInfo", mediaInfo)
    put("documentInfo", documentInfo)
    put("extractedPlatformName", extractedPlatformName)
    put("processed", processed)
    put("fetchedAtMs", fetchedAtMs)
}

private fun JSONObject.toTelegramPostEntity(): TelegramPostEntity? {
    val id = optString("postId")
    if (id.isBlank()) return null
    return TelegramPostEntity(
        postId = id,
        sourceHandle = optString("sourceHandle"),
        originalPostUrl = optString("originalPostUrl"),
        messageDate = optString("messageDate"),
        textContent = optString("textContent"),
        extractedLinks = optString("extractedLinks"),
        mediaInfo = optString("mediaInfo"),
        documentInfo = optString("documentInfo"),
        extractedPlatformName = optString("extractedPlatformName"),
        processed = optBoolean("processed", false),
        fetchedAtMs = optLong("fetchedAtMs", 0L),
    )
}

private fun YouTubeFindingEntity.toJson() = JSONObject().apply {
    put("id", id)
    put("userId", userId)
    put("videoTitle", videoTitle)
    put("channelName", channelName)
    put("videoUrl", videoUrl)
    put("publishDate", publishDate)
    put("descriptionLinks", descriptionLinks)
    put("mentionedPlatforms", mentionedPlatforms)
    put("platformName", platformName)
    put("officialWebsite", officialWebsite)
    put("registrationRequirements", registrationRequirements)
    put("tasksAndPaymentConditions", tasksAndPaymentConditions)
    put("claimsNeedingVerification", claimsNeedingVerification)
    put("urduExplanation", urduExplanation)
    put("verificationStatus", verificationStatus)
    put("transcriptAnalyzed", transcriptAnalyzed)
    put("createdAtMs", createdAtMs)
}

private fun JSONObject.toYouTubeEntity(): YouTubeFindingEntity? {
    val id = optString("id")
    if (id.isBlank()) return null
    return YouTubeFindingEntity(
        id = id,
        userId = optString("userId", AppSessionIdentity.GUEST_UID),
        videoTitle = optString("videoTitle"),
        channelName = optString("channelName"),
        videoUrl = optString("videoUrl"),
        publishDate = optString("publishDate"),
        descriptionLinks = optString("descriptionLinks"),
        mentionedPlatforms = optString("mentionedPlatforms"),
        platformName = optString("platformName"),
        officialWebsite = optString("officialWebsite"),
        registrationRequirements = optString("registrationRequirements"),
        tasksAndPaymentConditions = optString("tasksAndPaymentConditions"),
        claimsNeedingVerification = optString("claimsNeedingVerification"),
        urduExplanation = optString("urduExplanation"),
        verificationStatus = optString("verificationStatus"),
        transcriptAnalyzed = optBoolean("transcriptAnalyzed", false),
        createdAtMs = optLong("createdAtMs", System.currentTimeMillis()),
    )
}

private fun WorkTaskEntity.toJson() = JSONObject().apply {
    put("id", id)
    put("userId", userId)
    put("platformId", platformId)
    put("platformName", platformName)
    put("taskTitle", taskTitle)
    put("taskType", taskType)
    put("priority", priority)
    put("taskInstructions", taskInstructions)
    put("executionMode", executionMode)
    put("status", status)
    put("aiPrepOutput", aiPrepOutput)
    put("verifiedRewardUsd", verifiedRewardUsd)
    put("startTimeMs", startTimeMs)
    put("completionTimeMs", completionTimeMs)
    put("retryCount", retryCount)
    put("errorDetails", errorDetails)
    put("verificationResult", verificationResult)
    put("failureReason", failureReason)
    put("updatedAtMs", updatedAtMs)
}

private fun JSONObject.toWorkTaskEntity(): WorkTaskEntity? {
    val id = optString("id")
    if (id.isBlank()) return null
    return WorkTaskEntity(
        id = id,
        userId = optString("userId", AppSessionIdentity.GUEST_UID),
        platformId = optString("platformId"),
        platformName = optString("platformName"),
        taskTitle = optString("taskTitle"),
        taskType = optString("taskType"),
        priority = optString("priority"),
        taskInstructions = optString("taskInstructions"),
        executionMode = optString("executionMode"),
        status = optString("status"),
        aiPrepOutput = optString("aiPrepOutput"),
        verifiedRewardUsd = optDouble("verifiedRewardUsd", 0.0),
        startTimeMs = optLong("startTimeMs", 0L),
        completionTimeMs = optLong("completionTimeMs", 0L),
        retryCount = optLong("retryCount", 0L),
        errorDetails = optString("errorDetails").takeIf { it.isNotBlank() && it != "null" },
        verificationResult = optString("verificationResult").takeIf { it.isNotBlank() && it != "null" },
        failureReason = optString("failureReason").takeIf { it.isNotBlank() && it != "null" },
        updatedAtMs = optLong("updatedAtMs", System.currentTimeMillis()),
    )
}

private fun ResearchLogEntity.toJson() = JSONObject().apply {
    put("id", id)
    put("userId", userId)
    put("cyclePhase", cyclePhase)
    put("queriesUsed", queriesUsed)
    put("newPlatformsCount", newPlatformsCount)
    put("freePlatformsCount", freePlatformsCount)
    put("rejectedScamsCount", rejectedScamsCount)
    put("availableTasksCount", availableTasksCount)
    put("completedTasksCount", completedTasksCount)
    put("verifiedEarningsUsd", verifiedEarningsUsd)
    put("pendingApprovalsCount", pendingApprovalsCount)
    put("searchJobsCompleted", searchJobsCompleted)
    put("searchFailuresCount", searchFailuresCount)
    put("telegramPostsProcessed", telegramPostsProcessed)
    put("executedAtMs", executedAtMs)
    put("errorNotes", errorNotes)
    put("urduDailySummary", urduDailySummary)
    put("selfImprovementNotes", selfImprovementNotes)
}

private fun JSONObject.toResearchLogEntity(): ResearchLogEntity? {
    val id = optString("id")
    if (id.isBlank()) return null
    return ResearchLogEntity(
        id = id,
        userId = optString("userId", AppSessionIdentity.GUEST_UID),
        cyclePhase = optString("cyclePhase"),
        queriesUsed = optString("queriesUsed"),
        newPlatformsCount = optLong("newPlatformsCount", 0L),
        freePlatformsCount = optLong("freePlatformsCount", 0L),
        rejectedScamsCount = optLong("rejectedScamsCount", 0L),
        availableTasksCount = optLong("availableTasksCount", 0L),
        completedTasksCount = optLong("completedTasksCount", 0L),
        verifiedEarningsUsd = optDouble("verifiedEarningsUsd", 0.0),
        pendingApprovalsCount = optLong("pendingApprovalsCount", 0L),
        searchJobsCompleted = optLong("searchJobsCompleted", 0L),
        searchFailuresCount = optLong("searchFailuresCount", 0L),
        telegramPostsProcessed = optLong("telegramPostsProcessed", 0L),
        executedAtMs = optLong("executedAtMs", 0L),
        errorNotes = optString("errorNotes"),
        urduDailySummary = optString("urduDailySummary"),
        selfImprovementNotes = optString("selfImprovementNotes"),
    )
}

private fun ChatMessageEntity.toJson() = JSONObject().apply {
    put("id", id)
    put("threadId", threadId)
    put("role", role)
    put("content", content)
    put("language", language)
    put("toolUsed", toolUsed)
    put("requiresApproval", requiresApproval)
    put("approvalStatus", approvalStatus)
    put("proposedActionJson", proposedActionJson)
    put("createdAtMs", createdAtMs)
}

private fun JSONObject.toChatMessageEntity(): ChatMessageEntity? {
    val id = optString("id")
    if (id.isBlank()) return null
    return ChatMessageEntity(
        id = id,
        threadId = optString("threadId", "default"),
        role = optString("role", "USER"),
        content = optString("content"),
        language = optString("language", "ENGLISH"),
        toolUsed = optString("toolUsed"),
        requiresApproval = optBoolean("requiresApproval", false),
        approvalStatus = optString("approvalStatus", "NONE"),
        proposedActionJson = optString("proposedActionJson"),
        createdAtMs = optLong("createdAtMs", System.currentTimeMillis()),
    )
}

private fun AiMemoryEntity.toJson() = JSONObject().apply {
    put("id", id)
    put("category", category)
    put("memoryKey", memoryKey)
    put("memoryValue", memoryValue)
    put("isPinned", isPinned)
    put("isActive", isActive)
    put("source", source)
    put("updatedAtMs", updatedAtMs)
}

private fun JSONObject.toAiMemoryEntity(): AiMemoryEntity? {
    val id = optString("id")
    val key = optString("memoryKey")
    if (id.isBlank() || key.isBlank()) return null
    return AiMemoryEntity(
        id = id,
        category = optString("category", "PREFERENCE"),
        memoryKey = key,
        memoryValue = optString("memoryValue"),
        isPinned = optBoolean("isPinned", false),
        isActive = optBoolean("isActive", true),
        source = optString("source", "USER"),
        updatedAtMs = optLong("updatedAtMs", System.currentTimeMillis()),
    )
}

private fun AgentTaskEntity.toJson() = JSONObject().apply {
    put("taskId", taskId)
    put("goalId", goalId)
    put("assignedAgent", assignedAgent)
    put("delegatedBy", delegatedBy)
    put("title", title)
    put("inputPayload", inputPayload)
    put("status", status)
    put("retryCount", retryCount)
    put("resultSummary", resultSummary)
    put("verificationPassed", verificationPassed)
    put("verificationNotes", verificationNotes)
    put("requiresApproval", requiresApproval)
    put("approvedByUser", approvedByUser)
    put("errorDetails", errorDetails)
    put("createdAtMs", createdAtMs)
    put("updatedAtMs", updatedAtMs)
}

private fun JSONObject.toAgentTaskEntity(): AgentTaskEntity? {
    val id = optString("taskId")
    if (id.isBlank()) return null
    return AgentTaskEntity(
        taskId = id,
        goalId = optString("goalId"),
        assignedAgent = optString("assignedAgent"),
        delegatedBy = optString("delegatedBy"),
        title = optString("title"),
        inputPayload = optString("inputPayload"),
        status = optString("status", "QUEUED"),
        retryCount = optInt("retryCount", 0),
        resultSummary = optString("resultSummary"),
        verificationPassed = optBoolean("verificationPassed", false),
        verificationNotes = optString("verificationNotes"),
        requiresApproval = optBoolean("requiresApproval", false),
        approvedByUser = optBoolean("approvedByUser", false),
        errorDetails = optString("errorDetails"),
        createdAtMs = optLong("createdAtMs", System.currentTimeMillis()),
        updatedAtMs = optLong("updatedAtMs", System.currentTimeMillis()),
    )
}

private fun AgentHandoffLogEntity.toJson() = JSONObject().apply {
    put("id", id)
    put("goalId", goalId)
    put("fromAgent", fromAgent)
    put("toAgent", toAgent)
    put("message", message)
    put("status", status)
    put("createdAtMs", createdAtMs)
}

private fun JSONObject.toAgentHandoffEntity(): AgentHandoffLogEntity? {
    val id = optString("id")
    if (id.isBlank()) return null
    return AgentHandoffLogEntity(
        id = id,
        goalId = optString("goalId"),
        fromAgent = optString("fromAgent"),
        toAgent = optString("toAgent"),
        message = optString("message"),
        status = optString("status", "HANDED_OFF"),
        createdAtMs = optLong("createdAtMs", System.currentTimeMillis()),
    )
}

private fun InstalledToolEntity.toJson() = JSONObject().apply {
    put("toolId", toolId)
    put("displayName", displayName)
    put("category", category)
    put("installed", installed)
    put("installedVersion", installedVersion)
    put("lastCheckStatus", lastCheckStatus)
    put("lastCheckDetails", lastCheckDetails)
    put("updatedAtMs", updatedAtMs)
}

private fun JSONObject.toInstalledToolEntity(): InstalledToolEntity? {
    val id = optString("toolId")
    if (id.isBlank()) return null
    return InstalledToolEntity(
        toolId = id,
        displayName = optString("displayName"),
        category = optString("category"),
        installed = optBoolean("installed", false),
        installedVersion = optString("installedVersion"),
        lastCheckStatus = optString("lastCheckStatus"),
        lastCheckDetails = optString("lastCheckDetails"),
        updatedAtMs = optLong("updatedAtMs", System.currentTimeMillis()),
    )
}
