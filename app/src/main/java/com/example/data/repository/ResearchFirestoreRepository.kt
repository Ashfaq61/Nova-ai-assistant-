package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.example.background.BackgroundEngineStateStore
import com.example.data.local.AppSessionIdentity
import com.example.data.local.LocalResearchStore
import com.example.data.local.db.NovaDatabase
import com.example.data.local.db.toEntity
import com.example.data.local.db.toModel
import com.example.data.model.ApprovalStatus
import com.example.data.model.AutonomousTaskItem
import com.example.data.model.DashboardDatabaseMetrics
import com.example.data.model.EarningPlatform
import com.example.data.model.PlatformLifecycleStatus
import com.example.data.model.ResearchCycleLog
import com.example.data.model.RiskClassification
import com.example.data.model.SearchHistoryRecord
import com.example.data.model.TelegramConnectionState
import com.example.data.model.TelegramPostRecord
import com.example.data.model.TelegramSourceRecord
import com.example.data.model.TelegramSourceType
import com.example.data.model.UserResearchProfile
import com.example.data.model.WorkTaskStatus
import com.example.data.model.YouTubeResearchItem
import com.example.data.remote.TelegramIngestionService
import com.example.domain.UrlNormalizer
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ResearchFirestoreRepository(
    context: Context,
    private val forceGuestMode: Boolean = false,
    private val database: NovaDatabase = NovaDatabase.getInstance(context),
    private val autoMigrateLegacy: Boolean = true,
) {
    private val appContext: Context = context.applicationContext
    private val localStore: LocalResearchStore = LocalResearchStore(appContext)
    private val bgStateStore: BackgroundEngineStateStore = BackgroundEngineStateStore(appContext)
    private val migrationMutex = Mutex()
    @Volatile
    private var migratedLegacyData = false

    private val auth: FirebaseAuth? = if (forceGuestMode) {
        null
    } else {
        try {
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                FirebaseApp.initializeApp(appContext)
            }
            if (FirebaseApp.getApps(appContext).isEmpty()) null else Firebase.auth
        } catch (t: Throwable) {
            Log.e(TAG, "FirebaseAuth unavailable; using local Room database", t)
            null
        }
    }

    private val db: FirebaseFirestore? = if (forceGuestMode) {
        null
    } else {
        try {
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                FirebaseApp.initializeApp(appContext)
            }
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                null
            } else {
                val dbId = runCatching { appContext.getString(R.string.firestore_database_id) }
                    .getOrNull()
                    ?.takeIf { it.isNotBlank() }
                if (dbId != null) {
                    FirebaseFirestore.getInstance(dbId)
                } else {
                    FirebaseFirestore.getInstance()
                }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "FirebaseFirestore unavailable; using local Room database", t)
            null
        }
    }

    private suspend fun ensureLegacyMigrated() {
        if (!autoMigrateLegacy || migratedLegacyData) return
        migrationMutex.withLock {
            if (!autoMigrateLegacy || migratedLegacyData) return
            runCatching {
                val platformDao = database.platformDao()
                if (platformDao.getAllPlatformsOnce().isEmpty()) {
                    localStore.getPlatformsOnce().forEach { legacy ->
                        val normUrl = UrlNormalizer.normalizeUrl(legacy.officialWebsite)
                        val docId = legacy.id.ifBlank { UrlNormalizer.stablePlatformId(legacy.platformName, normUrl) }
                        platformDao.upsertPlatform(
                            legacy.copy(
                                id = docId,
                                normalizedUrl = normUrl,
                                officialWebsite = normUrl.ifBlank { legacy.officialWebsite },
                            ).toEntity(docId, legacy.userId.ifBlank { AppSessionIdentity.GUEST_UID }),
                        )
                    }
                }
                val ytDao = database.youTubeDao()
                if (ytDao.getFindingsOnce().isEmpty()) {
                    localStore.observeYouTubeFindings().first().forEach { legacyYt ->
                        val docId = legacyYt.id.ifBlank { sanitizeDocumentId(legacyYt.videoUrl) }
                        ytDao.upsertFinding(legacyYt.toEntity(docId, legacyYt.userId.ifBlank { AppSessionIdentity.GUEST_UID }))
                    }
                }
                val taskDao = database.workTaskDao()
                if (taskDao.getTasksOnce().isEmpty()) {
                    localStore.getTasksOnce().forEach { legacyTask ->
                        val docId = legacyTask.id.ifBlank { sanitizeDocumentId("${legacyTask.platformId}_${legacyTask.taskTitle}") }
                        taskDao.upsertTask(legacyTask.toEntity(docId, legacyTask.userId.ifBlank { AppSessionIdentity.GUEST_UID }))
                    }
                }
                val tgDao = database.telegramDao()
                if (tgDao.getSourcesOnce().isEmpty()) {
                    val csv = bgStateStore.getConfig().telegramChannels
                    csv.split(",")
                        .map { TelegramIngestionService.normalizeHandleOrId(it) }
                        .filter { it.isNotBlank() }
                        .distinct()
                        .forEach { handle ->
                            tgDao.upsertSource(
                                TelegramSourceRecord(
                                    sourceId = "tg_${handle.lowercase(Locale.US)}",
                                    channelHandleOrId = handle,
                                    displayName = "@$handle",
                                    sourceType = TelegramSourceType.PUBLIC.name,
                                    connectionState = TelegramConnectionState.PUBLIC_PREVIEW.label,
                                ).toEntity(),
                            )
                        }
                }
            }.onFailure { err ->
                Log.w(TAG, "Legacy store migration warning: ${err.message}")
            }
            migratedLegacyData = true
        }
    }

    private fun isCloudEnabled(): Boolean {
        val firebaseAuth = auth
        if (forceGuestMode || db == null || firebaseAuth == null) return false
        return runCatching { firebaseAuth.currentUser != null }.getOrDefault(false)
    }

    private fun activeUidOrGuest(): String =
        runCatching { auth?.currentUser?.uid }.getOrNull() ?: AppSessionIdentity.GUEST_UID

    private fun requireCloudUserId(): String {
        return auth?.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun userDocRef(firestore: FirebaseFirestore, uid: String) =
        firestore.collection("users").document(uid)

    fun observeProfile(userId: String): Flow<UserResearchProfile?> = flow {
        val firestore = db
        if (!isCloudEnabled() || firestore == null || userId == AppSessionIdentity.GUEST_UID) {
            emitAll(localStore.observeProfile(userId))
            return@flow
        }
        val uid = requireCloudUserId()
        check(uid == userId) { "User ID mismatch." }
        val ref = userDocRef(firestore, uid)
        emitAll(
            ref.snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        UserResearchProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
                .catch {
                    emitAll(localStore.observeProfile(userId))
                },
        )
    }

    fun observePlatforms(userId: String): Flow<List<EarningPlatform>> = flow {
        ensureLegacyMigrated()
        emitAll(
            database.platformDao().observeAllPlatforms().map { entities ->
                entities.map { it.toModel() }
            },
        )
    }

    fun observeYouTubeFindings(userId: String): Flow<List<YouTubeResearchItem>> = flow {
        ensureLegacyMigrated()
        emitAll(
            database.youTubeDao().observeFindings().map { entities ->
                entities.map { it.toModel() }
            },
        )
    }

    fun observeWorkTasks(userId: String): Flow<List<AutonomousTaskItem>> = flow {
        ensureLegacyMigrated()
        emitAll(
            database.workTaskDao().observeTasks().map { entities ->
                entities.map { it.toModel() }
            },
        )
    }

    fun observeResearchRuns(userId: String): Flow<List<ResearchCycleLog>> = flow {
        ensureLegacyMigrated()
        emitAll(
            database.researchLogDao().observeLogs().map { entities ->
                entities.map { it.toModel() }
            },
        )
    }

    fun observeSearchHistory(): Flow<List<SearchHistoryRecord>> = flow {
        ensureLegacyMigrated()
        emitAll(
            database.searchHistoryDao().observeSearchHistory().map { list ->
                list.map { it.toModel() }
            },
        )
    }

    fun observeTelegramSources(): Flow<List<TelegramSourceRecord>> = flow {
        ensureLegacyMigrated()
        emitAll(
            database.telegramDao().observeSources().map { list ->
                list.map { it.toModel() }
            },
        )
    }

    fun observeTelegramPosts(): Flow<List<TelegramPostRecord>> = flow {
        ensureLegacyMigrated()
        emitAll(
            database.telegramDao().observePosts().map { list ->
                list.map { it.toModel() }
            },
        )
    }

    fun observeDashboardMetrics(): Flow<DashboardDatabaseMetrics> = flow {
        ensureLegacyMigrated()
        val platformFlow = combine(
            database.platformDao().observeTotalCount(),
            database.platformDao().observeVerifiedCount(),
            database.platformDao().observeNeedsReviewCount(),
            database.platformDao().observeHighRiskCount(),
        ) { total, verified, needsReview, highRisk ->
            intArrayOf(total, verified, needsReview, highRisk)
        }
        val activityFlow = combine(
            database.telegramDao().observeProcessedPostsCount(),
            database.searchHistoryDao().observeCompletedSearchCount(),
            database.searchHistoryDao().observeFailedSearchCount(),
            bgStateStore.configFlow,
        ) { tgProcessed, searchOk, searchFail, bgCfg ->
            DashboardDatabaseMetrics(
                telegramPostsProcessed = tgProcessed,
                searchJobsCompleted = searchOk,
                searchFailures = searchFail,
                lastSuccessfulSyncMs = maxOf(bgCfg.lastSuccessfulResearchMs, bgCfg.lastSyncMs),
                nextScheduledSyncMs = bgCfg.nextScheduledResearchMs,
            )
        }
        emitAll(
            combine(platformFlow, activityFlow) { pCounts, activity ->
                activity.copy(
                    platformsDiscovered = pCounts[0],
                    platformsSaved = pCounts[0],
                    verifiedPlatforms = pCounts[1],
                    needsReviewPlatforms = pCounts[2],
                    highRiskPlatforms = pCounts[3],
                )
            },
        )
    }

    suspend fun ensureUserProfile(
        displayName: String,
        targetRegion: String = "Pakistan",
        autoScheduleEnabled: Boolean = true,
    ): Result<Unit> {
        ensureLegacyMigrated()
        runCatching {
            localStore.ensureProfile(
                userId = activeUidOrGuest(),
                displayName = displayName,
                targetRegion = targetRegion,
                autoScheduleEnabled = autoScheduleEnabled,
            )
        }
        val firestore = db
        if (!isCloudEnabled() || firestore == null) {
            return Result.success(Unit)
        }
        var path = "users"
        return try {
            val uid = requireCloudUserId()
            val ref = userDocRef(firestore, uid)
            path = ref.path
            val existing = ref.get().await()
            if (!existing.exists()) {
                val payload = buildMap<String, Any?> {
                    put("userId", uid)
                    put("displayName", displayName.ifBlank { "Nova Researcher" }.take(120))
                    put("targetRegion", targetRegion.take(64))
                    put("autoScheduleEnabled", autoScheduleEnabled)
                    put("preferredPaymentMethods", "Payoneer, Wise, Direct Bank, Freelance Escrow")
                    put("customSearchFocus", "")
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }.filterValues { it != null }.mapValues { it.value!! }
                ref.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.success(Unit)
        }
    }

    suspend fun updateProfilePreferences(
        autoScheduleEnabled: Boolean,
        customSearchFocus: String,
        preferredPaymentMethods: String,
    ): Result<Unit> {
        localStore.updateProfilePreferences(
            userId = activeUidOrGuest(),
            autoScheduleEnabled = autoScheduleEnabled,
            customSearchFocus = customSearchFocus,
            preferredPaymentMethods = preferredPaymentMethods,
        )
        val firestore = db
        if (!isCloudEnabled() || firestore == null) {
            return Result.success(Unit)
        }
        var path = "users"
        return try {
            val uid = requireCloudUserId()
            val ref = userDocRef(firestore, uid)
            path = ref.path
            ref.update(
                mapOf(
                    "autoScheduleEnabled" to autoScheduleEnabled,
                    "customSearchFocus" to customSearchFocus.take(300),
                    "preferredPaymentMethods" to preferredPaymentMethods.take(300),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun getExistingPlatformsOnce(): Result<List<EarningPlatform>> {
        ensureLegacyMigrated()
        return runCatching {
            database.platformDao().getAllPlatformsOnce().map { it.toModel() }
        }
    }

    suspend fun getExistingYouTubeUrlsOnce(): Result<Set<String>> {
        ensureLegacyMigrated()
        return runCatching {
            database.youTubeDao().getFindingsOnce().mapNotNull { it.videoUrl.takeIf(String::isNotBlank) }.toSet()
        }
    }

    suspend fun getExistingTasksOnce(): Result<List<AutonomousTaskItem>> {
        ensureLegacyMigrated()
        return runCatching {
            database.workTaskDao().getTasksOnce().map { it.toModel() }
        }
    }

    suspend fun getTelegramSourcesOnce(): List<TelegramSourceRecord> {
        ensureLegacyMigrated()
        return database.telegramDao().getSourcesOnce().map { it.toModel() }
    }

    suspend fun saveTelegramSource(source: TelegramSourceRecord) {
        ensureLegacyMigrated()
        val cleanHandle = TelegramIngestionService.normalizeHandleOrId(source.channelHandleOrId)
        val id = source.sourceId.ifBlank { "tg_${cleanHandle.lowercase(Locale.US)}" }
        database.telegramDao().upsertSource(
            source.copy(sourceId = id, channelHandleOrId = cleanHandle).toEntity(),
        )
        syncTelegramHandlesCsvToPrefs()
    }

    suspend fun deleteTelegramSource(sourceId: String) {
        ensureLegacyMigrated()
        database.telegramDao().deleteSource(sourceId)
        syncTelegramHandlesCsvToPrefs()
    }

    suspend fun saveTelegramPosts(posts: List<TelegramPostRecord>) {
        if (posts.isEmpty()) return
        ensureLegacyMigrated()
        database.telegramDao().upsertPosts(posts.map { it.toEntity() })
    }

    suspend fun recordSearchHistory(items: List<SearchHistoryRecord>) {
        if (items.isEmpty()) return
        ensureLegacyMigrated()
        database.searchHistoryDao().insertAll(items.map { it.toEntity() })
    }

    private suspend fun syncTelegramHandlesCsvToPrefs() {
        val csv = database.telegramDao().getSourcesOnce()
            .map { it.channelHandleOrId }
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(",")
        val cfg = bgStateStore.getConfig()
        bgStateStore.saveSettings(
            wifiOnly = cfg.wifiOnlyResearch,
            telegramChannels = csv,
            backendSchedulerUrl = cfg.backendSchedulerUrl,
            researchIntervalHours = cfg.researchIntervalHours,
            failureNotificationsEnabled = cfg.failureNotificationsEnabled,
        )
    }

    suspend fun updatePlatformStatus(
        platformId: String,
        newLifecycleStatus: PlatformLifecycleStatus,
    ): Result<Unit> = runCatching {
        ensureLegacyMigrated()
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val (approval, risk, verif) = when (newLifecycleStatus) {
            PlatformLifecycleStatus.VERIFIED -> Triple(
                ApprovalStatus.APPROVED.name,
                RiskClassification.VERIFIED.name,
                RiskClassification.VERIFIED.name,
            )
            PlatformLifecycleStatus.HIGH_RISK -> Triple(
                ApprovalStatus.REJECTED_SCAM.name,
                RiskClassification.HIGH_RISK.name,
                RiskClassification.HIGH_RISK.name,
            )
            PlatformLifecycleStatus.SUSPICIOUS -> Triple(
                ApprovalStatus.REJECTED_SCAM.name,
                RiskClassification.SUSPICIOUS.name,
                RiskClassification.SUSPICIOUS.name,
            )
            PlatformLifecycleStatus.ARCHIVED -> Triple(
                ApprovalStatus.PENDING_REVIEW.name,
                RiskClassification.NEEDS_REVIEW.name,
                RiskClassification.NEEDS_REVIEW.name,
            )
            PlatformLifecycleStatus.NEW_NEEDS_REVIEW, PlatformLifecycleStatus.NEEDS_REVIEW -> Triple(
                ApprovalStatus.PENDING_REVIEW.name,
                RiskClassification.NEEDS_REVIEW.name,
                RiskClassification.NEEDS_REVIEW.name,
            )
        }
        database.platformDao().updatePlatformStatuses(
            platformId = platformId,
            status = newLifecycleStatus.label,
            approvalStatus = approval,
            riskLevel = risk,
            verificationStatus = verif,
            lastVerified = today,
        )
    }

    suspend fun saveOrUpdatePlatform(platform: EarningPlatform): Result<String> =
        saveOrUpdatePlatformWithResult(platform).map { it.first }

    suspend fun saveOrUpdatePlatformWithResult(platform: EarningPlatform): Result<Pair<String, Boolean>> {
        ensureLegacyMigrated()
        val uid = activeUidOrGuest()
        val normUrl = UrlNormalizer.normalizeUrl(platform.officialWebsite)
        val normName = UrlNormalizer.normalizePlatformName(platform.platformName)

        // Duplicate prevention via normalized URL OR normalized name
        val existingByUrl = if (normUrl.isNotBlank()) database.platformDao().findByNormalizedUrl(normUrl) else null
        val existingByName = if (existingByUrl == null && normName.isNotBlank()) {
            database.platformDao().findByNormalizedName(normName)
        } else {
            null
        }
        val existingEntity = existingByUrl ?: existingByName
        val isNew = existingEntity == null

        val docId = existingEntity?.platformId
            ?: sanitizeDocumentId(platform.id.ifBlank { UrlNormalizer.stablePlatformId(platform.platformName, normUrl) })

        val mergedPlatform = if (existingEntity != null) {
            // Preserve user's explicit Archived or manually Verified status unless new finding flagged HIGH RISK
            val keepArchived = existingEntity.platformStatus == PlatformLifecycleStatus.ARCHIVED.label
            val keepUserVerified = existingEntity.platformStatus == PlatformLifecycleStatus.VERIFIED.label &&
                platform.riskLevel != RiskClassification.HIGH_RISK.name
            platform.copy(
                id = docId,
                userId = uid,
                officialWebsite = normUrl.ifBlank { platform.officialWebsite },
                normalizedUrl = normUrl,
                discoveryDate = existingEntity.discoveryDate.ifBlank { platform.discoveryDate },
                platformStatus = when {
                    keepArchived -> PlatformLifecycleStatus.ARCHIVED.label
                    keepUserVerified -> PlatformLifecycleStatus.VERIFIED.label
                    else -> platform.platformStatus
                },
                approvalStatus = when {
                    keepUserVerified -> ApprovalStatus.APPROVED.name
                    else -> platform.approvalStatus
                },
            )
        } else {
            platform.copy(
                id = docId,
                userId = uid,
                officialWebsite = normUrl.ifBlank { platform.officialWebsite },
                normalizedUrl = normUrl,
            )
        }

        database.platformDao().upsertPlatform(mergedPlatform.toEntity(docId, uid))
        runCatching { localStore.saveOrUpdatePlatform(uid, mergedPlatform, docId) }

        val firestore = db
        if (isCloudEnabled() && firestore != null) {
            val cloudUid = requireCloudUserId()
            val ref = userDocRef(firestore, cloudUid).collection("platforms").document(docId)
            runCatching {
                val existing = ref.get().await()
                if (!existing.exists()) {
                    ref.set(mergedPlatform.toCreateMap(cloudUid)).await()
                } else {
                    val updateMap = buildMap<String, Any?> {
                        put("platformName", mergedPlatform.platformName.take(140))
                        put("officialWebsite", mergedPlatform.officialWebsite.take(500))
                        put("androidAppLink", mergedPlatform.androidAppLink?.take(500))
                        put("countryAvailability", mergedPlatform.countryAvailability.take(300))
                        put("availableInPakistan", mergedPlatform.availableInPakistan)
                        put("registrationRequirements", mergedPlatform.registrationRequirements.take(1000))
                        put("availableTasks", mergedPlatform.availableTasks.take(1000))
                        put("freeStatus", mergedPlatform.freeStatus)
                        put("zeroJoiningFee", mergedPlatform.zeroJoiningFee)
                        put("noDepositRequired", mergedPlatform.noDepositRequired)
                        put("estimatedTaskTime", mergedPlatform.estimatedTaskTime.take(200))
                        put("advertisedReward", mergedPlatform.advertisedReward.take(300))
                        put("actualPaymentEvidence", mergedPlatform.actualPaymentEvidence.take(1000))
                        put("minimumWithdrawal", mergedPlatform.minimumWithdrawal.take(200))
                        put("supportedPaymentMethods", mergedPlatform.supportedPaymentMethods.take(400))
                        put("accountRestrictions", mergedPlatform.accountRestrictions.take(500))
                        put("automationPolicy", mergedPlatform.automationPolicy.take(500))
                        put("riskScore", mergedPlatform.riskScore.coerceIn(0L, 100L))
                        put("opportunityScore", mergedPlatform.opportunityScore.coerceIn(0L, 100L))
                        put("approvalStatus", ApprovalStatus.fromRaw(mergedPlatform.approvalStatus).name)
                        put("rejectionReason", mergedPlatform.rejectionReason?.take(600))
                        put("researchSourceLinks", mergedPlatform.researchSourceLinks.take(1200))
                        put("lastVerificationDate", mergedPlatform.lastVerificationDate.take(64))
                        put("urduSummary", mergedPlatform.urduSummary.take(2000))
                        put("updatedAt", FieldValue.serverTimestamp())
                    }.filterValues { it != null }.mapValues { it.value!! }
                    ref.update(updateMap).await()
                }
            }.onFailure { err ->
                Log.w(TAG, "Firestore sync failed for platform $docId (saved locally in Room): ${err.message}")
            }
        }

        return Result.success(docId to isNew)
    }

    suspend fun saveYouTubeFinding(item: YouTubeResearchItem): Result<String> {
        ensureLegacyMigrated()
        val uid = activeUidOrGuest()
        val docId = sanitizeDocumentId(item.id.ifBlank { item.videoUrl.substringAfterLast("v=").take(32) + "_" + item.platformName })
        database.youTubeDao().upsertFinding(item.toEntity(docId, uid))
        runCatching { localStore.saveYouTubeFinding(uid, item, docId) }

        val firestore = db
        if (isCloudEnabled() && firestore != null) {
            runCatching {
                val cloudUid = requireCloudUserId()
                val ref = userDocRef(firestore, cloudUid).collection("youtubeFindings").document(docId)
                val existing = ref.get().await()
                if (!existing.exists()) {
                    ref.set(item.toCreateMap(cloudUid)).await()
                } else {
                    ref.update(
                        mapOf(
                            "videoTitle" to item.videoTitle.take(300),
                            "channelName" to item.channelName.take(160),
                            "platformName" to item.platformName.take(140),
                            "officialWebsite" to item.officialWebsite.take(500),
                            "registrationRequirements" to item.registrationRequirements.take(1000),
                            "tasksAndPaymentConditions" to item.tasksAndPaymentConditions.take(1200),
                            "claimsNeedingVerification" to item.claimsNeedingVerification.take(1200),
                            "urduExplanation" to item.urduExplanation.take(2500),
                            "verificationStatus" to item.verificationStatus,
                            "transcriptAnalyzed" to item.transcriptAnalyzed,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    ).await()
                }
            }.onFailure { err ->
                Log.w(TAG, "Firestore YouTube sync warning: ${err.message}")
            }
        }
        return Result.success(docId)
    }

    suspend fun createWorkTask(task: AutonomousTaskItem): Result<String> {
        ensureLegacyMigrated()
        val uid = activeUidOrGuest()
        val docId = sanitizeDocumentId(task.id.ifBlank { "${task.platformId}_${task.taskTitle}" })
        if (database.workTaskDao().findById(docId) == null) {
            database.workTaskDao().upsertTask(task.toEntity(docId, uid))
        }
        runCatching { localStore.createWorkTask(uid, task, docId) }

        val firestore = db
        if (isCloudEnabled() && firestore != null) {
            runCatching {
                val cloudUid = requireCloudUserId()
                val ref = userDocRef(firestore, cloudUid).collection("workTasks").document(docId)
                val existing = ref.get().await()
                if (!existing.exists()) {
                    ref.set(task.toCreateMap(cloudUid)).await()
                }
            }.onFailure { err ->
                Log.w(TAG, "Firestore workTask sync warning: ${err.message}")
            }
        }
        return Result.success(docId)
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
    ): Result<Unit> {
        ensureLegacyMigrated()
        require(taskId.isNotBlank()) { "Task ID must not be blank." }
        val old = database.workTaskDao().findById(taskId)
        if (old != null) {
            database.workTaskDao().upsertTask(
                old.copy(
                    status = status.name,
                    aiPrepOutput = aiPrepOutput?.take(4000) ?: old.aiPrepOutput,
                    verifiedRewardUsd = verifiedRewardUsd?.coerceIn(0.0, 100000.0) ?: old.verifiedRewardUsd,
                    failureReason = failureReason?.take(500) ?: old.failureReason,
                    startTimeMs = startTimeMs?.coerceAtLeast(0L) ?: old.startTimeMs,
                    completionTimeMs = completionTimeMs?.coerceAtLeast(0L) ?: old.completionTimeMs,
                    retryCount = retryCount?.coerceIn(0L, 50L) ?: old.retryCount,
                    errorDetails = errorDetails?.take(800) ?: old.errorDetails,
                    verificationResult = verificationResult?.take(800) ?: old.verificationResult,
                    updatedAtMs = System.currentTimeMillis(),
                ),
            )
        }
        runCatching {
            localStore.updateWorkTaskStatus(
                taskId = taskId,
                status = status,
                aiPrepOutput = aiPrepOutput,
                verifiedRewardUsd = verifiedRewardUsd,
                failureReason = failureReason,
                startTimeMs = startTimeMs,
                completionTimeMs = completionTimeMs,
                retryCount = retryCount,
                errorDetails = errorDetails,
                verificationResult = verificationResult,
            )
        }

        val firestore = db
        if (isCloudEnabled() && firestore != null) {
            runCatching {
                val cloudUid = requireCloudUserId()
                val ref = userDocRef(firestore, cloudUid).collection("workTasks").document(taskId)
                val updates = buildMap<String, Any?> {
                    put("status", status.name)
                    if (aiPrepOutput != null) put("aiPrepOutput", aiPrepOutput.take(4000))
                    if (verifiedRewardUsd != null) put("verifiedRewardUsd", verifiedRewardUsd.coerceIn(0.0, 100000.0))
                    if (failureReason != null) put("failureReason", failureReason.take(500))
                    if (startTimeMs != null) put("startTimeMs", startTimeMs.coerceAtLeast(0L))
                    if (completionTimeMs != null) put("completionTimeMs", completionTimeMs.coerceAtLeast(0L))
                    if (retryCount != null) put("retryCount", retryCount.coerceIn(0L, 50L))
                    if (errorDetails != null) put("errorDetails", errorDetails.take(800))
                    if (verificationResult != null) put("verificationResult", verificationResult.take(800))
                    put("updatedAt", FieldValue.serverTimestamp())
                }.filterValues { it != null }.mapValues { it.value!! }
                ref.update(updates).await()
            }
        }
        return Result.success(Unit)
    }

    suspend fun recordResearchRun(log: ResearchCycleLog): Result<String> {
        ensureLegacyMigrated()
        val uid = activeUidOrGuest()
        val runId = log.id.ifBlank { "run_${System.currentTimeMillis()}" }
        database.researchLogDao().insertLog(log.toEntity(runId, uid))
        runCatching { localStore.recordResearchRun(uid, log.copy(id = runId)) }

        val firestore = db
        if (isCloudEnabled() && firestore != null) {
            runCatching {
                val cloudUid = requireCloudUserId()
                val ref = userDocRef(firestore, cloudUid).collection("researchRuns").document(runId)
                ref.set(log.toCreateMap(cloudUid)).await()
            }
        }
        return Result.success(runId)
    }

    private fun sanitizeDocumentId(raw: String): String {
        val cleaned = raw.lowercase()
            .replace(Regex("[^a-z0-9_\\-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .take(96)
        return if (cleaned.isNotBlank()) cleaned else "item_${System.currentTimeMillis()}"
    }

    private fun unwrapAndThrow(
        error: Throwable,
        operationType: OperationType,
        path: String,
        expectedUid: String,
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth?.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    companion object {
        private const val TAG = "ResearchRepo"
    }
}
