package com.example.domain

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import com.example.data.local.ResearchCredentialsStore
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

class MissingCredentialsException(message: String) : IllegalStateException(message)

enum class AiProviderMode(val label: String) {
    FIREBASE_AI_LOGIC("Firebase AI Logic"),
    USER_GEMINI_KEY("User Gemini API Key"),
    BLOCKED_MISSING_CREDENTIALS("Blocked — Missing Credentials"),
}

data class AiBackendStatus(
    val mode: AiProviderMode,
    val firebaseAppInitialized: Boolean,
    val hasUserGeminiKey: Boolean,
    val details: String,
)

class NovaAiGateway(
    private val context: Context? = null,
    private val httpClient: OkHttpClient = defaultHttpClient,
    private val geminiBaseUrl: String = "https://generativelanguage.googleapis.com",
) {
    private val appContext = context?.applicationContext

    suspend fun getBackendStatus(): AiBackendStatus {
        val ctx = appContext
        val firebaseReady = ctx != null && runCatching {
            FirebaseApp.getApps(ctx).isNotEmpty()
        }.getOrDefault(false)
        val hasUserKey = ctx != null && runCatching {
            !ResearchCredentialsStore(ctx).getGeminiApiKey().isNullOrBlank()
        }.getOrDefault(false)

        val mode = when {
            firebaseReady -> AiProviderMode.FIREBASE_AI_LOGIC
            hasUserKey -> AiProviderMode.USER_GEMINI_KEY
            else -> AiProviderMode.BLOCKED_MISSING_CREDENTIALS
        }
        val details = when (mode) {
            AiProviderMode.FIREBASE_AI_LOGIC -> "Connected via Firebase AI Logic (no hardcoded API key)."
            AiProviderMode.USER_GEMINI_KEY -> "Connected via encrypted user-supplied Gemini API key."
            AiProviderMode.BLOCKED_MISSING_CREDENTIALS ->
                "Missing google-services.json (Firebase AI Logic) and no Gemini API key entered in Credentials Manager."
        }
        return AiBackendStatus(
            mode = mode,
            firebaseAppInitialized = firebaseReady,
            hasUserGeminiKey = hasUserKey,
            details = details,
        )
    }

    suspend fun generateText(
        prompt: String,
        systemInstruction: String? = null,
        responseMimeType: String? = null,
        firebaseSchema: Schema? = null,
        modelName: String = DEFAULT_TEXT_MODEL,
        timeoutMs: Long = 45_000L,
    ): Result<String> {
        val ctx = appContext
        val firebaseReady = ctx != null && runCatching {
            FirebaseApp.getApps(ctx).isNotEmpty()
        }.getOrDefault(false)

        if (firebaseReady) {
            return runCatching {
                val model = Firebase.ai.generativeModel(
                    modelName = FIREBASE_AI_MODEL,
                    generationConfig = if (responseMimeType != null || firebaseSchema != null) {
                        generationConfig {
                            if (responseMimeType != null) this.responseMimeType = responseMimeType
                            if (firebaseSchema != null) this.responseSchema = firebaseSchema
                        }
                    } else {
                        null
                    },
                    systemInstruction = systemInstruction?.takeIf { it.isNotBlank() }?.let { sys ->
                        content { text(sys) }
                    },
                )
                val response = withTimeout(timeoutMs) { model.generateContent(prompt) }
                response.text?.takeIf { it.isNotBlank() }
                    ?: error("Firebase AI returned an empty response.")
            }
        }

        val userKey = if (ctx != null) {
            runCatching { ResearchCredentialsStore(ctx).getGeminiApiKey() }.getOrNull()
        } else {
            null
        }
        if (!userKey.isNullOrBlank()) {
            return callGeminiRestText(
                apiKey = userKey,
                prompt = prompt,
                systemInstruction = systemInstruction,
                responseMimeType = responseMimeType,
                modelName = modelName,
                timeoutMs = timeoutMs,
            )
        }

        return Result.failure(
            MissingCredentialsException(
                "BLOCKED BY MISSING CREDENTIALS: Add app/google-services.json for Firebase AI Logic OR save a Gemini API Key in Tools & Credentials Manager.",
            ),
        )
    }

    suspend fun generateWithImage(
        bitmap: Bitmap,
        prompt: String,
        responseMimeType: String? = "application/json",
        firebaseSchema: Schema? = null,
        modelName: String = DEFAULT_TEXT_MODEL,
        timeoutMs: Long = 45_000L,
    ): Result<String> {
        val ctx = appContext
        val firebaseReady = ctx != null && runCatching {
            FirebaseApp.getApps(ctx).isNotEmpty()
        }.getOrDefault(false)

        if (firebaseReady) {
            return runCatching {
                val model = Firebase.ai.generativeModel(
                    modelName = FIREBASE_AI_MODEL,
                    generationConfig = if (responseMimeType != null || firebaseSchema != null) {
                        generationConfig {
                            if (responseMimeType != null) this.responseMimeType = responseMimeType
                            if (firebaseSchema != null) this.responseSchema = firebaseSchema
                        }
                    } else {
                        null
                    },
                )
                val response = withTimeout(timeoutMs) {
                    model.generateContent(
                        content {
                            image(bitmap)
                            text(prompt)
                        },
                    )
                }
                response.text?.takeIf { it.isNotBlank() }
                    ?: error("Firebase AI Vision returned an empty response.")
            }
        }

        val userKey = if (ctx != null) {
            runCatching { ResearchCredentialsStore(ctx).getGeminiApiKey() }.getOrNull()
        } else {
            null
        }
        if (!userKey.isNullOrBlank()) {
            val bytes = ByteArrayOutputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 90, out)
                out.toByteArray()
            }
            val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            return callGeminiRestMultimodal(
                apiKey = userKey,
                prompt = prompt,
                imageBase64 = b64,
                mimeType = "image/png",
                responseMimeType = responseMimeType,
                modelName = modelName,
                timeoutMs = timeoutMs,
            )
        }

        return Result.failure(
            MissingCredentialsException(
                "BLOCKED BY MISSING CREDENTIALS: Configure Firebase AI Logic (google-services.json) OR enter a Gemini API Key in Tools & Credentials Manager for Multimodal Vision.",
            ),
        )
    }

    private suspend fun callGeminiRestText(
        apiKey: String,
        prompt: String,
        systemInstruction: String?,
        responseMimeType: String?,
        modelName: String,
        timeoutMs: Long,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val parts = JSONArray().apply {
                put(JSONObject().put("text", prompt))
            }
            val payload = JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().apply {
                            put("role", "user")
                            put("parts", parts)
                        },
                    ),
                )
                if (!systemInstruction.isNullOrBlank()) {
                    put(
                        "systemInstruction",
                        JSONObject().put(
                            "parts",
                            JSONArray().put(JSONObject().put("text", systemInstruction)),
                        ),
                    )
                }
                if (!responseMimeType.isNullOrBlank()) {
                    put("generationConfig", JSONObject().put("responseMimeType", responseMimeType))
                }
            }
            executeGeminiRest(apiKey, modelName, payload, timeoutMs)
        }
    }

    private suspend fun callGeminiRestMultimodal(
        apiKey: String,
        prompt: String,
        imageBase64: String,
        mimeType: String,
        responseMimeType: String?,
        modelName: String,
        timeoutMs: Long,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val parts = JSONArray().apply {
                put(
                    JSONObject().put(
                        "inlineData",
                        JSONObject()
                            .put("mimeType", mimeType)
                            .put("data", imageBase64),
                    ),
                )
                put(JSONObject().put("text", prompt))
            }
            val payload = JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().apply {
                            put("role", "user")
                            put("parts", parts)
                        },
                    ),
                )
                if (!responseMimeType.isNullOrBlank()) {
                    put("generationConfig", JSONObject().put("responseMimeType", responseMimeType))
                }
            }
            executeGeminiRest(apiKey, modelName, payload, timeoutMs)
        }
    }

    private suspend fun executeGeminiRest(
        apiKey: String,
        modelName: String,
        payload: JSONObject,
        timeoutMs: Long,
    ): String = withTimeout(timeoutMs) {
        val url = "${geminiBaseUrl.trimEnd('/')}/v1beta/models/$modelName:generateContent"
        val request = Request.Builder()
            .url(url)
            .header("x-goog-api-key", apiKey)
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val errMsg = runCatching {
                    JSONObject(rawBody).optJSONObject("error")?.optString("message").orEmpty()
                }.getOrDefault("")
                error("Gemini API HTTP ${response.code}: ${errMsg.ifBlank { rawBody.take(180) }}")
            }
            val root = JSONObject(rawBody)
            val candidates = root.optJSONArray("candidates")
                ?: error("Gemini API returned no candidates.")
            val first = candidates.optJSONObject(0)
                ?: error("Gemini API candidate list is empty.")
            val contentParts = first.optJSONObject("content")?.optJSONArray("parts")
                ?: error("Gemini API returned empty content parts.")
            val text = buildString {
                for (i in 0 until contentParts.length()) {
                    val t = contentParts.optJSONObject(i)?.optString("text").orEmpty()
                    if (t.isNotBlank()) append(t)
                }
            }.trim()
            if (text.isBlank()) error("Gemini API returned empty text response.")
            text
        }
    }

    companion object {
        const val FIREBASE_AI_MODEL = "gemini-3.8-flash"
        const val DEFAULT_TEXT_MODEL = "gemini-2.5-flash"

        private val defaultHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(45, TimeUnit.SECONDS)
                .writeTimeout(20, TimeUnit.SECONDS)
                .build()
        }
    }
}
