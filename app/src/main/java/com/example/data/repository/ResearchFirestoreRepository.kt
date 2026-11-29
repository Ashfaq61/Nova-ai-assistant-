package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.local.AppSessionIdentity
import com.example.data.local.LocalResearchStore
import com.example.data.model.ApprovalStatus
import com.example.data.model.AutonomousTaskItem
import com.example.data.model.EarningPlatform
import com.example.data.model.ResearchCycleLog
import com.example.data.model.UserResearchProfile
import com.example.data.model.WorkTaskStatus
import com.example.data.model.YouTubeResearchItem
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
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class ResearchFirestoreRepository(
    context: Context,
    private val forceGuestMode: Boolean = false,
) {
    private val appContext: Context = context.applicationContext
    private val localStore: LocalResearchStore = LocalResearchStore(appContext)

    private val auth: FirebaseAuth? = if (forceGuestMode) {
        null
    } else {
        try {
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                FirebaseApp.initializeApp(appContext)
            }
            if (FirebaseApp.getApps(appContext).isEmpty()) null else Firebase.auth
        } catch (t: Throwable) {
            Log.e(TAG, "FirebaseAuth unavailable; using local research DataStore", t)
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
            Log.e(TAG, "FirebaseFirestore unavailable; using local research DataStore", t)
            null
        }
    }

    private fun isCloudEnabled(): Boolean {
        val firebaseAuth = auth
        if (forceGuestMode || db == null || firebaseAuth == null) return false
        return runCatching { firebaseAuth.currentUser != null }.getOrDefault(false)
    }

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
                .catch { error ->
                    unwrapAndThrow(error, OperationType.GET, ref.path, uid)
                },
        )
    }

    fun observePlatforms(userId: String): Flow<List<EarningPlatform>> = flow {
        val firestore = db
        if (!isCloudEnabled() || firestore == null || userId == AppSessionIdentity.GUEST_UID) {
            emitAll(localStore.observePlatforms())
            return@flow
        }
        val uid = requireCloudUserId()
        check(uid == userId) { "User ID mismatch." }
        val path = "users/$uid/platforms"
        emitAll(
            userDocRef(firestore, uid).collection("platforms")
                .orderBy("opportunityScore", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        EarningPlatform::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
                .catch { error ->
                    unwrapAndThrow(error, OperationType.LIST, path, uid)
                },
        )
    }

    fun observeYouTubeFindings(userId: String): Flow<List<YouTubeResearchItem>> = flow {
        val firestore = db
        if (!isCloudEnabled() || firestore == null || userId == AppSessionIdentity.GUEST_UID) {
            emitAll(localStore.observeYouTubeFindings())
            return@flow
        }
        val uid = requireCloudUserId()
        check(uid == userId) { "User ID mismatch." }
        val path = "users/$uid/youtubeFindings"
        emitAll(
            userDocRef(firestore, uid).collection("youtubeFindings")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        YouTubeResearchItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
                .catch { error ->
                    unwrapAndThrow(error, OperationType.LIST, path, uid)
                },
        )
    }

    fun observeWorkTasks(userId: String): Flow<List<AutonomousTaskItem>> = flow {
        val firestore = db
        if (!isCloudEnabled() || firestore == null || userId == AppSessionIdentity.GUEST_UID) {
            emitAll(localStore.observeWorkTasks())
            return@flow
        }
        val uid = requireCloudUserId()
        check(uid == userId) { "User ID mismatch." }
        val path = "users/$uid/workTasks"
        emitAll(
            userDocRef(firestore, uid).collection("workTasks")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AutonomousTaskItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
                .catch { error ->
                    unwrapAndThrow(error, OperationType.LIST, path, uid)
                },
        )
    }

    fun observeResearchRuns(userId: String): Flow<List<ResearchCycleLog>> = flow {
        val firestore = db
        if (!isCloudEnabled() || firestore == null || userId == AppSessionIdentity.GUEST_UID) {
            emitAll(localStore.observeResearchRuns())
            return@flow
        }
        val uid = requireCloudUserId()
        check(uid == userId) { "User ID mismatch." }
        val path = "users/$uid/researchRuns"
        emitAll(
            userDocRef(firestore, uid).collection("researchRuns")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(30)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ResearchCycleLog::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
                .catch { error ->
                    unwrapAndThrow(error, OperationType.LIST, path, uid)
                },
        )
    }

    suspend fun ensureUserProfile(
        displayName: String,
        targetRegion: String = "Pakistan",
        autoScheduleEnabled: Boolean = true,
    ): Result<Unit> {
        val firestore = db
        if (!isCloudEnabled() || firestore == null) {
            return runCatching {
                localStore.ensureProfile(
                    userId = AppSessionIdentity.GUEST_UID,
                    displayName = displayName,
                    targetRegion = targetRegion,
                    autoScheduleEnabled = autoScheduleEnabled,
                )
            }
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
            Result.failure(e)
        }
    }

    suspend fun updateProfilePreferences(
        autoScheduleEnabled: Boolean,
        customSearchFocus: String,
        preferredPaymentMethods: String,
    ): Result<Unit> {
        val firestore = db
        if (!isCloudEnabled() || firestore == null) {
            return runCatching {
                localStore.updateProfilePreferences(
                    userId = AppSessionIdentity.GUEST_UID,
                    autoScheduleEnabled = autoScheduleEnabled,
                    customSearchFocus = customSearchFocus,
                    preferredPaymentMethods = preferredPaymentMethods,
                )
            }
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
        val firestore = db
        if (!isCloudEnabled() || firestore == null) {
            return runCatching { localStore.getPlatformsOnce() }
        }
        var path = "users"
        return try {
            val uid = requireCloudUserId()
            path = "users/$uid/platforms"
            val snapshot = userDocRef(firestore, uid).collection("platforms").get().await()
            Result.success(
                snapshot.toObjects(
                    EarningPlatform::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun getExistingYouTubeUrlsOnce(): Result<Set<String>> {
        val firestore = db
        if (!isCloudEnabled() || firestore == null) {
            return runCatching { localStore.getYouTubeUrlsOnce() }
        }
        var path = "users"
        return try {
            val uid = requireCloudUserId()
            path = "users/$uid/youtubeFindings"
            val snapshot = userDocRef(firestore, uid).collection("youtubeFindings").get().await()
            val urls = snapshot.documents.mapNotNull { it.getString("videoUrl") }.toSet()
            Result.success(urls)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun getExistingTasksOnce(): Result<List<AutonomousTaskItem>> {
        val firestore = db
        if (!isCloudEnabled() || firestore == null) {
            return runCatching { localStore.getTasksOnce() }
        }
        var path = "users"
        return try {
            val uid = requireCloudUserId()
            path = "users/$uid/workTasks"
            val snapshot = userDocRef(firestore, uid).collection("workTasks").get().await()
            Result.success(
                snapshot.toObjects(
                    AutonomousTaskItem::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun saveOrUpdatePlatform(platform: EarningPlatform): Result<String> {
        val docId = sanitizeDocumentId(platform.id.ifBlank { platform.platformName })
        val firestore = db
        if (!isCloudEnabled() || firestore == null) {
            return runCatching {
                localStore.saveOrUpdatePlatform(AppSessionIdentity.GUEST_UID, platform, docId)
            }
        }
        var path = "users"
        return try {
            val uid = requireCloudUserId()
            val ref = userDocRef(firestore, uid).collection("platforms").document(docId)
            path = ref.path
            val existing = ref.get().await()
            if (!existing.exists()) {
                ref.set(platform.toCreateMap(uid)).await()
            } else {
                val updateMap = buildMap<String, Any?> {
                    put("platformName", platform.platformName.take(140))
                    put("officialWebsite", platform.officialWebsite.take(500))
                    put("androidAppLink", platform.androidAppLink?.take(500))
                    put("countryAvailability", platform.countryAvailability.take(300))
                    put("availableInPakistan", platform.availableInPakistan)
                    put("registrationRequirements", platform.registrationRequirements.take(1000))
                    put("availableTasks", platform.availableTasks.take(1000))
                    put("freeStatus", platform.freeStatus)
                    put("zeroJoiningFee", platform.zeroJoiningFee)
                    put("noDepositRequired", platform.noDepositRequired)
                    put("estimatedTaskTime", platform.estimatedTaskTime.take(200))
                    put("advertisedReward", platform.advertisedReward.take(300))
                    put("actualPaymentEvidence", platform.actualPaymentEvidence.take(1000))
                    put("minimumWithdrawal", platform.minimumWithdrawal.take(200))
                    put("supportedPaymentMethods", platform.supportedPaymentMethods.take(400))
                    put("accountRestrictions", platform.accountRestrictions.take(500))
                    put("automationPolicy", platform.automationPolicy.take(500))
                    put("riskScore", platform.riskScore.coerceIn(0L, 100L))
                    put("opportunityScore", platform.opportunityScore.coerceIn(0L, 100L))
                    put("approvalStatus", ApprovalStatus.fromRaw(platform.approvalStatus).name)
                    put("rejectionReason", platform.rejectionReason?.take(600))
                    put("researchSourceLinks", platform.researchSourceLinks.take(1200))
                    put("lastVerificationDate", platform.lastVerificationDate.take(64))
                    put("urduSummary", platform.urduSummary.take(2000))
                    put("updatedAt", FieldValue.serverTimestamp())
                }.filterValues { it != null }.mapValues { it.value!! }
                ref.update(updateMap).await()
            }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun saveYouTubeFinding(item: YouTubeResearchItem): Result<String> {
        val docId = sanitizeDocumentId(item.id.ifBlank { item.videoUrl.substringAfterLast("v=").take(32) + "_" + item.platformName })
        val firestore = db
        if (!isCloudEnabled() || firestore == null) {
            return runCatching {
                localStore.saveYouTubeFinding(AppSessionIdentity.GUEST_UID, item, docId)
            }
        }
        var path = "users"
        return try {
            val uid = requireCloudUserId()
            val ref = userDocRef(firestore, uid).collection("youtubeFindings").document(docId)
            path = ref.path
            val existing = ref.get().await()
            if (!existing.exists()) {
                ref.set(item.toCreateMap(uid)).await()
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
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun createWorkTask(task: AutonomousTaskItem): Result<String> {
        val docId = sanitizeDocumentId(task.id.ifBlank { "${task.platformId}_${task.taskTitle}" })
        val firestore = db
        if (!isCloudEnabled() || firestore == null) {
            return runCatching {
                localStore.createWorkTask(AppSessionIdentity.GUEST_UID, task, docId)
            }
        }
        var path = "users"
        return try {
            val uid = requireCloudUserId()
            val ref = userDocRef(firestore, uid).collection("workTasks").document(docId)
            path = ref.path
            val existing = ref.get().await()
            if (!existing.exists()) {
                ref.set(task.toCreateMap(uid)).await()
            }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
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
        val firestore = db
        if (!isCloudEnabled() || firestore == null) {
            return runCatching {
                require(taskId.isNotBlank()) { "Task ID must not be blank." }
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
        }
        var path = "users"
        return try {
            val uid = requireCloudUserId()
            require(taskId.isNotBlank()) { "Task ID must not be blank." }
            val ref = userDocRef(firestore, uid).collection("workTasks").document(taskId)
            path = ref.path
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
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordResearchRun(log: ResearchCycleLog): Result<String> {
        val firestore = db
        if (!isCloudEnabled() || firestore == null) {
            return runCatching {
                localStore.recordResearchRun(AppSessionIdentity.GUEST_UID, log)
            }
        }
        var path = "users"
        return try {
            val uid = requireCloudUserId()
            val ref = userDocRef(firestore, uid).collection("researchRuns").document()
            path = ref.path
            ref.set(log.toCreateMap(uid)).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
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
