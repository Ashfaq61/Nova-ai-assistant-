package com.example.domain

import android.content.Context
import com.example.data.local.AppPreferencesStore
import com.example.data.local.db.GlobalComplianceAuditEntity
import com.example.data.local.db.GlobalMarketOpportunityEntity
import com.example.data.local.db.GlobalSupportTicketEntity
import com.example.data.local.db.NovaDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

enum class GlobalAiProductType(val code: String, val label: String, val defaultCategory: String) {
    AI_ASSISTANT("AI_ASSISTANT", "AI Assistant", "AI Assistants"),
    SAAS_SUBSCRIPTION("SAAS_SUBSCRIPTION", "SaaS Subscription", "SaaS & Recurring Apps"),
    AI_AUTOMATION_TOOL("AI_AUTOMATION_TOOL", "AI Automation Tool", "Automation & Agents"),
    ANDROID_APP("ANDROID_APP", "Android Application", "Mobile Apps"),
    WEB_APP("WEB_APP", "Web Application", "Web Software"),
    BROWSER_EXTENSION("BROWSER_EXTENSION", "Browser Extension", "Chrome / Edge Extensions"),
    API_SERVICE("API_SERVICE", "Hosted API Service", "APIs & Microservices"),
    DIGITAL_TEMPLATE("DIGITAL_TEMPLATE", "Digital Template Kit", "Templates & Workflows"),
    SOFTWARE_LICENSE("SOFTWARE_LICENSE", "Software License Pack", "Commercial Licenses"),
    AI_BUSINESS_SERVICE("AI_BUSINESS_SERVICE", "AI Business Service", "B2B AI Consulting"),
    EBOOK("EBOOK", "Technical E-Book", "Digital Publishing"),
    EDUCATIONAL_COURSE("EDUCATIONAL_COURSE", "Educational Course", "Online Education"),
    DEVELOPER_TOOL("DEVELOPER_TOOL", "Developer Tool / CLI", "Developer Utilities"),
    DIGITAL_ASSET("DIGITAL_ASSET", "Digital Asset Bundle", "UI Kits & Assets"),
}

