package com.example.domain

import com.example.data.model.ApprovalStatus
import com.example.data.model.EarningPlatform
import com.example.data.model.FreeStatus
import com.example.data.model.PlatformLifecycleStatus
import com.example.data.model.RiskClassification
import com.example.data.remote.RawWebDiscovery
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class PlatformVerificationEngine {

    private val highRiskScamPatterns = listOf(
        "guaranteed profit",
        "guaranteed daily income",
        "double your money",
        "roi guaranteed",
        "vip deposit",
        "pay to unlock",
        "deposit to withdraw",
        "activation fee",
        "withdrawal fee",
        "recharge balance",
        "buy vip level",
        "investment package",
        "ponzi",
        "pyramid",
        "mod apk",
        "cracked apk",
    )

    private val suspiciousPatterns = listOf(
        "registration fee",
        "joining fee",
        "security deposit",
        "referral only",
        "sell your account",
        "rent your account",
        "kyc verification sell",
        "send usdt first",
        "whatsapp admin for payment",
    )

    fun verifyPlatform(
        candidate: EarningPlatform,
        rawSource: RawWebDiscovery? = null,
        isExistingPlatform: Boolean = false,
    ): EarningPlatform {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val normUrl = UrlNormalizer.normalizeUrl(candidate.officialWebsite)
        val combined = buildString {
            append(candidate.platformName).append(" ")
            append(candidate.officialWebsite).append(" ")
            append(candidate.description).append(" ")
            append(candidate.availableTasks).append(" ")
            append(candidate.fees).append(" ")
            append(candidate.androidAppLink.orEmpty()).append(" ")
            append(rawSource?.fetchedPageTermsExcerpt.orEmpty())
        }.lowercase(Locale.US)

        val matchedHighRisk = highRiskScamPatterns.filter { combined.contains(it) }
        val matchedSuspicious = suspiciousPatterns.filter { containsNonNegatedPattern(combined, it) }
        val isApkDownload = candidate.officialWebsite.lowercase(Locale.US).endsWith(".apk") ||
            (candidate.androidAppLink?.lowercase(Locale.US)?.endsWith(".apk") == true)
        val hasValidHttps = normUrl.startsWith("https://", ignoreCase = true)
        val pageVerified = rawSource?.pageHttpVerified ?: false
        val hasTerms = rawSource?.hasTermsOrPrivacyLink ?: false

        val isHighRisk = matchedHighRisk.isNotEmpty() || isApkDownload || !hasValidHttps
        val isSuspicious = !isHighRisk && (matchedSuspicious.isNotEmpty() || !candidate.noDepositRequired)

        return when {
            isHighRisk -> {
                val reasons = buildList {
                    if (!hasValidHttps) add("Non-HTTPS or invalid domain URL")
                    if (isApkDownload) add("Direct APK sideload link detected (Play Protect risk)")
                    if (matchedHighRisk.isNotEmpty()) add("High-risk scam indicators: ${matchedHighRisk.joinToString(", ")}")
                }.joinToString("; ")
                candidate.copy(
                    officialWebsite = normUrl.ifBlank { candidate.officialWebsite },
                    normalizedUrl = normUrl,
                    freeStatus = FreeStatus.PAID_OR_DEPOSIT.name,
                    zeroJoiningFee = false,
                    noDepositRequired = false,
                    riskScore = 92L,
                    opportunityScore = 5L,
                    verificationStatus = RiskClassification.HIGH_RISK.name,
                    riskLevel = RiskClassification.HIGH_RISK.name,
                    platformStatus = PlatformLifecycleStatus.HIGH_RISK.label,
                    approvalStatus = ApprovalStatus.REJECTED_SCAM.name,
                    rejectionReason = reasons,
                    lastVerificationDate = today,
                    urduSummary = "${candidate.platformName} کو خطرے کی علامات کی وجہ سے مسترد کیا گیا: $reasons",
                )
            }

            isSuspicious -> {
                val reason = if (matchedSuspicious.isNotEmpty()) {
                    "Requires deposit/fee or suspicious terms: ${matchedSuspicious.joinToString(", ")}"
                } else {
                    "Requires upfront fee or deposit verification"
                }
                candidate.copy(
                    officialWebsite = normUrl,
                    normalizedUrl = normUrl,
                    freeStatus = FreeStatus.PAID_OR_DEPOSIT.name,
                    zeroJoiningFee = false,
                    noDepositRequired = false,
                    riskScore = 72L,
                    opportunityScore = 20L,
                    verificationStatus = RiskClassification.SUSPICIOUS.name,
                    riskLevel = RiskClassification.SUSPICIOUS.name,
                    platformStatus = PlatformLifecycleStatus.SUSPICIOUS.label,
                    approvalStatus = ApprovalStatus.REJECTED_SCAM.name,
                    rejectionReason = reason,
                    lastVerificationDate = today,
                )
            }

            else -> {
                val verifiedLive = hasValidHttps && pageVerified && hasTerms &&
                    candidate.zeroJoiningFee && candidate.noDepositRequired
                val riskClass = if (verifiedLive) RiskClassification.VERIFIED else RiskClassification.NEEDS_REVIEW
                val lifecycle = when {
                    !isExistingPlatform -> PlatformLifecycleStatus.NEW_NEEDS_REVIEW
                    verifiedLive -> PlatformLifecycleStatus.VERIFIED
                    else -> PlatformLifecycleStatus.NEEDS_REVIEW
                }
                val approval = if (verifiedLive && candidate.availableInPakistan) {
                    ApprovalStatus.APPROVED
                } else if (candidate.zeroJoiningFee && candidate.noDepositRequired && pageVerified) {
                    ApprovalStatus.APPROVED
                } else {
                    ApprovalStatus.PENDING_REVIEW
                }

                val riskScore = when {
                    verifiedLive -> 12L
                    pageVerified -> 24L
                    else -> 38L
                }
                val oppScore = computeOpportunityScore(
                    availableInPakistan = candidate.availableInPakistan,
                    zeroJoiningFee = candidate.zeroJoiningFee,
                    verifiedLive = verifiedLive,
                    hasPaymentMethods = candidate.supportedPaymentMethods.isNotBlank() &&
                        !candidate.supportedPaymentMethods.startsWith("Check"),
                )

                candidate.copy(
                    officialWebsite = normUrl,
                    normalizedUrl = normUrl,
                    freeStatus = if (candidate.zeroJoiningFee && candidate.noDepositRequired) {
                        FreeStatus.FREE.name
                    } else {
                        FreeStatus.UNVERIFIED.name
                    },
                    riskScore = riskScore,
                    opportunityScore = oppScore,
                    verificationStatus = riskClass.name,
                    riskLevel = riskClass.name,
                    platformStatus = lifecycle.label,
                    approvalStatus = approval.name,
                    rejectionReason = null,
                    lastVerificationDate = today,
                )
            }
        }
    }

    private fun containsNonNegatedPattern(lower: String, phrase: String): Boolean {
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

    private fun computeOpportunityScore(
        availableInPakistan: Boolean,
        zeroJoiningFee: Boolean,
        verifiedLive: Boolean,
        hasPaymentMethods: Boolean,
    ): Long {
        var score = 45L
        if (zeroJoiningFee) score += 20L
        if (availableInPakistan) score += 15L
        if (verifiedLive) score += 12L
        if (hasPaymentMethods) score += 8L
        return score.coerceIn(0L, 98L)
    }
}
