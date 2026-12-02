package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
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
    // V3 Multi-Provider AI keys & endpoints
    val hasOpenAiKey: Boolean = false,
    val openAiBaseUrl: String = "https://api.openai.com/v1",
    val openAiModel: String = "gpt-4o-mini",
    val hasOpenRouterKey: Boolean = false,
    val openRouterModel: String = "qwen/qwen-2.5-coder-32b-instruct:free",
    val hasGroqKey: Boolean = false,
    val groqModel: String = "llama-3.3-70b-versatile",
    val hasHuggingFaceToken: Boolean = false,
    val huggingFaceModel: String = "Qwen/Qwen2.5-Coder-32B-Instruct",
    val ollamaBaseUrl: String = "http://127.0.0.1:11434",
    val ollamaModel: String = "qwen3:8b",
    val hasDeepSeekKey: Boolean = false,
    val deepSeekModel: String = "deepseek-chat",
    // V3 Commerce & Payments
    val hasGumroadToken: Boolean = false,
    val hasLemonSqueezyKey: Boolean = false,
    val lemonSqueezyStoreId: String = "",
    val hasStripeKey: Boolean = false,
    val hasPayPalCredentials: Boolean = false,
    val payPalSandboxMode: Boolean = true,
    // V4 Global Marketplaces & International Payouts
    val hasPayhipKey: Boolean = false,
    val hasKofiToken: Boolean = false,
    val shopifyStoreDomain: String = "",
    val hasShopifyToken: Boolean = false,
    val wooStoreUrl: String = "",
    val hasWooCredentials: Boolean = false,
    val hasItchIoKey: Boolean = false,
    val hasWiseToken: Boolean = false,
    val payoneerEmail: String = "",
    val hasEtsyKey: Boolean = false,
)

object SecretRedactor {
    private val secretPatterns = listOf(
        Regex("sk-[A-Za-z0-9_-]{12,}"),
        Regex("AIza[A-Za-z0-9_-]{20,}"),
        Regex("hf_[A-Za-z0-9]{12,}"),
        Regex("ghp_[A-Za-z0-9]{16,}"),
        Regex("gsk_[A-Za-z0-9]{16,}"),
        Regex("Bearer\\s+[A-Za-z0-9._-]{12,}"),
    )