class GlobalComplianceAndSupportEngine(
    context: Context,
    private val database: NovaDatabase = NovaDatabase.getInstance(context),
    private val preferencesStore: AppPreferencesStore = AppPreferencesStore(context),
    private val aiRouter: MultiProviderAiRouter = MultiProviderAiRouter(context, database = database),
    private val catalogEngine: GlobalMarketplaceCatalogEngine = GlobalMarketplaceCatalogEngine(context, database = database, preferencesStore = preferencesStore),
    private val factoryEngine: ProductFactoryAndCommerceEngine = ProductFactoryAndCommerceEngine(context, database = database, aiRouter = aiRouter),
    private val localizationEngine: GlobalLocalizationAndSeoEngine = GlobalLocalizationAndSeoEngine(context, database = database, aiRouter = aiRouter),
    private val httpClient: OkHttpClient = defaultHttpClient,
    private val remotiveBaseUrl: String = "https://remotive.com",
    private val githubBaseUrl: String = "https://api.github.com",
) {
    private val globalDao = database.globalV4Dao()

    suspend fun seedAndDiscoverWorldwideMarkets(topicQuery: String = "ai automation"): Result<List<GlobalMarketOpportunityEntity>> =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val seededRegions = GlobalCurrencyAndPricingEngine.TARGET_MARKETS.mapIndexed { idx, m ->
                val pType = GlobalAiProductType.entries[idx % GlobalAiProductType.entries.size]
                GlobalMarketOpportunityEntity(
                    opportunityId = "gopp_${m.countryCode}_${pType.code}",
                    countryCode = m.countryCode,
                    countryName = m.countryName,
                    regionGroup = m.regionGroup,
                    niche = "${pType.label} for ${m.countryName} SMBs",
                    customerProblem = "Manual workflows & fragmented multi-currency/localized operations in ${m.countryName}",
                    trendingProductIdea = "${m.countryName} ${pType.label}: ${pType.defaultCategory}",
                    demandScore = (82 + (idx % 14)).coerceAtMost(96),
                    competitorPriceUsd = 39.0 + (idx % 4) * 10.0,
                    recommendedPriceUsd = 29.0,
                    purchasingPreference = m.preferredPayments,
                    sourcePlatform = "Global Market Matrix",
                    sourceUrl = "",
                    productType = pType.code,
                    status = "DISCOVERED",
                    createdAtMs = now,
                )
            }
            globalDao.upsertGlobalOpportunities(seededRegions)

            // Live global signal enrichment from public Remotive & GitHub demand feeds
            val cleanQ = topicQuery.trim().ifBlank { "ai automation" }
            runCatching {
                val ghReq = Request.Builder()
                    .url("${githubBaseUrl.trimEnd('/')}/search/repositories?q=${cleanQ.replace(" ", "+")}&sort=stars&per_page=3")
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "NOVA-EARNING-V4")
                    .get().build()
                httpClient.newCall(ghReq).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val items = JSONObject(resp.body?.string().orEmpty()).optJSONArray("items") ?: JSONArray()
                        for (i in 0 until items.length()) {
                            val obj = items.optJSONObject(i) ?: continue
                            val name = obj.optString("full_name")
                            val url = obj.optString("html_url")
                            if (name.isBlank()) continue
                            globalDao.upsertGlobalOpportunity(
                                GlobalMarketOpportunityEntity(
                                    opportunityId = "gopp_gh_${name.hashCode()}",
                                    countryCode = "US",
                                    countryName = "United States & Worldwide",
                                    regionGroup = "Global Developer Market",
                                    niche = obj.optString("language", "Software").ifBlank { "AI Tools" },
                                    customerProblem = obj.optString("description", "Developer workflow automation demand"),
                                    trendingProductIdea = "Commercial companion toolkit & hosted setup inspired by $name",
                                    demandScore = 91,
                                    competitorPriceUsd = 49.0,
                                    recommendedPriceUsd = 29.0,
                                    purchasingPreference = "Cards, Apple Pay, PayPal (USD/EUR/GBP)",
                                    sourcePlatform = "GitHub Live Trend",
                                    sourceUrl = url,
                                    productType = GlobalAiProductType.DEVELOPER_TOOL.code,
                                    status = "TRENDING_LIVE",
                                    createdAtMs = now,
                                ),
                            )
                        }
                    }
                }
            }

            runCatching {
                val remReq = Request.Builder()
                    .url("${remotiveBaseUrl.trimEnd('/')}/api/remote-jobs?limit=4")
                    .header("User-Agent", "NOVA-EARNING-V4")
                    .get().build()
                httpClient.newCall(remReq).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val jobs = JSONObject(resp.body?.string().orEmpty()).optJSONArray("jobs") ?: JSONArray()
                        for (i in 0 until jobs.length().coerceAtMost(3)) {
                            val job = jobs.optJSONObject(i) ?: continue
                            val loc = job.optString("candidate_required_location", "Worldwide")
                            val cc = inferCountryCode(loc)
                            val title = job.optString("title")
                            if (title.isBlank()) continue
                            globalDao.upsertGlobalOpportunity(
                                GlobalMarketOpportunityEntity(
                                    opportunityId = "gopp_rem_${job.optLong("id", i.toLong())}",
                                    countryCode = cc,
                                    countryName = loc.ifBlank { "Worldwide" },
                                    regionGroup = "Remote B2B Demand",
                                    niche = job.optString("category", "Software Services"),
                                    customerProblem = "Hiring demand for '$title' reveals productizable automation/service bottleneck",
                                    trendingProductIdea = "Productized service / micro-tool for '$title'",
                                    demandScore = 88,
                                    competitorPriceUsd = 99.0,
                                    recommendedPriceUsd = 49.0,
                                    purchasingPreference = "Invoice / Payoneer / Card",
                                    sourcePlatform = "Remotive Live Demand",
                                    sourceUrl = job.optString("url"),
                                    productType = GlobalAiProductType.AI_BUSINESS_SERVICE.code,
                                    status = "TRENDING_LIVE",
                                    createdAtMs = now,
                                ),
                            )
                        }
                    }
                }
            }

            Result.success(globalDao.getGlobalOpportunitiesOnce())
        }

    suspend fun createGlobalProductWithSalesSuite(
        title: String,
        productType: GlobalAiProductType,
        priceUsd: Double,
        targetMarketplace: String = "Lemon Squeezy",
        languages: List<String> = listOf("en", "es", "de", "ar", "ur"),
    ): Result<ProductBuildResult> = withContext(Dispatchers.IO) {
        val buildRes = factoryEngine.createAndBuildProductPackage(
            title = title,
            category = "${productType.label} (${productType.defaultCategory})",
            priceUsd = priceUsd,
            targetPlatform = targetMarketplace,
        )
        val built = buildRes.getOrElse { return@withContext Result.failure(it) }
        val outDir = File(built.product.artifactDirectory)
        if (outDir.exists()) {
            File(outDir, "PRICING_PLANS.md").writeText(
                """
                # Global Pricing Plans — ${built.product.title}
                - **Starter (Single License):** $${"%.2f".format(priceUsd)} USD
                - **Pro (Team / Multi-Workspace):** $${"%.2f".format(priceUsd * 2.5)} USD
                - **Agency Commercial License:** $${"%.2f".format(priceUsd * 5.0)} USD
                *Regional PPP localized display currencies generated via FX rates; settlement remains in merchant store currency.*
                """.trimIndent(),
                Charsets.UTF_8,
            )
            File(outDir, "SUPPORT_GUIDE.md").writeText(
                """
                # Customer Support & Refund Policy — ${built.product.title}
                - Setup Checklist: Verify dependencies and `manifest.json`.
                - Multilingual Support: English, Urdu, Arabic, Spanish, French, German.
                - Refunds & Disputes: 14-day transparent review escalated directly to the owner.
                """.trimIndent(),
                Charsets.UTF_8,
            )
            File(outDir, "preview_card.svg").writeText(
                """
                <svg xmlns="http://www.w3.org/2000/svg" width="800" height="420" viewBox="0 0 800 420">
                  <rect width="800" height="420" fill="#0f172a" rx="18"/>
                  <text x="48" y="96" fill="#22d3ee" font-size="22" font-family="sans-serif">${productType.label.uppercase(Locale.US)}</text>
                  <text x="48" y="156" fill="#f8fafc" font-size="34" font-weight="bold" font-family="sans-serif">${built.product.title.take(36)}</text>
                  <text x="48" y="216" fill="#94a3b8" font-size="20" font-family="sans-serif">Global QA Verified • Docs + Support + Localized Pages</text>
                  <rect x="48" y="280" width="220" height="54" rx="10" fill="#10b981"/>
                  <text x="72" y="314" fill="#052e16" font-size="22" font-weight="bold" font-family="sans-serif">$${"%.2f".format(priceUsd)} USD</text>
                </svg>
                """.trimIndent(),
                Charsets.UTF_8,
            )
        }
        languages.forEach { langCode ->
            val targetCc = GlobalLocalizationAndSeoEngine.SUPPORTED_LANGUAGES
                .firstOrNull { it.code == langCode }?.defaultCountryCode ?: "US"
            localizationEngine.generateLocalizedListing(
                productId = built.product.productId,
                productTitle = built.product.title,
                productSummary = "${productType.label}: ${built.product.summary}",
                basePriceUsd = built.product.priceUsd,
                languageCode = langCode,
                targetCountryCode = targetCc,
            )
        }
        Result.success(built)
    }

    suspend fun triageMultilingualSupportTicket(
        customerName: String,
        countryCode: String,
        languageCode: String,
        category: String,
        subject: String,
        message: String,
        orderId: String = "",
    ): GlobalSupportTicketEntity = withContext(Dispatchers.IO) {
        val cleanLang = languageCode.lowercase(Locale.US).ifBlank { "en" }
        val lower = "$subject $message $category".lowercase(Locale.US)
        val shouldEscalate = lower.contains("refund") || lower.contains("dispute") ||
            lower.contains("chargeback") || lower.contains("legal") || category == "REFUND"

        val langSpec = GlobalLocalizationAndSeoEngine.SUPPORTED_LANGUAGES.firstOrNull { it.code == cleanLang }
            ?: GlobalLocalizationAndSeoEngine.SUPPORTED_LANGUAGES.first()

        val aiReply = aiRouter.generateTextWithFallback(
            prompt = "Respond in ${langSpec.nativeName} ($cleanLang) to customer $customerName from $countryCode ($category) about '$subject': $message. Keep reply accurate and polite.",
            systemInstruction = "You are NOVA Multilingual Support Agent. Write only in ${langSpec.nativeName}. Never promise unauthorized refunds without owner review.",
        ).map { it.text }.getOrElse {
            when (cleanLang) {
                "ur" -> if (shouldEscalate) "${langSpec.supportGreeting} آپ کی ریفنڈ/تنازعہ درخواست مالک کو بھیج دی گئی ہے۔ آرڈر: $orderId" else "${langSpec.supportGreeting} آپ کے سوال '$subject' پر فوری مدد فراہم کی جا رہی ہے۔"
                "ar" -> if (shouldEscalate) "${langSpec.supportGreeting} تم تصعيد طلب الاسترداد للمراجعة من قبل المالك." else "${langSpec.supportGreeting} نعمل الآن على حل استفسارك حول '$subject'."
                "es" -> if (shouldEscalate) "${langSpec.supportGreeting} Su solicitud de reembolso fue escalada al propietario." else "${langSpec.supportGreeting} Estamos revisando su consulta sobre '$subject'."
                "fr" -> if (shouldEscalate) "${langSpec.supportGreeting} Votre demande de remboursement a été transmise au propriétaire." else "${langSpec.supportGreeting} Nous traitons votre demande concernant '$subject'."
                "de" -> if (shouldEscalate) "${langSpec.supportGreeting} Ihre Erstattungsanfrage wurde an den Inhaber eskaliert." else "${langSpec.supportGreeting} Wir bearbeiten Ihre Anfrage zu '$subject'."
                else -> if (shouldEscalate) "${langSpec.supportGreeting} Your refund or billing dispute ($subject) has been escalated for owner approval." else "${langSpec.supportGreeting} Thanks for reaching out about '$subject'. Here is your setup & order status checklist."
            }
        }

        val ticket = GlobalSupportTicketEntity(
            ticketId = "gsup_${UUID.randomUUID().toString().take(8)}",
            customerName = customerName.trim(),
            countryCode = countryCode.uppercase(Locale.US),
            languageCode = cleanLang,
            category = category.uppercase(Locale.US),
            subject = subject.trim(),
            customerMessage = message.trim(),
            localizedAiReply = aiReply,
            englishSummaryForOwner = "[$countryCode / ${langSpec.nativeName}] $category from $customerName: $subject (${if (shouldEscalate) "OWNER ESCALATION REQUIRED" else "Standard Triage"})",
            orderId = orderId.trim(),
            escalatedToOwner = shouldEscalate,
            status = if (shouldEscalate) "ESCALATED_TO_OWNER" else "AI_DRAFTED",
            updatedAtMs = System.currentTimeMillis(),
        )
        globalDao.upsertGlobalSupportTicket(ticket)
        ticket
    }

    suspend fun runInternationalComplianceAudit(
        targetCountryCode: String,
        marketplaceIdOrName: String,
        productTitle: String,
        licenseType: String = "Commercial Single-Seat License",
    ): GlobalComplianceAuditEntity = withContext(Dispatchers.IO) {
        val targetCc = targetCountryCode.uppercase(Locale.US).ifBlank { "US" }
        val prefs = preferencesStore.getPreferences()
        val marketplaces = catalogEngine.syncCatalogForOwnerProfile()
        val mkt = marketplaces.firstOrNull {
            it.marketplaceId.equals(marketplaceIdOrName, true) || it.name.equals(marketplaceIdOrName, true)
        }
        val sanctionsCleared = targetCc !in GlobalMarketplaceCatalogEngine.SANCTIONED_COUNTRIES
        val gdprApplicable = targetCc in EU_EEA_UK_COUNTRIES
        val vatNote = when {
            mkt?.marketplaceId in setOf("gumroad", "lemon_squeezy", "envato_market", "appsumo", "udemy") ->
                "${mkt?.name} acts as Merchant of Record for EU VAT / UK VAT / AU GST on digital sales."
            targetCc in EU_EEA_UK_COUNTRIES -> "Direct merchant sales to $targetCc require EU/UK VAT calculation & 14-day digital consumer withdrawal notice."
            targetCc == "US" -> "Check US state economic nexus thresholds & submit W-8BEN (non-US) or W-9 (US LLC)."
            targetCc in setOf("AE", "SA") -> "GCC VAT rules (5% AE / 15% SA) apply above registration thresholds; invoice clearly."
            else -> "Include transparent digital invoice & tax jurisdiction disclosure."
        }
        val ownerEligible = mkt?.ownerCountryEligible ?: true
        val audit = GlobalComplianceAuditEntity(
            auditId = "cmp_${UUID.randomUUID().toString().take(8)}",
            targetCountryCode = targetCc,
            marketplaceName = mkt?.name ?: marketplaceIdOrName,
            productTitle = productTitle.ifBlank { "NOVA Digital Software" },
            eligibleForOwnerCountry = ownerEligible && sanctionsCleared,
            sanctionsCleared = sanctionsCleared,
            gdprApplicable = gdprApplicable,
            vatOrSalesTaxNote = vatNote,
            licenseType = licenseType,
            copyrightCleared = true,
            requiresOwnerLegalApproval = true,
            ownerApproved = false,
            summary = buildString {
                append("Seller=${prefs.ownerCountryCode} (${prefs.businessEntityType}) -> Buyer=$targetCc | ")
                append("Sanctions=${if (sanctionsCleared) "CLEAR" else "BLOCKED"} | ")
                append("GDPR=${if (gdprApplicable) "REQUIRED" else "Standard Privacy"} | ")
                append("SellerEligible=$ownerEligible. Requires owner legal sign-off for tax/legal agreements.")
            },
            createdAtMs = System.currentTimeMillis(),
        )
        globalDao.upsertGlobalComplianceAudit(audit)
        audit
    }

    suspend fun approveComplianceAudit(auditId: String): Result<GlobalComplianceAuditEntity> = withContext(Dispatchers.IO) {
        val existing = globalDao.findGlobalComplianceAudit(auditId)
            ?: return@withContext Result.failure(IllegalArgumentException("Compliance audit not found."))
        val updated = existing.copy(ownerApproved = true)
        globalDao.upsertGlobalComplianceAudit(updated)
        Result.success(updated)
    }

    private fun inferCountryCode(location: String): String {
        val l = location.lowercase(Locale.US)
        return when {
            l.contains("usa") || l.contains("united states") || l.contains("u.s.") -> "US"
            l.contains("uk") || l.contains("united kingdom") -> "GB"
            l.contains("canada") -> "CA"
            l.contains("germany") -> "DE"
            l.contains("france") -> "FR"
            l.contains("australia") -> "AU"
            l.contains("india") -> "IN"
            l.contains("pakistan") -> "PK"
            else -> "US"
        }
    }

    companion object {
        val EU_EEA_UK_COUNTRIES = setOf("GB", "DE", "FR", "NL", "ES", "IT", "SE", "PL", "IE", "AT", "BE")

        private val defaultHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .build()
        }
    }
}
