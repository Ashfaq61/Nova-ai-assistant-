package com.example.data.remote

import android.util.Log
import com.example.domain.UrlNormalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.InetAddress
import java.net.URI
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class RawWebDiscovery(
    val source: String,
    val sourceType: String = "WEB_SEARCH",
    val queryUsed: String = "",
    val title: String,
    val url: String,
    val snippet: String,
    val fetchedPageTermsExcerpt: String = "",
    val discoveredAtMs: Long = System.currentTimeMillis(),
    val pageHttpVerified: Boolean = false,
    val hasHttps: Boolean = url.startsWith("https://", ignoreCase = true),
    val detectedPaymentMethods: String = "",
    val detectedCountries: String = "",
    val detectedCategoryHint: String = "",
    val hasTermsOrPrivacyLink: Boolean = false,
)

data class SearchAttemptOutcome(
    val query: String,
    val source: String,
    val resultUrl: String,
    val extractedInfo: String,
    val error: String = "",
    val executedAtMs: Long = System.currentTimeMillis(),
)

data class InternetSearchBatchResult(
    val discoveries: List<RawWebDiscovery>,
    val attempts: List<SearchAttemptOutcome>,
    val errors: List<String>,
)

data class RawYouTubeDiscovery(
    val videoId: String,
    val title: String,
    val channelName: String,
    val videoUrl: String,
    val publishDate: String = "",
    val description: String = "",
    val descriptionLinks: List<String> = emptyList(),
    val mentionedPlatforms: List<String> = emptyList(),
    val transcriptExcerpt: String = "",
)

data class SearchServiceEndpoints(
    val remoteOkUrl: String = "https://remoteok.com/api",
    val remotiveBaseUrl: String = "https://remotive.com/api/remote-jobs",
    val arbeitnowUrl: String = "https://www.arbeitnow.com/api/job-board-api",
    val jobicyBaseUrl: String = "https://jobicy.com/api/v2/remote-jobs",
    val hnAlgoliaBaseUrl: String = "https://hn.algolia.com/api/v1/search",
    val githubSearchBaseUrl: String = "https://api.github.com/search/repositories",
    val huggingFaceBaseUrl: String = "https://huggingface.co/api/datasets",
    val redditSearchBaseUrl: String = "https://www.reddit.com/search.json",
    val duckDuckGoBaseUrl: String = "https://html.duckduckgo.com/html/",
    val googleCustomSearchBaseUrl: String = "https://www.googleapis.com/customsearch/v1",
    val youtubeDataApiBaseUrl: String = "https://www.googleapis.com/youtube/v3",
    val youtubeWebBaseUrl: String = "https://www.youtube.com",
)

