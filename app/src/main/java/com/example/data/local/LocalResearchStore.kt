package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.ApprovalStatus
import com.example.data.model.AutonomousTaskItem
import com.example.data.model.EarningPlatform
import com.example.data.model.FreeStatus
import com.example.data.model.PlatformCategory
import com.example.data.model.ResearchCycleLog
import com.example.data.model.TaskExecutionMode
import com.example.data.model.TaskPriority
import com.example.data.model.UserResearchProfile
import com.example.data.model.WorkTaskStatus
import com.example.data.model.YouTubeResearchItem
import com.example.data.model.YouTubeVerificationStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.localResearchDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "nova_local_research_store",
)

class LocalResearchStore(private val context: Context) {

    private val appContext = context.applicationContext

    private object Keys {
        val PROFILE_JSON = stringPreferencesKey("guest_profile_json")
        val PLATFORMS_JSON = stringPreferencesKey("guest_platforms_json")
        val YOUTUBE_JSON = stringPreferencesKey("guest_youtube_json")
        val TASKS_JSON = stringPreferencesKey("guest_tasks_json")
        val RUNS_JSON = stringPreferencesKey("guest_runs_json")
    }

    private fun safeDataFlow(): Flow<Preferences> = appContext.localResearchDataStore.data
        .catch { emit(emptyPreferences()) }

    fun observeProfile(userId: String): Flow<UserResearchProfile?> = safeDataFlow().map { prefs ->
        val raw = prefs[Keys.PROFILE_JSON]
        if (raw.isNullOrBlank()) {
            UserResearchProfile(userId = userId, displayName = "Guest Researcher")
        } else {
            decodeProfile(raw, userId)
        }
    }

    fun observePlatforms(): Flow<List<EarningPlatform>> = safeDataFlow().map { prefs ->
        decodePlatforms(prefs[Keys.PLATFORMS_JSON]).sortedByDescending { it.opportunityScore }
    }

    fun observeYouTubeFindings(): Flow<List<YouTubeResearchItem>> = safeDataFlow().map { prefs ->
        decodeYouTubeItems(prefs[Keys.YOUTUBE_JSON]).reversed()
    }

    fun observeWorkTasks(): Flow<List<AutonomousTaskItem>> = safeDataFlow().map { prefs ->
        decodeTasks(prefs[Keys.TASKS_JSON]).reversed()
    }

    fun observeResearchRuns(): Flow<List<ResearchCycleLog>> = safeDataFlow().map { prefs ->
        decodeRuns(prefs[Keys.RUNS_JSON]).takeLast(30).reversed()
    }

    suspend fun ensureProfile(
        userId: String,
        displayName: String,
        targetRegion: String,
        autoScheduleEnabled: Boolean,
    ) {
        appContext.localResearchDataStore.edit { prefs ->
            if (prefs[Keys.PROFILE_JSON].isNullOrBlank()) {
                val profile = UserResearchProfile(
                    id = userId,
                    userId = userId,
                    displayName = displayName.ifBlank { "Guest Researcher" }.take(120),
                    targetRegion = targetRegion.take(64),
                    autoScheduleEnabled = autoScheduleEnabled,
                )
                prefs[Keys.PROFILE_JSON] = encodeProfile(profile)
            }
        }
    }

    suspend fun updateProfilePreferences(
        userId: String,
        autoScheduleEnabled: Boolean,
        customSearchFocus: String,
        preferredPaymentMethods: String,
    ) {
        appContext.localResearchDataStore.edit { prefs ->
            val current = prefs[Keys.PROFILE_JSON]?.let { decodeProfile(it, userId) }
                ?: UserResearchProfile(id = userId, userId = userId, displayName = "Guest Researcher")
            val updated = current.copy(
                autoScheduleEnabled = autoScheduleEnabled,
                customSearchFocus = customSearchFocus.take(300),
                preferredPaymentMethods = preferredPaymentMethods.take(300),
            )
            prefs[Keys.PROFILE_JSON] = encodeProfile(updated)
        }
    }

