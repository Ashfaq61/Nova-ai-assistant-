package com.example.data.remote

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.InetAddress
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class RawWebDiscovery(
    val source: String,
    val title: String,
    val url: String,
    val snippet: String,
    val fetchedPageTermsExcerpt: String = "",
)

data class RawYouTubeDiscovery(
    val videoId: String,
    val title: String,
    val channelName: String,
    val videoUrl: String,
    val description: String,
    val transcriptExcerpt: String,
)

class InternetResearchService {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val browserUserAgent =
        "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    suspend fun searchInternetOpportunities(
        queries: List<String>,
    ): Pair<List<RawWebDiscovery>, List<String>> = withContext(Dispatchers.IO) {
        val discoveries = mutableListOf<RawWebDiscovery>()
        val errors = mutableListOf<String>()

        // 1. Reddit public communities (beermoney, remotework, WorkOnline, AIJobs, Pakistan)
        val redditQueries = listOf(
            "remote AI data annotation evaluation Pakistan free",
            "legitimate free microtask freelance websites 2026",
        ) + queries.take(1)

        redditQueries.distinct().forEach { query ->
            runCatching {
                val encoded = URLEncoder.encode(query, "UTF-8")
                val url = "https://www.reddit.com/search.json?q=$encoded&sort=new&limit=8"
                val jsonText = fetchText(url, "NovaEarningAI-Research/1.0")
                val root = JSONObject(jsonText)
                val children = root.optJSONObject("data")?.optJSONArray("children")
                if (children != null) {
                    for (i in 0 until children.length()) {
                        val post = children.optJSONObject(i)?.optJSONObject("data") ?: continue
                        val title = post.optString("title").trim()
                        val permalink = "https://www.reddit.com${post.optString("permalink")}"
                        val externalUrl = post.optString("url_overridden_by_dest").ifBlank { permalink }
                        val selftext = post.optString("selftext").take(350)
                        val sub = post.optString("subreddit_name_prefixed", "Reddit")
                        if (title.isNotBlank()) {
                            discoveries += RawWebDiscovery(
                                source = sub,
                                title = title,
                                url = externalUrl,
                                snippet = selftext.ifBlank { "Reddit community discussion from $sub" },
                            )
                        }
                    }
                }
            }.onFailure { errors += "Reddit search: ${it.message}" }
        }

        // 2. Remotive public remote jobs API (AI, writing, translation, data)
        runCatching {
            val jsonText = fetchText("https://remotive.com/api/remote-jobs?limit=8", browserUserAgent)
            val root = JSONObject(jsonText)
            val jobs = root.optJSONArray("jobs")
            if (jobs != null) {
                for (i in 0 until jobs.length()) {
                    val job = jobs.optJSONObject(i) ?: continue
                    val title = job.optString("title").trim()
                    val company = job.optString("company_name").trim()
                    val jobUrl = job.optString("url").trim()
                    val region = job.optString("candidate_required_location", "Worldwide")
                    val salary = job.optString("salary", "Not listed")
                    if (title.isNotBlank() && jobUrl.startsWith("https://")) {
                        discoveries += RawWebDiscovery(
                            source = "Remotive Remote Jobs",
                            title = "$company — $title",
                            url = jobUrl,
                            snippet = "Region: $region | Compensation: $salary | Category: ${job.optString("category")}",
                        )
                    }
                }
            }
        }.onFailure { errors += "Remotive API: ${it.message}" }

        // 3. GitHub public repositories (open-source earning/freelance/AI datasets & tools)
        runCatching {
            val q = URLEncoder.encode("free remote jobs freelance microtask AI evaluation", "UTF-8")
            val jsonText = fetchText(
                "https://api.github.com/search/repositories?q=$q&sort=updated&per_page=5",
                "NovaEarningAI-Research/1.0",
            )
            val items = JSONObject(jsonText).optJSONArray("items")
            if (items != null) {
                for (i in 0 until items.length()) {
                    val repo = items.optJSONObject(i) ?: continue
                    val name = repo.optString("full_name")
                    val htmlUrl = repo.optString("html_url")
                    val desc = repo.optString("description", "")
                    if (name.isNotBlank()) {
                        discoveries += RawWebDiscovery(
                            source = "GitHub",
                            title = name,
                            url = htmlUrl,
                            snippet = desc.take(280),
                        )
                    }
                }
            }
        }.onFailure { errors += "GitHub search: ${it.message}" }

        // 4. Hugging Face public datasets (AI evaluation / labeling benchmarks)
        runCatching {
            val jsonText = fetchText(
                "https://huggingface.co/api/datasets?search=rlhf+annotation+evaluation&limit=5",
                browserUserAgent,
            )
            val arr = org.json.JSONArray(jsonText)
            for (i in 0 until arr.length()) {
                val ds = arr.optJSONObject(i) ?: continue
                val id = ds.optString("id")
                if (id.isNotBlank()) {
                    discoveries += RawWebDiscovery(
                        source = "Hugging Face",
                        title = "Hugging Face Dataset: $id",
                        url = "https://huggingface.co/datasets/$id",
                        snippet = "Public AI training/evaluation dataset ($id). Downloads: ${ds.optInt("downloads")}",
                    )
                }
            }
        }.onFailure { errors += "Hugging Face API: ${it.message}" }

        // 5. Public Web Search (Bing / DuckDuckGo HTML discovery)
        val webQueries = (queries + listOf("free AI data annotation remote work Pakistan Payoneer")).take(2)
        webQueries.forEach { q ->
            runCatching {
                val encoded = URLEncoder.encode(q, "UTF-8")
                val html = fetchText("https://html.duckduckgo.com/html/?q=$encoded", browserUserAgent)
                val linkRegex = Regex("""class="result__a"[^>]*href="([^"]+)"[^>]*>(.*?)</a>""", RegexOption.DOT_MATCHES_ALL)
                linkRegex.findAll(html).take(6).forEach { match ->
                    val rawHref = match.groupValues[1]
                    val cleanTitle = stripHtml(match.groupValues[2]).trim()
                    val cleanUrl = extractDuckDuckGoTarget(rawHref)
                    if (cleanTitle.isNotBlank() && cleanUrl.startsWith("https://")) {
                        discoveries += RawWebDiscovery(
                            source = "Web Search (DDG)",
                            title = cleanTitle,
                            url = cleanUrl,
                            snippet = "Discovered via web query: $q",
                        )
                    }
                }
            }.onFailure { errors += "Web search: ${it.message}" }
        }

        // Enrich top unique external discoveries with live terms/page excerpt check (never mark free blindly)
        val enriched = discoveries.distinctBy { it.url }.take(12).map { item ->
            val excerpt = if (isSafePublicHttpsUrl(item.url) && !item.url.contains("reddit.com")) {
                runCatching { fetchPageVisibleSummary(item.url) }.getOrDefault("")
            } else {
                ""
            }
            item.copy(fetchedPageTermsExcerpt = excerpt)
        }

        enriched to errors
    }

    suspend fun searchYouTubeOpportunities(
        queries: List<String>,
    ): Pair<List<RawYouTubeDiscovery>, List<String>> = withContext(Dispatchers.IO) {
        val results = mutableListOf<RawYouTubeDiscovery>()
        val errors = mutableListOf<String>()

        val targetQueries = queries.ifEmpty {
            listOf(
                "free online earning websites Pakistan no investment 2026",
                "AI data annotation training remote jobs tutorial",
            )
        }.take(2)

        targetQueries.forEach { q ->
            runCatching {
                val encoded = URLEncoder.encode(q, "UTF-8")
                val html = fetchText("https://www.youtube.com/results?search_query=$encoded", browserUserAgent)
                val videoIds = Regex(""""videoId":"([a-zA-Z0-9_-]{11})"""")
                    .findAll(html)
                    .map { it.groupValues[1] }
                    .distinct()
                    .take(4)
                    .toList()

                videoIds.forEach { vid ->
                    runCatching {
                        val videoUrl = "https://www.youtube.com/watch?v=$vid"
                        val watchHtml = fetchText(videoUrl, browserUserAgent)
                        val title = extractJsonField(watchHtml, "title")
                            ?: extractMetaTag(watchHtml, "og:title")
                            ?: "YouTube Video $vid"
                        val channel = extractJsonField(watchHtml, "ownerChannelName")
                            ?: extractJsonField(watchHtml, "author")
                            ?: "YouTube Creator"
                        val description = extractJsonField(watchHtml, "shortDescription")
                            ?: extractMetaTag(watchHtml, "og:description")
                            ?: ""
                        val transcript = fetchCaptionTranscriptIfAvailable(watchHtml)
                        results += RawYouTubeDiscovery(
                            videoId = vid,
                            title = unescapeJsonText(title).take(260),
                            channelName = unescapeJsonText(channel).take(120),
                            videoUrl = videoUrl,
                            description = unescapeJsonText(description).take(1500),
                            transcriptExcerpt = transcript.take(1500),
                        )
                    }.onFailure { err ->
                        errors += "YouTube video $vid: ${err.message}"
                    }
                }
            }.onFailure { err ->
                errors += "YouTube search '$q': ${err.message}"
            }
        }

        results.distinctBy { it.videoId } to errors
    }

    private fun fetchCaptionTranscriptIfAvailable(watchHtml: String): String {
        val baseUrlMatch = Regex(""""captionTracks":\[\{"baseUrl":"(https:[^"]+)"""").find(watchHtml)
            ?: return ""
        val rawUrl = baseUrlMatch.groupValues[1].replace("\\u0026", "&")
        if (!isSafePublicHttpsUrl(rawUrl)) return ""
        return runCatching {
            val xml = fetchText(rawUrl, browserUserAgent)
            stripHtml(xml).replace(Regex("\\s+"), " ").trim()
        }.getOrDefault("")
    }

    private fun fetchPageVisibleSummary(url: String): String {
        val html = fetchText(url, browserUserAgent)
        return stripHtml(html).replace(Regex("\\s+"), " ").trim().take(1200)
    }

    private fun fetchText(url: String, userAgent: String): String {
        require(isSafePublicHttpsUrl(url)) { "Blocked unsafe or non-HTTPS URL." }
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Accept-Language", "en-US,en;q=0.9")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("HTTP ${response.code} fetching $url")
            }
            return response.body?.string().orEmpty().take(350_000)
        }
    }

    // SSRF defense: strictly allow public HTTPS hosts and block loopback/private/link-local addresses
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
            Log.w("InternetResearch", "Blocked URL $rawUrl: ${it.message}")
            false
        }
    }

    private fun extractDuckDuckGoTarget(rawHref: String): String {
        val uddg = Regex("uddg=([^&]+)").find(rawHref)?.groupValues?.getOrNull(1)
        return if (uddg != null) {
            runCatching { java.net.URLDecoder.decode(uddg, "UTF-8") }.getOrDefault(rawHref)
        } else if (rawHref.startsWith("//")) {
            "https:$rawHref"
        } else {
            rawHref
        }
    }

    private fun extractMetaTag(html: String, property: String): String? {
        val regex = Regex("""<meta[^>]+(?:property|name)=["']$property["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        return regex.find(html)?.groupValues?.getOrNull(1)
    }

    private fun extractJsonField(html: String, key: String): String? {
        val regex = Regex(""""$key":"((?:\\.|[^"\\])*)"""")
        return regex.find(html)?.groupValues?.getOrNull(1)
    }

    private fun unescapeJsonText(text: String): String =
        text.replace("\\n", "\n")
            .replace("\\\"", "\"")
            .replace("\\u0026", "&")
            .replace("\\/", "/")

    private fun stripHtml(html: String): String =
        html.replace(Regex("<script[^>]*>.*?</script>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)), " ")
            .replace(Regex("<style[^>]*>.*?</style>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)), " ")
            .replace(Regex("<[^>]+>"), " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
}
