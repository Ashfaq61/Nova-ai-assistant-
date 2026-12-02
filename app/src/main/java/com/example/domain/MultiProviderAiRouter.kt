package com.example.domain

import android.content.Context
import com.example.data.local.AppPreferencesStore
import com.example.data.local.ResearchCredentialsConfig
import com.example.data.local.ResearchCredentialsStore
import com.example.data.local.SecretRedactor
import com.example.data.local.db.AiProviderConfigEntity
import com.example.data.local.db.NovaDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class EmergencyStopException(message: String) : IllegalStateException(message)

enum class AiProviderId(
    val id: String,
    val displayName: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val priorityOrder: Int,
    val approxUsdPer1MTokens: Double,
) {
    GEMINI("GEMINI", "Google Gemini / Firebase AI", "https://generativelanguage.googleapis.com", "gemini-2.5-flash", 1, 0.15),
    OPENAI("OPENAI", "OpenAI / Compatible", "https://api.openai.com/v1", "gpt-4o-mini", 2, 0.30),
    OPENROUTER("OPENROUTER", "OpenRouter", "https://openrouter.ai/api/v1", "qwen/qwen-2.5-coder-32b-instruct:free", 3, 0.05),
    GROQ("GROQ", "Groq Cloud", "https://api.groq.com/openai/v1", "llama-3.3-70b-versatile", 4, 0.20),
    DEEPSEEK("DEEPSEEK", "DeepSeek", "https://api.deepseek.com", "deepseek-chat", 5, 0.25),
    HUGGING_FACE("HUGGING_FACE", "Hugging Face Inference", "https://router.huggingface.co/v1", "Qwen/Qwen2.5-Coder-32B-Instruct", 6, 0.10),
    OLLAMA("OLLAMA", "Ollama (Local / LAN)", "http://127.0.0.1:11434", "qwen3:8b", 7, 0.0);

    companion object {
        fun fromId(raw: String): AiProviderId? = entries.firstOrNull { it.id.equals(raw, ignoreCase = true) }
    }
}

data class MultiAiResponse(
    val text: String,
    val providerUsed: AiProviderId,
    val modelUsed: String,
    val totalTokens: Long,
    val estimatedCostUsd: Double,
    val fallbackAttempts: List<String>,
)

data class ProviderHealthReport(
    val providerId: String,
    val healthy: Boolean,
    val latencyMs: Long,
    val message: String,
)

