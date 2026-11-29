package com.example.data.local

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import com.example.R
import com.example.security.configureAppCheck
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.authSessionDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "nova_auth_session_prefs",
)

data class AppSessionIdentity(
    val uid: String,
    val displayName: String,
    val subtitle: String,
    val isGuest: Boolean,
) {
    companion object {
        const val GUEST_UID = "guest_offline"

        fun guest(fallbackReason: String? = null): AppSessionIdentity = AppSessionIdentity(
            uid = GUEST_UID,
            displayName = "Guest Researcher",
            subtitle = if (fallbackReason.isNullOrBlank()) {
                "Offline Guest Mode (Local DataStore)"
            } else {
                "Offline Guest Mode ($fallbackReason)"
            },
            isGuest = true,
        )
    }
}

data class FirebaseBootstrapStatus(
    val firebaseAppReady: Boolean = false,
    val authReady: Boolean = false,
    val firestoreReady: Boolean = false,
    val failureReason: String? = null,
) {
    val allReady: Boolean get() = firebaseAppReady && authReady && firestoreReady
}

object FirebaseBootstrap {

    private const val TAG = "FirebaseBootstrap"

    @Volatile
    var latestStatus: FirebaseBootstrapStatus = FirebaseBootstrapStatus()
        private set

    fun tryInitAll(context: Context, intent: Intent? = null): FirebaseBootstrapStatus {
        val appContext = context.applicationContext ?: context
        var appReady = false
        var authReady = false
        var firestoreReady = false
        val errors = mutableListOf<String>()

        try {
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                FirebaseApp.initializeApp(appContext)
            }
            appReady = FirebaseApp.getApps(appContext).isNotEmpty()
            if (!appReady) {
                errors += "FirebaseApp missing"
                Log.e(TAG, "FirebaseApp unavailable (missing google-services.json or options)")
            }
        } catch (t: Throwable) {
            errors += "FirebaseApp: ${t.message ?: t::class.java.simpleName}"
            Log.e(TAG, "FirebaseApp initialization failed", t)
        }

        if (appReady) {
            try {
                configureAppCheck(appContext, intent)
            } catch (t: Throwable) {
                Log.e(TAG, "AppCheck initialization failed (continuing)", t)
            }
        }

        try {
            if (appReady) {
                Firebase.auth
                authReady = true
            } else {
                errors += "FirebaseAuth skipped (FirebaseApp not initialized)"
            }
        } catch (t: Throwable) {
            errors += "FirebaseAuth: ${t.message ?: t::class.java.simpleName}"
            Log.e(TAG, "FirebaseAuth initialization failed", t)
        }

        try {
            if (appReady) {
                val dbId = runCatching { appContext.getString(R.string.firestore_database_id) }
                    .getOrNull()
                    ?.takeIf { it.isNotBlank() }
                if (dbId != null) {
                    FirebaseFirestore.getInstance(dbId)
                } else {
                    FirebaseFirestore.getInstance()
                }
                firestoreReady = true
            } else {
                errors += "Firestore skipped (FirebaseApp not initialized)"
            }
        } catch (t: Throwable) {
            errors += "Firestore: ${t.message ?: t::class.java.simpleName}"
            Log.e(TAG, "FirebaseFirestore initialization failed", t)
        }

        val status = FirebaseBootstrapStatus(
            firebaseAppReady = appReady,
            authReady = authReady,
            firestoreReady = firestoreReady,
            failureReason = errors.takeIf { it.isNotEmpty() }?.joinToString("; "),
        )
        latestStatus = status
        return status
    }

    fun safeAuthOrNull(context: Context): FirebaseAuth? {
        return try {
            val appContext = context.applicationContext ?: context
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                FirebaseApp.initializeApp(appContext)
            }
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                null
            } else {
                Firebase.auth
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Firebase.auth unavailable", t)
            null
        }
    }
}

class AuthSessionStore(private val context: Context) {

    private object Keys {
        val GUEST_MODE_ENABLED = booleanPreferencesKey("guest_mode_enabled")
    }

    val isGuestModeFlow: Flow<Boolean> = context.applicationContext.authSessionDataStore.data
        .catch { emit(androidx.datastore.preferences.core.emptyPreferences()) }
        .map { prefs -> prefs[Keys.GUEST_MODE_ENABLED] ?: false }

    suspend fun isGuestMode(): Boolean {
        return runCatching { isGuestModeFlow.first() }.getOrDefault(false)
    }

    suspend fun setGuestMode(enabled: Boolean) {
        runCatching {
            context.applicationContext.authSessionDataStore.edit { prefs ->
                prefs[Keys.GUEST_MODE_ENABLED] = enabled
            }
        }
    }
}