    suspend fun getPlatformsOnce(): List<EarningPlatform> {
        val prefs = safeDataFlow().first()
        return decodePlatforms(prefs[Keys.PLATFORMS_JSON]).sortedByDescending { it.opportunityScore }
    }

    suspend fun getYouTubeUrlsOnce(): Set<String> {
        val prefs = safeDataFlow().first()
        return decodeYouTubeItems(prefs[Keys.YOUTUBE_JSON]).mapNotNull { it.videoUrl.takeIf(String::isNotBlank) }.toSet()
    }

    suspend fun getTasksOnce(): List<AutonomousTaskItem> {
        val prefs = safeDataFlow().first()
        return decodeTasks(prefs[Keys.TASKS_JSON]).reversed()
    }

    suspend fun saveOrUpdatePlatform(uid: String, platform: EarningPlatform, docId: String): String {
        appContext.localResearchDataStore.edit { prefs ->
            val current = decodePlatforms(prefs[Keys.PLATFORMS_JSON]).toMutableList()
            val normalized = platform.copy(
                id = docId,
                userId = uid,
                category = PlatformCategory.fromRaw(platform.category).name,
                freeStatus = FreeStatus.fromRaw(platform.freeStatus).name,
                approvalStatus = ApprovalStatus.fromRaw(platform.approvalStatus).name,
                riskScore = platform.riskScore.coerceIn(0L, 100L),
                opportunityScore = platform.opportunityScore.coerceIn(0L, 100L),
            )
            val idx = current.indexOfFirst { it.id == docId }
            if (idx >= 0) {
                current[idx] = normalized
            } else {
                current.add(normalized)
            }
            prefs[Keys.PLATFORMS_JSON] = encodePlatforms(current)
        }
        return docId
    }

    suspend fun saveYouTubeFinding(uid: String, item: YouTubeResearchItem, docId: String): String {
        appContext.localResearchDataStore.edit { prefs ->
            val current = decodeYouTubeItems(prefs[Keys.YOUTUBE_JSON]).toMutableList()
            val normalized = item.copy(
                id = docId,
                userId = uid,
                verificationStatus = YouTubeVerificationStatus.fromRaw(item.verificationStatus).name,
            )
            val idx = current.indexOfFirst { it.id == docId }
            if (idx >= 0) {
                current[idx] = normalized
            } else {
                current.add(normalized)
            }
            prefs[Keys.YOUTUBE_JSON] = encodeYouTubeItems(current)
        }
        return docId
    }

    suspend fun createWorkTask(uid: String, task: AutonomousTaskItem, docId: String): String {
        appContext.localResearchDataStore.edit { prefs ->
            val current = decodeTasks(prefs[Keys.TASKS_JSON]).toMutableList()
            if (current.none { it.id == docId }) {
                current.add(
                    task.copy(
                        id = docId,
                        userId = uid,
                        priority = TaskPriority.fromRaw(task.priority).name,
                        executionMode = TaskExecutionMode.fromRaw(task.executionMode).name,
                        status = WorkTaskStatus.fromRaw(task.status).name,
                    ),
                )
                prefs[Keys.TASKS_JSON] = encodeTasks(current)
            }
        }
        return docId
    }

    suspend fun updateWorkTaskStatus(
        taskId: String,
        status: WorkTaskStatus,
        aiPrepOutput: String? = null,
        verifiedRewardUsd: Double? = null,
        failureReason: String? = null,
        startTimeMs: Long? = null,
        completionTimeMs: Long? = null,
        retryCount: Long? = null,
        errorDetails: String? = null,
        verificationResult: String? = null,
    ) {
        appContext.localResearchDataStore.edit { prefs ->
            val current = decodeTasks(prefs[Keys.TASKS_JSON]).toMutableList()
            val idx = current.indexOfFirst { it.id == taskId }
            if (idx >= 0) {
                val old = current[idx]
                current[idx] = old.copy(
                    status = status.name,
                    aiPrepOutput = aiPrepOutput?.take(4000) ?: old.aiPrepOutput,
                    verifiedRewardUsd = verifiedRewardUsd?.coerceIn(0.0, 100000.0) ?: old.verifiedRewardUsd,
                    failureReason = failureReason?.take(500) ?: old.failureReason,
                    startTimeMs = startTimeMs?.coerceAtLeast(0L) ?: old.startTimeMs,
                    completionTimeMs = completionTimeMs?.coerceAtLeast(0L) ?: old.completionTimeMs,
                    retryCount = retryCount?.coerceIn(0L, 50L) ?: old.retryCount,
                    errorDetails = errorDetails?.take(800) ?: old.errorDetails,
                    verificationResult = verificationResult?.take(800) ?: old.verificationResult,
                )
                prefs[Keys.TASKS_JSON] = encodeTasks(current)
            }
        }
    }

