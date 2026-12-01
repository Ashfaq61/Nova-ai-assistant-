package com.example.domain

import java.net.URI
import java.util.Locale

object UrlNormalizer {

    private val trackingParams = setOf(
        "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content",
        "ref", "fbclid", "gclid", "mc_cid", "mc_eid", "source",
    )

    fun normalizeUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return ""
        val withScheme = when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) -> "https://${trimmed.substring(7)}"
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
            else -> return ""
        }
        return runCatching {
            val uri = URI(withScheme)
            val host = (uri.host ?: return "").lowercase(Locale.US).removePrefix("www.")
            if (host.isBlank() || !host.contains(".")) return ""
            val portSuffix = if (uri.port != -1 && uri.port != 443 && uri.port != 80) ":${uri.port}" else ""
            val cleanPath = (uri.rawPath ?: "").trimEnd('/')
            val filteredQuery = uri.rawQuery
                ?.split("&")
                ?.mapNotNull { param ->
                    val key = param.substringBefore("=").lowercase(Locale.US)
                    if (key.isBlank() || key in trackingParams) null else param
                }
                ?.filter { it.isNotBlank() }
                ?.joinToString("&")
                ?.takeIf { it.isNotBlank() }
            buildString {
                append("https://")
                append(host)
                append(portSuffix)
                if (cleanPath.isNotBlank()) append(cleanPath)
                if (filteredQuery != null) {
                    append("?")
                    append(filteredQuery)
                }
            }
        }.getOrDefault("")
    }

    fun extractHost(rawUrl: String): String {
        val normalized = normalizeUrl(rawUrl)
        if (normalized.isBlank()) return ""
        return runCatching {
            URI(normalized).host?.lowercase(Locale.US)?.removePrefix("www.").orEmpty()
        }.getOrDefault("")
    }

    fun normalizePlatformName(name: String): String {
        return name.lowercase(Locale.US)
            .replace(Regex("""\b(inc|llc|ltd|corp|official|platform|website|app|io|com|org|net)\b"""), " ")
            .replace(Regex("[^a-z0-9]"), "")
            .trim()
    }

    fun stablePlatformId(platformName: String, officialUrl: String): String {
        val host = extractHost(officialUrl).replace(Regex("[^a-z0-9]"), "_").trim('_')
        val cleanName = normalizePlatformName(platformName).take(40)
        val combined = listOf(host, cleanName).filter { it.isNotBlank() }.joinToString("_").take(88)
        return if (combined.isNotBlank()) combined else "plat_${System.currentTimeMillis()}"
    }

    fun extractAllHttpsUrls(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        val regex = Regex("""https?://[^\s<>"'\)\]]+""", RegexOption.IGNORE_CASE)
        return regex.findAll(text)
            .map { it.value.trimEnd('.', ',', ';', ')', ']', '!') }
            .mapNotNull { candidate -> normalizeUrl(candidate).takeIf { it.isNotBlank() } }
            .distinct()
            .toList()
    }
}
