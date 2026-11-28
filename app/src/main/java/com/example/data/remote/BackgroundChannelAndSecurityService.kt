package com.example.data.remote

import android.util.Log
import com.example.data.local.GitHubPreferencesStore
import com.example.data.model.EarningPlatform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.InetAddress
import java.net.URI
import java.util.concurrent.TimeUnit

data class ApkSecurityReport(
    val platformName: String,
    val targetUrl: String,
    val isPlayStoreVerifiedLink: Boolean,
    val isHighRiskSideloadApk: Boolean,
    val summary: String,
)

class BackgroundChannelAndSecurityService {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val browserUa =
        "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    /**
     * Activity #1: Public Telegram channel monitoring via public HTTPS preview (`t.me/s/<handle>`).
     * Does not require or store private Telegram API tokens or user credentials.
     */
    suspend fun monitorPublicTelegramChannels(
        channelsCsv: String,
    ): Pair<List<RawWebDiscovery>, List<String>> = withContext(Dispatchers.IO) {
        val findings = mutableListOf<RawWebDiscovery>()
        val errors = mutableListOf<String>()

        val handles = channelsCsv.split(",")
            .map { it.trim().removePrefix("@").removePrefix("https://t.me/s/").removePrefix("https://t.me/") }
            .filter { it.matches(Regex("^[a-zA-Z0-9_]{4,64}$")) }
            .distinct()
            .take(4)

        handles.forEach { handle ->
            runCatching {
                val url = "https://t.me/s/$handle"
                val html = fetchPublicHttpsText(url)
                val msgRegex = Regex(
                    """class="tgme_widget_message_text[^"]*"[^>]*>(.*?)</div>""",
                    setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
                )
                val posts = msgRegex.findAll(html)
                    .map { cleanHtml(it.groupValues[1]).trim() }
                    .filter { it.length > 20 }
                    .toList()
                    .takeLast(4)

                posts.forEachIndexed { idx, postText ->
                    val extractedUrl = Regex("""https://[^\s<>"']+""").find(postText)?.value ?: url
                    findings += RawWebDiscovery(
                        source = "Telegram @$handle",
                        title = postText.take(90),
                        url = extractedUrl,
                        snippet = postText.take(360),
                        fetchedPageTermsExcerpt = "Public Telegram preview @$handle #${idx + 1}: ${postText.take(500)}",
                    )
                }
            }.onFailure { err ->
                errors += "Telegram @$handle: ${err.message}"
            }
        }
        findings to errors
    }

    /**
     * Activity #5 & #6: Website & APK Security Analysis (Play Policy compliant — static/URL/metadata inspection only;
     * never downloads or dynamically executes external APK/DEX files).
     */
    suspend fun analyzePlatformApkSecurity(
        platforms: List<EarningPlatform>,
    ): List<ApkSecurityReport> = withContext(Dispatchers.IO) {
        platforms.take(8).map { platform ->
            val appLink = platform.androidAppLink.orEmpty().trim()
            val targetUrl = appLink.ifBlank { platform.officialWebsite }
            val lower = targetUrl.lowercase()

            val isPlayStore = lower.startsWith("https://play.google.com/store/apps/")
            val isDirectApkLink = lower.endsWith(".apk") || lower.contains("/download-apk") || lower.contains("modapk")
            val mentionsRiskKeywords = listOf("mod", "crack", "hack", "guaranteed profit", "vip deposit")
                .any { platform.platformName.lowercase().contains(it) || lower.contains(it) }

            val summary = when {
                isDirectApkLink || mentionsRiskKeywords ->
                    "HIGH RISK: Sideloaded APK or suspicious pattern detected ($targetUrl). Blocked from autonomous install/execution."
                isPlayStore ->
                    "Verified Google Play Store app listing ($targetUrl); inspect permissions & reviews before installing."
                appLink.isBlank() ->
                    "Web-only platform (${platform.officialWebsite}); no standalone Android APK required."
                else ->
                    "External HTTPS app reference ($targetUrl); verify developer identity and Play Protect status."
            }

            ApkSecurityReport(
                platformName = platform.platformName,
                targetUrl = targetUrl,
                isPlayStoreVerifiedLink = isPlayStore,
                isHighRiskSideloadApk = isDirectApkLink || mentionsRiskKeywords,
                summary = summary,
            )
        }
    }