    suspend fun recordResearchRun(uid: String, log: ResearchCycleLog): String {
        val runId = log.id.ifBlank { "local_run_${System.currentTimeMillis()}" }
        appContext.localResearchDataStore.edit { prefs ->
            val current = decodeRuns(prefs[Keys.RUNS_JSON]).toMutableList()
            current.add(log.copy(id = runId, userId = uid))
            val trimmed = if (current.size > 50) current.takeLast(50) else current
            prefs[Keys.RUNS_JSON] = encodeRuns(trimmed)
        }
        return runId
    }

    private fun encodeProfile(p: UserResearchProfile): String = JSONObject().apply {
        put("id", p.id)
        put("userId", p.userId)
        put("displayName", p.displayName)
        put("targetRegion", p.targetRegion)
        put("autoScheduleEnabled", p.autoScheduleEnabled)
        put("preferredPaymentMethods", p.preferredPaymentMethods)
        put("customSearchFocus", p.customSearchFocus)
    }.toString()

    private fun decodeProfile(raw: String, fallbackUid: String): UserResearchProfile = runCatching {
        val obj = JSONObject(raw)
        UserResearchProfile(
            id = obj.optString("id", fallbackUid),
            userId = obj.optString("userId", fallbackUid),
            displayName = obj.optString("displayName", "Guest Researcher"),
            targetRegion = obj.optString("targetRegion", "Pakistan"),
            autoScheduleEnabled = obj.optBoolean("autoScheduleEnabled", true),
            preferredPaymentMethods = obj.optString("preferredPaymentMethods", "Payoneer, Wise, Direct Bank, Freelance Escrow"),
            customSearchFocus = obj.optString("customSearchFocus", ""),
        )
    }.getOrDefault(UserResearchProfile(userId = fallbackUid, displayName = "Guest Researcher"))

    private fun encodePlatforms(items: List<EarningPlatform>): String = JSONArray().apply {
        items.forEach { p ->
            put(
                JSONObject().apply {
                    put("id", p.id)
                    put("userId", p.userId)
                    put("platformName", p.platformName)
                    put("officialWebsite", p.officialWebsite)
                    put("androidAppLink", p.androidAppLink)
                    put("category", p.category)
                    put("countryAvailability", p.countryAvailability)
                    put("availableInPakistan", p.availableInPakistan)
                    put("registrationRequirements", p.registrationRequirements)
                    put("availableTasks", p.availableTasks)
                    put("freeStatus", p.freeStatus)
                    put("zeroJoiningFee", p.zeroJoiningFee)
                    put("noDepositRequired", p.noDepositRequired)
                    put("estimatedTaskTime", p.estimatedTaskTime)
                    put("advertisedReward", p.advertisedReward)
                    put("actualPaymentEvidence", p.actualPaymentEvidence)
                    put("minimumWithdrawal", p.minimumWithdrawal)
                    put("supportedPaymentMethods", p.supportedPaymentMethods)
                    put("accountRestrictions", p.accountRestrictions)
                    put("automationPolicy", p.automationPolicy)
                    put("riskScore", p.riskScore)
                    put("opportunityScore", p.opportunityScore)
                    put("approvalStatus", p.approvalStatus)
                    put("rejectionReason", p.rejectionReason)
                    put("researchSourceLinks", p.researchSourceLinks)
                    put("lastVerificationDate", p.lastVerificationDate)
                    put("urduSummary", p.urduSummary)
                },
            )
        }
    }.toString()

