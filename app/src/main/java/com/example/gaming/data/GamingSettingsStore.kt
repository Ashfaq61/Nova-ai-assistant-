package com.example.gaming.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.gaming.model.GamingSettingsConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.gamingDataStore by preferencesDataStore(name = "nova_gaming_settings")

class GamingSettingsStore(private val context: Context) {

    private val fairPlayKey = booleanPreferencesKey("fair_play_enforced")
    private val demoOnlyCrashKey = booleanPreferencesKey("demo_only_crash")
    private val bgLearningKey = booleanPreferencesKey("bg_offline_learning")
    private val bgDiscoveryKey = booleanPreferencesKey("bg_game_discovery")
    private val wifiOnlyKey = booleanPreferencesKey("wifi_only_external")
    private val maxActionsKey = intPreferencesKey("max_actions_per_episode")
    private val minConfidenceKey = intPreferencesKey("min_vision_confidence")

    val settingsFlow: Flow<GamingSettingsConfig> = context.gamingDataStore.data.map { prefs ->
        GamingSettingsConfig(
            fairPlayModeEnforced = prefs[fairPlayKey] ?: true,
            blockAntiCheatBypass = true,
            demoOnlyForCrashGames = prefs[demoOnlyCrashKey] ?: true,
            realMoneyBettingUnlocked = false,
            backgroundOfflineLearningEnabled = prefs[bgLearningKey] ?: true,
            backgroundGameDiscoveryEnabled = prefs[bgDiscoveryKey] ?: true,
            wifiOnlyExternalApis = prefs[wifiOnlyKey] ?: false,
            maxActionsPerEpisode = (prefs[maxActionsKey] ?: 60).coerceIn(10, 200),
            minVisionConfidencePercent = (prefs[minConfidenceKey] ?: 75).coerceIn(50, 99),
        )
    }

    suspend fun getSettings(): GamingSettingsConfig = settingsFlow.first()

    suspend fun saveSettings(config: GamingSettingsConfig) {
        context.gamingDataStore.edit { prefs ->
            prefs[fairPlayKey] = config.fairPlayModeEnforced
            prefs[demoOnlyCrashKey] = true // Enforced for Fair-Play safety
            prefs[bgLearningKey] = config.backgroundOfflineLearningEnabled
            prefs[bgDiscoveryKey] = config.backgroundGameDiscoveryEnabled
            prefs[wifiOnlyKey] = config.wifiOnlyExternalApis
            prefs[maxActionsKey] = config.maxActionsPerEpisode.coerceIn(10, 200)
            prefs[minConfidenceKey] = config.minVisionConfidencePercent.coerceIn(50, 99)
        }
    }
}
