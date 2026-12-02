package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.appPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "nova_app_preferences",
)

enum class AppThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System Default");

    companion object {
        fun fromRaw(raw: String?): AppThemeMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DARK
    }
}

enum class PreferredAiLanguage(
    val label: String,
    val promptInstruction: String,
    val ttsLanguageTag: String,
) {
    ENGLISH(
        label = "English",
        promptInstruction = "Respond clearly and concisely in English.",
        ttsLanguageTag = "en-US",
    ),
    ROMAN_URDU(
        label = "Roman Urdu",
        promptInstruction = "Respond naturally in Roman Urdu (Urdu written in English Latin script, clear and helpful).",
        ttsLanguageTag = "ur-PK",
    ),
    URDU(
        label = "اردو (Urdu)",
        promptInstruction = "Respond naturally in clear Urdu script (اردو) with accurate technical terms.",
        ttsLanguageTag = "ur-PK",
    );

    companion object {
        fun fromRaw(raw: String?): PreferredAiLanguage =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ENGLISH
    }
}

enum class AutonomyLevel(
    val levelNumber: Int,
    val label: String,
    val description: String,
) {
    LEVEL_1_SUPERVISED(
        levelNumber = 1,
        label = "Level 1: Supervised",
        description = "Researches and prepares drafts; requires owner approval for every external or publishing action.",
    ),
    LEVEL_2_SEMI_AUTONOMOUS(
        levelNumber = 2,
        label = "Level 2: Semi-Autonomous",
        description = "Builds internal assets & runs QA automatically; still requires approval for publishing, outreach, and payments.",
    ),
    LEVEL_3_AUTONOMOUS(
        levelNumber = 3,
        label = "Level 3: Autonomous",
        description = "Runs approved multi-agent pipelines end-to-end; always gates money commitments, legal terms, and Emergency STOP.",
    );

    companion object {
        fun fromRaw(raw: String?): AutonomyLevel =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: LEVEL_1_SUPERVISED
    }
}

data class AppUserPreferences(
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val aiLanguage: PreferredAiLanguage = PreferredAiLanguage.ENGLISH,
    val autoSaveMemories: Boolean = true,
    val ttsAutoSpeakReplies: Boolean = false,
    val updateRepoSlug: String = "",
    val autonomyLevel: AutonomyLevel = AutonomyLevel.LEVEL_1_SUPERVISED,
    val emergencyStopActive: Boolean = false,
    val selectedAiProviderId: String = "AUTO",
    val fallbackProvidersEnabled: Boolean = true,
    val monthlyAiSpendLimitUsd: Double = 25.0,
    val ownerCountryCode: String = "PK",
    val businessEntityType: String = "INDIVIDUAL",
    val preferredDisplayCurrency: String = "USD",
    val globalAutonomousEnabled: Boolean = true,
)

