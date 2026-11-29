package com.example.gaming.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.gaming.model.GameCatalogItem
import com.example.gaming.model.GameCategory
import com.example.gaming.model.GameMemoryProfile
import com.example.gaming.model.GameOutcome
import com.example.gaming.model.GameSessionMode
import com.example.gaming.model.GameSessionRecord
import com.example.gaming.model.QaSupportStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.localGamingDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "nova_local_gaming_store",
)

class LocalGamingStore(private val context: Context) {

    private val appContext = context.applicationContext

    private object Keys {
        val GAMES_JSON = stringPreferencesKey("guest_games_json")
        val MEMORIES_JSON = stringPreferencesKey("guest_game_memories_json")
        val SESSIONS_JSON = stringPreferencesKey("guest_game_sessions_json")
    }

    private fun safeDataFlow(): Flow<Preferences> = appContext.localGamingDataStore.data
        .catch { emit(emptyPreferences()) }

    fun observeGames(): Flow<List<GameCatalogItem>> = safeDataFlow().map { prefs ->
        decodeGames(prefs[Keys.GAMES_JSON]).sortedByDescending { it.compatibilityScore }
    }

    fun observeGameMemories(): Flow<List<GameMemoryProfile>> = safeDataFlow().map { prefs ->
        decodeMemories(prefs[Keys.MEMORIES_JSON]).reversed()
    }

    fun observeGameSessions(): Flow<List<GameSessionRecord>> = safeDataFlow().map { prefs ->
        decodeSessions(prefs[Keys.SESSIONS_JSON]).takeLast(100).reversed()
    }

    suspend fun getGamesOnce(): List<GameCatalogItem> {
        val prefs = safeDataFlow().first()
        return decodeGames(prefs[Keys.GAMES_JSON]).sortedByDescending { it.compatibilityScore }
    }

    suspend fun getGameMemoryOnce(cleanGameId: String): GameMemoryProfile? {
        val prefs = safeDataFlow().first()
        return decodeMemories(prefs[Keys.MEMORIES_JSON]).firstOrNull {
            it.gameId == cleanGameId || it.id == cleanGameId
        }
    }

    suspend fun saveOrUpdateGame(uid: String, item: GameCatalogItem, docId: String): String {
        appContext.localGamingDataStore.edit { prefs ->
            val current = decodeGames(prefs[Keys.GAMES_JSON]).toMutableList()
            val normalized = item.copy(
                id = docId,
                userId = uid,
                category = GameCategory.fromRaw(item.category).name,
                qaStatus = QaSupportStatus.fromRaw(item.qaStatus).name,
                compatibilityScore = item.compatibilityScore.coerceIn(0L, 100L),
            )
            val idx = current.indexOfFirst { it.id == docId }
            if (idx >= 0) {
                current[idx] = normalized
            } else {
                current.add(normalized)
            }
            prefs[Keys.GAMES_JSON] = encodeGames(current)
        }
        return docId
    }

    suspend fun upsertGameMemory(uid: String, profile: GameMemoryProfile, cleanGameId: String): String {
        appContext.localGamingDataStore.edit { prefs ->
            val current = decodeMemories(prefs[Keys.MEMORIES_JSON]).toMutableList()
            val normalized = profile.copy(
                id = cleanGameId,
                userId = uid,
                gameId = cleanGameId,
            )
            val idx = current.indexOfFirst { it.gameId == cleanGameId || it.id == cleanGameId }
            if (idx >= 0) {
                current[idx] = normalized
            } else {
                current.add(normalized)
            }
            prefs[Keys.MEMORIES_JSON] = encodeMemories(current)
        }
        return cleanGameId
    }

    suspend fun recordGameSession(uid: String, session: GameSessionRecord, cleanGameId: String): String {
        val sessionId = session.id.ifBlank { "local_sess_${System.currentTimeMillis()}" }
        appContext.localGamingDataStore.edit { prefs ->
            val current = decodeSessions(prefs[Keys.SESSIONS_JSON]).toMutableList()
            val normalized = session.copy(
                id = sessionId,
                userId = uid,
                gameId = cleanGameId,
                mode = GameSessionMode.fromRaw(session.mode).name,
                outcome = GameOutcome.fromRaw(session.outcome).name,
            )
            current.add(normalized)
            val trimmed = if (current.size > 150) current.takeLast(150) else current
            prefs[Keys.SESSIONS_JSON] = encodeSessions(trimmed)
        }
        return sessionId
    }

    private fun encodeGames(items: List<GameCatalogItem>): String = JSONArray().apply {
        items.forEach { g ->
            put(
                JSONObject().apply {
                    put("id", g.id)
                    put("userId", g.userId)
                    put("gameName", g.gameName)
                    put("packageOrUrl", g.packageOrUrl)
                    put("sourceType", g.sourceType)
                    put("category", g.category)
                    put("rulesSummary", g.rulesSummary)
                    put("supportedControls", g.supportedControls)
                    put("androidCompatible", g.androidCompatible)
                    put("automationPermission", g.automationPermission)
                    put("hasDemoMode", g.hasDemoMode)
                    put("compatibilityScore", g.compatibilityScore)
                    put("qaStatus", g.qaStatus)
                    put("qaPassedChecks", g.qaPassedChecks)
                    put("qaTotalChecks", g.qaTotalChecks)
                    put("aiEngineName", g.aiEngineName)
                    put("moduleVersion", g.moduleVersion)
                    put("marketplaceInstalled", g.marketplaceInstalled)
                    put("pakistanEligible", g.pakistanEligible)
                    put("rewardConditions", g.rewardConditions)
                },
            )
        }
    }.toString()