    /**
     * Activity #12: Background GitHub Actions build monitor when user has configured GitHub credentials locally.
     */
    suspend fun checkGitHubBuildStatus(
        prefsStore: GitHubPreferencesStore,
    ): String = withContext(Dispatchers.IO) {
        val config = prefsStore.configFlow.first()
        val token = prefsStore.getDecryptedToken()
        if (config.ownerLogin.isBlank() || config.repoName.isBlank() || token.isNullOrBlank()) {
            return@withContext "GitHub CI/CD not configured"
        }

        return@withContext runCatching {
            val apiUrl = "https://api.github.com/repos/${config.ownerLogin}/${config.repoName}/actions/runs?per_page=1"
            val req = Request.Builder()
                .url(apiUrl)
                .header("Accept", "application/vnd.github+json")
                .header("Authorization", "Bearer $token")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@runCatching "GitHub API HTTP ${resp.code}"
                }
                val body = resp.body?.string().orEmpty()
                val run = JSONObject(body).optJSONArray("workflow_runs")?.optJSONObject(0)
                    ?: return@runCatching "No workflow runs found for ${config.repoName}"
                val status = run.optString("status", "unknown")
                val conclusion = run.optString("conclusion", "pending")
                val number = run.optLong("run_number", 0L)
                "Run #$number: $status ($conclusion)"
            }
        }.getOrElse { err ->
            "GitHub monitor error: ${err.message}"
        }
    }

    /**
     * Section I: Optional user-configured secure backend API synchronization.
     */
    suspend fun syncWithOptionalBackend(
        backendUrl: String,
        userId: String,
        summaryPayload: JSONObject,
    ): Result<String> = withContext(Dispatchers.IO) {
        val trimmed = backendUrl.trim()
        if (trimmed.isBlank()) return@withContext Result.success("Local + Firestore sync only")
        if (!isSafePublicHttpsUrl(trimmed)) {
            return@withContext Result.failure(IllegalArgumentException("Backend URL must be a valid public HTTPS endpoint."))
        }

        return@withContext runCatching {
            val payload = JSONObject().apply {
                put("userId", userId)
                put("timestampMs", System.currentTimeMillis())
                put("summary", summaryPayload)
            }
            val request = Request.Builder()
                .url(trimmed)
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header("User-Agent", "NovaEarningAI/1.0")
                .build()
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) error("Backend sync HTTP ${resp.code}")
                "Synced to backend (${resp.code})"
            }
        }
    }

    private fun fetchPublicHttpsText(url: String): String {
        require(isSafePublicHttpsUrl(url)) { "Blocked non-HTTPS or private URL." }
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", browserUa)
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            return response.body?.string().orEmpty().take(300_000)
        }
    }

    private fun isSafePublicHttpsUrl(rawUrl: String): Boolean {
        return runCatching {
            val uri = URI(rawUrl)
            if (!uri.scheme.equals("https", ignoreCase = true)) return false
            val host = uri.host?.lowercase() ?: return false
            if (host == "localhost" || host.endsWith(".local")) return false
            val address = InetAddress.getByName(host)
            !(address.isLoopbackAddress ||
                address.isSiteLocalAddress ||
                address.isLinkLocalAddress ||
                address.isAnyLocalAddress)
        }.getOrElse {
            Log.w("BgSecurityService", "Blocked URL $rawUrl: ${it.message}")
            false
        }
    }

    private fun cleanHtml(raw: String): String =
        raw.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]+>"), " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace(Regex("\\s+"), " ")
}
