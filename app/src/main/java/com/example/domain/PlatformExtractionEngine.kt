package com.example.domain

import com.example.data.model.ApprovalStatus
import com.example.data.model.AutomationCapability
import com.example.data.model.EarningPlatform
import com.example.data.model.FreeStatus
import com.example.data.model.PlatformCategory
import com.example.data.model.PlatformLifecycleStatus
import com.example.data.model.RiskClassification
import com.example.data.model.YouTubeResearchItem
import com.example.data.model.YouTubeVerificationStatus
import com.example.data.remote.RawWebDiscovery
import com.example.data.remote.RawYouTubeDiscovery
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class PlatformExtractionEngine {

    fun extractCandidates(
        rawDiscoveries: List<RawWebDiscovery>,
        targetRegion: String = "Pakistan",
    ): List<EarningPlatform> {
        val today = todayDate()
        return rawDiscoveries.mapNotNull { raw ->
            extractSinglePlatform(raw, targetRegion, today)
        }.distinctBy { it.normalizedUrl.ifBlank { UrlNormalizer.normalizePlatformName(it.platformName) } }
    }

    fun extractSinglePlatform(
        raw: RawWebDiscovery,
        targetRegion: String = "Pakistan",
        today: String = todayDate(),
    ): EarningPlatform? {
        val normalizedUrl = UrlNormalizer.normalizeUrl(raw.url)
        if (normalizedUrl.isBlank()) return null

        val host = UrlNormalizer.extractHost(normalizedUrl)
        val combinedText = buildString {
            append(raw.title).append(" ")
            append(raw.snippet).append(" ")
            append(raw.fetchedPageTermsExcerpt)
        }
        val lower = combinedText.lowercase(Locale.US)

        val platformName = derivePlatformName(raw.title, host)
        if (platformName.isBlank()) return null

        val category = inferCategory(raw.detectedCategoryHint, lower, host)
        val countries = raw.detectedCountries.ifBlank { inferCountryAvailability(lower, targetRegion) }
        val pakistanAvailable = countries.contains("pakistan", ignoreCase = true) ||
            countries.contains("worldwide", ignoreCase = true) ||
            countries.contains("global", ignoreCase = true) ||
            countries.contains("remote", ignoreCase = true) ||
            countries.contains("anywhere", ignoreCase = true)

        val paymentMethods = raw.detectedPaymentMethods.ifBlank {
            extractPaymentMethods(lower)
        }
        val minWithdrawal = extractMinimumWithdrawal(combinedText)
        val feesText = extractFeeIndication(lower)
        val zeroJoiningFee = !hasPaidOrDepositLanguage(lower) && !feesText.contains("Deposit", ignoreCase = true)
        val noDepositRequired = !hasDepositLanguage(lower)
        val requiredSkills = inferRequiredSkills(category, lower)
        val registrationReq = inferRegistrationRequirements(lower, normalizedUrl)
        val earningMethod = inferEarningMethod(category, raw.snippet)
        val apiAvailable = lower.contains("api") || lower.contains("webhook") ||
            host.contains("github.com") || host.contains("huggingface.co")
        val automationCap = inferAutomationCapability(category, lower, apiAvailable)
        val automatedWorkAllowed = automationCap == AutomationCapability.API_SUPPORTED ||
            automationCap == AutomationCapability.APP_INTEGRATION_SUPPORTED ||
            automationCap == AutomationCapability.BROWSER_AUTOMATION_SUPPORTED

        val registrationUrl = inferRegistrationUrl(normalizedUrl, lower)
        val description = buildDescription(raw, platformName, earningMethod)
        val stableId = UrlNormalizer.stablePlatformId(platformName, normalizedUrl)

        return EarningPlatform(
            id = stableId,
            platformName = platformName.take(140),
            officialWebsite = normalizedUrl,
            normalizedUrl = normalizedUrl,
            description = description.take(600),
            earningMethod = earningMethod.take(300),
            requiredSkills = requiredSkills.take(300),
            registrationUrl = registrationUrl,
            fees = feesText,
            apiAvailable = apiAvailable,
            automatedWorkAllowed = automatedWorkAllowed,
            automationCapability = automationCap.name,
            sourceType = raw.sourceType,
            sourceUrl = raw.url,
            discoveryDate = today,
            verificationStatus = RiskClassification.NEEDS_REVIEW.name,
            riskLevel = RiskClassification.NEEDS_REVIEW.name,
            platformStatus = PlatformLifecycleStatus.NEW_NEEDS_REVIEW.label,
            androidAppLink = extractPlayStoreLink(combinedText),
            category = category.name,
            countryAvailability = countries.take(280),
            availableInPakistan = pakistanAvailable,
            registrationRequirements = registrationReq.take(500),
            availableTasks = raw.snippet.take(400).ifBlank { earningMethod },
            freeStatus = if (zeroJoiningFee && noDepositRequired) FreeStatus.FREE.name else FreeStatus.UNVERIFIED.name,
            zeroJoiningFee = zeroJoiningFee,
            noDepositRequired = noDepositRequired,
            estimatedTaskTime = inferEstimatedTaskTime(category),
            advertisedReward = extractAdvertisedReward(combinedText),
            actualPaymentEvidence = if (raw.pageHttpVerified) {
                "Official HTTPS page verified (${raw.source})"
            } else {
                "Pending live verification (${raw.source})"
            },
            minimumWithdrawal = minWithdrawal,
            supportedPaymentMethods = paymentMethods.ifBlank { "Check official payout page" },
            accountRestrictions = "1 account per person; obey platform terms & regional KYC rules",
            automationPolicy = automationCap.label,
            riskScore = 40L,
            opportunityScore = if (pakistanAvailable && zeroJoiningFee) 68L else 52L,
            approvalStatus = ApprovalStatus.PENDING_REVIEW.name,
            rejectionReason = null,
            researchSourceLinks = listOf(raw.source, raw.url).filter { it.isNotBlank() }.joinToString(" | "),
            lastVerificationDate = today,
            urduSummary = buildDeterministicUrduSummary(
                platformName = platformName,
                category = category,
                pakistanAvailable = pakistanAvailable,
                zeroJoiningFee = zeroJoiningFee,
                paymentMethods = paymentMethods,
                source = raw.source,
            ),
        )
    }

    fun extractYouTubeFinding(raw: RawYouTubeDiscovery): YouTubeResearchItem {
        val text = "${raw.title} ${raw.description} ${raw.transcriptExcerpt}".lowercase(Locale.US)
        val firstExternalLink = raw.descriptionLinks.firstOrNull {
            !it.contains("youtube.com") && !it.contains("youtu.be") &&
                !it.contains("instagram.com") && !it.contains("facebook.com")
        }.orEmpty()
        val platformName = raw.mentionedPlatforms.firstOrNull()
            ?: UrlNormalizer.extractHost(firstExternalLink).substringBefore(".")
                .replaceFirstChar { it.uppercase() }
                .ifBlank { "Unspecified Platform" }

        val suspiciousClaims = listOf(
            "guaranteed", "100% daily", "per day $", "instant withdraw",
            "easy money", "no work", "1000$ daily", "vip package", "deposit",
        ).filter { text.contains(it) }

        val verificationStatus = when {
            suspiciousClaims.isNotEmpty() -> YouTubeVerificationStatus.FLAGGED_MISLEADING
            firstExternalLink.startsWith("https://") && !text.contains("deposit") ->
                YouTubeVerificationStatus.UNVERIFIED_CLAIM
            else -> YouTubeVerificationStatus.UNVERIFIED_CLAIM
        }

        val claimsWarning = buildString {
            append("YouTube creator claims are NEVER treated as verified proof. ")
            if (suspiciousClaims.isNotEmpty()) {
                append("High-risk phrases detected: ${suspiciousClaims.joinToString(", ")}. ")
            }
            if (firstExternalLink.isNotBlank()) {
                append("Verify official terms directly at $firstExternalLink before signing up.")
            } else {
                append("No direct official HTTPS link found in video description; verify domain independently.")
            }
        }

        val paymentHints = extractPaymentMethods(text).ifBlank { "Not confirmed independently" }
        val urduNote = buildString {
            append("یوٹیوب ویڈیو (${raw.channelName}) میں '$platformName' کا ذکر ہے۔ ")
            append("ویڈیو کے دعوے خودکار طور پر تصدیق شدہ نہیں سمجھے جاتے؛ ")
            if (suspiciousClaims.isNotEmpty()) {
                append("اس میں مشکوک منافع یا ڈپازٹ کے دعوے شامل ہو سکتے ہیں، احتیاط کریں۔")
            } else {
                append("سائن اپ سے پہلے آفیشل ویب سائٹ کی شرائط اور ادائیگی کے طریقے ($paymentHints) ضرور چیک کریں۔")
            }
        }

        return YouTubeResearchItem(
            id = "yt_${raw.videoId}",
            videoTitle = raw.title,
            channelName = raw.channelName,
            videoUrl = raw.videoUrl,
            publishDate = raw.publishDate,
            descriptionLinks = raw.descriptionLinks.joinToString(", "),
            mentionedPlatforms = raw.mentionedPlatforms.joinToString(", "),
            platformName = platformName,
            officialWebsite = firstExternalLink,
            registrationRequirements = if (text.contains("email")) "Email registration mentioned; verify official sign-up requirements" else "Check official platform registration terms",
            tasksAndPaymentConditions = "Payout hints: $paymentHints. ${raw.description.take(240)}".trim(),
            claimsNeedingVerification = claimsWarning,
            urduExplanation = urduNote,
            verificationStatus = verificationStatus.name,
            transcriptAnalyzed = raw.transcriptExcerpt.isNotBlank(),
        )
    }

    private fun derivePlatformName(title: String, host: String): String {
        val beforeDash = title.substringBefore("—").substringBefore(" - ").substringBefore("|").trim()
        return when {
            beforeDash.length in 3..55 && !beforeDash.startsWith("http", ignoreCase = true) -> beforeDash
            host.isNotBlank() -> host.substringBefore(".").replaceFirstChar { it.uppercase() }
            else -> title.take(55).trim()
        }
    }

    private fun inferCategory(hint: String, lower: String, host: String): PlatformCategory {
        if (hint.isNotBlank()) return PlatformCategory.fromRaw(hint)
        return when {
            lower.contains("rlhf") || lower.contains("ai eval") || lower.contains("prompt") || lower.contains("outlier") ->
                PlatformCategory.AI_EVALUATION
            lower.contains("annotat") || lower.contains("labeling") || lower.contains("bounding") ->
                PlatformCategory.DATA_LABELING
            lower.contains("transcri") -> PlatformCategory.TRANSCRIPTION
            lower.contains("translat") || lower.contains("bilingual") -> PlatformCategory.TRANSLATION
            lower.contains("writer") || lower.contains("copyedit") || lower.contains("content writing") ->
                PlatformCategory.WRITING
            lower.contains("ui/ux") || lower.contains("graphic design") || lower.contains("figma") ->
                PlatformCategory.DESIGN
            lower.contains("video edit") || lower.contains("premiere") -> PlatformCategory.VIDEO_EDITING
            lower.contains("bug bounty") || lower.contains("bounty") || host.contains("github.com") ->
                PlatformCategory.DEVELOPER_BOUNTY
            lower.contains("survey") || lower.contains("user interview") -> PlatformCategory.SURVEY
            lower.contains("microtask") || lower.contains("crowd") -> PlatformCategory.MICROTASK
            else -> PlatformCategory.FREELANCE
        }
    }

    private fun inferCountryAvailability(lower: String, targetRegion: String): String {
        val pk = lower.contains("pakistan")
        val global = lower.contains("worldwide") || lower.contains("global") ||
            lower.contains("anywhere") || lower.contains("remote")
        return when {
            pk && global -> "Worldwide & $targetRegion"
            pk -> targetRegion
            global -> "Worldwide / Remote"
            else -> "Verify regional availability"
        }
    }

    private fun extractPaymentMethods(lower: String): String {
        val found = listOf(
            "payoneer" to "Payoneer",
            "wise" to "Wise",
            "paypal" to "PayPal",
            "stripe" to "Stripe",
            "bank transfer" to "Bank Transfer",
            "direct bank" to "Direct Bank",
            "jazzcash" to "JazzCash",
            "easypaisa" to "Easypaisa",
            "usdt" to "USDT/Crypto",
            "ach" to "ACH",
        ).filter { lower.contains(it.first) }.map { it.second }
        return found.joinToString(", ")
    }

    private fun extractMinimumWithdrawal(text: String): String {
        val match = Regex("""(?:minimum\s*(?:withdrawal|payout|cashout)|min\.?\s*payout)[^.\n]{0,40}(\$\s*\d+(?:\.\d+)?|\d+\s*USD)""", RegexOption.IGNORE_CASE)
            .find(text)
        return match?.groupValues?.getOrNull(1)?.trim() ?: "Check official payout policy"
    }

    private fun extractAdvertisedReward(text: String): String {
        val salaryMatch = Regex("""(\$\s?\d[\d,]*(?:\s?[-–]\s?\$?\d[\d,]*)?(?:\s?(?:/hr|per hour|/task|/mo|USD))?)""", RegexOption.IGNORE_CASE)
            .find(text)
        return salaryMatch?.value?.trim()?.take(60) ?: "Not stated on listing"
    }

    private fun extractFeeIndication(lower: String): String {
        val hasPositiveFee = listOf("security deposit", "joining fee", "vip deposit", "activation fee")
            .any { containsNonNegatedPhrase(lower, it) }
        return when {
            hasPositiveFee -> "Requires fee or deposit (Blocked)"
            lower.contains("free to join") || lower.contains("no fee") || lower.contains("no investment") ||
                lower.contains("zero fee") || lower.contains("zero joining fee") || lower.contains("no joining fee") ->
                "Free to join / No upfront fee stated"
            else -> "No joining fee observed (Verify official terms)"
        }
    }

    private fun hasPaidOrDepositLanguage(lower: String): Boolean =
        listOf("joining fee", "registration fee", "pay to unlock", "vip package", "buy plan", "membership fee")
            .any { containsNonNegatedPhrase(lower, it) }

    private fun hasDepositLanguage(lower: String): Boolean =
        listOf("security deposit", "deposit to withdraw", "recharge balance", "upfront investment", "minimum deposit")
            .any { containsNonNegatedPhrase(lower, it) }

    private fun containsNonNegatedPhrase(lower: String, phrase: String): Boolean {
        var idx = lower.indexOf(phrase)
        while (idx >= 0) {
            val prefix = lower.substring(maxOf(0, idx - 16), idx)
            val negated = prefix.endsWith("no ") ||
                prefix.endsWith("zero ") ||
                prefix.endsWith("without ") ||
                prefix.endsWith("free ") ||
                prefix.endsWith("0 ") ||
                prefix.endsWith("$0 ")
            if (!negated) return true
            idx = lower.indexOf(phrase, idx + phrase.length)
        }
        return false
    }

    private fun inferRequiredSkills(category: PlatformCategory, lower: String): String = when {
        lower.contains("python") || lower.contains("kotlin") || lower.contains("react") -> "Software development / coding"
        category == PlatformCategory.AI_EVALUATION -> "Critical thinking, prompt evaluation, fluent English/Urdu"
        category == PlatformCategory.DATA_LABELING -> "Attention to detail, data tagging guidelines"
        category == PlatformCategory.TRANSCRIPTION -> "Listening accuracy & fast typing"
        category == PlatformCategory.TRANSLATION -> "Bilingual fluency (e.g., Urdu/English)"
        category == PlatformCategory.WRITING -> "Research, writing & editing"
        category == PlatformCategory.DESIGN -> "UI/UX or graphic design portfolio"
        category == PlatformCategory.VIDEO_EDITING -> "Video editing & storytelling"
        else -> "Domain skill check & onboarding profile"
    }

    private fun inferRegistrationRequirements(lower: String, url: String): String = buildString {
        append("Register at $url")
        if (lower.contains("kyc") || lower.contains("identity") || lower.contains("passport") || lower.contains("id card")) {
            append("; KYC / ID verification may be required")
        }
        if (lower.contains("assessment") || lower.contains("test") || lower.contains("qualification")) {
            append("; qualification assessment required")
        }
    }

    private fun inferEarningMethod(category: PlatformCategory, snippet: String): String {
        val base = category.label
        return if (snippet.isNotBlank()) "$base — ${snippet.take(140)}" else base
    }

    private fun inferEstimatedTaskTime(category: PlatformCategory): String = when (category) {
        PlatformCategory.MICROTASK, PlatformCategory.DATA_LABELING -> "5–30 mins per task"
        PlatformCategory.SURVEY -> "10–25 mins per study"
        PlatformCategory.AI_EVALUATION, PlatformCategory.TRANSCRIPTION -> "15–60 mins per assignment"
        else -> "Project-based / hourly contract"
    }

    private fun inferAutomationCapability(
        category: PlatformCategory,
        lower: String,
        apiAvailable: Boolean,
    ): AutomationCapability {
        if (lower.contains("captcha") || lower.contains("no bots") || lower.contains("automation prohibited")) {
            return AutomationCapability.MANUAL_ONLY
        }
        if (category == PlatformCategory.SURVEY || lower.contains("kyc") || lower.contains("interview")) {
            return AutomationCapability.REQUIRES_HUMAN_APPROVAL
        }
        if (apiAvailable && (category == PlatformCategory.DEVELOPER_BOUNTY || lower.contains("rest api") || lower.contains("webhook"))) {
            return AutomationCapability.API_SUPPORTED
        }
        if (category == PlatformCategory.AI_EVALUATION || category == PlatformCategory.DATA_LABELING || category == PlatformCategory.FREELANCE) {
            return AutomationCapability.REQUIRES_HUMAN_APPROVAL
        }
        return AutomationCapability.MANUAL_ONLY
    }

    private fun inferRegistrationUrl(officialUrl: String, lower: String): String {
        return if (officialUrl.contains("signup") || officialUrl.contains("register") || officialUrl.contains("apply")) {
            officialUrl
        } else if (lower.contains("careers") || lower.contains("apply")) {
            officialUrl
        } else {
            officialUrl
        }
    }

    private fun extractPlayStoreLink(text: String): String? {
        return Regex("""https://play\.google\.com/store/apps/[^\s<>"']+""")
            .find(text)?.value
    }

    private fun buildDescription(raw: RawWebDiscovery, name: String, method: String): String {
        return buildString {
            append("$name discovered via ${raw.source}. ")
            if (raw.snippet.isNotBlank()) append(raw.snippet.take(280))
            else append(method)
        }
    }

    private fun buildDeterministicUrduSummary(
        platformName: String,
        category: PlatformCategory,
        pakistanAvailable: Boolean,
        zeroJoiningFee: Boolean,
        paymentMethods: String,
        source: String,
    ): String {
        val feeNote = if (zeroJoiningFee) "بغیر کسی فیس یا ڈپازٹ کے" else "فیس/ڈپازٹ کی تصدیق ضروری ہے"
        val pkNote = if (pakistanAvailable) "پاکستان/عالمی ریموٹ صارفین کے لیے ممکنہ طور پر دستیاب" else "پاکستان میں دستیابی کی تصدیق کریں"
        val payNote = paymentMethods.ifBlank { "ادائیگی کا طریقہ آفیشل سائٹ پر چیک کریں" }
        return "$platformName (${category.label}) — ماخذ: $source۔ حیثیت: $feeNote، $pkNote۔ ادائیگی: $payNote۔"
    }

    private fun todayDate(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
}
