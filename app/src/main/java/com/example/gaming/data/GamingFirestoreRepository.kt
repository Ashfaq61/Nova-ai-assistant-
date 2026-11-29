package com.example.gaming.data

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.local.AppSessionIdentity
import com.example.data.repository.OperationType
import com.example.data.repository.handleFirestoreError
import com.example.gaming.model.GameCatalogItem
import com.example.gaming.model.GameCategory
import com.example.gaming.model.GameMemoryProfile
import com.example.gaming.model.GameOutcome
import com.example.gaming.model.GameSessionMode
import com.example.gaming.model.GameSessionRecord
import com.example.gaming.model.QaSupportStatus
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

class GamingFirestoreRepository(
    context: Context,
    private val forceGuestMode: Boolean = false,
) {
    private val appContext: Context = context.applicationContext
    private val localStore: LocalGamingStore = LocalGamingStore(appContext)

    private val auth: FirebaseAuth? = if (forceGuestMode) {
        null
    } else {
        try {
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                FirebaseApp.initializeApp(appContext)
            }
            if (FirebaseApp.getApps(appContext).isEmpty()) null else Firebase.auth
        } catch (t: Throwable) {
            Log.e(TAG, "FirebaseAuth unavailable; using local gaming DataStore", t)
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
            Log.e(TAG, "FirebaseFirestore unavailable; using local gaming DataStore", t)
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
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore gaming records.")
    }

    private fun userDocRef(firestore: FirebaseFirestore, uid: String) =
        firestore.collection("users").document(uid)

    fun observeGames(userId: String): Flow<List<GameCatalogItem>> = flow {
        val firestore = db
        if (!isCloudEnabled() || firestore == null || userId == AppSessionIdentity.GUEST_UID) {
            emitAll(localStore.observeGames())
            return@flow
        }
        val uid = requireCloudUserId()
        check(uid == userId) { "User ID mismatch." }
        val path = "users/$uid/games"
        emitAll(
            userDocRef(firestore, uid).collection("games")
                .orderBy("compatibilityScore", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        GameCatalogItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
                .catch { error ->
                    unwrapAndThrow(error, OperationType.LIST, path, uid)
                },
        )
    }

    fun observeGameMemories(userId: String): Flow<List<GameMemoryProfile>> = flow {
        val firestore = db
        if (!isCloudEnabled() || firestore == null || userId == AppSessionIdentity.GUEST_UID) {
            emitAll(localStore.observeGameMemories())
            return@flow
        }
        val uid = requireCloudUserId()
        check(uid == userId) { "User ID mismatch." }
        val path = "users/$uid/gameMemories"
        emitAll(
            userDocRef(firestore, uid).collection("gameMemories")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        GameMemoryProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
                .catch { error ->
                    unwrapAndThrow(error, OperationType.LIST, path, uid)
                },
        )
    }

    fun observeGameSessions(userId: String): Flow<List<GameSessionRecord>> = flow {
        val firestore = db
        if (!isCloudEnabled() || firestore == null || userId == AppSessionIdentity.GUEST_UID) {
            emitAll(localStore.observeGameSessions())
            return@flow
        }
        val uid = requireCloudUserId()
        check(uid == userId) { "User ID mismatch." }
        val path = "users/$uid/gameSessions"
        emitAll(
            userDocRef(firestore, uid).collection("gameSessions")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        GameSessionRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
                .catch { error ->
                    unwrapAndThrow(error, OperationType.LIST, path, uid)
                },
        )
    }

    suspend fun getGamesOnce(): Result<List<GameCatalogItem>> {
        val firestore = db
        if (!isCloudEnabled() || firestore == null) {
            return runCatching { localStore.getGamesOnce() }
        }
        var path = "users"
        return try {
            val uid = requireCloudUserId()
            path = "users/$uid/games"
            val snapshot = userDocRef(firestore, uid).collection("games").get().await()
            Result.success(
                snapshot.toObjects(
                    GameCatalogItem::class.java,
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

    suspend fun getGameMemoryOnce(gameId: String): Result<GameMemoryProfile?> {
        val cleanId = sanitizeDocumentId(gameId)
        val firestore = db
        if (!isCloudEnabled() || firestore == null) {
            return runCatching { localStore.getGameMemoryOnce(cleanId) }
        }
        var path = "users"
        return try {
            val uid = requireCloudUserId()
            val ref = userDocRef(firestore, uid).collection("gameMemories").document(cleanId)
            path = ref.path
            val snapshot = ref.get().await()
            Result.success(
                snapshot.toObject(
                    GameMemoryProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun saveOrUpdateGame(item: GameCatalogItem): Result<String> {
        val docId = sanitizeDocumentId(item.id.ifBlank { "${item.category}_${item.gameName}" })
        val firestore = db
        if (!isCloudEnabled() || firestore == null) {
            return runCatching {
                localStore.saveOrUpdateGame(AppSessionIdentity.GUEST_UID, item, docId)
            }
        }
        var path = "users"
        return try {
            val uid = requireCloudUserId()
            val ref = userDocRef(firestore, uid).collection("games").document(docId)
            path = ref.path
            val existing = ref.get().await()
            if (!existing.exists()) {
                ref.set(item.toCreateMap(uid)).await()
            } else {
                ref.update(
                    mapOf(
                        "gameName" to item.gameName.take(140),
                        "packageOrUrl" to item.packageOrUrl.take(500),
                        "sourceType" to item.sourceType.take(80),
                        "category" to GameCategory.fromRaw(item.category).name,
                        "rulesSummary" to item.rulesSummary.take(1500),
                        "supportedControls" to item.supportedControls.take(500),
                        "androidCompatible" to item.androidCompatible,
                        "automationPermission" to item.automationPermission.take(120),
                        "hasDemoMode" to item.hasDemoMode,
                        "compatibilityScore" to item.compatibilityScore.coerceIn(0L, 100L),
                        "qaStatus" to QaSupportStatus.fromRaw(item.qaStatus).name,
                        "qaPassedChecks" to item.qaPassedChecks.coerceIn(0L, 20L),
                        "qaTotalChecks" to item.qaTotalChecks.coerceIn(0L, 20L),
                        "aiEngineName" to item.aiEngineName.take(120),
                        "moduleVersion" to item.moduleVersion.take(40),
                        "marketplaceInstalled" to item.marketplaceInstalled,
                        "pakistanEligible" to item.pakistanEligible,
                        "rewardConditions" to item.rewardConditions.take(1000),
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

    suspend fun upsertGameMemory(profile: GameMemoryProfile): Result<String> {
        val cleanGameId = sanitizeDocumentId(profile.gameId.ifBlank { profile.id.ifBlank { profile.gameName } })
        val firestore = db
        if (!isCloudEnabled() || firestore == null) {
            return runCatching {
                localStore.upsertGameMemory(AppSessionIdentity.GUEST_UID, profile, cleanGameId)
            }
        }
        var path = "users"
        return try {
            val uid = requireCloudUserId()
            val ref = userDocRef(firestore, uid).collection("gameMemories").document(cleanGameId)
            path = ref.path
            val existing = ref.get().await()
            if (!existing.exists()) {
                ref.set(profile.copy(gameId = cleanGameId).toCreateMap(uid)).await()
            } else {
                ref.update(
                    mapOf(
                        "gameName" to profile.gameName.take(140),
                        "rulesNotes" to profile.rulesNotes.take(1500),
                        "controlMapping" to profile.controlMapping.take(500),
                        "activeStrategyName" to profile.activeStrategyName.take(160),
                        "successfulStrategies" to profile.successfulStrategies.take(2000),
                        "failedStrategies" to profile.failedStrategies.take(2000),
                        "modelVersion" to profile.modelVersion.take(64),
                        "gamesPlayed" to profile.gamesPlayed.coerceAtLeast(0L),
                        "gamesCompleted" to profile.gamesCompleted.coerceAtLeast(0L),
                        "bestScore" to profile.bestScore.coerceAtLeast(0.0),
                        "averageScore" to profile.averageScore.coerceAtLeast(0.0),
                        "totalDurationMs" to profile.totalDurationMs.coerceAtLeast(0L),
                        "mistakeCount" to profile.mistakeCount.coerceAtLeast(0L),
                        "learningStatus" to profile.learningStatus.take(80),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            }
            Result.success(cleanGameId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun recordGameSession(session: GameSessionRecord): Result<String> {
        val cleanGameId = sanitizeDocumentId(session.gameId.ifBlank { session.gameName })
        val firestore = db
        if (!isCloudEnabled() || firestore == null) {
            return runCatching {
                localStore.recordGameSession(AppSessionIdentity.GUEST_UID, session, cleanGameId)
            }
        }
        var path = "users"
        return try {
            val uid = requireCloudUserId()
            val ref = userDocRef(firestore, uid).collection("gameSessions").document()
            path = ref.path
            val normalized = session.copy(
                gameId = cleanGameId,
                mode = GameSessionMode.fromRaw(session.mode).name,
                outcome = GameOutcome.fromRaw(session.outcome).name,
            )
            ref.set(normalized.toCreateMap(uid)).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun sanitizeDocumentId(raw: String): String {
        val cleaned = raw.lowercase()
            .replace(Regex("[^a-z0-9_\\-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .take(96)
        return if (cleaned.isNotBlank()) cleaned else "game_${System.currentTimeMillis()}"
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
        private const val TAG = "GamingRepo"
    }
}
