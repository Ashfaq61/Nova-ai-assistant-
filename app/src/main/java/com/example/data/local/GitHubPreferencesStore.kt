package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.novaDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "nova_github_prefs"
)

data class StoredGitHubConfig(
    val encryptedToken: String? = null,
    val ownerLogin: String = "",
    val repoName: String = "NOVA-EARNING-AI",
    val isPrivateRepo: Boolean = true,
    val autoRecoveryRetries: Int = 0,
    val lastSyncedAt: String? = null,
)

class GitHubPreferencesStore(
    private val context: Context,
    private val cryptoTokenManager: CryptoTokenManager = CryptoTokenManager(),
) {
    private object Keys {
        val ENCRYPTED_TOKEN = stringPreferencesKey("encrypted_github_pat")
        val OWNER_LOGIN = stringPreferencesKey("owner_login")
        val REPO_NAME = stringPreferencesKey("repo_name")
        val IS_PRIVATE_REPO = booleanPreferencesKey("is_private_repo")
        val AUTO_RECOVERY_RETRIES = intPreferencesKey("auto_recovery_retries")
        val LAST_SYNCED_AT = stringPreferencesKey("last_synced_at")
    }

    val configFlow: Flow<StoredGitHubConfig> = context.novaDataStore.data.map { prefs ->
        StoredGitHubConfig(
            encryptedToken = prefs[Keys.ENCRYPTED_TOKEN],
            ownerLogin = prefs[Keys.OWNER_LOGIN] ?: "",
            repoName = prefs[Keys.REPO_NAME] ?: "NOVA-EARNING-AI",
            isPrivateRepo = prefs[Keys.IS_PRIVATE_REPO] ?: true,
            autoRecoveryRetries = prefs[Keys.AUTO_RECOVERY_RETRIES] ?: 0,
            lastSyncedAt = prefs[Keys.LAST_SYNCED_AT],
        )
    }

    suspend fun saveTokenAndConnection(
        plainToken: String,
        ownerLogin: String,
        repoName: String,
        isPrivateRepo: Boolean,
    ) {
        val encrypted = cryptoTokenManager.encrypt(plainToken.trim())
        context.novaDataStore.edit { prefs ->
            prefs[Keys.ENCRYPTED_TOKEN] = encrypted
            prefs[Keys.OWNER_LOGIN] = ownerLogin
            prefs[Keys.REPO_NAME] = repoName.ifBlank { "NOVA-EARNING-AI" }
            prefs[Keys.IS_PRIVATE_REPO] = isPrivateRepo
        }
    }

    suspend fun updateRepoSettings(repoName: String, isPrivateRepo: Boolean) {
        context.novaDataStore.edit { prefs ->
            prefs[Keys.REPO_NAME] = repoName.ifBlank { "NOVA-EARNING-AI" }
            prefs[Keys.IS_PRIVATE_REPO] = isPrivateRepo
        }
    }

    suspend fun updateSyncTimestamp(timestamp: String) {
        context.novaDataStore.edit { prefs ->
            prefs[Keys.LAST_SYNCED_AT] = timestamp
        }
    }

    suspend fun incrementRetryCount(): Int {
        var next = 0
        context.novaDataStore.edit { prefs ->
            next = (prefs[Keys.AUTO_RECOVERY_RETRIES] ?: 0) + 1
            prefs[Keys.AUTO_RECOVERY_RETRIES] = next
        }
        return next
    }

    suspend fun resetRetryCount() {
        context.novaDataStore.edit { prefs ->
            prefs[Keys.AUTO_RECOVERY_RETRIES] = 0
        }
    }

    suspend fun getDecryptedToken(): String? {
        val encrypted = context.novaDataStore.data.first()[Keys.ENCRYPTED_TOKEN] ?: return null
        return cryptoTokenManager.decrypt(encrypted)
    }

    suspend fun clearConnection() {
        context.novaDataStore.edit { prefs ->
            prefs.remove(Keys.ENCRYPTED_TOKEN)
            prefs.remove(Keys.OWNER_LOGIN)
            prefs[Keys.AUTO_RECOVERY_RETRIES] = 0
        }
    }
}
