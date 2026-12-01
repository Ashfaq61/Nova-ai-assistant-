package com.example.data.remote

import android.content.Context
import com.example.BuildConfig
import com.example.data.local.ResearchCredentialsStore
import com.example.domain.AiProviderMode
import com.example.domain.NovaAiGateway
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class ConnectionProbeResult(
    val serviceId: String,
    val serviceName: String,
    val connected: Boolean,
    val statusLabel: String,
    val latencyMs: Long,
    val details: String,
    val checkedAtMs: Long = System.currentTimeMillis(),
)

data class AppUpdateCheckResult(
    val checked: Boolean,
    val updateAvailable: Boolean,
    val currentVersion: String,
    val latestTag: String,
    val releaseName: String,
    val downloadApkUrl: String?,
    val releaseHtmlUrl: String?,
    val notes: String,
)

class LiveConnectionTester(
    private val httpClient: OkHttpClient = defaultClient,
    private val geminiBaseUrl: String = "https://generativelanguage.googleapis.com",
    private val telegramBaseUrl: String = "https://api.telegram.org",
    private val googleSearchBaseUrl: String = "https://www.googleapis.com",
    private val youtubeBaseUrl: String = "https://www.googleapis.com",
    private val githubBaseUrl: String = "https://api.github.com",
) {

    suspend fun testAiService(context: Context, overrideGeminiKey: String? = null): ConnectionProbeResult =
        withContext(Dispatchers.IO) {
            val start = System.currentTimeMillis()
            val gateway = NovaAiGateway(context = context, httpClient = httpClient, geminiBaseUrl = geminiBaseUrl)
            val status = gateway.getBackendStatus()
            val cleanOverride = overrideGeminiKey?.trim().orEmpty()

            if (cleanOverride.isNotBlank()) {
                return@withContext probeGeminiKey(cleanOverride, start)
            }

            when (status.mode) {
                AiProviderMode.FIREBASE_AI_LOGIC -> {
                    val result = gateway.generateText(
                        prompt = "Reply strictly with OK.",
                        timeoutMs = 15_000L,
                    )
                    val latency = System.currentTimeMillis() - start
                    result.fold(
                        onSuccess = { reply ->
                            ConnectionProbeResult(
                                serviceId = "ai_service",
                                serviceName = "Firebase AI Logic / Gemini",
                                connected = true,
                                statusLabel = "CONNECTED (FIREBASE AI)",
                                latencyMs = latency,
                                details = "Live probe succeeded: ${reply.take(60)}",
                            )
                        },
                        onFailure = { err ->
                            ConnectionProbeResult(
                                serviceId = "ai_service",
                                serviceName = "Firebase AI Logic / Gemini",
                                connected = false,
                                statusLabel = "PROBE FAILED",
                                latencyMs = latency,
                                details = sanitizeError(err.message, emptyList()),
                            )
                        },
                    )
                }

                AiProviderMode.USER_GEMINI_KEY -> {
                    val savedKey = ResearchCredentialsStore(context).getGeminiApiKey().orEmpty()
                    probeGeminiKey(savedKey, start)
                }

                AiProviderMode.BLOCKED_MISSING_CREDENTIALS -> {
                    ConnectionProbeResult(
                        serviceId = "ai_service",
                        serviceName = "Firebase AI Logic / Gemini",
                        connected = false,
                        statusLabel = "BLOCKED BY MISSING CREDENTIALS",
                        latencyMs = System.currentTimeMillis() - start,
                        details = status.details,
                    )
                }
            }
        }

    private fun probeGeminiKey(apiKey: String, startMs: Long): ConnectionProbeResult {
        return runCatching {
            val req = Request.Builder()
                .url("${geminiBaseUrl.trimEnd('/')}/v1beta/models?pageSize=1")
                .header("x-goog-api-key", apiKey)
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val latency = System.currentTimeMillis() - startMs
                if (resp.isSuccessful) {
                    ConnectionProbeResult(
                        serviceId = "ai_service",
                        serviceName = "Gemini API",
                        connected = true,
                        statusLabel = "CONNECTED (HTTP ${resp.code})",
                        latencyMs = latency,
                        details = "Gemini API key verified via /v1beta/models.",
                    )
                } else {
                    val msg = runCatching {
                        JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
                    }.getOrDefault("")
                    ConnectionProbeResult(
                        serviceId = "ai_service",
                        serviceName = "Gemini API",
                        connected = false,
                        statusLabel = "FAILED (HTTP ${resp.code})",
                        latencyMs = latency,
                        details = sanitizeError(msg.ifBlank { body.take(160) }, listOf(apiKey)),
                    )
                }
            }
        }.getOrElse { err ->
            ConnectionProbeResult(
                serviceId = "ai_service",
                serviceName = "Gemini API",
                connected = false,
                statusLabel = "CONNECTION ERROR",
                latencyMs = System.currentTimeMillis() - startMs,
                details = sanitizeError(err.message, listOf(apiKey)),
            )
        }
    }

    suspend fun testTelegramBot(botToken: String): ConnectionProbeResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        val clean = botToken.trim()
        if (clean.isBlank()) {
            return@withContext ConnectionProbeResult(
                serviceId = "telegram_bot",
                serviceName = "Telegram Bot API",
                connected = false,
                statusLabel = "PUBLIC PREVIEW ONLY",
                latencyMs = 0L,
                details = "No Bot Token configured. Public @handles work via HTTPS web preview; private/admin channels require a BotFather token.",
            )
        }
        runCatching {
            val req = Request.Builder()
                .url("${telegramBaseUrl.trimEnd('/')}/bot$clean/getMe")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val latency = System.currentTimeMillis() - start
                if (resp.isSuccessful) {
                    val json = JSONObject(body)
                    val ok = json.optBoolean("ok", false)
                    val username = json.optJSONObject("result")?.optString("username").orEmpty()
                    if (ok && username.isNotBlank()) {
                        ConnectionProbeResult(
                            serviceId = "telegram_bot",
                            serviceName = "Telegram Bot API",
                            connected = true,
                            statusLabel = "CONNECTED (@$username)",
                            latencyMs = latency,
                            details = "Bot verified cleanly via Telegram getMe.",
                        )
                    } else {
                        ConnectionProbeResult(
                            serviceId = "telegram_bot",
                            serviceName = "Telegram Bot API",
                            connected = false,
                            statusLabel = "AUTH REJECTED",
                            latencyMs = latency,
                            details = sanitizeError(json.optString("description"), listOf(clean)),
                        )
                    }
                } else {
                    ConnectionProbeResult(
                        serviceId = "telegram_bot",
                        serviceName = "Telegram Bot API",
                        connected = false,
                        statusLabel = "FAILED (HTTP ${resp.code})",
                        latencyMs = latency,
                        details = sanitizeError(body.take(150), listOf(clean)),
                    )
                }
            }
        }.getOrElse { err ->
            ConnectionProbeResult(
                serviceId = "telegram_bot",
                serviceName = "Telegram Bot API",
                connected = false,
                statusLabel = "NETWORK ERROR",
                latencyMs = System.currentTimeMillis() - start,
                details = sanitizeError(err.message, listOf(clean)),
            )
        }
    }

    suspend fun testGoogleSearch(apiKey: String, cx: String): ConnectionProbeResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        val key = apiKey.trim()
        val engineId = cx.trim()
        if (key.isBlank() || engineId.isBlank()) {
            return@withContext ConnectionProbeResult(
                serviceId = "google_search",
                serviceName = "Google Custom Search",
                connected = false,
                statusLabel = "BLOCKED BY MISSING CREDENTIALS",
                latencyMs = 0L,
                details = "Both Google Search API Key and Search Engine CX ID are required (optional; public API feeds stay active).",
            )
        }
        runCatching {
            val url = "${googleSearchBaseUrl.trimEnd('/')}/customsearch/v1" +
                "?key=${URLEncoder.encode(key, "UTF-8")}" +
                "&cx=${URLEncoder.encode(engineId, "UTF-8")}" +
                "&num=1&q=remote+work"
            val req = Request.Builder().url(url).get().build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val latency = System.currentTimeMillis() - start
                if (resp.isSuccessful) {
                    val count = JSONObject(body).optJSONArray("items")?.length() ?: 0
                    ConnectionProbeResult(
                        serviceId = "google_search",
                        serviceName = "Google Custom Search",
                        connected = true,
                        statusLabel = "CONNECTED ($count result)",
                        latencyMs = latency,
                        details = "Custom Search API & CX verified live.",
                    )
                } else {
                    val msg = runCatching {
                        JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
                    }.getOrDefault("")
                    ConnectionProbeResult(
                        serviceId = "google_search",
                        serviceName = "Google Custom Search",
                        connected = false,
                        statusLabel = "FAILED (HTTP ${resp.code})",
                        latencyMs = latency,
                        details = sanitizeError(msg.ifBlank { body.take(150) }, listOf(key, engineId)),
                    )
                }
            }
        }.getOrElse { err ->
            ConnectionProbeResult(
                serviceId = "google_search",
                serviceName = "Google Custom Search",
                connected = false,
                statusLabel = "CONNECTION ERROR",
                latencyMs = System.currentTimeMillis() - start,
                details = sanitizeError(err.message, listOf(key)),
            )
        }
    }

    suspend fun testYouTubeApi(apiKey: String, oauthClientId: String): ConnectionProbeResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        val key = apiKey.trim()
        val cleanOauth = oauthClientId.trim()
        val oauthHint = if (cleanOauth.isBlank()) {
            "OAuth Client ID not set."
        } else if (cleanOauth.endsWith(".apps.googleusercontent.com")) {
            "OAuth Client ID format valid."
        } else {
            "Warning: OAuth Client ID usually ends with .apps.googleusercontent.com."
        }

        if (key.isBlank()) {
            return@withContext ConnectionProbeResult(
                serviceId = "youtube_api",
                serviceName = "YouTube Data API v3",
                connected = false,
                statusLabel = "PUBLIC FALLBACK MODE",
                latencyMs = 0L,
                details = "YouTube API key not entered. Public HTML fallback active. $oauthHint",
            )
        }
        runCatching {
            val url = "${youtubeBaseUrl.trimEnd('/')}/youtube/v3/search?part=snippet&type=video&maxResults=1&q=freelancing" +
                "&key=${URLEncoder.encode(key, "UTF-8")}"
            val req = Request.Builder().url(url).get().build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val latency = System.currentTimeMillis() - start
                if (resp.isSuccessful) {
                    val items = JSONObject(body).optJSONArray("items")?.length() ?: 0
                    ConnectionProbeResult(
                        serviceId = "youtube_api",
                        serviceName = "YouTube Data API v3",
                        connected = true,
                        statusLabel = "CONNECTED ($items video)",
                        latencyMs = latency,
                        details = "YouTube Data API v3 verified live. $oauthHint",
                    )
                } else {
                    val msg = runCatching {
                        JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
                    }.getOrDefault("")
                    ConnectionProbeResult(
                        serviceId = "youtube_api",
                        serviceName = "YouTube Data API v3",
                        connected = false,
                        statusLabel = "FAILED (HTTP ${resp.code})",
                        latencyMs = latency,
                        details = "${sanitizeError(msg.ifBlank { body.take(140) }, listOf(key))} | $oauthHint",
                    )
                }
            }
        }.getOrElse { err ->
            ConnectionProbeResult(
                serviceId = "youtube_api",
                serviceName = "YouTube Data API v3",
                connected = false,
                statusLabel = "CONNECTION ERROR",
                latencyMs = System.currentTimeMillis() - start,
                details = sanitizeError(err.message, listOf(key)),
            )
        }
    }

    suspend fun testGitHubToken(token: String): ConnectionProbeResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        val clean = token.trim()
        if (clean.isBlank()) {
            return@withContext ConnectionProbeResult(
                serviceId = "github_pat",
                serviceName = "GitHub CI/CD Token",
                connected = false,
                statusLabel = "BLOCKED BY MISSING CREDENTIALS",
                latencyMs = 0L,
                details = "Enter a GitHub Personal Access Token (repo + workflow scopes).",
            )
        }
        runCatching {
            val req = Request.Builder()
                .url("${githubBaseUrl.trimEnd('/')}/user")
                .header("Authorization", "Bearer $clean")
                .header("Accept", "application/vnd.github+json")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val latency = System.currentTimeMillis() - start
                if (resp.isSuccessful) {
                    val login = JSONObject(body).optString("login")
                    val scopes = resp.header("X-OAuth-Scopes").orEmpty()
                    ConnectionProbeResult(
                        serviceId = "github_pat",
                        serviceName = "GitHub CI/CD Token",
                        connected = true,
                        statusLabel = "CONNECTED (@$login)",
                        latencyMs = latency,
                        details = "Authenticated as @$login${if (scopes.isNotBlank()) " • Scopes: $scopes" else ""}",
                    )
                } else {
                    ConnectionProbeResult(
                        serviceId = "github_pat",
                        serviceName = "GitHub CI/CD Token",
                        connected = false,
                        statusLabel = "FAILED (HTTP ${resp.code})",
                        latencyMs = latency,
                        details = sanitizeError(body.take(160), listOf(clean)),
                    )
                }
            }
        }.getOrElse { err ->
            ConnectionProbeResult(
                serviceId = "github_pat",
                serviceName = "GitHub CI/CD Token",
                connected = false,
                statusLabel = "CONNECTION ERROR",
                latencyMs = System.currentTimeMillis() - start,
                details = sanitizeError(err.message, listOf(clean)),
            )
        }
    }

    suspend fun testBackendScheduler(url: String, bearerToken: String? = null): ConnectionProbeResult =
        withContext(Dispatchers.IO) {
            val start = System.currentTimeMillis()
            val cleanUrl = url.trim()
            if (cleanUrl.isBlank()) {
                return@withContext ConnectionProbeResult(
                    serviceId = "backend_scheduler",
                    serviceName = "Optional Backend Sync",
                    connected = false,
                    statusLabel = "NOT CONFIGURED",
                    latencyMs = 0L,
                    details = "No backend scheduler HTTPS URL set. Local Room + WorkManager scheduler remain active.",
                )
            }
            if (!cleanUrl.startsWith("https://", ignoreCase = true) && !cleanUrl.startsWith("http://127.0.0.1")) {
                return@withContext ConnectionProbeResult(
                    serviceId = "backend_scheduler",
                    serviceName = "Optional Backend Sync",
                    connected = false,
                    statusLabel = "INVALID URL",
                    latencyMs = 0L,
                    details = "Backend URL must use https:// for transport security.",
                )
            }
            runCatching {
                val builder = Request.Builder().url(cleanUrl).get()
                if (!bearerToken.isNullOrBlank()) {
                    builder.header("Authorization", "Bearer ${bearerToken.trim()}")
                }
                httpClient.newCall(builder.build()).execute().use { resp ->
                    val latency = System.currentTimeMillis() - start
                    ConnectionProbeResult(
                        serviceId = "backend_scheduler",
                        serviceName = "Optional Backend Sync",
                        connected = resp.isSuccessful,
                        statusLabel = if (resp.isSuccessful) "REACHABLE (HTTP ${resp.code})" else "HTTP ${resp.code}",
                        latencyMs = latency,
                        details = if (resp.isSuccessful) {
                            "Endpoint responded HTTP ${resp.code}."
                        } else {
                            "Endpoint returned HTTP ${resp.code}."
                        },
                    )
                }
            }.getOrElse { err ->
                ConnectionProbeResult(
                    serviceId = "backend_scheduler",
                    serviceName = "Optional Backend Sync",
                    connected = false,
                    statusLabel = "UNREACHABLE",
                    latencyMs = System.currentTimeMillis() - start,
                    details = sanitizeError(err.message, listOfNotNull(bearerToken)),
                )
            }
        }

    suspend fun checkGitHubLatestRelease(
        repoSlug: String,
        token: String? = null,
        currentVersionName: String = BuildConfig.VERSION_NAME,
    ): AppUpdateCheckResult = withContext(Dispatchers.IO) {
        val cleanSlug = repoSlug.trim().removePrefix("https://github.com/").trim('/')
        if (!cleanSlug.contains('/')) {
            return@withContext AppUpdateCheckResult(
                checked = false,
                updateAvailable = false,
                currentVersion = currentVersionName,
                latestTag = "",
                releaseName = "",
                downloadApkUrl = null,
                releaseHtmlUrl = null,
                notes = "Set a valid GitHub repository (owner/repo) in Update Settings or connect GitHub CI/CD first.",
            )
        }
        runCatching {
            val builder = Request.Builder()
                .url("${githubBaseUrl.trimEnd('/')}/repos/$cleanSlug/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .get()
            if (!token.isNullOrBlank()) {
                builder.header("Authorization", "Bearer ${token.trim()}")
            }
            httpClient.newCall(builder.build()).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.code == 404) {
                    return@use AppUpdateCheckResult(
                        checked = true,
                        updateAvailable = false,
                        currentVersion = currentVersionName,
                        latestTag = "",
                        releaseName = "",
                        downloadApkUrl = null,
                        releaseHtmlUrl = "https://github.com/$cleanSlug/releases",
                        notes = "No published GitHub releases found yet for $cleanSlug.",
                    )
                }
                if (!resp.isSuccessful) {
                    return@use AppUpdateCheckResult(
                        checked = false,
                        updateAvailable = false,
                        currentVersion = currentVersionName,
                        latestTag = "",
                        releaseName = "",
                        downloadApkUrl = null,
                        releaseHtmlUrl = null,
                        notes = "Release check failed (HTTP ${resp.code}).",
                    )
                }
                val json = JSONObject(body)
                val tag = json.optString("tag_name").trim()
                val name = json.optString("name").ifBlank { tag }
                val htmlUrl = json.optString("html_url").takeIf { it.isNotBlank() }
                val notes = json.optString("body").take(300)
                val assets = json.optJSONArray("assets")
                var apkUrl: String? = null
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val a = assets.optJSONObject(i) ?: continue
                        val assetName = a.optString("name")
                        if (assetName.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = a.optString("browser_download_url").takeIf { it.isNotBlank() }
                            break
                        }
                    }
                }
                val normalizedRemote = tag.removePrefix("v").trim()
                val normalizedLocal = currentVersionName.removePrefix("v").trim()
                val updateAvail = normalizedRemote.isNotBlank() && compareSemVer(normalizedRemote, normalizedLocal) > 0
                AppUpdateCheckResult(
                    checked = true,
                    updateAvailable = updateAvail,
                    currentVersion = currentVersionName,
                    latestTag = tag,
                    releaseName = name,
                    downloadApkUrl = apkUrl,
                    releaseHtmlUrl = htmlUrl,
                    notes = if (updateAvail) {
                        "New version $tag is available (installed: v$currentVersionName)."
                    } else {
                        "App is up to date (installed: v$currentVersionName, latest: $tag)."
                    } + if (notes.isNotBlank()) "\n$notes" else "",
                )
            }
        }.getOrElse { err ->
            AppUpdateCheckResult(
                checked = false,
                updateAvailable = false,
                currentVersion = currentVersionName,
                latestTag = "",
                releaseName = "",
                downloadApkUrl = null,
                releaseHtmlUrl = null,
                notes = "Update check failed: ${sanitizeError(err.message, listOfNotNull(token))}",
            )
        }
    }

    private fun compareSemVer(remote: String, local: String): Int {
        val rParts = remote.split(Regex("[^0-9]+")).mapNotNull { it.toIntOrNull() }
        val lParts = local.split(Regex("[^0-9]+")).mapNotNull { it.toIntOrNull() }
        val len = maxOf(rParts.size, lParts.size)
        for (i in 0 until len) {
            val r = rParts.getOrElse(i) { 0 }
            val l = lParts.getOrElse(i) { 0 }
            if (r != l) return r.compareTo(l)
        }
        return 0
    }

    private fun sanitizeError(message: String?, secrets: List<String>): String {
        var clean = message.orEmpty().ifBlank { "Unknown connection error." }
        secrets.filter { it.length > 4 }.forEach { secret ->
            clean = clean.replace(secret, "***")
        }
        return clean.take(220)
    }

    companion object {
        private val defaultClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(12, TimeUnit.SECONDS)
                .build()
        }
    }
}
