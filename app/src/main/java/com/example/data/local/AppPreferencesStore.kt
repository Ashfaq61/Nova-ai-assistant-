package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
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

data class AppUserPreferences(
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val aiLanguage: PreferredAiLanguage = PreferredAiLanguage.ENGLISH,
    val autoSaveMemories: Boolean = true,
    val ttsAutoSpeakReplies: Boolean = false,
    val updateRepoSlug: String = "",
)

class AppPreferencesStore(context: Context) {
    private val appContext = context.applicationContext

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val AI_LANGUAGE = stringPreferencesKey("ai_language")
        val AUTO_SAVE_MEMORIES = booleanPreferencesKey("auto_save_memories")
        val TTS_AUTO_SPEAK = booleanPreferencesKey("tts_auto_speak")
        val UPDATE_REPO_SLUG = stringPreferencesKey("update_repo_slug")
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
}