    private fun decodeGames(raw: String?): List<GameCatalogItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        GameCatalogItem(
                            id = o.optString("id"),
                            userId = o.optString("userId"),
                            gameName = o.optString("gameName"),
                            packageOrUrl = o.optString("packageOrUrl"),
                            sourceType = o.optString("sourceType", "BUILTIN_ADAPTER"),
                            category = o.optString("category", GameCategory.PUZZLE.name),
                            rulesSummary = o.optString("rulesSummary"),
                            supportedControls = o.optString("supportedControls"),
                            androidCompatible = o.optBoolean("androidCompatible", true),
                            automationPermission = o.optString("automationPermission", "SANDBOX_ONLY"),
                            hasDemoMode = o.optBoolean("hasDemoMode", true),
                            compatibilityScore = o.optLong("compatibilityScore"),
                            qaStatus = o.optString("qaStatus", QaSupportStatus.ANALYSIS_ONLY.name),
                            qaPassedChecks = o.optLong("qaPassedChecks"),
                            qaTotalChecks = o.optLong("qaTotalChecks", 9L),
                            aiEngineName = o.optString("aiEngineName"),
                            moduleVersion = o.optString("moduleVersion", "1.0.0"),
                            marketplaceInstalled = o.optBoolean("marketplaceInstalled", true),
                            pakistanEligible = o.optBoolean("pakistanEligible", true),
                            rewardConditions = o.optString("rewardConditions"),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeMemories(items: List<GameMemoryProfile>): String = JSONArray().apply {
        items.forEach { m ->
            put(
                JSONObject().apply {
                    put("id", m.id)
                    put("userId", m.userId)
                    put("gameId", m.gameId)
                    put("gameName", m.gameName)
                    put("rulesNotes", m.rulesNotes)
                    put("controlMapping", m.controlMapping)
                    put("activeStrategyName", m.activeStrategyName)
                    put("successfulStrategies", m.successfulStrategies)
                    put("failedStrategies", m.failedStrategies)
                    put("modelVersion", m.modelVersion)
                    put("gamesPlayed", m.gamesPlayed)
                    put("gamesCompleted", m.gamesCompleted)
                    put("bestScore", m.bestScore)
                    put("averageScore", m.averageScore)
                    put("totalDurationMs", m.totalDurationMs)
                    put("mistakeCount", m.mistakeCount)
                    put("learningStatus", m.learningStatus)
                },
            )
        }
    }.toString()

    private fun decodeMemories(raw: String?): List<GameMemoryProfile> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        GameMemoryProfile(
                            id = o.optString("id"),
                            userId = o.optString("userId"),
                            gameId = o.optString("gameId"),
                            gameName = o.optString("gameName"),
                            rulesNotes = o.optString("rulesNotes"),
                            controlMapping = o.optString("controlMapping"),
                            activeStrategyName = o.optString("activeStrategyName"),
                            successfulStrategies = o.optString("successfulStrategies"),
                            failedStrategies = o.optString("failedStrategies"),
                            modelVersion = o.optString("modelVersion", "v1.0"),
                            gamesPlayed = o.optLong("gamesPlayed"),
                            gamesCompleted = o.optLong("gamesCompleted"),
                            bestScore = o.optDouble("bestScore", 0.0),
                            averageScore = o.optDouble("averageScore", 0.0),
                            totalDurationMs = o.optLong("totalDurationMs"),
                            mistakeCount = o.optLong("mistakeCount"),
                            learningStatus = o.optString("learningStatus", "Initialized"),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeSessions(items: List<GameSessionRecord>): String = JSONArray().apply {
        items.forEach { s ->
            put(
                JSONObject().apply {
                    put("id", s.id)
                    put("userId", s.userId)
                    put("gameId", s.gameId)
                    put("gameName", s.gameName)
                    put("category", s.category)
                    put("mode", s.mode)
                    put("strategyUsed", s.strategyUsed)
                    put("outcome", s.outcome)
                    put("score", s.score)
                    put("actionsTaken", s.actionsTaken)
                    put("mistakesCount", s.mistakesCount)
                    put("durationMs", s.durationMs)
                    put("verificationNote", s.verificationNote)
                },
            )
        }
    }.toString()

    private fun decodeSessions(raw: String?): List<GameSessionRecord> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        GameSessionRecord(
                            id = o.optString("id"),
                            userId = o.optString("userId"),
                            gameId = o.optString("gameId"),
                            gameName = o.optString("gameName"),
                            category = o.optString("category", GameCategory.PUZZLE.name),
                            mode = o.optString("mode", GameSessionMode.AUTONOMOUS.name),
                            strategyUsed = o.optString("strategyUsed"),
                            outcome = o.optString("outcome", GameOutcome.COMPLETED.name),
                            score = o.optDouble("score", 0.0),
                            actionsTaken = o.optLong("actionsTaken"),
                            mistakesCount = o.optLong("mistakesCount"),
                            durationMs = o.optLong("durationMs"),
                            verificationNote = o.optString("verificationNote"),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