class InternetResearchService(
    private val client: OkHttpClient = defaultClient(),
    private val endpoints: SearchServiceEndpoints = SearchServiceEndpoints(),
    private val enforcePublicHttpsOnly: Boolean = true,
) {

    private val browserUserAgent =
        "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    suspend fun searchInternetOpportunities(
        queries: List<String>,
        googleApiKey: String? = null,
        googleSearchCx: String? = null,
    ): Pair<List<RawWebDiscovery>, List<String>> {
        val batch = searchInternetOpportunitiesDetailed(
            queries = queries,
            googleApiKey = googleApiKey,
            googleSearchCx = googleSearchCx,
        )
        return batch.discoveries to batch.errors
    }

    suspend fun searchInternetOpportunitiesDetailed(
        queries: List<String>,
        googleApiKey: String? = null,
        googleSearchCx: String? = null,
    ): InternetSearchBatchResult = withContext(Dispatchers.IO) {
        val discoveries = mutableListOf<RawWebDiscovery>()
        val attempts = mutableListOf<SearchAttemptOutcome>()
        val errors = mutableListOf<String>()

        val effectiveQueries = queries.filter { it.isNotBlank() }.ifEmpty {
            listOf(
                "remote AI data annotation evaluation Pakistan free",
                "legitimate remote freelance writing microtask websites",
            )
        }
        val primaryQuery = effectiveQueries.first()

        // 0. Optional Official Google Custom Search JSON API (if user configured key + CX)
        if (!googleApiKey.isNullOrBlank() && !googleSearchCx.isNullOrBlank()) {
            effectiveQueries.take(2).forEach { q ->
                runCatching {
                    val url = "${endpoints.googleCustomSearchBaseUrl}?key=${encode(googleApiKey)}&cx=${encode(googleSearchCx)}&num=6&q=${encode(q)}"
                    val json = fetchTextWithRetry(url, browserUserAgent)
                    val items = JSONObject(json).optJSONArray("items")
                    var found = 0
                    if (items != null) {
                        for (i in 0 until items.length()) {
                            val obj = items.optJSONObject(i) ?: continue
                            val title = obj.optString("title").trim()
                            val link = obj.optString("link").trim()
                            val snippet = obj.optString("snippet").trim()
                            if (title.isNotBlank() && isAllowedUrl(link)) {
                                found++
                                discoveries += RawWebDiscovery(
                                    source = "Google Custom Search",
                                    sourceType = "GOOGLE_SEARCH",
                                    queryUsed = q,
                                    title = title,
                                    url = link,
                                    snippet = snippet.ifBlank { "Google search result for $q" },
                                )
                            }
                        }
                    }
                    attempts += SearchAttemptOutcome(
                        query = q,
                        source = "Google Custom Search",
                        resultUrl = "${endpoints.googleCustomSearchBaseUrl}?q=${encode(q)}",
                        extractedInfo = "Retrieved $found results",
                    )
                }.onFailure { err ->
                    val msg = "Google Search ($q): ${err.message}"
                    errors += msg
                    attempts += SearchAttemptOutcome(
                        query = q,
                        source = "Google Custom Search",
                        resultUrl = endpoints.googleCustomSearchBaseUrl,
                        extractedInfo = "",
                        error = msg,
                    )
                }
            }
        }

        // 1. RemoteOK Public Remote Jobs & Platforms JSON API
        runCatching {
            val jsonText = fetchTextWithRetry(endpoints.remoteOkUrl, "NovaEarningAI-Research/2.0")
            val arr = JSONArray(jsonText)
            val terms = effectiveQueries.flatMap { it.lowercase().split(" ") }.filter { it.length >= 4 }.toSet()
            var count = 0
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val company = obj.optString("company").trim()
                val position = obj.optString("position").trim()
                val jobUrl = obj.optString("url").trim()
                val location = obj.optString("location", "Worldwide").trim().ifBlank { "Worldwide" }
                val tagsArr = obj.optJSONArray("tags")
                val tags = buildList {
                    if (tagsArr != null) {
                        for (t in 0 until tagsArr.length()) add(tagsArr.optString(t))
                    }
                }.joinToString(", ")
                if (position.isBlank() || company.isBlank() || !isAllowedUrl(jobUrl)) continue
                val combined = "$company $position $tags".lowercase()
                val relevant = terms.isEmpty() || terms.any { combined.contains(it) } || count < 5
                if (relevant && count < 8) {
                    count++
                    discoveries += RawWebDiscovery(
                        source = "RemoteOK API",
                        sourceType = "API_FEED",
                        queryUsed = primaryQuery,
                        title = "$company — $position",
                        url = jobUrl,
                        snippet = "Company: $company | Location: $location | Tags: $tags",
                        detectedCountries = location,
                        detectedCategoryHint = classifyHint("$position $tags"),
                    )
                }
            }
            attempts += SearchAttemptOutcome(
                query = primaryQuery,
                source = "RemoteOK API",
                resultUrl = endpoints.remoteOkUrl,
                extractedInfo = "Parsed $count remote opportunities",
            )
        }.onFailure { err ->
            val msg = "RemoteOK API: ${err.message}"
            errors += msg
            attempts += SearchAttemptOutcome(primaryQuery, "RemoteOK API", endpoints.remoteOkUrl, "", msg)
        }

        // 2. Remotive Public Remote Jobs API
        runCatching {
            val remotiveUrl = "${endpoints.remotiveBaseUrl}?limit=10"
            val jsonText = fetchTextWithRetry(remotiveUrl, browserUserAgent)
            val jobs = JSONObject(jsonText).optJSONArray("jobs")
            var count = 0
            if (jobs != null) {
                for (i in 0 until jobs.length()) {
                    val job = jobs.optJSONObject(i) ?: continue
                    val title = job.optString("title").trim()
                    val company = job.optString("company_name").trim()
                    val jobUrl = job.optString("url").trim()
                    val region = job.optString("candidate_required_location", "Worldwide").ifBlank { "Worldwide" }
                    val salary = job.optString("salary", "Not stated").ifBlank { "Not stated" }
                    val cat = job.optString("category", "")
                    if (title.isNotBlank() && isAllowedUrl(jobUrl)) {
                        count++
                        discoveries += RawWebDiscovery(
                            source = "Remotive API",
                            sourceType = "API_FEED",
                            queryUsed = primaryQuery,
                            title = if (company.isNotBlank()) "$company — $title" else title,
                            url = jobUrl,
                            snippet = "Region: $region | Compensation: $salary | Category: $cat",
                            detectedCountries = region,
                            detectedCategoryHint = classifyHint("$title $cat"),
                        )
                    }
                }
            }
            attempts += SearchAttemptOutcome(
                query = primaryQuery,
                source = "Remotive API",
                resultUrl = remotiveUrl,
                extractedInfo = "Parsed $count remote jobs",
            )
        }.onFailure { err ->
            val msg = "Remotive API: ${err.message}"
            errors += msg
            attempts += SearchAttemptOutcome(primaryQuery, "Remotive API", endpoints.remotiveBaseUrl, "", msg)
        }

        // 3. Arbeitnow Public Job Board API
        runCatching {
            val jsonText = fetchTextWithRetry(endpoints.arbeitnowUrl, browserUserAgent)
            val dataArr = JSONObject(jsonText).optJSONArray("data")
            var count = 0
            if (dataArr != null) {
                for (i in 0 until dataArr.length()) {
                    val job = dataArr.optJSONObject(i) ?: continue
                    val remote = job.optBoolean("remote", false)
                    val title = job.optString("title").trim()
                    val company = job.optString("company_name").trim()
                    val url = job.optString("url").trim()
                    val location = job.optString("location", "Remote").trim()
                    if ((remote || count < 4) && title.isNotBlank() && isAllowedUrl(url) && count < 6) {
                        count++
                        discoveries += RawWebDiscovery(
                            source = "Arbeitnow API",
                            sourceType = "API_FEED",
                            queryUsed = primaryQuery,
                            title = if (company.isNotBlank()) "$company — $title" else title,
                            url = url,
                            snippet = "Remote: $remote | Location: $location",
                            detectedCountries = if (remote) "Remote ($location)" else location,
                            detectedCategoryHint = classifyHint(title),
                        )
                    }
                }
            }
            attempts += SearchAttemptOutcome(
                query = primaryQuery,
                source = "Arbeitnow API",
                resultUrl = endpoints.arbeitnowUrl,
                extractedInfo = "Parsed $count job board listings",
            )
        }.onFailure { err ->
            val msg = "Arbeitnow API: ${err.message}"
            errors += msg
            attempts += SearchAttemptOutcome(primaryQuery, "Arbeitnow API", endpoints.arbeitnowUrl, "", msg)
        }

        // 4. Jobicy Remote Jobs API
        runCatching {
            val jobicyUrl = "${endpoints.jobicyBaseUrl}?count=8"
            val jsonText = fetchTextWithRetry(jobicyUrl, browserUserAgent)
            val jobs = JSONObject(jsonText).optJSONArray("jobs")
            var count = 0
            if (jobs != null) {
                for (i in 0 until jobs.length()) {
                    val job = jobs.optJSONObject(i) ?: continue
                    val title = job.optString("jobTitle").trim()
                    val company = job.optString("companyName").trim()
                    val url = job.optString("url").trim()
                    val geo = job.optString("jobGeo", "Worldwide").ifBlank { "Worldwide" }
                    val excerpt = stripHtml(job.optString("jobExcerpt", "")).take(240)
                    if (title.isNotBlank() && isAllowedUrl(url)) {
                        count++
                        discoveries += RawWebDiscovery(
                            source = "Jobicy API",
                            sourceType = "API_FEED",
                            queryUsed = primaryQuery,
                            title = if (company.isNotBlank()) "$company — $title" else title,
                            url = url,
                            snippet = "Geo: $geo | $excerpt",
                            detectedCountries = geo,
                            detectedCategoryHint = classifyHint(title),
                        )
                    }
                }
            }
            attempts += SearchAttemptOutcome(
                query = primaryQuery,
                source = "Jobicy API",
                resultUrl = jobicyUrl,
                extractedInfo = "Parsed $count remote jobs",
            )
        }.onFailure { err ->
            val msg = "Jobicy API: ${err.message}"
            errors += msg
            attempts += SearchAttemptOutcome(primaryQuery, "Jobicy API", endpoints.jobicyBaseUrl, "", msg)
        }

        // 5. Hacker News Algolia Search API (tech, AI evaluation, bounties, remote freelance platforms)
        runCatching {
            val q = effectiveQueries.firstOrNull() ?: "remote AI data annotation freelance platform"
            val hnUrl = "${endpoints.hnAlgoliaBaseUrl}?query=${encode(q)}&tags=story&hitsPerPage=6"
            val jsonText = fetchTextWithRetry(hnUrl, "NovaEarningAI-Research/2.0")
            val hits = JSONObject(jsonText).optJSONArray("hits")
            var count = 0
            if (hits != null) {
                for (i in 0 until hits.length()) {
                    val hit = hits.optJSONObject(i) ?: continue
                    val title = hit.optString("title").trim()
                    val targetUrl = hit.optString("url").trim()
                    if (title.isNotBlank() && isAllowedUrl(targetUrl)) {
                        count++
                        discoveries += RawWebDiscovery(
                            source = "Hacker News",
                            sourceType = "COMMUNITY_SEARCH",
                            queryUsed = q,
                            title = title,
                            url = targetUrl,
                            snippet = "HN discussion (${hit.optInt("points")} pts, ${hit.optInt("num_comments")} comments): $title",
                        )
                    }
                }
            }
            attempts += SearchAttemptOutcome(q, "Hacker News", hnUrl, "Found $count HN external links")
        }.onFailure { err ->
            val msg = "Hacker News: ${err.message}"
            errors += msg
            attempts += SearchAttemptOutcome(primaryQuery, "Hacker News", endpoints.hnAlgoliaBaseUrl, "", msg)
        }

        // 6. Reddit public search JSON
        effectiveQueries.take(2).forEach { query ->
            val redditUrl = "${endpoints.redditSearchBaseUrl}?q=${encode(query)}&sort=new&limit=6"
            runCatching {
                val jsonText = fetchTextWithRetry(redditUrl, "NovaEarningAI-Research/2.0")
                val children = JSONObject(jsonText).optJSONObject("data")?.optJSONArray("children")
                var count = 0
                if (children != null) {
                    for (i in 0 until children.length()) {
                        val post = children.optJSONObject(i)?.optJSONObject("data") ?: continue
                        val title = post.optString("title").trim()
                        val permalink = "https://www.reddit.com${post.optString("permalink")}"
                        val externalUrl = post.optString("url_overridden_by_dest").ifBlank { permalink }
                        val selftext = post.optString("selftext").take(350)
                        val sub = post.optString("subreddit_name_prefixed", "Reddit")
                        if (title.isNotBlank() && isAllowedUrl(externalUrl)) {
                            count++
                            discoveries += RawWebDiscovery(
                                source = sub,
                                sourceType = "REDDIT",
                                queryUsed = query,
                                title = title,
                                url = externalUrl,
                                snippet = selftext.ifBlank { "Reddit discussion from $sub" },
                            )
                        }
                    }
                }
                attempts += SearchAttemptOutcome(query, "Reddit", redditUrl, "Parsed $count posts")
            }.onFailure { err ->
                val msg = "Reddit ($query): ${err.message}"
                errors += msg
                attempts += SearchAttemptOutcome(query, "Reddit", redditUrl, "", msg)
            }
        }

        // 7. GitHub public repositories (bounty/open-source/AI evaluation platforms)
        runCatching {
            val q = "remote freelance microtask AI evaluation bounty"
            val ghUrl = "${endpoints.githubSearchBaseUrl}?q=${encode(q)}&sort=updated&per_page=5"
            val jsonText = fetchTextWithRetry(ghUrl, "NovaEarningAI-Research/2.0")
            val items = JSONObject(jsonText).optJSONArray("items")
            var count = 0
            if (items != null) {
                for (i in 0 until items.length()) {
                    val repo = items.optJSONObject(i) ?: continue
                    val name = repo.optString("full_name")
                    val htmlUrl = repo.optString("html_url")
                    val desc = repo.optString("description", "")
                    if (name.isNotBlank() && isAllowedUrl(htmlUrl)) {
                        count++
                        discoveries += RawWebDiscovery(
                            source = "GitHub",
                            sourceType = "GITHUB",
                            queryUsed = q,
                            title = name,
                            url = htmlUrl,
                            snippet = desc.take(280),
                            detectedCategoryHint = "DEVELOPER_BOUNTY",
                        )
                    }
                }
            }
            attempts += SearchAttemptOutcome(q, "GitHub", ghUrl, "Found $count repositories")
        }.onFailure { err ->
            val msg = "GitHub search: ${err.message}"
            errors += msg
            attempts += SearchAttemptOutcome(primaryQuery, "GitHub", endpoints.githubSearchBaseUrl, "", msg)
        }

        // 8. Hugging Face public datasets
        runCatching {
            val hfUrl = "${endpoints.huggingFaceBaseUrl}?search=rlhf+annotation+evaluation&limit=4"
            val jsonText = fetchTextWithRetry(hfUrl, browserUserAgent)
            val arr = JSONArray(jsonText)
            var count = 0
            for (i in 0 until arr.length()) {
                val ds = arr.optJSONObject(i) ?: continue
                val id = ds.optString("id")
                if (id.isNotBlank()) {
                    count++
                    discoveries += RawWebDiscovery(
                        source = "Hugging Face",
                        sourceType = "AI_DATASET",
                        queryUsed = "rlhf annotation evaluation",
                        title = "Hugging Face: $id",
                        url = "https://huggingface.co/datasets/$id",
                        snippet = "Public AI training/evaluation dataset ($id). Downloads: ${ds.optInt("downloads")}",
                        detectedCategoryHint = "AI_EVALUATION",
                    )
                }
            }
            attempts += SearchAttemptOutcome("rlhf annotation evaluation", "Hugging Face", hfUrl, "Found $count datasets")
        }.onFailure { err ->
            val msg = "Hugging Face API: ${err.message}"
            errors += msg
            attempts += SearchAttemptOutcome(primaryQuery, "Hugging Face", endpoints.huggingFaceBaseUrl, "", msg)
        }

        // 9. Public DuckDuckGo HTML Search
        effectiveQueries.take(2).forEach { q ->
            val ddgUrl = "${endpoints.duckDuckGoBaseUrl}?q=${encode(q)}"
            runCatching {
                val html = fetchTextWithRetry(ddgUrl, browserUserAgent)
                val linkRegex = Regex("""class="result__a"[^>]*href="([^"]+)"[^>]*>(.*?)</a>""", RegexOption.DOT_MATCHES_ALL)
                var count = 0
                linkRegex.findAll(html).take(6).forEach { match ->
                    val rawHref = match.groupValues[1]
                    val cleanTitle = stripHtml(match.groupValues[2]).trim()
                    val cleanUrl = extractDuckDuckGoTarget(rawHref)
                    if (cleanTitle.isNotBlank() && isAllowedUrl(cleanUrl)) {
                        count++
                        discoveries += RawWebDiscovery(
                            source = "DuckDuckGo Web",
                            sourceType = "WEB_SEARCH",
                            queryUsed = q,
                            title = cleanTitle,
                            url = cleanUrl,
                            snippet = "Discovered via web query: $q",
                        )
                    }
                }
                attempts += SearchAttemptOutcome(q, "DuckDuckGo Web", ddgUrl, "Extracted $count web links")
            }.onFailure { err ->
                val msg = "Web search ($q): ${err.message}"
                errors += msg
                attempts += SearchAttemptOutcome(q, "DuckDuckGo Web", ddgUrl, "", msg)
            }
        }

        // Deduplicate by normalized URL and enrich top discoveries with live HTTP target inspection
        val unique = discoveries
            .distinctBy { UrlNormalizer.normalizeUrl(it.url).ifBlank { it.url } }
            .take(16)

        val enriched = enrichOfficialPages(unique)

        InternetSearchBatchResult(
            discoveries = enriched,
            attempts = attempts,
            errors = errors,
        )
    }

    suspend fun enrichOfficialPages(items: List<RawWebDiscovery>): List<RawWebDiscovery> =
        withContext(Dispatchers.IO) {
            items.map { item ->
                if (isAllowedUrl(item.url) && !item.url.contains("reddit.com") && !item.url.contains("t.me/")) {
                    val fetched = enrichFromOfficialPage(item)
                    if (item.fetchedPageTermsExcerpt.isNotBlank() && fetched.pageHttpVerified) {
                        fetched.copy(
                            fetchedPageTermsExcerpt = "${item.fetchedPageTermsExcerpt} | ${fetched.fetchedPageTermsExcerpt}".take(1400),
                        )
                    } else {
                        fetched
                    }
                } else {
                    item
                }
            }
        }

    suspend fun searchYouTubeOpportunities(
        queries: List<String>,
        youtubeApiKey: String? = null,
    ): Pair<List<RawYouTubeDiscovery>, List<String>> = withContext(Dispatchers.IO) {
        val results = mutableListOf<RawYouTubeDiscovery>()
        val errors = mutableListOf<String>()

        val targetQueries = queries.filter { it.isNotBlank() }.ifEmpty {
            listOf(
                "free online earning websites Pakistan no investment 2026",
                "AI data annotation training remote jobs tutorial",
            )
        }.take(2)

        // Official YouTube Data API v3 when key is configured
        if (!youtubeApiKey.isNullOrBlank()) {
            targetQueries.forEach { q ->
                runCatching {
                    val searchUrl = "${endpoints.youtubeDataApiBaseUrl}/search?part=snippet&type=video&maxResults=4&q=${encode(q)}&key=${encode(youtubeApiKey)}"
                    val searchJson = JSONObject(fetchTextWithRetry(searchUrl, browserUserAgent))
                    val items = searchJson.optJSONArray("items")
                    val ids = buildList {
                        if (items != null) {
                            for (i in 0 until items.length()) {
                                val id = items.optJSONObject(i)?.optJSONObject("id")?.optString("videoId").orEmpty()
                                if (id.isNotBlank()) add(id)
                            }
                        }
                    }
                    if (ids.isNotEmpty()) {
                        val videosUrl = "${endpoints.youtubeDataApiBaseUrl}/videos?part=snippet&id=${ids.joinToString(",")}&key=${encode(youtubeApiKey)}"
                        val vJson = JSONObject(fetchTextWithRetry(videosUrl, browserUserAgent))
                        val vItems = vJson.optJSONArray("items")
                        if (vItems != null) {
                            for (i in 0 until vItems.length()) {
                                val vObj = vItems.optJSONObject(i) ?: continue
                                val vid = vObj.optString("id")
                                val snip = vObj.optJSONObject("snippet") ?: continue
                                val desc = snip.optString("description", "")
                                val links = UrlNormalizer.extractAllHttpsUrls(desc)
                                val mentioned = extractMentionedPlatforms(snip.optString("title"), desc, links)
                                results += RawYouTubeDiscovery(
                                    videoId = vid,
                                    title = snip.optString("title").take(260),
                                    channelName = snip.optString("channelTitle", "YouTube Creator").take(120),
                                    videoUrl = "https://www.youtube.com/watch?v=$vid",
                                    publishDate = snip.optString("publishedAt", "").take(32),
                                    description = desc.take(1500),
                                    descriptionLinks = links,
                                    mentionedPlatforms = mentioned,
                                    transcriptExcerpt = "",
                                )
                            }
                        }
                    }
                }.onFailure { err ->
                    errors += "YouTube Data API '$q': ${err.message}"
                }
            }
        }

        // Public YouTube search HTML fallback if API key is absent or yielded empty results
        if (results.isEmpty()) {
            targetQueries.forEach { q ->
                runCatching {
                    val html = fetchTextWithRetry("${endpoints.youtubeWebBaseUrl}/results?search_query=${encode(q)}", browserUserAgent)
                    val videoIds = Regex(""""videoId":"([a-zA-Z0-9_-]{11})"""")
                        .findAll(html)
                        .map { it.groupValues[1] }
                        .distinct()
                        .take(4)
                        .toList()

                    videoIds.forEach { vid ->
                        runCatching {
                            val canonicalVideoUrl = "https://www.youtube.com/watch?v=$vid"
                            val fetchUrl = "${endpoints.youtubeWebBaseUrl}/watch?v=$vid"
                            val watchHtml = fetchTextWithRetry(fetchUrl, browserUserAgent)
                            val title = extractJsonField(watchHtml, "title")
                                ?: extractMetaTag(watchHtml, "og:title")
                                ?: "YouTube Video $vid"
                            val channel = extractJsonField(watchHtml, "ownerChannelName")
                                ?: extractJsonField(watchHtml, "author")
                                ?: "YouTube Creator"
                            val publishDate = extractJsonField(watchHtml, "publishDate")
                                ?: extractMetaTag(watchHtml, "datePublished")
                                ?: ""
                            val description = extractJsonField(watchHtml, "shortDescription")
                                ?: extractMetaTag(watchHtml, "og:description")
                                ?: ""
                            val unescapedDesc = unescapeJsonText(description).take(1500)
                            val links = UrlNormalizer.extractAllHttpsUrls(unescapedDesc)
                            val transcript = fetchCaptionTranscriptIfAvailable(watchHtml)
                            results += RawYouTubeDiscovery(
                                videoId = vid,
                                title = unescapeJsonText(title).take(260),
                                channelName = unescapeJsonText(channel).take(120),
                                videoUrl = canonicalVideoUrl,
                                publishDate = publishDate.take(32),
                                description = unescapedDesc,
                                descriptionLinks = links,
                                mentionedPlatforms = extractMentionedPlatforms(title, unescapedDesc, links),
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
        }

        results.distinctBy { it.videoId } to errors
    }

    private suspend fun enrichFromOfficialPage(item: RawWebDiscovery): RawWebDiscovery {
        return runCatching {
            val html = fetchTextWithRetry(item.url, browserUserAgent, maxRetries = 2)
            val pageTitle = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
                .find(html)?.groupValues?.getOrNull(1)?.let { stripHtml(it).trim() }.orEmpty()
            val metaDesc = extractMetaTag(html, "description")
                ?: extractMetaTag(html, "og:description")
                ?: ""
            val visible = stripHtml(html).replace(Regex("\\s+"), " ").trim().take(1200)
            val lower = html.lowercase()
            val hasTerms = lower.contains("terms") || lower.contains("privacy policy")
            val paymentMethods = detectPaymentMethods(visible)
            val countries = detectCountries(visible, item.detectedCountries)
            item.copy(
                fetchedPageTermsExcerpt = buildString {
                    if (pageTitle.isNotBlank()) append("Page Title: $pageTitle. ")
                    if (metaDesc.isNotBlank()) append("Meta: $metaDesc. ")
                    append(visible.take(900))
                }.trim(),
                pageHttpVerified = true,
                hasHttps = item.url.startsWith("https://", ignoreCase = true) || !enforcePublicHttpsOnly,
                detectedPaymentMethods = paymentMethods,
                detectedCountries = countries,
                hasTermsOrPrivacyLink = hasTerms,
            )
        }.getOrElse {
            item.copy(pageHttpVerified = false)
        }
    }

    private suspend fun fetchCaptionTranscriptIfAvailable(watchHtml: String): String {
        val baseUrlMatch = Regex(""""captionTracks":\[\{"baseUrl":"(https:[^"]+)"""").find(watchHtml)
            ?: return ""
        val rawUrl = baseUrlMatch.groupValues[1].replace("\\u0026", "&")
        if (!isAllowedUrl(rawUrl)) return ""
        return runCatching {
            val xml = fetchTextWithRetry(rawUrl, browserUserAgent, maxRetries = 1)
            stripHtml(xml).replace(Regex("\\s+"), " ").trim()
        }.getOrDefault("")
    }

    private suspend fun fetchTextWithRetry(
        url: String,
        userAgent: String,
        maxRetries: Int = 2,
    ): String {
        require(isAllowedUrl(url)) { "Blocked unsafe or invalid URL: $url" }
        var lastError: Throwable? = null
        for (attempt in 0..maxRetries) {
            if (attempt > 0) delay(350L * attempt)
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", userAgent)
                    .header("Accept", "application/json,text/html,application/xhtml+xml;q=0.9,*/*;q=0.8")
                    .header("Accept-Language", "en-US,en;q=0.9")
                    .build()
                client.newCall(request).execute().use { response ->
                    if (response.code == 429 || response.code >= 500) {
                        lastError = IllegalStateException("HTTP ${response.code} fetching $url")
                        return@use
                    }
                    if (!response.isSuccessful) {
                        error("HTTP ${response.code} fetching $url")
                    }
                    return response.body?.string().orEmpty().take(350_000)
                }
            } catch (t: Throwable) {
                lastError = t
            }
        }
        throw lastError ?: IllegalStateException("Failed fetching $url")
    }

    private fun isAllowedUrl(rawUrl: String): Boolean {
        if (!enforcePublicHttpsOnly) {
            return rawUrl.startsWith("http://", ignoreCase = true) ||
                rawUrl.startsWith("https://", ignoreCase = true)
        }
        return isSafePublicHttpsUrl(rawUrl)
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
            Log.w("InternetResearch", "Blocked URL $rawUrl: ${it.message}")
            false
        }
    }

    private fun detectPaymentMethods(text: String): String {
        val candidates = listOf(
            "Payoneer", "Wise", "PayPal", "Stripe", "Bank Transfer",
            "JazzCash", "Easypaisa", "USDT", "Crypto", "ACH", "SEPA",
        )
        return candidates.filter { text.contains(it, ignoreCase = true) }.joinToString(", ")
    }

    private fun detectCountries(text: String, existing: String): String {
        val mentionsPk = text.contains("pakistan", ignoreCase = true)
        val mentionsGlobal = text.contains("worldwide", ignoreCase = true) ||
            text.contains("global", ignoreCase = true) ||
            text.contains("anywhere", ignoreCase = true)
        return when {
            existing.isNotBlank() && mentionsPk && !existing.contains("pakistan", ignoreCase = true) ->
                "$existing (Pakistan mentioned)"
            existing.isNotBlank() -> existing
            mentionsPk && mentionsGlobal -> "Worldwide including Pakistan"
            mentionsPk -> "Pakistan"
            mentionsGlobal -> "Worldwide"
            else -> "Check regional eligibility"
        }
    }

    private fun classifyHint(text: String): String {
        val l = text.lowercase()
        return when {
            l.contains("rlhf") || l.contains("ai eval") || l.contains("llm") -> "AI_EVALUATION"
            l.contains("annotat") || l.contains("label") -> "DATA_LABELING"
            l.contains("transcri") -> "TRANSCRIPTION"
            l.contains("translat") -> "TRANSLATION"
            l.contains("writ") || l.contains("editor") || l.contains("content") -> "WRITING"
            l.contains("design") || l.contains("ui/ux") || l.contains("figma") -> "DESIGN"
            l.contains("video edit") -> "VIDEO_EDITING"
            l.contains("bounty") || l.contains("security") || l.contains("developer") || l.contains("github") -> "DEVELOPER_BOUNTY"
            l.contains("survey") -> "SURVEY"
            else -> "FREELANCE"
        }
    }

    private fun extractMentionedPlatforms(
        title: String,
        description: String,
        links: List<String>,
    ): List<String> {
        val hosts = links
            .map { UrlNormalizer.extractHost(it) }
            .filter { it.isNotBlank() && !it.contains("youtube.com") && !it.contains("youtu.be") }
            .map { it.substringBefore(".").replaceFirstChar { c -> c.uppercase() } }
        val known = listOf(
            "Outlier", "Remotasks", "Toloka", "Appen", "Clickworker",
            "Upwork", "Fiverr", "DataAnnotation", "Prolific", "UserTesting", "Rev", "Scale",
        ).filter { title.contains(it, ignoreCase = true) || description.contains(it, ignoreCase = true) }
        return (known + hosts).distinct().take(6)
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

    private fun encode(s: String): String = URLEncoder.encode(s, "UTF-8")

    companion object {
        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()

        fun formatUtcIso(epochSeconds: Long): String {
            if (epochSeconds <= 0L) return ""
            val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm 'UTC'", Locale.US)
            fmt.timeZone = TimeZone.getTimeZone("UTC")
            return fmt.format(Date(epochSeconds * 1000L))
        }
    }
}