class AppPreferencesStore(context: Context) {
    private val appContext = context.applicationContext

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val AI_LANGUAGE = stringPreferencesKey("ai_language")
        val AUTO_SAVE_MEMORIES = booleanPreferencesKey("auto_save_memories")
        val TTS_AUTO_SPEAK = booleanPreferencesKey("tts_auto_speak")
        val UPDATE_REPO_SLUG = stringPreferencesKey("update_repo_slug")
        val AUTONOMY_LEVEL = stringPreferencesKey("autonomy_level")
        val EMERGENCY_STOP_ACTIVE = booleanPreferencesKey("emergency_stop_active")
        val SELECTED_AI_PROVIDER_ID = stringPreferencesKey("selected_ai_provider_id")
        val FALLBACK_PROVIDERS_ENABLED = booleanPreferencesKey("fallback_providers_enabled")
        val MONTHLY_AI_SPEND_LIMIT_USD = doublePreferencesKey("monthly_ai_spend_limit_usd")
        val OWNER_COUNTRY_CODE = stringPreferencesKey("v4_owner_country_code")
        val BUSINESS_ENTITY_TYPE = stringPreferencesKey("v4_business_entity_type")
        val PREFERRED_DISPLAY_CURRENCY = stringPreferencesKey("v4_preferred_display_currency")
        val GLOBAL_AUTONOMOUS_ENABLED = booleanPreferencesKey("v4_global_autonomous_enabled")
    }

    val preferencesFlow: Flow<AppUserPreferences> = appContext.appPreferencesDataStore.data
        .catch { emit(emptyPreferences()) }
        .map { prefs ->
            AppUserPreferences(
                themeMode = AppThemeMode.fromRaw(prefs[Keys.THEME_MODE]),
                aiLanguage = PreferredAiLanguage.fromRaw(prefs[Keys.AI_LANGUAGE]),
                autoSaveMemories = prefs[Keys.AUTO_SAVE_MEMORIES] ?: true,
                ttsAutoSpeakReplies = prefs[Keys.TTS_AUTO_SPEAK] ?: false,
                updateRepoSlug = prefs[Keys.UPDATE_REPO_SLUG].orEmpty(),
                autonomyLevel = AutonomyLevel.fromRaw(prefs[Keys.AUTONOMY_LEVEL]),
                emergencyStopActive = prefs[Keys.EMERGENCY_STOP_ACTIVE] ?: false,
                selectedAiProviderId = prefs[Keys.SELECTED_AI_PROVIDER_ID]?.takeIf { it.isNotBlank() } ?: "AUTO",
                fallbackProvidersEnabled = prefs[Keys.FALLBACK_PROVIDERS_ENABLED] ?: true,
                monthlyAiSpendLimitUsd = (prefs[Keys.MONTHLY_AI_SPEND_LIMIT_USD] ?: 25.0).coerceAtLeast(0.0),
                ownerCountryCode = prefs[Keys.OWNER_COUNTRY_CODE]?.ifBlank { null } ?: "PK",
                businessEntityType = prefs[Keys.BUSINESS_ENTITY_TYPE]?.ifBlank { null } ?: "INDIVIDUAL",
                preferredDisplayCurrency = prefs[Keys.PREFERRED_DISPLAY_CURRENCY]?.ifBlank { null } ?: "USD",
                globalAutonomousEnabled = prefs[Keys.GLOBAL_AUTONOMOUS_ENABLED] ?: true,
            )
        }

    suspend fun getPreferences(): AppUserPreferences = preferencesFlow.first()

    suspend fun setThemeMode(mode: AppThemeMode) {
        appContext.appPreferencesDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAiLanguage(language: PreferredAiLanguage) {
        appContext.appPreferencesDataStore.edit { it[Keys.AI_LANGUAGE] = language.name }
    }

    suspend fun setAutoSaveMemories(enabled: Boolean) {
        appContext.appPreferencesDataStore.edit { it[Keys.AUTO_SAVE_MEMORIES] = enabled }
    }

    suspend fun setTtsAutoSpeakReplies(enabled: Boolean) {
        appContext.appPreferencesDataStore.edit { it[Keys.TTS_AUTO_SPEAK] = enabled }
    }

    suspend fun setUpdateRepoSlug(slug: String) {
        val clean = slug.trim().removePrefix("https://github.com/").trim('/')
        appContext.appPreferencesDataStore.edit {
            if (clean.isBlank()) it.remove(Keys.UPDATE_REPO_SLUG) else it[Keys.UPDATE_REPO_SLUG] = clean
        }
    }

    suspend fun setAutonomyLevel(level: AutonomyLevel) {
        appContext.appPreferencesDataStore.edit { it[Keys.AUTONOMY_LEVEL] = level.name }
    }

    suspend fun setEmergencyStopActive(active: Boolean) {
        appContext.appPreferencesDataStore.edit { it[Keys.EMERGENCY_STOP_ACTIVE] = active }
    }

    suspend fun setSelectedAiProviderId(providerId: String) {
        appContext.appPreferencesDataStore.edit {
            it[Keys.SELECTED_AI_PROVIDER_ID] = providerId.trim().ifBlank { "AUTO" }
        }
    }

    suspend fun setFallbackProvidersEnabled(enabled: Boolean) {
        appContext.appPreferencesDataStore.edit { it[Keys.FALLBACK_PROVIDERS_ENABLED] = enabled }
    }

    suspend fun setMonthlyAiSpendLimitUsd(limitUsd: Double) {
        appContext.appPreferencesDataStore.edit {
            it[Keys.MONTHLY_AI_SPEND_LIMIT_USD] = limitUsd.coerceIn(0.0, 100_000.0)
        }
    }

    suspend fun setGlobalSellerProfile(
        ownerCountryCode: String,
        businessEntityType: String,
        preferredCurrency: String = "USD",
    ) {
        appContext.appPreferencesDataStore.edit {
            it[Keys.OWNER_COUNTRY_CODE] = ownerCountryCode.trim().uppercase().ifBlank { "PK" }
            it[Keys.BUSINESS_ENTITY_TYPE] = businessEntityType.trim().uppercase().ifBlank { "INDIVIDUAL" }
            it[Keys.PREFERRED_DISPLAY_CURRENCY] = preferredCurrency.trim().uppercase().ifBlank { "USD" }
        }
    }

    suspend fun setGlobalAutonomousEnabled(enabled: Boolean) {
        appContext.appPreferencesDataStore.edit { it[Keys.GLOBAL_AUTONOMOUS_ENABLED] = enabled }
    }
}