    private fun decodePlatforms(raw: String?): List<EarningPlatform> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        EarningPlatform(
                            id = o.optString("id"),
                            userId = o.optString("userId"),
                            platformName = o.optString("platformName"),
                            officialWebsite = o.optString("officialWebsite"),
                            androidAppLink = o.optString("androidAppLink").takeIf { it.isNotBlank() && it != "null" },
                            category = o.optString("category", PlatformCategory.MICROTASK.name),
                            countryAvailability = o.optString("countryAvailability"),
                            availableInPakistan = o.optBoolean("availableInPakistan"),
                            registrationRequirements = o.optString("registrationRequirements"),
                            availableTasks = o.optString("availableTasks"),
                            freeStatus = o.optString("freeStatus", FreeStatus.UNVERIFIED.name),
                            zeroJoiningFee = o.optBoolean("zeroJoiningFee"),
                            noDepositRequired = o.optBoolean("noDepositRequired"),
                            estimatedTaskTime = o.optString("estimatedTaskTime"),
                            advertisedReward = o.optString("advertisedReward"),
                            actualPaymentEvidence = o.optString("actualPaymentEvidence"),
                            minimumWithdrawal = o.optString("minimumWithdrawal"),
                            supportedPaymentMethods = o.optString("supportedPaymentMethods"),
                            accountRestrictions = o.optString("accountRestrictions"),
                            automationPolicy = o.optString("automationPolicy"),
                            riskScore = o.optLong("riskScore", 50L),
                            opportunityScore = o.optLong("opportunityScore", 0L),
                            approvalStatus = o.optString("approvalStatus", ApprovalStatus.PENDING_REVIEW.name),
                            rejectionReason = o.optString("rejectionReason").takeIf { it.isNotBlank() && it != "null" },
                            researchSourceLinks = o.optString("researchSourceLinks"),
                            lastVerificationDate = o.optString("lastVerificationDate"),
                            urduSummary = o.optString("urduSummary"),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeYouTubeItems(items: List<YouTubeResearchItem>): String = JSONArray().apply {
        items.forEach { y ->
            put(
                JSONObject().apply {
                    put("id", y.id)
                    put("userId", y.userId)
                    put("videoTitle", y.videoTitle)
                    put("channelName", y.channelName)
                    put("videoUrl", y.videoUrl)
                    put("platformName", y.platformName)
                    put("officialWebsite", y.officialWebsite)
                    put("registrationRequirements", y.registrationRequirements)
                    put("tasksAndPaymentConditions", y.tasksAndPaymentConditions)
                    put("claimsNeedingVerification", y.claimsNeedingVerification)
                    put("urduExplanation", y.urduExplanation)
                    put("verificationStatus", y.verificationStatus)
                    put("transcriptAnalyzed", y.transcriptAnalyzed)
                },
            )
        }
    }.toString()

    private fun decodeYouTubeItems(raw: String?): List<YouTubeResearchItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        YouTubeResearchItem(
                            id = o.optString("id"),
                            userId = o.optString("userId"),
                            videoTitle = o.optString("videoTitle"),
                            channelName = o.optString("channelName"),
                            videoUrl = o.optString("videoUrl"),
                            platformName = o.optString("platformName"),
                            officialWebsite = o.optString("officialWebsite"),
                            registrationRequirements = o.optString("registrationRequirements"),
                            tasksAndPaymentConditions = o.optString("tasksAndPaymentConditions"),
                            claimsNeedingVerification = o.optString("claimsNeedingVerification"),
                            urduExplanation = o.optString("urduExplanation"),
                            verificationStatus = o.optString("verificationStatus", YouTubeVerificationStatus.UNVERIFIED_CLAIM.name),
                            transcriptAnalyzed = o.optBoolean("transcriptAnalyzed"),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeTasks(items: List<AutonomousTaskItem>): String = JSONArray().apply {
        items.forEach { t ->
            put(
                JSONObject().apply {
                    put("id", t.id)
                    put("userId", t.userId)
                    put("platformId", t.platformId)
                    put("platformName", t.platformName)
                    put("taskTitle", t.taskTitle)
                    put("taskType", t.taskType)
                    put("priority", t.priority)
                    put("taskInstructions", t.taskInstructions)
                    put("executionMode", t.executionMode)
                    put("status", t.status)
                    put("aiPrepOutput", t.aiPrepOutput)
                    put("verifiedRewardUsd", t.verifiedRewardUsd)
                    put("startTimeMs", t.startTimeMs)
                    put("completionTimeMs", t.completionTimeMs)
                    put("retryCount", t.retryCount)
                    put("errorDetails", t.errorDetails)
                    put("verificationResult", t.verificationResult)
                    put("failureReason", t.failureReason)
                },
            )
        }
    }.toString()

    private fun decodeTasks(raw: String?): List<AutonomousTaskItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        AutonomousTaskItem(
                            id = o.optString("id"),
                            userId = o.optString("userId"),
                            platformId = o.optString("platformId"),
                            platformName = o.optString("platformName"),
                            taskTitle = o.optString("taskTitle"),
                            taskType = o.optString("taskType", "TASK_QUEUE_PREP"),
                            priority = o.optString("priority", TaskPriority.MEDIUM.name),
                            taskInstructions = o.optString("taskInstructions"),
                            executionMode = o.optString("executionMode", TaskExecutionMode.USER_HUMAN_REQUIRED.name),
                            status = o.optString("status", WorkTaskStatus.READY.name),
                            aiPrepOutput = o.optString("aiPrepOutput"),
                            verifiedRewardUsd = o.optDouble("verifiedRewardUsd", 0.0),
                            startTimeMs = o.optLong("startTimeMs", 0L),
                            completionTimeMs = o.optLong("completionTimeMs", 0L),
                            retryCount = o.optLong("retryCount", 0L),
                            errorDetails = o.optString("errorDetails").takeIf { it.isNotBlank() && it != "null" },
                            verificationResult = o.optString("verificationResult").takeIf { it.isNotBlank() && it != "null" },
                            failureReason = o.optString("failureReason").takeIf { it.isNotBlank() && it != "null" },
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeRuns(items: List<ResearchCycleLog>): String = JSONArray().apply {
        items.forEach { r ->
            put(
                JSONObject().apply {
                    put("id", r.id)
                    put("userId", r.userId)
                    put("cyclePhase", r.cyclePhase)
                    put("queriesUsed", r.queriesUsed)
                    put("newPlatformsCount", r.newPlatformsCount)
                    put("freePlatformsCount", r.freePlatformsCount)
                    put("rejectedScamsCount", r.rejectedScamsCount)
                    put("availableTasksCount", r.availableTasksCount)
                    put("completedTasksCount", r.completedTasksCount)
                    put("verifiedEarningsUsd", r.verifiedEarningsUsd)
                    put("pendingApprovalsCount", r.pendingApprovalsCount)
                    put("errorNotes", r.errorNotes)
                    put("urduDailySummary", r.urduDailySummary)
                    put("selfImprovementNotes", r.selfImprovementNotes)
                },
            )
        }
    }.toString()

    private fun decodeRuns(raw: String?): List<ResearchCycleLog> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        ResearchCycleLog(
                            id = o.optString("id"),
                            userId = o.optString("userId"),
                            cyclePhase = o.optString("cyclePhase"),
                            queriesUsed = o.optString("queriesUsed"),
                            newPlatformsCount = o.optLong("newPlatformsCount"),
                            freePlatformsCount = o.optLong("freePlatformsCount"),
                            rejectedScamsCount = o.optLong("rejectedScamsCount"),
                            availableTasksCount = o.optLong("availableTasksCount"),
                            completedTasksCount = o.optLong("completedTasksCount"),
                            verifiedEarningsUsd = o.optDouble("verifiedEarningsUsd", 0.0),
                            pendingApprovalsCount = o.optLong("pendingApprovalsCount"),
                            errorNotes = o.optString("errorNotes"),
                            urduDailySummary = o.optString("urduDailySummary"),
                            selfImprovementNotes = o.optString("selfImprovementNotes"),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
