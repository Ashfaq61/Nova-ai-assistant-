package com.example.domain

import android.content.Context
import android.net.Uri
import com.example.data.local.db.BrowserSessionLogEntity
import com.example.data.local.db.ClientCrmEntity
import com.example.data.local.db.EarningOpportunityEntity
import com.example.data.local.db.FreelanceJobEntity
import com.example.data.local.db.MarketingCampaignEntity
import com.example.data.local.db.NovaDatabase
import com.example.data.local.db.SupportTicketEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

data class EarningCategoryDefinition(
    val code: String,
    val title: String,
    val examples: String,
    val pakistanPayoutHint: String,
)

class UniversalBusinessEngine(
    context: Context,
    private val database: NovaDatabase = NovaDatabase.getInstance(context),
    private val aiRouter: MultiProviderAiRouter = MultiProviderAiRouter(context, database = database),
    private val httpClient: OkHttpClient = defaultHttpClient,
    private val remoteOkBaseUrl: String = "https://remoteok.com",
    private val remotiveBaseUrl: String = "https://remotive.com",
) {
    private val dao = database.businessV3Dao()

    suspend fun ensureDynamicOpportunitiesSeeded() = withContext(Dispatchers.IO) {
        if (dao.getOpportunitiesOnce().isNotEmpty()) return@withContext
        val now = System.currentTimeMillis()
        val curated = listOf(
            EarningOpportunityEntity(
                id = "opp_a_saas",
                categoryCode = "A",
                categoryName = "Software, SaaS & Micro-Tools",
                title = "AI Workflow & Webhook Micro-SaaS for Shopify / WooCommerce Sellers",
                description = "Automates product SEO tags, order alerts, and FAQ drafts with $0 upfront infra using free-tier Workers.",
                sourceType = "CURATED_CATEGORY_SEED",
                sourceUrl = "https://lemonsqueezy.com",
                demandScore = 88,
                competitionScore = 54,
                startupCostUsd = 0.0,
                marginScore = 91,
                pakistanEligible = true,
                riskLevel = "LOW",
                scamFlags = "None",
                status = "APPROVED",
                createdAtMs = now,
                updatedAtMs = now,
            ),
            EarningOpportunityEntity(
                id = "opp_b_freelance",
                categoryCode = "B",
                categoryName = "Freelancing & Consulting",
                title = "n8n / Zapier / Python Business Automation Setup Gigs",
                description = "Build client lead-routing, invoice reminders, and reporting pipelines for remote SMBs via Payoneer payouts.",
                sourceType = "CURATED_CATEGORY_SEED",
                sourceUrl = "https://remoteok.com",
                demandScore = 92,
                competitionScore = 62,
                startupCostUsd = 0.0,
                marginScore = 94,
                pakistanEligible = true,
                riskLevel = "LOW",
                scamFlags = "Verify client payment history; never pay upfront registration fees.",
                status = "APPROVED",
                createdAtMs = now,
                updatedAtMs = now,
            ),
            EarningOpportunityEntity(
                id = "opp_c_digital",
                categoryCode = "C",
                categoryName = "Digital Products",
                title = "Developer Prompt Kits, Notion Operating Systems & Android Starter Templates",
                description = "Reusable templates and scripts sold on Gumroad, Lemon Squeezy, or GitHub Sponsors.",
                sourceType = "CURATED_CATEGORY_SEED",
                sourceUrl = "https://gumroad.com",
                demandScore = 84,
                competitionScore = 58,
                startupCostUsd = 0.0,
                marginScore = 95,
                pakistanEligible = true,
                riskLevel = "LOW",
                scamFlags = "None",
                status = "APPROVED",
                createdAtMs = now,
                updatedAtMs = now,
            ),
            EarningOpportunityEntity(
                id = "opp_d_content",
                categoryCode = "D",
                categoryName = "Content, SEO & Media",
                title = "High-Intent Technical Comparison Guides & YouTube Automation Scripts",
                description = "Original research tutorials monetized via Google AdSense and transparent tool sponsorships.",
                sourceType = "CURATED_CATEGORY_SEED",
                sourceUrl = "https://developers.google.com/search",
                demandScore = 80,
                competitionScore = 65,
                startupCostUsd = 0.0,
                marginScore = 82,
                pakistanEligible = true,
                riskLevel = "LOW",
                scamFlags = "Maintain original editorial quality to comply with Google Helpful Content guidelines.",
                status = "DISCOVERED",
                createdAtMs = now,
                updatedAtMs = now,
            ),
            EarningOpportunityEntity(
                id = "opp_e_affiliate",
                categoryCode = "E",
                categoryName = "Affiliate Marketing",
                title = "Verified SaaS & Cloud Hosting Partner Programs (With Disclosure)",
                description = "Recommend vetted tools with genuine reviews & clear affiliate disclosures; strictly zero self-referrals.",
                sourceType = "CURATED_CATEGORY_SEED",
                sourceUrl = "https://partnerstack.com",
                demandScore = 79,
                competitionScore = 68,
                startupCostUsd = 0.0,
                marginScore = 85,
                pakistanEligible = true,
                riskLevel = "LOW",
                scamFlags = "Never run cookie stuffing or self-referral clicks.",
                status = "DISCOVERED",
                createdAtMs = now,
                updatedAtMs = now,
            ),
            EarningOpportunityEntity(
                id = "opp_h_b2b",
                categoryCode = "H",
                categoryName = "B2B Automation Agencies",
                title = "Customer Support FAQ Triage & WhatsApp/Email Draft Assistant",
                description = "Managed support automation setup for e-commerce stores and SaaS teams.",
                sourceType = "CURATED_CATEGORY_SEED",
                sourceUrl = "https://github.com/langgenius/dify",
                demandScore = 86,
                competitionScore = 49,
                startupCostUsd = 0.0,
                marginScore = 90,
                pakistanEligible = true,
                riskLevel = "LOW",
                scamFlags = "None",
                status = "APPROVED",
                createdAtMs = now,
                updatedAtMs = now,
            ),
        )
        dao.upsertOpportunities(curated)
    }

    suspend fun discoverLiveOpportunitiesAndFreelanceLeads(focusTopic: String = "software"): Result<Pair<Int, Int>> =
        withContext(Dispatchers.IO) {
            ensureDynamicOpportunitiesSeeded()
            var oppsSaved = 0
            var jobsSaved = 0
            val errors = mutableListOf<String>()

            // 1. Live Remotive public remote jobs API
            runCatching {
                val url = "${remotiveBaseUrl.trimEnd('/')}/api/remote-jobs?limit=12"
                val req = Request.Builder().url(url).header("User-Agent", "NOVA-EARNING-V3").get().build()
                httpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error("Remotive HTTP ${resp.code}")
                    val jobsArr = JSONObject(raw).optJSONArray("jobs") ?: JSONArray()
                    val now = System.currentTimeMillis()
                    for (i in 0 until jobsArr.length().coerceAtMost(8)) {
                        val obj = jobsArr.optJSONObject(i) ?: continue
                        val title = obj.optString("title")
                        val company = obj.optString("company_name", "Remote Employer")
                        val jobUrl = obj.optString("url")
                        val region = obj.optString("candidate_required_location", "Worldwide")
                        if (title.isBlank() || jobUrl.isBlank()) continue
                        val pkOk = checkPakistanEligibility(region)
                        val scamNote = detectScamSignals("$title ${obj.optString("description")}")
                        val job = FreelanceJobEntity(
                            jobId = "rem_${obj.optLong("id", i.toLong())}",
                            platform = "Remotive Live",
                            title = title,
                            clientInfo = "$company ($region)",
                            budgetText = obj.optString("salary", "").ifBlank { "Contract / Remote" },
                            budgetUsd = 0.0,
                            pakistanEligible = pkOk,
                            scamFlags = scamNote,
                            feasibilityScore = if (pkOk && scamNote == "Clean") 86 else 52,
                            proposalDraft = "",
                            deliverableNotes = "",
                            status = if (scamNote.contains("HIGH RISK")) "REJECTED" else "DISCOVERED",
                            sourceUrl = jobUrl,
                            updatedAtMs = now,
                        )
                        dao.upsertFreelanceJob(job)
                        jobsSaved++
                    }
                }
            }.onFailure { errors += "Remotive: ${it.message}" }

            // 2. Live RemoteOK public JSON feed
            runCatching {
                val url = "${remoteOkBaseUrl.trimEnd('/')}/api"
                val req = Request.Builder().url(url).header("User-Agent", "NOVA-EARNING-V3").get().build()
                httpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error("RemoteOK HTTP ${resp.code}")
                    val arr = JSONArray(raw)
                    val now = System.currentTimeMillis()
                    for (i in 0 until arr.length().coerceAtMost(10)) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val pos = obj.optString("position")
                        val slugUrl = obj.optString("url")
                        if (pos.isBlank() || slugUrl.isBlank()) continue
                        val loc = obj.optString("location", "Worldwide").ifBlank { "Worldwide" }
                        val pkOk = checkPakistanEligibility(loc)
                        val scamNote = detectScamSignals(pos)
                        val opp = EarningOpportunityEntity(
                            id = "rok_${obj.optString("id", i.toString())}",
                            categoryCode = "B",
                            categoryName = "Freelancing & Consulting",
                            title = pos,
                            description = "Company: ${obj.optString("company", "RemoteOK")} | Region: $loc",
                            sourceType = "REMOTEOK_LIVE_API",
                            sourceUrl = slugUrl,
                            demandScore = 82,
                            competitionScore = 58,
                            startupCostUsd = 0.0,
                            marginScore = if (pkOk) 85 else 55,
                            pakistanEligible = pkOk,
                            riskLevel = if (scamNote == "Clean") "LOW" else "HIGH",
                            scamFlags = scamNote,
                            status = if (scamNote == "Clean") "DISCOVERED" else "REJECTED",
                            createdAtMs = now,
                            updatedAtMs = now,
                        )
                        dao.upsertOpportunity(opp)
                        oppsSaved++
                    }
                }
            }.onFailure { errors += "RemoteOK: ${it.message}" }

            if (oppsSaved > 0 || jobsSaved > 0) {
                Result.success(oppsSaved to jobsSaved)
            } else {
                Result.failure(
                    IllegalStateException("Live feed fetch encountered errors: ${errors.joinToString("; ")}"),
                )
            }
        }

    suspend fun addCustomOpportunity(
        categoryCode: String,
        categoryName: String,
        title: String,
        description: String,
        startupCostUsd: Double,
        pakistanEligible: Boolean,
    ): EarningOpportunityEntity = withContext(Dispatchers.IO) {
        val scam = detectScamSignals("$title $description")
        val now = System.currentTimeMillis()
        val opp = EarningOpportunityEntity(
            id = "opp_custom_${UUID.randomUUID().toString().take(8)}",
            categoryCode = categoryCode.uppercase().ifBlank { "K" },
            categoryName = categoryName.ifBlank { "Other Verified Online Business" },
            title = title.trim(),
            description = description.trim(),
            sourceType = "OWNER_CUSTOM",
            sourceUrl = "",
            demandScore = 78,
            competitionScore = 50,
            startupCostUsd = startupCostUsd.coerceAtLeast(0.0),
            marginScore = if (scam == "Clean" && startupCostUsd <= 10.0) 86 else 45,
            pakistanEligible = pakistanEligible,
            riskLevel = if (scam == "Clean") "LOW" else "HIGH",
            scamFlags = scam,
            status = if (scam == "Clean") "DISCOVERED" else "REJECTED",
            createdAtMs = now,
            updatedAtMs = now,
        )
        dao.upsertOpportunity(opp)
        opp
    }

    suspend fun draftProposalForFreelanceJob(jobId: String): Result<FreelanceJobEntity> =
        withContext(Dispatchers.IO) {
            val job = dao.findFreelanceJob(jobId)
                ?: return@withContext Result.failure(IllegalArgumentException("Job not found."))
            val prompt = """
                Draft a concise, ethical client proposal for this freelance/remote job:
                Title: ${job.title}
                Client/Region: ${job.clientInfo}
                Platform: ${job.platform}
                Focus on exact deliverables, realistic timeline, and clear questions. No hype or fake claims.
            """.trimIndent()
            val draft = aiRouter.generateTextWithFallback(
                prompt = prompt,
                systemInstruction = "You are NOVA Freelancing Proposal Agent. Keep proposals honest and tailored.",
            ).map { it.text }.getOrElse {
                """
                Hello ${job.clientInfo},
                I reviewed your opening for "${job.title}" and can deliver a clean, well-documented implementation with milestone check-ins.
                Proposed Next Step:
                1. Confirm scope, target stack, and acceptance criteria.
                2. Deliver MVP milestone with automated tests & documentation.
                3. Final walkthrough and handover.
                """.trimIndent()
            }
            val updated = job.copy(
                proposalDraft = draft,
                status = "AWAITING_SEND_APPROVAL",
                updatedAtMs = System.currentTimeMillis(),
            )
            dao.upsertFreelanceJob(updated)
            Result.success(updated)
        }

    suspend fun createMarketingOrAffiliateCampaign(
        campaignType: String,
        title: String,
        targetChannel: String,
        affiliateProgram: String = "",
        destinationUrl: String = "",
        seoKeywords: String = "",
    ): Result<MarketingCampaignEntity> = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim()
        require(cleanTitle.isNotBlank()) { "Campaign title required." }
        val prompt = """
            Write an ethical, high-utility $campaignType draft:
            Title: $cleanTitle
            Channel: $targetChannel
            SEO Keywords: $seoKeywords
            Affiliate Program: ${affiliateProgram.ifBlank { "None" }}
            Requirements: Include honest pros/cons, zero fake testimonials, and clear affiliate disclosure if affiliateProgram is present.
        """.trimIndent()
        val body = aiRouter.generateTextWithFallback(
            prompt = prompt,
            systemInstruction = "You are NOVA SEO & Marketing Lead. Produce policy-compliant content.",
        ).map { it.text }.getOrElse {
            val disclosure = if (affiliateProgram.isNotBlank()) "\n\n*Disclosure: May include affiliate links ($affiliateProgram). Zero self-referrals.*" else ""
            "# $cleanTitle\n\nTarget Channel: $targetChannel\nKeywords: $seoKeywords\n\nStructured guide covering setup steps, cost comparison, and real-world limitations.$disclosure"
        }
        val entity = MarketingCampaignEntity(
            campaignId = "mkt_${UUID.randomUUID().toString().take(8)}",
            campaignType = campaignType,
            title = cleanTitle,
            targetChannel = targetChannel,
            affiliateProgram = affiliateProgram,
            destinationUrl = destinationUrl,
            contentDraft = body,
            seoKeywords = seoKeywords,
            approvalStatus = "AWAITING_APPROVAL",
            clicksOrConversionsNote = "Awaiting owner review before publishing",
            updatedAtMs = System.currentTimeMillis(),
        )
        dao.upsertMarketingCampaign(entity)
        Result.success(entity)
    }

    suspend fun addCrmLeadWithComplianceDraft(
        nameOrHandle: String,
        organization: String,
        contact: String,
        leadSource: String,
        consentGranted: Boolean,
    ): ClientCrmEntity = withContext(Dispatchers.IO) {
        val complianceNote = if (consentGranted) {
            "Verified consent ($leadSource) — eligible for approved outreach draft."
        } else {
            "NO CONSENT RECORDED — outreach blocked from automated send; manual 1:1 review required."
        }
        val draft = if (consentGranted) {
            "Hi $nameOrHandle, thank you for connecting via $leadSource. Let us know if you'd like a walkthrough of our solution for $organization."
        } else {
            "[BLOCKED BY PRIVACY GUARD: Obtain explicit opt-in consent before emailing or messaging $nameOrHandle.]"
        }
        val client = ClientCrmEntity(
            clientId = "crm_${UUID.randomUUID().toString().take(8)}",
            nameOrHandle = nameOrHandle.trim(),
            organization = organization.trim(),
            emailOrContact = contact.trim(),
            leadSource = leadSource.trim(),
            consentGranted = consentGranted,
            complianceNote = complianceNote,
            stage = if (consentGranted) "DRAFT_READY" else "NEW_LEAD",
            outreachDraft = draft,
            followUpNote = "",
            updatedAtMs = System.currentTimeMillis(),
        )
        dao.upsertClientCrm(client)
        client
    }

    suspend fun createAndResolveSupportTicket(
        customerName: String,
        channel: String,
        subject: String,
        message: String,
    ): SupportTicketEntity = withContext(Dispatchers.IO) {
        val lower = "$subject $message".lowercase(Locale.US)
        val refund = lower.contains("refund") || lower.contains("chargeback") || lower.contains("cancel")
        val faqMatch = when {
            lower.contains("download") || lower.contains("zip") || lower.contains("access") -> "FAQ-01: Digital Delivery Access"
            lower.contains("license") || lower.contains("commercial") -> "FAQ-02: License Scope"
            refund -> "FAQ-03: Refund Policy (Requires Owner Escalation)"
            else -> "FAQ-00: General Support"
        }
        val reply = aiRouter.generateTextWithFallback(
            prompt = "Draft a polite, factual support reply for $customerName about '$subject': $message",
            systemInstruction = "Be concise, empathetic, and escalate refunds/account security issues to the owner.",
        ).map { it.text }.getOrElse {
            if (refund) {
                "Hi $customerName, we received your refund/billing request regarding '$subject' and escalated it to the account owner for prompt verification."
            } else {
                "Hi $customerName, thanks for reaching out via $channel about '$subject'. Per $faqMatch, please verify your order ID so we can assist immediately."
            }
        }
        val ticket = SupportTicketEntity(
            ticketId = "sup_${UUID.randomUUID().toString().take(8)}",
            customerName = customerName.trim(),
            sourceChannel = channel.trim(),
            subject = subject.trim(),
            customerMessage = message.trim(),
            aiSuggestedReply = reply,
            faqMatched = faqMatch,
            refundRequested = refund,
            status = if (refund) "ESCALATED" else "AI_DRAFTED",
            updatedAtMs = System.currentTimeMillis(),
        )
        dao.upsertSupportTicket(ticket)
        ticket
    }

    suspend fun inspectAllowlistedUrl(rawUrl: String): Result<BrowserSessionLogEntity> =
        withContext(Dispatchers.IO) {
            val trimmed = rawUrl.trim()
            val uri = runCatching { Uri.parse(trimmed) }.getOrNull()
            val host = uri?.host?.lowercase(Locale.US).orEmpty().removePrefix("www.")
            val scheme = uri?.scheme?.lowercase(Locale.US).orEmpty()
            val allowlisted = scheme == "https" && ALLOWED_BROWSER_DOMAINS.any { allowed ->
                host == allowed || host.endsWith(".$allowed")
            }

            if (!allowlisted) {
                val blocked = BrowserSessionLogEntity(
                    sessionId = "br_${UUID.randomUUID().toString().take(8)}",
                    url = trimmed,
                    domain = host.ifBlank { "invalid" },
                    allowlisted = false,
                    status = "BLOCKED_DOMAIN",
                    pageTitle = "Blocked by Domain Allowlist",
                    extractedSummary = "Domain '$host' is not in NOVA's safe HTTPS allowlist. Only approved public documentation, repo, and marketplace domains can be inspected.",
                    authOrCaptchaDetected = false,
                    createdAtMs = System.currentTimeMillis(),
                )
                dao.insertBrowserSession(blocked)
                return@withContext Result.failure(IllegalArgumentException(blocked.extractedSummary))
            }

            val req = Request.Builder()
                .url(trimmed)
                .header("User-Agent", "NOVA-EARNING-BrowserInspector/3.0")
                .get()
                .build()

            runCatching {
                httpClient.newCall(req).execute().use { resp ->
                    val html = resp.body?.string().orEmpty().take(48_000)
                    val title = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                        .find(html)?.groupValues?.getOrNull(1)?.replace(Regex("\\s+"), " ")?.trim()
                        ?: "HTTP ${resp.code} ($host)"
                    val lowerHtml = html.lowercase(Locale.US)
                    val authWall = resp.code in listOf(401, 403, 429) ||
                        lowerHtml.contains("captcha") ||
                        lowerHtml.contains("cf-challenge") ||
                        lowerHtml.contains("verify you are human") ||
                        lowerHtml.contains("two-factor")

                    val status = if (authWall) "PAUSED_AUTH_WALL" else "INSPECTED"
                    val summary = if (authWall) {
                        "Paused immediately: detected login, rate-limit, or CAPTCHA challenge (HTTP ${resp.code}). Human verification required in interactive browser."
                    } else {
                        "HTTP ${resp.code} OK on $host. Extracted title '$title' (${html.length} bytes scanned)."
                    }
                    val session = BrowserSessionLogEntity(
                        sessionId = "br_${UUID.randomUUID().toString().take(8)}",
                        url = trimmed,
                        domain = host,
                        allowlisted = true,
                        status = status,
                        pageTitle = title.take(120),
                        extractedSummary = summary,
                        authOrCaptchaDetected = authWall,
                        createdAtMs = System.currentTimeMillis(),
                    )
                    dao.insertBrowserSession(session)
                    session
                }
            }.onFailure { err ->
                dao.insertBrowserSession(
                    BrowserSessionLogEntity(
                        sessionId = "br_${UUID.randomUUID().toString().take(8)}",
                        url = trimmed,
                        domain = host,
                        allowlisted = true,
                        status = "ERROR",
                        pageTitle = "Inspection Failed",
                        extractedSummary = err.message ?: "Network error",
                        authOrCaptchaDetected = false,
                        createdAtMs = System.currentTimeMillis(),
                    ),
                )
            }
        }

    suspend fun updateCrmStage(clientId: String, newStage: String): Result<ClientCrmEntity> =
        withContext(Dispatchers.IO) {
            runCatching {
                val existing = dao.getClientCrmOnce().firstOrNull { it.clientId == clientId }
                    ?: error("CRM client not found.")
                if (!existing.consentGranted && (newStage == "APPROVED_FOLLOWUP" || newStage == "SENT" || newStage == "WON")) {
                    error("Cannot advance '$clientId' to $newStage without verified opt-in consent.")
                }
                val updated = existing.copy(
                    stage = newStage,
                    updatedAtMs = System.currentTimeMillis(),
                )
                dao.upsertClientCrm(updated)
                updated
            }
        }

    suspend fun resolveSupportTicket(ticketId: String, newStatus: String = "RESOLVED"): Result<SupportTicketEntity> =
        withContext(Dispatchers.IO) {
            runCatching {
                val existing = dao.getSupportTicketsOnce().firstOrNull { it.ticketId == ticketId }
                    ?: error("Support ticket not found.")
                val updated = existing.copy(
                    status = newStatus,
                    updatedAtMs = System.currentTimeMillis(),
                )
                dao.upsertSupportTicket(updated)
                updated
            }
        }

    fun checkPakistanEligibility(regionText: String): Boolean {
        val lower = regionText.lowercase(Locale.US).trim()
        if (lower.isBlank()) return false
        val exclusionPatterns = listOf(
            "excluding pakistan",
            "except pakistan",
            "not available in pakistan",
            "no pakistan",
            "us only",
            "usa only",
            "u.s. only",
            "united states only",
            "north america only",
            "canada only",
            "eu only",
            "europe only",
            "uk only",
            "united kingdom only",
            "australia only",
            "latam only",
            "emea only",
        )
        if (exclusionPatterns.any { lower.contains(it) }) return false

        val hasExplicitPakistan = lower.contains("pakistan")
        if (hasExplicitPakistan) return true

        val lockedSingleRegions = listOf(
            "united states",
            "north america",
            "canada",
            "united kingdom",
            "european union",
            "australia",
            "germany",
            "france",
            "latam",
        )
        val hasGlobalSignal = lower.contains("worldwide") ||
            lower.contains("anywhere") ||
            lower.contains("global") ||
            lower.contains("apac") ||
            lower.contains("international")
        if (hasGlobalSignal) return true

        // "Remote" only counts if not locked to an excluded region like "Remote (United States)" or "Remote - USA".
        if (lower.contains("remote")) {
            val looksUsaOrEuropeLocked = Regex("""\b(usa|us|u\.s\.|uk|eu|emea)\b""").containsMatchIn(lower) ||
                lockedSingleRegions.any { lower.contains(it) }
            return !looksUsaOrEuropeLocked
        }
        return false
    }

    fun detectScamSignals(text: String): String {
        val lower = text.lowercase(Locale.US)
        val flags = mutableListOf<String>()
        if (lower.contains("registration fee") || lower.contains("security deposit") || lower.contains("pay to join")) {
            flags += "HIGH RISK: Upfront fee / deposit requested"
        }
        if (lower.contains("guaranteed $") || lower.contains("get rich quick") || lower.contains("whatsapp only crypto")) {
            flags += "HIGH RISK: Unrealistic guarantee / off-platform red flag"
        }
        if (lower.contains("mlm") || lower.contains("pyramid") || lower.contains("ponzi")) {
            flags += "HIGH RISK: Multi-level recruitment scheme"
        }
        return if (flags.isEmpty()) "Clean" else flags.joinToString("; ")
    }

    companion object {
        val EARNING_CATEGORIES = listOf(
            EarningCategoryDefinition("A", "Software, SaaS & Micro-Tools", "Micro-SaaS, Chrome extensions, workflow apps, API utilities", "Lemon Squeezy / Paddle / Payoneer"),
            EarningCategoryDefinition("B", "Freelancing & Consulting", "Upwork, Fiverr, Remotive, Python/AI/Android automation", "Payoneer / Wise / Bank Wire"),
            EarningCategoryDefinition("C", "Digital Products", "Code templates, Notion systems, UI kits, ebooks, prompt packs", "Gumroad / Lemon Squeezy / GitHub"),
            EarningCategoryDefinition("D", "Content, SEO & Media", "Blogs, YouTube scripts, technical comparisons, newsletters", "AdSense / Sponsorships"),
            EarningCategoryDefinition("E", "Affiliate Marketing", "SaaS, cloud & software reviews with proper disclosure", "PartnerStack / Direct SaaS Affiliates"),
            EarningCategoryDefinition("F", "E-Commerce & Print-on-Demand", "Shopify, Etsy digital/POD, WooCommerce catalogs", "Payoneer / Merchant Checkout"),
            EarningCategoryDefinition("G", "Online Education", "Mini-courses, paid workshops, downloadable study guides", "Gumroad / Teachable / Payoneer"),
            EarningCategoryDefinition("H", "B2B Automation Agencies", "Lead routing, support triage, reporting bots for SMBs", "Direct Invoice / Payoneer"),
            EarningCategoryDefinition("I", "Lead Generation & CRM", "Opted-in directories, curated B2B newsletters", "Retainer / Subscription"),
            EarningCategoryDefinition("J", "Research, Data & AI Services", "Dataset cleanup, evaluation audits, prompt QA", "Payoneer / Direct Contract"),
            EarningCategoryDefinition("K", "Other Verified Online Business", "Dynamic custom category discovered or defined by owner", "Verified Payout Rail"),
        )

        val ALLOWED_BROWSER_DOMAINS = setOf(
            "github.com",
            "api.github.com",
            "huggingface.co",
            "gumroad.com",
            "lemonsqueezy.com",
            "remoteok.com",
            "remotive.com",
            "weworkremotely.com",
            "developers.google.com",
            "stripe.com",
            "paypal.com",
            "payoneer.com",
            "example.com",
        )

        private val defaultHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(25, TimeUnit.SECONDS)
                .build()
        }
    }
}
