package com.example.data.remote

import android.util.Log
import com.example.data.model.TelegramConnectionState
import com.example.data.model.TelegramPostRecord
import com.example.data.model.TelegramSourceRecord
import com.example.data.model.TelegramSourceType
import com.example.domain.UrlNormalizer
import kotlinx.coroutines.Dispatchers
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

data class TelegramSyncOutcome(
    val updatedSources: List<TelegramSourceRecord>,
    val posts: List<TelegramPostRecord>,
    val rawDiscoveries: List<RawWebDiscovery>,
    val errors: List<String>,
)

data class TelegramTestOutcome(
    val updatedSource: TelegramSourceRecord,
    val samplePosts: List<TelegramPostRecord>,
    val success: Boolean,
    val statusMessage: String,
)

class TelegramIngestionService(
    private val client: OkHttpClient = defaultClient(),
    private val telegramWebBaseUrl: String = "https://t.me",
    private val telegramBotApiBaseUrl: String = "https://api.telegram.org",
    private val enforcePublicHttpsOnly: Boolean = true,
) {

    private val browserUa =
        "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    suspend fun syncConfiguredSources(
        sources: List<TelegramSourceRecord>,
        botToken: String?,
    ): TelegramSyncOutcome = withContext(Dispatchers.IO) {
        if (sources.isEmpty()) {
            return@withContext TelegramSyncOutcome(emptyList(), emptyList(), emptyList(), emptyList())
        }

        val updatedSources = mutableListOf<TelegramSourceRecord>()
        val allPosts = mutableListOf<TelegramPostRecord>()
        val rawDiscoveries = mutableListOf<RawWebDiscovery>()
        val errors = mutableListOf<String>()

        // Fetch bot updates once if botToken is configured and at least one source uses BOT_ADMIN or private numeric ID
        val botContext: BotCheckSummary? = if (!botToken.isNullOrBlank()) {
            inspectBotMeAndUpdates(botToken)
        } else {
            null
        }
        if (botContext != null && botContext.error != null) {
            errors += "Telegram Bot API: ${botContext.error}"
        }

        sources.forEach { source ->
            val cleanHandle = normalizeHandleOrId(source.channelHandleOrId)
            val sourceType = TelegramSourceType.fromRaw(source.sourceType)
            val useBot = !botToken.isNullOrBlank() &&
                (sourceType == TelegramSourceType.BOT_ADMIN ||
                    sourceType == TelegramSourceType.PRIVATE ||
                    cleanHandle.startsWith("-100") ||
                    cleanHandle.toLongOrNull() != null)

            if (useBot && !botToken.isNullOrBlank()) {
                val res = syncViaBotApi(source, cleanHandle, botToken, botContext)
                updatedSources += res.updatedSource
                allPosts += res.samplePosts
                if (!res.success) {
                    errors += "Telegram ${source.channelHandleOrId}: ${res.statusMessage}"
                }
            } else {
                val res = syncViaPublicPreview(source, cleanHandle)
                updatedSources += res.updatedSource
                allPosts += res.samplePosts
                if (!res.success && sourceType != TelegramSourceType.PRIVATE) {
                    errors += "Telegram @$cleanHandle: ${res.statusMessage}"
                } else if (!res.success && sourceType == TelegramSourceType.PRIVATE) {
                    errors += "Telegram @$cleanHandle: ${res.statusMessage}"
                }
            }
        }

        allPosts.distinctBy { it.postId }.forEach { post ->
            val links = post.extractedLinks.split(",").map { it.trim() }.filter { it.startsWith("http") }
            val primaryUrl = links.firstOrNull() ?: post.originalPostUrl
            if (post.textContent.isNotBlank() && primaryUrl.isNotBlank()) {
                rawDiscoveries += RawWebDiscovery(
                    source = "Telegram @${post.sourceHandle}",
                    sourceType = "TELEGRAM",
                    queryUsed = "telegram:${post.sourceHandle}",
                    title = post.extractedPlatformName.ifBlank { post.textContent.take(80) },
                    url = primaryUrl,
                    snippet = post.textContent.take(400),
                    fetchedPageTermsExcerpt = buildString {
                        append("Telegram post ${post.originalPostUrl} (${post.messageDate}): ")
                        append(post.textContent.take(600))
                        if (post.documentInfo.isNotBlank()) append(" | Doc: ${post.documentInfo}")
                        if (post.mediaInfo.isNotBlank()) append(" | Media: ${post.mediaInfo}")
                    },
                )
            }
        }

        TelegramSyncOutcome(
            updatedSources = updatedSources,
            posts = allPosts.distinctBy { it.postId },
            rawDiscoveries = rawDiscoveries,
            errors = errors,
        )
    }

    suspend fun testTelegramSource(
        source: TelegramSourceRecord,
        botToken: String?,
    ): TelegramTestOutcome = withContext(Dispatchers.IO) {
        val cleanHandle = normalizeHandleOrId(source.channelHandleOrId)
        val sourceType = TelegramSourceType.fromRaw(source.sourceType)
        val useBot = !botToken.isNullOrBlank() &&
            (sourceType == TelegramSourceType.BOT_ADMIN ||
                sourceType == TelegramSourceType.PRIVATE ||
                cleanHandle.startsWith("-100") ||
                cleanHandle.toLongOrNull() != null)

        if (sourceType == TelegramSourceType.PRIVATE && botToken.isNullOrBlank()) {
            val now = System.currentTimeMillis()
            val updated = source.copy(
                connectionState = TelegramConnectionState.PRIVATE_AUTH_REQUIRED.label,
                lastSyncMs = now,
                lastError = "Private channels require Bot API authorization with the bot added as channel Administrator.",
            )
            return@withContext TelegramTestOutcome(
                updatedSource = updated,
                samplePosts = emptyList(),
                success = false,
                statusMessage = updated.lastError,
            )
        }

        if (useBot && !botToken.isNullOrBlank()) {
            val botCtx = inspectBotMeAndUpdates(botToken)
            return@withContext syncViaBotApi(source, cleanHandle, botToken, botCtx)
        }
        return@withContext syncViaPublicPreview(source, cleanHandle)
    }

    private fun syncViaPublicPreview(
        source: TelegramSourceRecord,
        cleanHandle: String,
    ): TelegramTestOutcome {
        val now = System.currentTimeMillis()
        if (!cleanHandle.matches(Regex("^[a-zA-Z0-9_]{4,64}$"))) {
            val updated = source.copy(
                connectionState = TelegramConnectionState.CONNECTION_FAILED.label,
                lastSyncMs = now,
                lastError = "Invalid Telegram public handle '$cleanHandle'.",
            )
            return TelegramTestOutcome(updated, emptyList(), false, updated.lastError)
        }

        val previewUrl = "${telegramWebBaseUrl.trimEnd('/')}/s/$cleanHandle"
        return runCatching {
            val html = fetchText(previewUrl)
            val parsedPosts = parseTelegramPreviewHtml(cleanHandle, html, now)
            val isPrivateOrEmpty = parsedPosts.isEmpty() && (
                html.contains("tgme_page_extra", ignoreCase = true) ||
                    html.contains("If you have Telegram", ignoreCase = true) ||
                    html.contains("Preview channel", ignoreCase = true) ||
                    !html.contains("tgme_widget_message", ignoreCase = true)
                )

            if (isPrivateOrEmpty) {
                val msg = "Public preview unavailable for @$cleanHandle (private channel or web preview disabled by channel owner). Add a Bot Token & make the bot Admin to ingest updates."
                val updated = source.copy(
                    connectionState = TelegramConnectionState.PRIVATE_AUTH_REQUIRED.label,
                    lastSyncMs = now,
                    lastError = msg,
                )
                TelegramTestOutcome(updated, emptyList(), false, msg)
            } else if (parsedPosts.isEmpty()) {
                val msg = "Connected to @$cleanHandle preview, but no recent text/link posts were found."
                val updated = source.copy(
                    connectionState = TelegramConnectionState.PUBLIC_PREVIEW.label,
                    lastSyncMs = now,
                    lastError = "",
                    postsFetchedCount = 0,
                )
                TelegramTestOutcome(updated, emptyList(), true, msg)
            } else {
                val latest = parsedPosts.last()
                val updated = source.copy(
                    connectionState = TelegramConnectionState.PUBLIC_PREVIEW.label,
                    lastSyncMs = now,
                    lastMessageDate = latest.messageDate,
                    lastMessageExcerpt = latest.textContent.take(180),
                    lastError = "",
                    postsFetchedCount = parsedPosts.size,
                )
                TelegramTestOutcome(
                    updatedSource = updated,
                    samplePosts = parsedPosts,
                    success = true,
                    statusMessage = "Retrieved ${parsedPosts.size} live post(s) from @$cleanHandle (latest: ${latest.messageDate.ifBlank { "recent" }}).",
                )
            }
        }.getOrElse { err ->
            val updated = source.copy(
                connectionState = TelegramConnectionState.CONNECTION_FAILED.label,
                lastSyncMs = now,
                lastError = err.message ?: "Network error connecting to Telegram",
            )
            TelegramTestOutcome(updated, emptyList(), false, updated.lastError)
        }
    }

    private fun syncViaBotApi(
        source: TelegramSourceRecord,
        cleanHandleOrId: String,
        botToken: String,
        botContext: BotCheckSummary?,
    ): TelegramTestOutcome {
        val now = System.currentTimeMillis()
        if (botContext == null || botContext.botUserId == null) {
            val errMsg = botContext?.error ?: "Bot token verification failed (getMe)."
            val updated = source.copy(
                connectionState = TelegramConnectionState.CONNECTION_FAILED.label,
                lastSyncMs = now,
                lastError = errMsg,
            )
            return TelegramTestOutcome(updated, emptyList(), false, errMsg)
        }

        val chatParam = if (cleanHandleOrId.startsWith("-100") || cleanHandleOrId.toLongOrNull() != null) {
            cleanHandleOrId
        } else {
            "@$cleanHandleOrId"
        }

        val base = telegramBotApiBaseUrl.trimEnd('/')
        return runCatching {
            val chatJson = JSONObject(
                fetchText("$base/bot$botToken/getChat?chat_id=${URLEncoder.encode(chatParam, "UTF-8")}"),
            )
            if (!chatJson.optBoolean("ok", false)) {
                val desc = chatJson.optString("description", "Chat unreachable")
                val updated = source.copy(
                    connectionState = TelegramConnectionState.WAITING_BOT_ADMIN.label,
                    lastSyncMs = now,
                    lastError = "Bot cannot access $chatParam: $desc",
                )
                return@runCatching TelegramTestOutcome(updated, emptyList(), false, updated.lastError)
            }

            val chatObj = chatJson.optJSONObject("result") ?: JSONObject()
            val chatTitle = chatObj.optString("title", source.displayName.ifBlank { chatParam })
            val chatId = chatObj.optLong("id", 0L)
            val chatUsername = chatObj.optString("username", cleanHandleOrId).ifBlank { cleanHandleOrId }

            // Check admin status of bot in this channel
            val memberChatParam = if (chatId != 0L) chatId.toString() else chatParam
            val memberJson = runCatching {
                JSONObject(
                    fetchText("$base/bot$botToken/getChatMember?chat_id=${URLEncoder.encode(memberChatParam, "UTF-8")}&user_id=${botContext.botUserId}"),
                )
            }.getOrNull()

            val memberStatus = memberJson?.optJSONObject("result")?.optString("status", "").orEmpty()
            val isAdmin = memberStatus in setOf("administrator", "creator")

            if (!isAdmin && memberJson != null) {
                val msg = "Bot @${botContext.botUsername} is in channel '$chatTitle' with status '$memberStatus', not Administrator. Add the bot as Channel Admin to receive channel posts."
                val updated = source.copy(
                    displayName = chatTitle,
                    connectionState = TelegramConnectionState.WAITING_BOT_ADMIN.label,
                    lastSyncMs = now,
                    lastError = msg,
                )
                return@runCatching TelegramTestOutcome(updated, emptyList(), false, msg)
            }

            val matchingPosts = botContext.channelPosts.filter { post ->
                val matchesId = chatId != 0L && post.chatId == chatId
                val matchesUsername = post.chatUsername.equals(chatUsername, ignoreCase = true) ||
                    post.sourceHandle.equals(cleanHandleOrId, ignoreCase = true)
                matchesId || matchesUsername
            }.map { it.record }

            val latest = matchingPosts.lastOrNull()
            val updated = source.copy(
                displayName = chatTitle,
                connectionState = TelegramConnectionState.CONNECTED_LIVE.label,
                lastSyncMs = now,
                lastMessageDate = latest?.messageDate ?: source.lastMessageDate,
                lastMessageExcerpt = latest?.textContent?.take(180) ?: source.lastMessageExcerpt,
                lastError = "",
                postsFetchedCount = matchingPosts.size,
            )
            val statusMsg = if (matchingPosts.isNotEmpty()) {
                "Bot @${botContext.botUsername} connected as Admin to '$chatTitle'; retrieved ${matchingPosts.size} live post(s)."
            } else {
                "Bot @${botContext.botUsername} verified as Admin in '$chatTitle' (no new unconsumed channel_post updates in current queue)."
            }
            TelegramTestOutcome(updated, matchingPosts, true, statusMsg)
        }.getOrElse { err ->
            val msg = err.message ?: "Bot API error"
            val state = if (msg.contains("403") || msg.contains("400") || msg.contains("Forbidden")) {
                TelegramConnectionState.WAITING_BOT_ADMIN.label
            } else {
                TelegramConnectionState.CONNECTION_FAILED.label
            }
            val updated = source.copy(
                connectionState = state,
                lastSyncMs = now,
                lastError = msg,
            )
            TelegramTestOutcome(updated, emptyList(), false, msg)
        }
    }

    private fun inspectBotMeAndUpdates(botToken: String): BotCheckSummary {
        val base = telegramBotApiBaseUrl.trimEnd('/')
        return runCatching {
            val meJson = JSONObject(fetchText("$base/bot$botToken/getMe"))
            if (!meJson.optBoolean("ok", false)) {
                return BotCheckSummary(error = meJson.optString("description", "Invalid bot token"))
            }
            val meResult = meJson.optJSONObject("result") ?: JSONObject()
            val botId = meResult.optLong("id", 0L).takeIf { it > 0L }
            val botUsername = meResult.optString("username", "nova_bot")

            val allowedUpdates = URLEncoder.encode("""["channel_post","edited_channel_post"]""", "UTF-8")
            val updatesJson = JSONObject(
                fetchText("$base/bot$botToken/getUpdates?limit=50&allowed_updates=$allowedUpdates"),
            )
            val updatesArr = updatesJson.optJSONArray("result") ?: JSONArray()
            val posts = mutableListOf<BotParsedPost>()
            for (i in 0 until updatesArr.length()) {
                val update = updatesArr.optJSONObject(i) ?: continue
                val msg = update.optJSONObject("channel_post")
                    ?: update.optJSONObject("edited_channel_post")
                    ?: continue
                val chat = msg.optJSONObject("chat") ?: continue
                val chatId = chat.optLong("id", 0L)
                val username = chat.optString("username", "").ifBlank { chatId.toString() }
                val messageId = msg.optLong("message_id", 0L)
                val dateSec = msg.optLong("date", 0L)
                val text = msg.optString("text").ifBlank { msg.optString("caption") }.trim()
                if (text.isBlank()) continue

                val entityUrls = extractBotEntityUrls(msg)
                val textUrls = UrlNormalizer.extractAllHttpsUrls(text)
                val allLinks = (entityUrls + textUrls).distinct()

                val docTitle = msg.optJSONObject("document")?.optString("file_name").orEmpty()
                val hasPhoto = msg.optJSONArray("photo") != null

                val permalink = if (chat.optString("username").isNotBlank() && messageId > 0L) {
                    "https://t.me/${chat.optString("username")}/$messageId"
                } else {
                    "https://t.me/c/${chatId.toString().removePrefix("-100")}/$messageId"
                }

                posts += BotParsedPost(
                    chatId = chatId,
                    chatUsername = username,
                    sourceHandle = username,
                    record = TelegramPostRecord(
                        postId = "${username}_$messageId",
                        sourceHandle = username,
                        originalPostUrl = permalink,
                        messageDate = formatUnixDate(dateSec),
                        textContent = text.take(2500),
                        extractedLinks = allLinks.joinToString(", "),
                        mediaInfo = if (hasPhoto) "Photo attachment present" else "",
                        documentInfo = docTitle,
                        extractedPlatformName = inferPlatformNameFromPost(text, allLinks),
                        processed = true,
                        fetchedAtMs = System.currentTimeMillis(),
                    ),
                )
            }
            BotCheckSummary(botUserId = botId, botUsername = botUsername, channelPosts = posts)
        }.getOrElse { err ->
            BotCheckSummary(error = err.message ?: "Failed calling Telegram Bot API")
        }
    }

    internal fun parseTelegramPreviewHtml(
        handle: String,
        html: String,
        fetchedAtMs: Long = System.currentTimeMillis(),
    ): List<TelegramPostRecord> {
        // Split each Telegram widget message block by data-post attribute
        val blockStarts = Regex("""data-post="([^"]+)"""").findAll(html).toList()
        if (blockStarts.isEmpty()) return emptyList()

        val posts = mutableListOf<TelegramPostRecord>()
        for (i in blockStarts.indices) {
            val match = blockStarts[i]
            val startIdx = match.range.first
            val endIdx = if (i + 1 < blockStarts.size) blockStarts[i + 1].range.first else html.length
            val chunk = html.substring(startIdx, minOf(endIdx, startIdx + 25_000))
            val dataPost = match.groupValues[1].trim() // e.g., "remoteworkjobs/123"
            val msgNum = dataPost.substringAfter("/", "")
            val permalink = "https://t.me/$dataPost"

            val textHtml = Regex(
                """class="tgme_widget_message_text[^"]*"[^>]*>(.*?)</div>""",
                setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
            ).find(chunk)?.groupValues?.getOrNull(1).orEmpty()

            val cleanedText = cleanHtml(textHtml).trim()
            if (cleanedText.isBlank()) continue

            val dateStr = Regex("""<time[^>]*datetime="([^"]+)"""")
                .find(chunk)?.groupValues?.getOrNull(1).orEmpty()

            val hrefLinks = Regex("""href="(https?://[^"]+)"""", RegexOption.IGNORE_CASE)
                .findAll(textHtml)
                .map { it.groupValues[1].replace("&amp;", "&") }
                .filterNot { it.contains("t.me/$dataPost") }
                .mapNotNull { UrlNormalizer.normalizeUrl(it).takeIf { u -> u.isNotBlank() } }
                .toList()
            val inlineLinks = UrlNormalizer.extractAllHttpsUrls(cleanedText)
            val allLinks = (hrefLinks + inlineLinks).distinct()

            val mediaUrl = Regex("""tgme_widget_message_photo_wrap[^>]*style="[^"]*url\('([^']+)'\)""")
                .find(chunk)?.groupValues?.getOrNull(1).orEmpty()
            val docTitle = Regex("""class="tgme_widget_message_document_title[^"]*"[^>]*>(.*?)</div>""", RegexOption.DOT_MATCHES_ALL)
                .find(chunk)?.groupValues?.getOrNull(1)?.let { cleanHtml(it).trim() }.orEmpty()

            posts += TelegramPostRecord(
                postId = "${handle}_${msgNum.ifBlank { i.toString() }}",
                sourceHandle = handle,
                originalPostUrl = permalink,
                messageDate = dateStr,
                textContent = cleanedText.take(2500),
                extractedLinks = allLinks.joinToString(", "),
                mediaInfo = mediaUrl,
                documentInfo = docTitle,
                extractedPlatformName = inferPlatformNameFromPost(cleanedText, allLinks),
                processed = true,
                fetchedAtMs = fetchedAtMs,
            )
        }
        return posts
    }

    private fun extractBotEntityUrls(msg: JSONObject): List<String> {
        val list = mutableListOf<String>()
        listOf("entities", "caption_entities").forEach { key ->
            val arr = msg.optJSONArray(key) ?: return@forEach
            for (i in 0 until arr.length()) {
                val ent = arr.optJSONObject(i) ?: continue
                val url = ent.optString("url").trim()
                if (url.startsWith("http")) {
                    UrlNormalizer.normalizeUrl(url).takeIf { it.isNotBlank() }?.let { list += it }
                }
            }
        }
        return list
    }

    private fun inferPlatformNameFromPost(text: String, links: List<String>): String {
        val host = links.firstOrNull()?.let { UrlNormalizer.extractHost(it) }.orEmpty()
        if (host.isNotBlank()) {
            return host.substringBefore(".").replaceFirstChar { it.uppercase() }
        }
        return text.lineSequence().firstOrNull { it.isNotBlank() }?.take(48)?.trim().orEmpty()
    }

    private fun fetchText(url: String): String {
        require(isAllowedUrl(url)) { "Blocked unsafe or invalid URL: $url" }
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", browserUa)
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code} fetching $url")
            return response.body?.string().orEmpty().take(350_000)
        }
    }

    private fun isAllowedUrl(rawUrl: String): Boolean {
        if (!enforcePublicHttpsOnly) {
            return rawUrl.startsWith("http://", ignoreCase = true) ||
                rawUrl.startsWith("https://", ignoreCase = true)
        }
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
            Log.w("TelegramIngestion", "Blocked URL $rawUrl: ${it.message}")
            false
        }
    }

    private fun cleanHtml(raw: String): String =
        raw.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]+>"), " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace(Regex("[ \\t]+"), " ")
            .replace(Regex("\\n{3,}"), "\n\n")

    private fun formatUnixDate(seconds: Long): String {
        if (seconds <= 0L) return ""
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(seconds * 1000L))
    }

    private data class BotParsedPost(
        val chatId: Long,
        val chatUsername: String,
        val sourceHandle: String,
        val record: TelegramPostRecord,
    )

    private data class BotCheckSummary(
        val botUserId: Long? = null,
        val botUsername: String = "",
        val channelPosts: List<BotParsedPost> = emptyList(),
        val error: String? = null,
    )

    companion object {
        fun normalizeHandleOrId(raw: String): String = raw.trim()
            .removePrefix("@")
            .removePrefix("https://t.me/s/")
            .removePrefix("https://t.me/")
            .removePrefix("http://t.me/s/")
            .removePrefix("http://t.me/")
            .substringBefore("/")
            .substringBefore("?")
            .trim()

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }
}