class MultiProviderAiRouter(
    context: Context,
    private val database: NovaDatabase = NovaDatabase.getInstance(context),
    private val credentialsStore: ResearchCredentialsStore = ResearchCredentialsStore(context),
    private val preferencesStore: AppPreferencesStore = AppPreferencesStore(context),
    private val geminiGateway: NovaAiGateway = NovaAiGateway(context),
    private val httpClient: OkHttpClient = defaultClient,
    private val openRouterBaseUrlOverride: String? = null,
    private val groqBaseUrlOverride: String? = null,
    private val deepSeekBaseUrlOverride: String? = null,
    private val huggingFaceBaseUrlOverride: String? = null,
) {
    private val dao = database.businessV3Dao()

    suspend fun ensureDefaultProvidersSeeded() = withContext(Dispatchers.IO) {
        val existing = dao.getAiProvidersOnce().associateBy { it.providerId }
        val cfg = credentialsStore.getConfig()
        val now = System.currentTimeMillis()
        val merged = AiProviderId.entries.map { p ->
            val old = existing[p.id]
            val resolvedBaseUrl = when (p) {
                AiProviderId.OPENAI -> cfg.openAiBaseUrl
                AiProviderId.OLLAMA -> cfg.ollamaBaseUrl
                else -> old?.baseUrl?.ifBlank { null } ?: p.defaultBaseUrl
            }
            val resolvedModel = when (p) {
                AiProviderId.OPENAI -> cfg.openAiModel
                AiProviderId.OPENROUTER -> cfg.openRouterModel
                AiProviderId.GROQ -> cfg.groqModel
                AiProviderId.HUGGING_FACE -> cfg.huggingFaceModel
                AiProviderId.OLLAMA -> cfg.ollamaModel
                AiProviderId.DEEPSEEK -> cfg.deepSeekModel
                AiProviderId.GEMINI -> old?.modelName?.ifBlank { null } ?: p.defaultModel
            }
            AiProviderConfigEntity(
                providerId = p.id,
                displayName = p.displayName,
                baseUrl = resolvedBaseUrl,
                modelName = resolvedModel,
                priorityOrder = old?.priorityOrder ?: p.priorityOrder,
                enabled = old?.enabled ?: true,
                lastStatus = old?.lastStatus ?: if (isConfigured(p, cfg)) "CONFIGURED" else "MISSING_KEY",
                lastLatencyMs = old?.lastLatencyMs ?: 0L,
                totalTokensUsed = old?.totalTokensUsed ?: 0L,
                estimatedCostUsd = old?.estimatedCostUsd ?: 0.0,
                updatedAtMs = now,
            )
        }
        dao.upsertAiProviders(merged)
    }

    suspend fun generateTextWithFallback(
        prompt: String,
        systemInstruction: String? = null,
        preferProviderId: String? = null,
        bypassEmergencyStop: Boolean = false,
        timeoutMs: Long = 35_000L,
    ): Result<MultiAiResponse> = withContext(Dispatchers.IO) {
        ensureDefaultProvidersSeeded()
        val prefs = preferencesStore.getPreferences()
        if (prefs.emergencyStopActive && !bypassEmergencyStop) {
            return@withContext Result.failure(
                EmergencyStopException("Emergency STOP is active. Autonomous AI execution is halted until cleared by the owner."),
            )
        }

        val providersInDb = dao.getAiProvidersOnce().sortedBy { it.priorityOrder }
        val totalSpend = providersInDb.sumOf { it.estimatedCostUsd }
        if (prefs.monthlyAiSpendLimitUsd > 0.0 && totalSpend >= prefs.monthlyAiSpendLimitUsd) {
            return@withContext Result.failure(
                IllegalStateException(
                    "Monthly AI spend limit reached ($${"%.2f".format(totalSpend)} / $${"%.2f".format(prefs.monthlyAiSpendLimitUsd)}). Increase budget or reset ledger in AI Settings.",
                ),
            )
        }

        val cfg = credentialsStore.getConfig()
        val preferred = preferProviderId ?: prefs.selectedAiProviderId
        val rawCandidates = buildCandidateOrder(preferred, prefs.fallbackProvidersEnabled, providersInDb, cfg)
        val orderedCandidates = if (prefs.monthlyAiSpendLimitUsd == 0.0) {
            val zeroCostOnly = rawCandidates.filter { it.approxUsdPer1MTokens == 0.0 }
            if (rawCandidates.isNotEmpty() && zeroCostOnly.isEmpty()) {
                return@withContext Result.failure(
                    IllegalStateException(
                        "Monthly AI spend limit is $0.00 (free-only mode). Paid providers blocked; configure Ollama or increase AI budget.",
                    ),
                )
            }
            zeroCostOnly
        } else {
            rawCandidates
        }
        if (orderedCandidates.isEmpty()) {
            return@withContext Result.failure(
                MissingCredentialsException(
                    "No AI provider credentials configured. Add Gemini, OpenAI, OpenRouter, Groq, DeepSeek, Hugging Face, or local Ollama in AI Provider Settings.",
                ),
            )
        }

        val errors = mutableListOf<String>()
        for (candidate in orderedCandidates) {
            val startMs = System.currentTimeMillis()
            val callResult = invokeSingleProvider(
                provider = candidate,
                prompt = prompt,
                systemInstruction = systemInstruction,
                cfg = cfg,
                timeoutMs = timeoutMs,
            )
            val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            if (callResult.isSuccess) {
                val (replyText, tokens, modelUsed) = callResult.getOrThrow()
                val estTokens = tokens.coerceAtLeast(((prompt.length + replyText.length) / 4).toLong())
                val estCost = (estTokens / 1_000_000.0) * candidate.approxUsdPer1MTokens
                val existing = dao.findAiProvider(candidate.id)
                if (existing != null) {
                    dao.upsertAiProvider(
                        existing.copy(
                            lastStatus = "OK ($modelUsed)",
                            lastLatencyMs = latency,
                            totalTokensUsed = existing.totalTokensUsed + estTokens,
                            estimatedCostUsd = existing.estimatedCostUsd + estCost,
                            updatedAtMs = System.currentTimeMillis(),
                        ),
                    )
                }
                return@withContext Result.success(
                    MultiAiResponse(
                        text = replyText,
                        providerUsed = candidate,
                        modelUsed = modelUsed,
                        totalTokens = estTokens,
                        estimatedCostUsd = estCost,
                        fallbackAttempts = errors.toList(),
                    ),
                )
            } else {
                val rawErr = callResult.exceptionOrNull()?.message ?: "Unknown provider error"
                val safeErr = SecretRedactor.redact(rawErr, collectSecrets())
                errors += "${candidate.id}: $safeErr"
                dao.findAiProvider(candidate.id)?.let { existing ->
                    dao.upsertAiProvider(
                        existing.copy(
                            lastStatus = "ERR: ${safeErr.take(80)}",
                            lastLatencyMs = latency,
                            updatedAtMs = System.currentTimeMillis(),
                        ),
                    )
                }
            }
        }

        val finalMessage = "All configured AI providers failed (${errors.size}): ${errors.joinToString(" | ")}"
        Result.failure(IllegalStateException(finalMessage))
    }

    suspend fun probeProvider(provider: AiProviderId): ProviderHealthReport = withContext(Dispatchers.IO) {
        ensureDefaultProvidersSeeded()
        val cfg = credentialsStore.getConfig()
        val started = System.currentTimeMillis()
        val res = when (provider) {
            AiProviderId.GEMINI -> {
                val status = geminiGateway.getBackendStatus()
                if (status.mode == AiProviderMode.BLOCKED_MISSING_CREDENTIALS) {
                    Result.failure(MissingCredentialsException(status.details))
                } else {
                    geminiGateway.generateText("Reply with OK", modelName = NovaAiGateway.DEFAULT_TEXT_MODEL, timeoutMs = 15_000L)
                        .map { Triple(it, 10L, NovaAiGateway.DEFAULT_TEXT_MODEL) }
                }
            }
            else -> invokeSingleProvider(provider, "Reply with OK", null, cfg, timeoutMs = 15_000L)
        }
        val latency = (System.currentTimeMillis() - started).coerceAtLeast(1L)
        val existing = dao.findAiProvider(provider.id)
        if (res.isSuccess) {
            val (_, _, model) = res.getOrThrow()
            val msg = "Connected to ${provider.displayName} ($model) in ${latency}ms"
            if (existing != null) {
                dao.upsertAiProvider(existing.copy(lastStatus = "HEALTHY", lastLatencyMs = latency, updatedAtMs = System.currentTimeMillis()))
            }
            ProviderHealthReport(provider.id, true, latency, msg)
        } else {
            val safe = SecretRedactor.redact(res.exceptionOrNull()?.message ?: "Probe failed", collectSecrets())
            if (existing != null) {
                dao.upsertAiProvider(existing.copy(lastStatus = "FAILED: ${safe.take(60)}", lastLatencyMs = latency, updatedAtMs = System.currentTimeMillis()))
            }
            ProviderHealthReport(provider.id, false, latency, safe)
        }
    }

    private suspend fun isConfigured(provider: AiProviderId, cfg: ResearchCredentialsConfig): Boolean {
        return when (provider) {
            AiProviderId.GEMINI -> {
                val st = geminiGateway.getBackendStatus()
                st.mode != AiProviderMode.BLOCKED_MISSING_CREDENTIALS
            }
            AiProviderId.OPENAI -> cfg.hasOpenAiKey
            AiProviderId.OPENROUTER -> cfg.hasOpenRouterKey
            AiProviderId.GROQ -> cfg.hasGroqKey
            AiProviderId.DEEPSEEK -> cfg.hasDeepSeekKey
            AiProviderId.HUGGING_FACE -> cfg.hasHuggingFaceToken
            AiProviderId.OLLAMA -> {
                val u = cfg.ollamaBaseUrl.trim().lowercase()
                u.startsWith("http://") || u.startsWith("https://")
            }
        }
    }

    private suspend fun buildCandidateOrder(
        preferred: String,
        fallbackEnabled: Boolean,
        dbProviders: List<AiProviderConfigEntity>,
        cfg: ResearchCredentialsConfig,
    ): List<AiProviderId> {
        val enabledIds = dbProviders.filter { it.enabled }.mapNotNull { AiProviderId.fromId(it.providerId) }
        val configured = enabledIds.filter { p ->
            when (p) {
                AiProviderId.OLLAMA -> isConfigured(p, cfg) && (
                    preferred.equals("OLLAMA", ignoreCase = true) ||
                        cfg.ollamaBaseUrl.trim().trimEnd('/') != "http://127.0.0.1:11434"
                    )
                else -> isConfigured(p, cfg)
            }
        }
        val prefEnum = AiProviderId.fromId(preferred)
        return if (prefEnum != null && !preferred.equals("AUTO", ignoreCase = true)) {
            val rest = if (fallbackEnabled) configured.filter { it != prefEnum } else emptyList()
            val primaryReady = if (isConfigured(prefEnum, cfg)) listOf(prefEnum) else emptyList()
            (primaryReady + rest).distinct()
        } else {
            configured.distinct()
        }
    }

    private suspend fun invokeSingleProvider(
        provider: AiProviderId,
        prompt: String,
        systemInstruction: String?,
        cfg: ResearchCredentialsConfig,
        timeoutMs: Long,
    ): Result<Triple<String, Long, String>> {
        return when (provider) {
            AiProviderId.GEMINI -> {
                geminiGateway.generateText(
                    prompt = prompt,
                    systemInstruction = systemInstruction,
                    timeoutMs = timeoutMs,
                ).map { text -> Triple(text, 0L, NovaAiGateway.DEFAULT_TEXT_MODEL) }
            }
            AiProviderId.OPENAI -> {
                val key = credentialsStore.getOpenAiKey()
                    ?: return Result.failure(MissingCredentialsException("OpenAI key missing."))
                callOpenAiCompatible(
                    baseUrl = cfg.openAiBaseUrl,
                    apiKey = key,
                    model = cfg.openAiModel,
                    prompt = prompt,
                    systemInstruction = systemInstruction,
                    timeoutMs = timeoutMs,
                )
            }
            AiProviderId.OPENROUTER -> {
                val key = credentialsStore.getOpenRouterKey()
                    ?: return Result.failure(MissingCredentialsException("OpenRouter key missing."))
                callOpenAiCompatible(
                    baseUrl = openRouterBaseUrlOverride ?: AiProviderId.OPENROUTER.defaultBaseUrl,
                    apiKey = key,
                    model = cfg.openRouterModel,
                    prompt = prompt,
                    systemInstruction = systemInstruction,
                    extraHeaders = mapOf("X-Title" to "NOVA EARNING AI"),
                    timeoutMs = timeoutMs,
                )
            }
            AiProviderId.GROQ -> {
                val key = credentialsStore.getGroqKey()
                    ?: return Result.failure(MissingCredentialsException("Groq API key missing."))
                callOpenAiCompatible(
                    baseUrl = groqBaseUrlOverride ?: AiProviderId.GROQ.defaultBaseUrl,
                    apiKey = key,
                    model = cfg.groqModel,
                    prompt = prompt,
                    systemInstruction = systemInstruction,
                    timeoutMs = timeoutMs,
                )
            }
            AiProviderId.DEEPSEEK -> {
                val key = credentialsStore.getDeepSeekKey()
                    ?: return Result.failure(MissingCredentialsException("DeepSeek API key missing."))
                callOpenAiCompatible(
                    baseUrl = deepSeekBaseUrlOverride ?: AiProviderId.DEEPSEEK.defaultBaseUrl,
                    apiKey = key,
                    model = cfg.deepSeekModel,
                    prompt = prompt,
                    systemInstruction = systemInstruction,
                    timeoutMs = timeoutMs,
                )
            }
            AiProviderId.HUGGING_FACE -> {
                val token = credentialsStore.getHuggingFaceToken()
                    ?: return Result.failure(MissingCredentialsException("Hugging Face token missing."))
                callOpenAiCompatible(
                    baseUrl = huggingFaceBaseUrlOverride ?: AiProviderId.HUGGING_FACE.defaultBaseUrl,
                    apiKey = token,
                    model = cfg.huggingFaceModel,
                    prompt = prompt,
                    systemInstruction = systemInstruction,
                    timeoutMs = timeoutMs,
                )
            }
            AiProviderId.OLLAMA -> {
                callOllamaChat(
                    baseUrl = cfg.ollamaBaseUrl,
                    model = cfg.ollamaModel,
                    prompt = prompt,
                    systemInstruction = systemInstruction,
                    timeoutMs = timeoutMs,
                )
            }
        }
    }

    private suspend fun callOpenAiCompatible(
        baseUrl: String,
        apiKey: String,
        model: String,
        prompt: String,
        systemInstruction: String?,
        extraHeaders: Map<String, String> = emptyMap(),
        timeoutMs: Long,
    ): Result<Triple<String, Long, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanBase = baseUrl.trimEnd('/')
            val endpoint = if (cleanBase.endsWith("/chat/completions")) cleanBase else "$cleanBase/chat/completions"
            val messages = JSONArray().apply {
                if (!systemInstruction.isNullOrBlank()) {
                    put(JSONObject().put("role", "system").put("content", systemInstruction))
                }
                put(JSONObject().put("role", "user").put("content", prompt))
            }
            val payload = JSONObject()
                .put("model", model)
                .put("messages", messages)
                .put("temperature", 0.3)

            val builder = Request.Builder()
                .url(endpoint)
                .header("Authorization", "Bearer $apiKey")
                .header("Content-Type", "application/json")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            extraHeaders.forEach { (k, v) -> builder.header(k, v) }

            withTimeout(timeoutMs) {
                httpClient.newCall(builder.build()).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        val msg = runCatching {
                            JSONObject(raw).optJSONObject("error")?.optString("message")
                        }.getOrNull().orEmpty()
                        error("HTTP ${resp.code}: ${msg.ifBlank { raw.take(160) }}")
                    }
                    val root = JSONObject(raw)
                    val content = root.optJSONArray("choices")
                        ?.optJSONObject(0)
                        ?.optJSONObject("message")
                        ?.optString("content")
                        ?.trim()
                        .orEmpty()
                    if (content.isBlank()) error("Provider returned empty completion.")
                    val totalTokens = root.optJSONObject("usage")?.optLong("total_tokens", 0L) ?: 0L
                    Triple(content, totalTokens, model)
                }
            }
        }
    }

    private suspend fun callOllamaChat(
        baseUrl: String,
        model: String,
        prompt: String,
        systemInstruction: String?,
        timeoutMs: Long,
    ): Result<Triple<String, Long, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanBase = baseUrl.trimEnd('/')
            val endpoint = "$cleanBase/api/chat"
            val messages = JSONArray().apply {
                if (!systemInstruction.isNullOrBlank()) {
                    put(JSONObject().put("role", "system").put("content", systemInstruction))
                }
                put(JSONObject().put("role", "user").put("content", prompt))
            }
            val payload = JSONObject()
                .put("model", model)
                .put("messages", messages)
                .put("stream", false)

            val request = Request.Builder()
                .url(endpoint)
                .header("Content-Type", "application/json")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            withTimeout(timeoutMs) {
                httpClient.newCall(request).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error("Ollama HTTP ${resp.code}: ${raw.take(150)}")
                    val root = JSONObject(raw)
                    val content = root.optJSONObject("message")?.optString("content")?.trim().orEmpty()
                    if (content.isBlank()) error("Ollama returned empty message.")
                    val tokens = root.optLong("eval_count", 0L) + root.optLong("prompt_eval_count", 0L)
                    Triple(content, tokens, model)
                }
            }
        }
    }

    private suspend fun collectSecrets(): List<String> = listOfNotNull(
        credentialsStore.getGeminiApiKey(),
        credentialsStore.getOpenAiKey(),
        credentialsStore.getOpenRouterKey(),
        credentialsStore.getGroqKey(),
        credentialsStore.getHuggingFaceToken(),
        credentialsStore.getDeepSeekKey(),
    )

    companion object {
        private val defaultClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(40, TimeUnit.SECONDS)
                .writeTimeout(20, TimeUnit.SECONDS)
                .build()
        }
    }
}
