package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.researchCredentialsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "nova_research_credentials",
)

data class ResearchCredentialsConfig(
    val hasTelegramBotToken: Boolean = false,
    val hasGoogleSearchKey: Boolean = false,
    val googleSearchCx: String = "",
    val hasYouTubeApiKey: Boolean = false,
    val youtubeOAuthClientId: String = "",
    val hasGeminiApiKey: Boolean = false,
    val hasBackendBearerToken: Boolean = false,
    val researchIntervalHours: Int = 24,
)

class ResearchCredentialsStore(
    private val context: Context,
    private val cryptoTokenManager: CryptoTokenManager = CryptoTokenManager(),
) {
    private val appContext = context.applicationContext

    private object Keys {
        val ENC_TELEGRAM_BOT_TOKEN = stringPreferencesKey("enc_telegram_bot_token")
        val ENC_GOOGLE_SEARCH_KEY = stringPreferencesKey("enc_google_search_key")
        val GOOGLE_SEARCH_CX = stringPreferencesKey("google_search_cx")
        val ENC_YOUTUBE_API_KEY = stringPreferencesKey("enc_youtube_api_key")
        val YOUTUBE_OAUTH_CLIENT_ID = stringPreferencesKey("youtube_oauth_client_id")
        val ENC_GEMINI_API_KEY = stringPreferencesKey("enc_gemini_api_key")
        val ENC_BACKEND_BEARER_TOKEN = stringPreferencesKey("enc_backend_bearer_token")
        val RESEARCH_INTERVAL_HOURS = intPreferencesKey("research_interval_hours")
    }

    val configFlow: Flow<ResearchCredentialsConfig> = appContext.researchCredentialsDataStore.data
        .catch { emit(emptyPreferences()) }
        .map { prefs ->
            ResearchCredentialsConfig(
                hasTelegramBotToken = !prefs[Keys.ENC_TELEGRAM_BOT_TOKEN].isNullOrBlank(),
                hasGoogleSearchKey = !prefs[Keys.ENC_GOOGLE_SEARCH_KEY].isNullOrBlank(),
                googleSearchCx = prefs[Keys.GOOGLE_SEARCH_CX].orEmpty(),
                hasYouTubeApiKey = !prefs[Keys.ENC_YOUTUBE_API_KEY].isNullOrBlank(),
                youtubeOAuthClientId = prefs[Keys.YOUTUBE_OAUTH_CLIENT_ID].orEmpty(),
                hasGeminiApiKey = !prefs[Keys.ENC_GEMINI_API_KEY].isNullOrBlank(),
                hasBackendBearerToken = !prefs[Keys.ENC_BACKEND_BEARER_TOKEN].isNullOrBlank(),
                researchIntervalHours = (prefs[Keys.RESEARCH_INTERVAL_HOURS] ?: 24).coerceIn(1, 168),
            )
        }

    suspend fun getConfig(): ResearchCredentialsConfig = configFlow.first()

    suspend fun saveTelegramBotToken(token: String) {
        val trimmed = token.trim()
        appContext.researchCredentialsDataStore.edit { prefs ->
            if (trimmed.isBlank()) {
                prefs.remove(Keys.ENC_TELEGRAM_BOT_TOKEN)
            } else {
                prefs[Keys.ENC_TELEGRAM_BOT_TOKEN] = encryptSafe(trimmed)
            }
        }
    }

    suspend fun getTelegramBotToken(): String? {
        val raw = appContext.researchCredentialsDataStore.data.catch { emit(emptyPreferences()) }
            .first()[Keys.ENC_TELEGRAM_BOT_TOKEN] ?: return null
        return decryptSafe(raw)
    }

    suspend fun saveSearchCredentials(googleApiKey: String, cx: String, youtubeApiKey: String) {
        appContext.researchCredentialsDataStore.edit { prefs ->
            val gKey = googleApiKey.trim()
            if (gKey.isBlank()) prefs.remove(Keys.ENC_GOOGLE_SEARCH_KEY)
            else prefs[Keys.ENC_GOOGLE_SEARCH_KEY] = encryptSafe(gKey)

            val cleanCx = cx.trim()
            if (cleanCx.isBlank()) prefs.remove(Keys.GOOGLE_SEARCH_CX)
            else prefs[Keys.GOOGLE_SEARCH_CX] = cleanCx

            val ytKey = youtubeApiKey.trim()
            if (ytKey.isBlank()) prefs.remove(Keys.ENC_YOUTUBE_API_KEY)
            else prefs[Keys.ENC_YOUTUBE_API_KEY] = encryptSafe(ytKey)
        }
    }

    suspend fun saveExtendedCredentials(
        geminiApiKey: String? = null,
        googleApiKey: String? = null,
        googleCx: String? = null,
        youtubeApiKey: String? = null,
        youtubeOAuthClientId: String? = null,
        telegramBotToken: String? = null,
        backendBearerToken: String? = null,
    ) {
        appContext.researchCredentialsDataStore.edit { prefs ->
            geminiApiKey?.let {
                val clean = it.trim()
                if (clean.isBlank()) prefs.remove(Keys.ENC_GEMINI_API_KEY)
                else prefs[Keys.ENC_GEMINI_API_KEY] = encryptSafe(clean)
            }
            googleApiKey?.let {
                val clean = it.trim()
                if (clean.isBlank()) prefs.remove(Keys.ENC_GOOGLE_SEARCH_KEY)
                else prefs[Keys.ENC_GOOGLE_SEARCH_KEY] = encryptSafe(clean)
            }
            googleCx?.let {
                val clean = it.trim()
                if (clean.isBlank()) prefs.remove(Keys.GOOGLE_SEARCH_CX)
                else prefs[Keys.GOOGLE_SEARCH_CX] = clean
            }
            youtubeApiKey?.let {
                val clean = it.trim()
                if (clean.isBlank()) prefs.remove(Keys.ENC_YOUTUBE_API_KEY)
                else prefs[Keys.ENC_YOUTUBE_API_KEY] = encryptSafe(clean)
            }
            youtubeOAuthClientId?.let {
                val clean = it.trim()
                if (clean.isBlank()) prefs.remove(Keys.YOUTUBE_OAUTH_CLIENT_ID)
                else prefs[Keys.YOUTUBE_OAUTH_CLIENT_ID] = clean
            }
            telegramBotToken?.let {
                val clean = it.trim()
                if (clean.isBlank()) prefs.remove(Keys.ENC_TELEGRAM_BOT_TOKEN)
                else prefs[Keys.ENC_TELEGRAM_BOT_TOKEN] = encryptSafe(clean)
            }
            backendBearerToken?.let {
                val clean = it.trim()
                if (clean.isBlank()) prefs.remove(Keys.ENC_BACKEND_BEARER_TOKEN)
                else prefs[Keys.ENC_BACKEND_BEARER_TOKEN] = encryptSafe(clean)
            }
        }
    }

    suspend fun getGoogleSearchCredentials(): Pair<String, String>? {
        val prefs = appContext.researchCredentialsDataStore.data.catch { emit(emptyPreferences()) }.first()
        val encKey = prefs[Keys.ENC_GOOGLE_SEARCH_KEY] ?: return null
        val cx = prefs[Keys.GOOGLE_SEARCH_CX].orEmpty()
        val key = decryptSafe(encKey) ?: return null
        if (key.isBlank() || cx.isBlank()) return null
        return key to cx
    }

    suspend fun getYouTubeApiKey(): String? {
        val raw = appContext.researchCredentialsDataStore.data.catch { emit(emptyPreferences()) }
            .first()[Keys.ENC_YOUTUBE_API_KEY] ?: return null
        return decryptSafe(raw)?.takeIf { it.isNotBlank() }
    }

    suspend fun getYouTubeOAuthClientId(): String {
        return appContext.researchCredentialsDataStore.data.catch { emit(emptyPreferences()) }
            .first()[Keys.YOUTUBE_OAUTH_CLIENT_ID].orEmpty()
    }

    suspend fun getGeminiApiKey(): String? {
        val raw = appContext.researchCredentialsDataStore.data.catch { emit(emptyPreferences()) }
            .first()[Keys.ENC_GEMINI_API_KEY] ?: return null
        return decryptSafe(raw)?.takeIf { it.isNotBlank() }
    }

    suspend fun getBackendBearerToken(): String? {
        val raw = appContext.researchCredentialsDataStore.data.catch { emit(emptyPreferences()) }
            .first()[Keys.ENC_BACKEND_BEARER_TOKEN] ?: return null
        return decryptSafe(raw)?.takeIf { it.isNotBlank() }
    }

    suspend fun setResearchIntervalHours(hours: Int) {
        appContext.researchCredentialsDataStore.edit { prefs ->
            prefs[Keys.RESEARCH_INTERVAL_HOURS] = hours.coerceIn(1, 168)
        }
    }

    private fun encryptSafe(plain: String): String {
        return runCatching { "ENC:" + cryptoTokenManager.encrypt(plain) }
            .getOrElse {
                // Fallback for JVM/Robolectric unit test environments without AndroidKeyStore provider
                "B64:" + android.util.Base64.encodeToString(plain.toByteArray(Charsets.UTF_8), android.util.Base64.NO_WRAP)
            }
    }

    private fun decryptSafe(stored: String): String? {
        return when {
            stored.startsWith("ENC:") -> cryptoTokenManager.decrypt(stored.removePrefix("ENC:"))
            stored.startsWith("B64:") -> runCatching {
                String(android.util.Base64.decode(stored.removePrefix("B64:"), android.util.Base64.NO_WRAP), Charsets.UTF_8)
            }.getOrNull()
            else -> cryptoTokenManager.decrypt(stored)
        }
    }
}