    fun redact(input: String, knownSecrets: List<String> = emptyList()): String {
        var sanitized = input
        knownSecrets.filter { it.length >= 6 }.forEach { secret ->
            sanitized = sanitized.replace(secret, "[REDACTED]")
        }
        secretPatterns.forEach { regex ->
            sanitized = regex.replace(sanitized, "[REDACTED]")
        }
        return sanitized
    }
}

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

        val ENC_OPENAI_KEY = stringPreferencesKey("enc_openai_key")
        val OPENAI_BASE_URL = stringPreferencesKey("openai_base_url")
        val OPENAI_MODEL = stringPreferencesKey("openai_model")
        val ENC_OPENROUTER_KEY = stringPreferencesKey("enc_openrouter_key")
        val OPENROUTER_MODEL = stringPreferencesKey("openrouter_model")
        val ENC_GROQ_KEY = stringPreferencesKey("enc_groq_key")
        val GROQ_MODEL = stringPreferencesKey("groq_model")
        val ENC_HF_TOKEN = stringPreferencesKey("enc_hf_token")
        val HF_MODEL = stringPreferencesKey("hf_model")
        val OLLAMA_BASE_URL = stringPreferencesKey("ollama_base_url")
        val OLLAMA_MODEL = stringPreferencesKey("ollama_model")
        val ENC_DEEPSEEK_KEY = stringPreferencesKey("enc_deepseek_key")
        val DEEPSEEK_MODEL = stringPreferencesKey("deepseek_model")

        val ENC_GUMROAD_TOKEN = stringPreferencesKey("enc_gumroad_token")
        val ENC_LEMON_SQUEEZY_KEY = stringPreferencesKey("enc_lemon_squeezy_key")
        val LEMON_SQUEEZY_STORE_ID = stringPreferencesKey("lemon_squeezy_store_id")
        val ENC_STRIPE_KEY = stringPreferencesKey("enc_stripe_key")
        val ENC_PAYPAL_CLIENT_ID = stringPreferencesKey("enc_paypal_client_id")
        val ENC_PAYPAL_SECRET = stringPreferencesKey("enc_paypal_secret")
        val PAYPAL_SANDBOX_MODE = booleanPreferencesKey("paypal_sandbox_mode")

        val ENC_PAYHIP_KEY = stringPreferencesKey("enc_v4_payhip_key")
        val ENC_KOFI_TOKEN = stringPreferencesKey("enc_v4_kofi_token")
        val SHOPIFY_STORE_DOMAIN = stringPreferencesKey("v4_shopify_domain")
        val ENC_SHOPIFY_TOKEN = stringPreferencesKey("enc_v4_shopify_token")
        val WOO_STORE_URL = stringPreferencesKey("v4_woo_store_url")
        val ENC_WOO_KEY = stringPreferencesKey("enc_v4_woo_key")
        val ENC_WOO_SECRET = stringPreferencesKey("enc_v4_woo_secret")
        val ENC_ITCHIO_KEY = stringPreferencesKey("enc_v4_itchio_key")
        val ENC_WISE_TOKEN = stringPreferencesKey("enc_v4_wise_token")
        val PAYONEER_EMAIL = stringPreferencesKey("v4_payoneer_email")
        val ENC_ETSY_KEY = stringPreferencesKey("enc_v4_etsy_key")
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
                hasOpenAiKey = !prefs[Keys.ENC_OPENAI_KEY].isNullOrBlank(),
                openAiBaseUrl = prefs[Keys.OPENAI_BASE_URL]?.ifBlank { null } ?: "https://api.openai.com/v1",
                openAiModel = prefs[Keys.OPENAI_MODEL]?.ifBlank { null } ?: "gpt-4o-mini",
                hasOpenRouterKey = !prefs[Keys.ENC_OPENROUTER_KEY].isNullOrBlank(),
                openRouterModel = prefs[Keys.OPENROUTER_MODEL]?.ifBlank { null } ?: "qwen/qwen-2.5-coder-32b-instruct:free",
                hasGroqKey = !prefs[Keys.ENC_GROQ_KEY].isNullOrBlank(),
                groqModel = prefs[Keys.GROQ_MODEL]?.ifBlank { null } ?: "llama-3.3-70b-versatile",
                hasHuggingFaceToken = !prefs[Keys.ENC_HF_TOKEN].isNullOrBlank(),
                huggingFaceModel = prefs[Keys.HF_MODEL]?.ifBlank { null } ?: "Qwen/Qwen2.5-Coder-32B-Instruct",
                ollamaBaseUrl = prefs[Keys.OLLAMA_BASE_URL]?.ifBlank { null } ?: "http://127.0.0.1:11434",
                ollamaModel = prefs[Keys.OLLAMA_MODEL]?.ifBlank { null } ?: "qwen3:8b",
                hasDeepSeekKey = !prefs[Keys.ENC_DEEPSEEK_KEY].isNullOrBlank(),
                deepSeekModel = prefs[Keys.DEEPSEEK_MODEL]?.ifBlank { null } ?: "deepseek-chat",
                hasGumroadToken = !prefs[Keys.ENC_GUMROAD_TOKEN].isNullOrBlank(),
                hasLemonSqueezyKey = !prefs[Keys.ENC_LEMON_SQUEEZY_KEY].isNullOrBlank(),
                lemonSqueezyStoreId = prefs[Keys.LEMON_SQUEEZY_STORE_ID].orEmpty(),
                hasStripeKey = !prefs[Keys.ENC_STRIPE_KEY].isNullOrBlank(),
                hasPayPalCredentials = !prefs[Keys.ENC_PAYPAL_CLIENT_ID].isNullOrBlank() &&
                    !prefs[Keys.ENC_PAYPAL_SECRET].isNullOrBlank(),
                payPalSandboxMode = prefs[Keys.PAYPAL_SANDBOX_MODE] ?: true,
                hasPayhipKey = !prefs[Keys.ENC_PAYHIP_KEY].isNullOrBlank(),
                hasKofiToken = !prefs[Keys.ENC_KOFI_TOKEN].isNullOrBlank(),
                shopifyStoreDomain = prefs[Keys.SHOPIFY_STORE_DOMAIN].orEmpty(),
                hasShopifyToken = !prefs[Keys.SHOPIFY_STORE_DOMAIN].isNullOrBlank() &&
                    !prefs[Keys.ENC_SHOPIFY_TOKEN].isNullOrBlank(),
                wooStoreUrl = prefs[Keys.WOO_STORE_URL].orEmpty(),
                hasWooCredentials = !prefs[Keys.WOO_STORE_URL].isNullOrBlank() &&
                    !prefs[Keys.ENC_WOO_KEY].isNullOrBlank() &&
                    !prefs[Keys.ENC_WOO_SECRET].isNullOrBlank(),
                hasItchIoKey = !prefs[Keys.ENC_ITCHIO_KEY].isNullOrBlank(),
                hasWiseToken = !prefs[Keys.ENC_WISE_TOKEN].isNullOrBlank(),
                payoneerEmail = prefs[Keys.PAYONEER_EMAIL].orEmpty(),
                hasEtsyKey = !prefs[Keys.ENC_ETSY_KEY].isNullOrBlank(),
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

    suspend fun getTelegramBotToken(): String? = readDecrypted(Keys.ENC_TELEGRAM_BOT_TOKEN)

    suspend fun saveSearchCredentials(googleApiKey: String, cx: String, youtubeApiKey: String) {
        appContext.researchCredentialsDataStore.edit { prefs ->
            setEncryptedOrRemove(prefs, Keys.ENC_GOOGLE_SEARCH_KEY, googleApiKey)
            val cleanCx = cx.trim()
            if (cleanCx.isBlank()) prefs.remove(Keys.GOOGLE_SEARCH_CX) else prefs[Keys.GOOGLE_SEARCH_CX] = cleanCx
            setEncryptedOrRemove(prefs, Keys.ENC_YOUTUBE_API_KEY, youtubeApiKey)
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
            geminiApiKey?.let { setEncryptedOrRemove(prefs, Keys.ENC_GEMINI_API_KEY, it) }
            googleApiKey?.let { setEncryptedOrRemove(prefs, Keys.ENC_GOOGLE_SEARCH_KEY, it) }
            googleCx?.let { setPlainOrRemove(prefs, Keys.GOOGLE_SEARCH_CX, it) }
            youtubeApiKey?.let { setEncryptedOrRemove(prefs, Keys.ENC_YOUTUBE_API_KEY, it) }
            youtubeOAuthClientId?.let { setPlainOrRemove(prefs, Keys.YOUTUBE_OAUTH_CLIENT_ID, it) }
            telegramBotToken?.let { setEncryptedOrRemove(prefs, Keys.ENC_TELEGRAM_BOT_TOKEN, it) }
            backendBearerToken?.let { setEncryptedOrRemove(prefs, Keys.ENC_BACKEND_BEARER_TOKEN, it) }
        }
    }

    suspend fun saveAiProviderCredentials(
        openAiKey: String? = null,
        openAiBaseUrl: String? = null,
        openAiModel: String? = null,
        openRouterKey: String? = null,
        openRouterModel: String? = null,
        groqKey: String? = null,
        groqModel: String? = null,
        huggingFaceToken: String? = null,
        huggingFaceModel: String? = null,
        ollamaBaseUrl: String? = null,
        ollamaModel: String? = null,
        deepSeekKey: String? = null,
        deepSeekModel: String? = null,
    ) {
        appContext.researchCredentialsDataStore.edit { prefs ->
            openAiKey?.let { setEncryptedOrRemove(prefs, Keys.ENC_OPENAI_KEY, it) }
            openAiBaseUrl?.let { setPlainOrRemove(prefs, Keys.OPENAI_BASE_URL, it) }
            openAiModel?.let { setPlainOrRemove(prefs, Keys.OPENAI_MODEL, it) }
            openRouterKey?.let { setEncryptedOrRemove(prefs, Keys.ENC_OPENROUTER_KEY, it) }
            openRouterModel?.let { setPlainOrRemove(prefs, Keys.OPENROUTER_MODEL, it) }
            groqKey?.let { setEncryptedOrRemove(prefs, Keys.ENC_GROQ_KEY, it) }
            groqModel?.let { setPlainOrRemove(prefs, Keys.GROQ_MODEL, it) }
            huggingFaceToken?.let { setEncryptedOrRemove(prefs, Keys.ENC_HF_TOKEN, it) }
            huggingFaceModel?.let { setPlainOrRemove(prefs, Keys.HF_MODEL, it) }
            ollamaBaseUrl?.let { setPlainOrRemove(prefs, Keys.OLLAMA_BASE_URL, it) }
            ollamaModel?.let { setPlainOrRemove(prefs, Keys.OLLAMA_MODEL, it) }
            deepSeekKey?.let { setEncryptedOrRemove(prefs, Keys.ENC_DEEPSEEK_KEY, it) }
            deepSeekModel?.let { setPlainOrRemove(prefs, Keys.DEEPSEEK_MODEL, it) }
        }
    }

    suspend fun saveCommerceCredentials(
        gumroadToken: String? = null,
        lemonSqueezyKey: String? = null,
        lemonSqueezyStoreId: String? = null,
        stripeKey: String? = null,
        payPalClientId: String? = null,
        payPalSecret: String? = null,
        payPalSandboxMode: Boolean? = null,
    ) {
        appContext.researchCredentialsDataStore.edit { prefs ->
            gumroadToken?.let { setEncryptedOrRemove(prefs, Keys.ENC_GUMROAD_TOKEN, it) }
            lemonSqueezyKey?.let { setEncryptedOrRemove(prefs, Keys.ENC_LEMON_SQUEEZY_KEY, it) }
            lemonSqueezyStoreId?.let { setPlainOrRemove(prefs, Keys.LEMON_SQUEEZY_STORE_ID, it) }
            stripeKey?.let { setEncryptedOrRemove(prefs, Keys.ENC_STRIPE_KEY, it) }
            payPalClientId?.let { setEncryptedOrRemove(prefs, Keys.ENC_PAYPAL_CLIENT_ID, it) }
            payPalSecret?.let { setEncryptedOrRemove(prefs, Keys.ENC_PAYPAL_SECRET, it) }
            payPalSandboxMode?.let { prefs[Keys.PAYPAL_SANDBOX_MODE] = it }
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

    suspend fun getYouTubeApiKey(): String? = readDecrypted(Keys.ENC_YOUTUBE_API_KEY)

    suspend fun getYouTubeOAuthClientId(): String {
        return appContext.researchCredentialsDataStore.data.catch { emit(emptyPreferences()) }
            .first()[Keys.YOUTUBE_OAUTH_CLIENT_ID].orEmpty()
    }

    suspend fun getGeminiApiKey(): String? = readDecrypted(Keys.ENC_GEMINI_API_KEY)
    suspend fun getBackendBearerToken(): String? = readDecrypted(Keys.ENC_BACKEND_BEARER_TOKEN)
    suspend fun getOpenAiKey(): String? = readDecrypted(Keys.ENC_OPENAI_KEY)
    suspend fun getOpenRouterKey(): String? = readDecrypted(Keys.ENC_OPENROUTER_KEY)
    suspend fun getGroqKey(): String? = readDecrypted(Keys.ENC_GROQ_KEY)
    suspend fun getHuggingFaceToken(): String? = readDecrypted(Keys.ENC_HF_TOKEN)
    suspend fun getDeepSeekKey(): String? = readDecrypted(Keys.ENC_DEEPSEEK_KEY)
    suspend fun getGumroadToken(): String? = readDecrypted(Keys.ENC_GUMROAD_TOKEN)
    suspend fun getLemonSqueezyKey(): String? = readDecrypted(Keys.ENC_LEMON_SQUEEZY_KEY)
    suspend fun getStripeKey(): String? = readDecrypted(Keys.ENC_STRIPE_KEY)

    suspend fun getPayPalCredentials(): Pair<String, String>? {
        val id = readDecrypted(Keys.ENC_PAYPAL_CLIENT_ID) ?: return null
        val sec = readDecrypted(Keys.ENC_PAYPAL_SECRET) ?: return null
        return id to sec
    }

    suspend fun saveGlobalCommerceCredentials(
        payhipKey: String? = null,
        kofiToken: String? = null,
        shopifyDomain: String? = null,
        shopifyToken: String? = null,
        wooStoreUrl: String? = null,
        wooKey: String? = null,
        wooSecret: String? = null,
        itchIoKey: String? = null,
        wiseToken: String? = null,
        payoneerEmail: String? = null,
        etsyKey: String? = null,
    ) {
        appContext.researchCredentialsDataStore.edit { prefs ->
            payhipKey?.let { setEncryptedOrRemove(prefs, Keys.ENC_PAYHIP_KEY, it) }
            kofiToken?.let { setEncryptedOrRemove(prefs, Keys.ENC_KOFI_TOKEN, it) }
            shopifyDomain?.let { setPlainOrRemove(prefs, Keys.SHOPIFY_STORE_DOMAIN, it) }
            shopifyToken?.let { setEncryptedOrRemove(prefs, Keys.ENC_SHOPIFY_TOKEN, it) }
            wooStoreUrl?.let { setPlainOrRemove(prefs, Keys.WOO_STORE_URL, it) }
            wooKey?.let { setEncryptedOrRemove(prefs, Keys.ENC_WOO_KEY, it) }
            wooSecret?.let { setEncryptedOrRemove(prefs, Keys.ENC_WOO_SECRET, it) }
            itchIoKey?.let { setEncryptedOrRemove(prefs, Keys.ENC_ITCHIO_KEY, it) }
            wiseToken?.let { setEncryptedOrRemove(prefs, Keys.ENC_WISE_TOKEN, it) }
            payoneerEmail?.let { setPlainOrRemove(prefs, Keys.PAYONEER_EMAIL, it) }
            etsyKey?.let { setEncryptedOrRemove(prefs, Keys.ENC_ETSY_KEY, it) }
        }
    }

    suspend fun getPayhipKey(): String? = readDecrypted(Keys.ENC_PAYHIP_KEY)
    suspend fun getKofiToken(): String? = readDecrypted(Keys.ENC_KOFI_TOKEN)
    suspend fun getShopifyCredentials(): Pair<String, String>? {
        val domain = appContext.researchCredentialsDataStore.data.catch { emit(emptyPreferences()) }.first()[Keys.SHOPIFY_STORE_DOMAIN].orEmpty()
        val token = readDecrypted(Keys.ENC_SHOPIFY_TOKEN) ?: return null
        if (domain.isBlank()) return null
        return domain to token
    }
    suspend fun getWooCredentials(): Triple<String, String, String>? {
        val url = appContext.researchCredentialsDataStore.data.catch { emit(emptyPreferences()) }.first()[Keys.WOO_STORE_URL].orEmpty()
        val key = readDecrypted(Keys.ENC_WOO_KEY) ?: return null
        val sec = readDecrypted(Keys.ENC_WOO_SECRET) ?: return null
        if (url.isBlank()) return null
        return Triple(url, key, sec)
    }
    suspend fun getItchIoKey(): String? = readDecrypted(Keys.ENC_ITCHIO_KEY)
    suspend fun getWiseToken(): String? = readDecrypted(Keys.ENC_WISE_TOKEN)
    suspend fun getEtsyKey(): String? = readDecrypted(Keys.ENC_ETSY_KEY)

    suspend fun setResearchIntervalHours(hours: Int) {
        appContext.researchCredentialsDataStore.edit { prefs ->
            prefs[Keys.RESEARCH_INTERVAL_HOURS] = hours.coerceIn(1, 168)
        }
    }

    private suspend fun readDecrypted(key: Preferences.Key<String>): String? {
        val raw = appContext.researchCredentialsDataStore.data.catch { emit(emptyPreferences()) }
            .first()[key] ?: return null
        return decryptSafe(raw)?.takeIf { it.isNotBlank() }
    }

    private fun setEncryptedOrRemove(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        key: Preferences.Key<String>,
        value: String,
    ) {
        val clean = value.trim()
        if (clean.isBlank()) prefs.remove(key) else prefs[key] = encryptSafe(clean)
    }

    private fun setPlainOrRemove(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        key: Preferences.Key<String>,
        value: String,
    ) {
        val clean = value.trim()
        if (clean.isBlank()) prefs.remove(key) else prefs[key] = clean
    }

    private fun encryptSafe(plain: String): String {
        return runCatching { "ENC:" + cryptoTokenManager.encrypt(plain) }
            .getOrElse {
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
