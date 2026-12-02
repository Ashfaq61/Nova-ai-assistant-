package com.example.domain

import android.content.Context
import com.example.data.local.AppPreferencesStore
import com.example.data.local.ResearchCredentialsStore
import com.example.data.local.SecretRedactor
import com.example.data.local.db.GlobalMarketplaceEntity
import com.example.data.local.db.NovaDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class MarketplaceCategory(val code: String, val label: String) {
    DIGITAL_PRODUCTS("DIGITAL_PRODUCTS", "Digital Products"),
    SAAS_SOFTWARE("SAAS_SOFTWARE", "SaaS & Software"),
    FREELANCING("FREELANCING", "Freelancing"),
    E_COMMERCE("E_COMMERCE", "E-Commerce & POD"),
    CONTENT_EDUCATION("CONTENT_EDUCATION", "Content & Education"),
}

data class MarketplaceBlueprint(
    val id: String,
    val name: String,
    val category: MarketplaceCategory,
    val officialApiAvailable: Boolean,
    val apiEndpoint: String,
    val apiAuthType: String,
    val supportedPaymentMethods: String,
    val commissionSummary: String,
    val commissionRatePercent: Double,
    val productRestrictions: String,
    val verificationRequirements: String,
    val taxAndPayoutNotes: String,
    val manualOwnerSteps: String,
    val eligibleIndividualsInCountries: Set<String> = emptySet(),
    val blockedCountries: Set<String> = GlobalMarketplaceCatalogEngine.SANCTIONED_COUNTRIES,
    val requiresForeignEntityForPk: Boolean = false,
)

class GlobalMarketplaceCatalogEngine(
    context: Context,
    private val database: NovaDatabase = NovaDatabase.getInstance(context),
    private val credentialsStore: ResearchCredentialsStore = ResearchCredentialsStore(context),
    private val preferencesStore: AppPreferencesStore = AppPreferencesStore(context),
    private val httpClient: OkHttpClient = defaultHttpClient,
    private val gumroadBaseUrl: String = "https://api.gumroad.com",
    private val lemonSqueezyBaseUrl: String = "https://api.lemonsqueezy.com",
    private val gitHubBaseUrl: String = "https://api.github.com",
    private val itchIoBaseUrl: String = "https://itch.io",
) {
    private val dao = database.globalV4Dao()

    suspend fun syncCatalogForOwnerProfile(): List<GlobalMarketplaceEntity> = withContext(Dispatchers.IO) {
        val prefs = preferencesStore.getPreferences()
        val cfg = credentialsStore.getConfig()
        val existing = dao.getGlobalMarketplacesOnce().associateBy { it.marketplaceId }
        val now = System.currentTimeMillis()
        val ownerCountry = prefs.ownerCountryCode.uppercase(Locale.US)
        val hasForeignEntity = prefs.businessEntityType in setOf("US_LLC", "UK_LTD", "AE_FREEZONE")

        val entities = ALL_34_PLATFORMS.map { bp ->
            val old = existing[bp.id]
            val (eligible, reason) = evaluateEligibility(bp, ownerCountry, hasForeignEntity)
            val configuredStatus = computeBaselineStatus(bp, cfg, old)
            GlobalMarketplaceEntity(
                marketplaceId = bp.id,
                name = bp.name,
                category = bp.category.code,
                officialApiAvailable = bp.officialApiAvailable,
                apiEndpoint = bp.apiEndpoint,
                apiAuthType = bp.apiAuthType,
                connectionStatus = configuredStatus.first,
                connectionDetails = configuredStatus.second,
                supportedPaymentMethodsCsv = bp.supportedPaymentMethods,
                commissionSummary = bp.commissionSummary,
                commissionRatePercent = bp.commissionRatePercent,
                productRestrictions = bp.productRestrictions,
                verificationRequirements = bp.verificationRequirements,
                taxAndPayoutNotes = bp.taxAndPayoutNotes,
                ownerCountryEligible = eligible,
                eligibilityReason = reason,
                manualOwnerSteps = bp.manualOwnerSteps,
                lastCheckedMs = old?.lastCheckedMs ?: now,
            )
        }
        dao.upsertGlobalMarketplaces(entities)
        entities
    }

    suspend fun verifyPlatformConnection(marketplaceId: String): Result<GlobalMarketplaceEntity> =
        withContext(Dispatchers.IO) {
            syncCatalogForOwnerProfile()
            val current = dao.findGlobalMarketplace(marketplaceId)
                ?: return@withContext Result.failure(IllegalArgumentException("Unknown marketplace: $marketplaceId"))

            val now = System.currentTimeMillis()
            val outcome: Result<Pair<String, String>> = when (marketplaceId) {
                "gumroad" -> verifyGumroad()
                "lemon_squeezy" -> verifyLemonSqueezy()
                "shopify", "shopify_app_store" -> verifyShopify()
                "woocommerce" -> verifyWooCommerce()
                "github_marketplace" -> verifyGitHub()
                "itch_io" -> verifyItchIo()
                "payhip" -> verifyBearerCheck(
                    key = credentialsStore.getPayhipKey(),
                    platformName = "Payhip",
                    url = "https://payhip.com/api/v1/product",
                    missingMsg = "Payhip API Key not configured. Payhip supports seller checkout & webhooks once key is entered or manual dashboard listing is used.",
                )
                "kofi" -> {
                    val tok = credentialsStore.getKofiToken()
                    if (tok.isNullOrBlank()) {
                        Result.failure(MissingCredentialsException("Ko-fi webhook verification token not set. Ko-fi supports webhook validation only (no public product creation REST API)."))
                    } else {
                        Result.success("MANUAL_VERIFICATION_REQUIRED" to "Ko-fi webhook token encrypted locally; product setup runs via Ko-fi Shop dashboard.")
                    }
                }
                "etsy" -> {
                    val key = credentialsStore.getEtsyKey()
                    if (key.isNullOrBlank()) {
                        Result.failure(MissingCredentialsException("Etsy Open API v3 OAuth key missing. Verify Etsy seller country eligibility & create an Etsy Developer App first."))
                    } else {
                        Result.success("MANUAL_VERIFICATION_REQUIRED" to "Etsy API key saved; OAuth2 PKCE user consent required to activate shop endpoints.")
                    }
                }
                else -> {
                    val msg = if (!current.officialApiAvailable) {
                        "${current.name} has no public automated listing API (${current.verificationRequirements}). Use manual owner onboarding steps."
                    } else {
                        "${current.name} requires OAuth/Partner approval & owner KYC verification before API activation."
                    }
                    Result.success("MANUAL_VERIFICATION_REQUIRED" to msg)
                }
            }

            val updated = outcome.fold(
                onSuccess = { (status, details) ->
                    current.copy(connectionStatus = status, connectionDetails = details, lastCheckedMs = now)
                },
                onFailure = { err ->
                    val status = if (err is MissingCredentialsException) "NOT_CONFIGURED" else "FAILED"
                    val cleanMsg = SecretRedactor.redact(err.message ?: "Verification failed", collectAllSecrets())
                    val failedEntity = current.copy(connectionStatus = status, connectionDetails = cleanMsg, lastCheckedMs = now)
                    dao.upsertGlobalMarketplace(failedEntity)
                    return@withContext Result.failure(err)
                },
            )
            dao.upsertGlobalMarketplace(updated)
            Result.success(updated)
        }

    fun evaluateEligibility(
        bp: MarketplaceBlueprint,
        ownerCountryCode: String,
        hasForeignEntity: Boolean,
    ): Pair<Boolean, String> {
        val cc = ownerCountryCode.uppercase(Locale.US)
        if (cc in bp.blockedCountries) {
            return false to "Blocked by international sanctions/platform compliance policy for $cc."
        }
        if (bp.requiresForeignEntityForPk && cc == "PK" && !hasForeignEntity) {
            return false to "${bp.name} requires a supported country entity (e.g. US LLC / UK Ltd / UAE Freezone) or Payoneer/Merchant-of-Record setup if operating from $cc."
        }
        if (bp.eligibleIndividualsInCountries.isNotEmpty() && cc !in bp.eligibleIndividualsInCountries && !hasForeignEntity) {
            return false to "${bp.name} limits native payouts to ${bp.eligibleIndividualsInCountries.joinToString(", ")} unless paired with an eligible business entity."
        }
        val entityNote = if (hasForeignEntity) "Supported via registered foreign business entity." else "Eligible for $cc seller onboarding."
        return true to "$entityNote Payouts: ${bp.taxAndPayoutNotes}"
    }

    private fun computeBaselineStatus(
        bp: MarketplaceBlueprint,
        cfg: com.example.data.local.ResearchCredentialsConfig,
        old: GlobalMarketplaceEntity?,
    ): Pair<String, String> {
        if (old != null && old.connectionStatus == "CONNECTED_VERIFIED") {
            return old.connectionStatus to old.connectionDetails
        }
        val hasCreds = when (bp.id) {
            "gumroad" -> cfg.hasGumroadToken
            "lemon_squeezy" -> cfg.hasLemonSqueezyKey
            "shopify", "shopify_app_store" -> cfg.hasShopifyToken
            "woocommerce" -> cfg.hasWooCredentials
            "itch_io" -> cfg.hasItchIoKey
            "payhip" -> cfg.hasPayhipKey
            "kofi" -> cfg.hasKofiToken
            "etsy" -> cfg.hasEtsyKey
            else -> false
        }
        return when {
            hasCreds -> "MANUAL_VERIFICATION_REQUIRED" to "Credentials stored; tap Verify API to test live HTTP connection."
            !bp.officialApiAvailable -> "MANUAL_VERIFICATION_REQUIRED" to "Dashboard / OAuth submission only — follow Manual Owner Steps."
            else -> "NOT_CONFIGURED" to "No API credentials configured yet (Zero fake connections)."
        }
    }

    private suspend fun verifyGumroad(): Result<Pair<String, String>> = runCatching {
        val tok = credentialsStore.getGumroadToken()
            ?: throw MissingCredentialsException("Gumroad Access Token not configured.")
        val req = Request.Builder()
            .url("${gumroadBaseUrl.trimEnd('/')}/v2/user")
            .header("Authorization", "Bearer $tok")
            .get().build()
        httpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("Gumroad HTTP ${resp.code}: ${raw.take(120)}")
            val name = JSONObject(raw).optJSONObject("user")?.optString("name").orEmpty().ifBlank { "Gumroad Seller" }
            "CONNECTED_VERIFIED" to "Live Gumroad API verified for account '$name'."
        }
    }

    private suspend fun verifyLemonSqueezy(): Result<Pair<String, String>> = runCatching {
        val key = credentialsStore.getLemonSqueezyKey()
            ?: throw MissingCredentialsException("Lemon Squeezy API Key not configured.")
        val storeId = credentialsStore.getConfig().lemonSqueezyStoreId
        val path = if (storeId.isNotBlank()) "/v1/stores/$storeId" else "/v1/stores"
        val req = Request.Builder()
            .url("${lemonSqueezyBaseUrl.trimEnd('/')}$path")
            .header("Authorization", "Bearer $key")
            .header("Accept", "application/vnd.api+json")
            .get().build()
        httpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("Lemon Squeezy HTTP ${resp.code}: ${raw.take(120)}")
            "CONNECTED_VERIFIED" to "Live Lemon Squeezy MoR API verified (HTTP 200)."
        }
    }

    private suspend fun verifyShopify(): Result<Pair<String, String>> = runCatching {
        val (domain, token) = credentialsStore.getShopifyCredentials()
            ?: throw MissingCredentialsException("Shopify Store Domain & Admin Access Token not configured.")
        val cleanDomain = domain.removePrefix("https://").removePrefix("http://").trimEnd('/')
        val base = if (cleanDomain.startsWith("127.0.0.1") || cleanDomain.startsWith("localhost")) {
            "http://$cleanDomain"
        } else {
            "https://$cleanDomain"
        }
        val req = Request.Builder()
            .url("$base/admin/api/2024-10/shop.json")
            .header("X-Shopify-Access-Token", token)
            .get().build()
        httpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("Shopify Admin HTTP ${resp.code}: ${raw.take(120)}")
            val shopName = JSONObject(raw).optJSONObject("shop")?.optString("name").orEmpty().ifBlank { cleanDomain }
            "CONNECTED_VERIFIED" to "Live Shopify Admin API verified for store '$shopName'."
        }
    }

    private suspend fun verifyWooCommerce(): Result<Pair<String, String>> = runCatching {
        val (storeUrl, key, secret) = credentialsStore.getWooCredentials()
            ?: throw MissingCredentialsException("WooCommerce Store URL, Consumer Key & Consumer Secret not configured.")
        val base = storeUrl.trimEnd('/')
        val req = Request.Builder()
            .url("$base/wp-json/wc/v3/system_status")
            .header("Authorization", Credentials.basic(key, secret))
            .get().build()
        httpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("WooCommerce REST HTTP ${resp.code}: ${raw.take(120)}")
            "CONNECTED_VERIFIED" to "Live WooCommerce REST API verified at $base."
        }
    }

    private fun verifyGitHub(): Result<Pair<String, String>> = runCatching {
        val req = Request.Builder()
            .url("${gitHubBaseUrl.trimEnd('/')}/rate_limit")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "NOVA-EARNING-V4")
            .get().build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("GitHub HTTP ${resp.code}")
            "MANUAL_VERIFICATION_REQUIRED" to "GitHub REST API reachable (HTTP 200). Marketplace App submission requires GitHub OAuth App review & Stripe Connect."
        }
    }

    private suspend fun verifyItchIo(): Result<Pair<String, String>> = runCatching {
        val key = credentialsStore.getItchIoKey()
            ?: throw MissingCredentialsException("Itch.io API key not configured.")
        val req = Request.Builder()
            .url("${itchIoBaseUrl.trimEnd('/')}/api/1/$key/me")
            .get().build()
        httpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("Itch.io HTTP ${resp.code}: ${raw.take(120)}")
            val user = JSONObject(raw).optJSONObject("user")?.optString("username").orEmpty().ifBlank { "Verified Creator" }
            "CONNECTED_VERIFIED" to "Live Itch.io API verified for '$user'."
        }
    }

    private fun verifyBearerCheck(
        key: String?,
        platformName: String,
        url: String,
        missingMsg: String,
    ): Result<Pair<String, String>> = runCatching {
        if (key.isNullOrBlank()) throw MissingCredentialsException(missingMsg)
        val req = Request.Builder().url(url).header("Authorization", "Bearer $key").get().build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("$platformName HTTP ${resp.code}")
            "CONNECTED_VERIFIED" to "$platformName API key verified (HTTP ${resp.code})."
        }
    }

    private suspend fun collectAllSecrets(): List<String> = listOfNotNull(
        credentialsStore.getGumroadToken(),
        credentialsStore.getLemonSqueezyKey(),
        credentialsStore.getPayhipKey(),
        credentialsStore.getKofiToken(),
        credentialsStore.getItchIoKey(),
        credentialsStore.getShopifyCredentials()?.second,
        credentialsStore.getWooCredentials()?.second,
        credentialsStore.getWooCredentials()?.third,
    )

    companion object {
        val SANCTIONED_COUNTRIES = setOf("KP", "IR", "SY", "CU")

        val ALL_34_PLATFORMS: List<MarketplaceBlueprint> = listOf(
            // 1. DIGITAL PRODUCTS (7)
            MarketplaceBlueprint(
                id = "gumroad",
                name = "Gumroad",
                category = MarketplaceCategory.DIGITAL_PRODUCTS,
                officialApiAvailable = true,
                apiEndpoint = "https://api.gumroad.com/v2/",
                apiAuthType = "OAuth2 / Bearer Token",
                supportedPaymentMethods = "Visa, Mastercard, Apple Pay, PayPal (Buyer)",
                commissionSummary = "10% flat platform fee + processing; Gumroad Discover 30%",
                commissionRatePercent = 10.0,
                productRestrictions = "No illegal content, malware, financial scams, or unlicensed IP",
                verificationRequirements = "Email + payout ID/bank verification; Payoneer supported for global creators",
                taxAndPayoutNotes = "Acts as Merchant of Record for global VAT/Sales tax; weekly Payoneer/bank payout",
                manualOwnerSteps = "Create Gumroad account -> Settings -> Advanced -> Generate Access Token -> Upload ZIP assets if token restricts POST /products.",
            ),
            MarketplaceBlueprint(
                id = "lemon_squeezy",
                name = "Lemon Squeezy",
                category = MarketplaceCategory.DIGITAL_PRODUCTS,
                officialApiAvailable = true,
                apiEndpoint = "https://api.lemonsqueezy.com/v1/",
                apiAuthType = "Bearer API Key + Webhooks",
                supportedPaymentMethods = "Cards, Apple Pay, Google Pay, PayPal, SEPA, Alipay",
                commissionSummary = "5% + $0.50 base (+1.5% international/PayPal, +0.5% subscription)",
                commissionRatePercent = 6.5,
                productRestrictions = "No SaaS crypto/adult/unverified scraping tools",
                verificationRequirements = "Store review + KYC ID + Wise/Payoneer/Bank payout verification",
                taxAndPayoutNotes = "Full global Merchant of Record handling EU/UK/US/AU VAT & GST; pays Pakistan via Payoneer/Wise",
                manualOwnerSteps = "Register Lemon Squeezy Store -> Pass store compliance review -> Paste Store ID & API Key in NOVA Store Settings.",
            ),
            MarketplaceBlueprint(
                id = "payhip",
                name = "Payhip",
                category = MarketplaceCategory.DIGITAL_PRODUCTS,
                officialApiAvailable = true,
                apiEndpoint = "https://payhip.com/api/v1/",
                apiAuthType = "API Key + Webhooks",
                supportedPaymentMethods = "Stripe, PayPal",
                commissionSummary = "5% on Free plan; 2% on Plus ($29/mo); 0% on Pro ($99/mo)",
                commissionRatePercent = 5.0,
                productRestrictions = "Digital downloads, memberships, coaching; no pirated software",
                verificationRequirements = "Requires connected Stripe or PayPal Business account",
                taxAndPayoutNotes = "Handles EU/UK VAT on digital goods; requires Stripe/PayPal supported country or foreign LLC",
                manualOwnerSteps = "Connect an eligible Stripe/PayPal account in Payhip Settings -> Configure product ZIP via dashboard.",
                requiresForeignEntityForPk = true,
            ),
            MarketplaceBlueprint(
                id = "kofi",
                name = "Ko-fi",
                category = MarketplaceCategory.DIGITAL_PRODUCTS,
                officialApiAvailable = false,
                apiEndpoint = "Webhooks only (https://ko-fi.com/manage/webhooks)",
                apiAuthType = "Verification Token (Webhooks)",
                supportedPaymentMethods = "PayPal, Stripe Cards",
                commissionSummary = "0% on donations (5% shop/commissions on free tier)",
                commissionRatePercent = 5.0,
                productRestrictions = "Creative digital goods, templates, supporter memberships",
                verificationRequirements = "Requires linked Stripe or PayPal receiving account",
                taxAndPayoutNotes = "Direct payout to connected Stripe/PayPal; creator handles local income reporting",
                manualOwnerSteps = "Link supported PayPal/Stripe in Ko-fi -> Publish Shop items in Ko-fi Dashboard -> Add webhook token to NOVA.",
                requiresForeignEntityForPk = true,
            ),
            MarketplaceBlueprint(
                id = "creative_market",
                name = "Creative Market",
                category = MarketplaceCategory.DIGITAL_PRODUCTS,
                officialApiAvailable = false,
                apiEndpoint = "Partner Dashboard Only",
                apiAuthType = "None (Manual Seller Portal)",
                supportedPaymentMethods = "Cards, PayPal",
                commissionSummary = "50% revenue share to shop owner (varies by category/tier)",
                commissionRatePercent = 50.0,
                productRestrictions = "Design templates, UI kits, fonts, graphics, Notion/Figma assets; portfolio curation required",
                verificationRequirements = "Shop application with portfolio links + ID/W-8BEN tax form",
                taxAndPayoutNotes = "Pays monthly via Payoneer, Tipalti, or bank wire worldwide",
                manualOwnerSteps = "Apply via Creative Market Open a Shop -> Submit design portfolio -> Upload curated asset bundles manually.",
            ),
            MarketplaceBlueprint(
                id = "envato_market",
                name = "Envato Market",
                category = MarketplaceCategory.DIGITAL_PRODUCTS,
                officialApiAvailable = true,
                apiEndpoint = "https://api.envato.com/v3/market/",
                apiAuthType = "OAuth2 / Personal Token (Sales & License Verification)",
                supportedPaymentMethods = "Visa, Mastercard, PayPal, Skrill",
                commissionSummary = "12.5% to 37.5% author fee + fixed buyer fee (Exclusivity dependent)",
                commissionRatePercent = 25.0,
                productRestrictions = "CodeCanyon/ThemeForest enforce strict code review & GPL/MIT compatibility",
                verificationRequirements = "Mandatory Envato Author ID check + W-8BEN tax form + Item Review queue",
                taxAndPayoutNotes = "Monthly payouts via Payoneer, Wise, or SWIFT bank transfer; available globally",
                manualOwnerSteps = "Create Author account -> Complete W-8BEN -> Submit code package with documentation to Envato reviewer queue.",
            ),
            MarketplaceBlueprint(
                id = "itch_io",
                name = "Itch.io",
                category = MarketplaceCategory.DIGITAL_PRODUCTS,
                officialApiAvailable = true,
                apiEndpoint = "https://itch.io/api/1/",
                apiAuthType = "API Key + butler CLI",
                supportedPaymentMethods = "Cards via Stripe, PayPal, itch.io Payouts",
                commissionSummary = "Open revenue share (default 10%, adjustable 0%–30% by creator)",
                commissionRatePercent = 10.0,
                productRestrictions = "Indie games, developer tools, creative assets, Godot/Python utilities",
                verificationRequirements = "Two-factor auth + payout tax interview (W-8BEN supported)",
                taxAndPayoutNotes = "Itch.io collects payments and releases payouts after hold window to bank/Payoneer/PayPal",
                manualOwnerSteps = "Enable creator payouts on Itch.io -> Generate API Key in User Settings -> Upload builds with butler or ZIP.",
            ),

            // 2. SAAS AND SOFTWARE (7)
            MarketplaceBlueprint(
                id = "appsumo",
                name = "AppSumo",
                category = MarketplaceCategory.SAAS_SOFTWARE,
                officialApiAvailable = false,
                apiEndpoint = "Partner Portal (Self-Listed & Select)",
                apiAuthType = "Partner Webhook / License Code Redemption",
                supportedPaymentMethods = "Cards, PayPal (Handled by AppSumo)",
                commissionSummary = "5% transaction fee on Marketplace Self-List (~95% keep); Select negotiated",
                commissionRatePercent = 5.0,
                productRestrictions = "Working SaaS web app, Chrome extension, WordPress plugin, or AI tool",
                verificationRequirements = "Product QA review + company/seller identity + W-8BEN-E/W-8BEN",
                taxAndPayoutNotes = "60-day refund reserve; payouts via Stripe/PayPal/Wise/Payoneer bank transfer",
                manualOwnerSteps = "Apply at sell.appsumo.com -> Configure license key webhook -> Pass AppSumo QA onboarding.",
            ),
            MarketplaceBlueprint(
                id = "product_hunt",
                name = "Product Hunt",
                category = MarketplaceCategory.SAAS_SOFTWARE,
                officialApiAvailable = true,
                apiEndpoint = "https://api.producthunt.com/v2/api/graphql",
                apiAuthType = "OAuth2 GraphQL Token (Discovery & Analytics)",
                supportedPaymentMethods = "External Checkout Link (Traffic/Launch Channel)",
                commissionSummary = "0% (Free launch platform driving global SaaS buyers to your checkout)",
                commissionRatePercent = 0.0,
                productRestrictions = "No fake upvote rings or spam launches; authentic product maker account required",
                verificationRequirements = "Verified Maker profile via X/LinkedIn/GitHub",
                taxAndPayoutNotes = "Send buyers to Lemon Squeezy / Gumroad / Stripe landing page with clear pricing",
                manualOwnerSteps = "Prepare launch media, maker comment & Lemon Squeezy checkout URL -> Schedule launch day manually.",
            ),
            MarketplaceBlueprint(
                id = "github_marketplace",
                name = "GitHub Marketplace",
                category = MarketplaceCategory.SAAS_SOFTWARE,
                officialApiAvailable = true,
                apiEndpoint = "https://api.github.com",
                apiAuthType = "GitHub App Webhook + OAuth2",
                supportedPaymentMethods = "GitHub Billing (Stripe Connect Countries / Verified Publisher)",
                commissionSummary = "5% fee on paid GitHub Marketplace plans (0% for free listings)",
                commissionRatePercent = 5.0,
                productRestrictions = "GitHub Actions or GitHub Apps passing security & 2FA publisher rules",
                verificationRequirements = "GitHub Verified Publisher organization + Stripe Connect supported entity",
                taxAndPayoutNotes = "Requires verified business entity in Stripe-supported jurisdiction for paid plans",
                manualOwnerSteps = "Apply for GitHub Verified Organization -> Submit GitHub App -> Configure billing webhook.",
                requiresForeignEntityForPk = true,
            ),
            MarketplaceBlueprint(
                id = "rapidapi",
                name = "RapidAPI",
                category = MarketplaceCategory.SAAS_SOFTWARE,
                officialApiAvailable = false,
                apiEndpoint = "Provider Hub + Proxy Secret Header",
                apiAuthType = "RapidAPI Hub Studio + X-RapidAPI-Proxy-Secret",
                supportedPaymentMethods = "Cards, PayPal (Processed by RapidAPI)",
                commissionSummary = "20% marketplace transaction fee on API subscriptions",
                commissionRatePercent = 20.0,
                productRestrictions = "Hosted REST/GraphQL API endpoints with SLA uptime & privacy compliance",
                verificationRequirements = "Email + payout tax verification (PayPal / Wise / Wire depending on tier)",
                taxAndPayoutNotes = "Payouts released monthly once minimum threshold is met",
                manualOwnerSteps = "Deploy API backend (Cloudflare Workers / Cloud Run) -> Publish OpenAPI spec on RapidAPI Studio.",
            ),
            MarketplaceBlueprint(
                id = "shopify_app_store",
                name = "Shopify App Store",
                category = MarketplaceCategory.SAAS_SOFTWARE,
                officialApiAvailable = true,
                apiEndpoint = "https://shopify.dev/docs/api/partner",
                apiAuthType = "Shopify Partners + GraphQL Billing API",
                supportedPaymentMethods = "Shopify Merchant Billing",
                commissionSummary = "0% on first $1M USD/year (Shopify App Store Small Dev Plan), then 15%",
                commissionRatePercent = 0.0,
                productRestrictions = "Strict Shopify App Review + GDPR webhooks + Embedded App Bridge compliance",
                verificationRequirements = "Shopify Partner registration + Business Identity + Hyperwallet/PayPal/Bank payout",
                taxAndPayoutNotes = "Pays partners via Hyperwallet/Bank wire; handles Shopify Billing API invoicing",
                manualOwnerSteps = "Register Shopify Partner account -> Pass automated & manual App Review -> Submit billing plan.",
            ),
            MarketplaceBlueprint(
                id = "wordpress_plugin_dir",
                name = "WordPress Plugin Directory",
                category = MarketplaceCategory.SAAS_SOFTWARE,
                officialApiAvailable = false,
                apiEndpoint = "SVN Repository + Freemius/WooCommerce Licensing",
                apiAuthType = "WordPress.org Review Team + SVN",
                supportedPaymentMethods = "Freemius / Lemon Squeezy Pro Upgrade License",
                commissionSummary = "0% on WordPress.org free directory; Pro license paid via MoR (e.g. 5–7%)",
                commissionRatePercent = 5.0,
                productRestrictions = "GPLv2+ license required; zero obfuscated code or tracking without opt-in",
                verificationRequirements = "Code review by WordPress Plugin Review Team",
                taxAndPayoutNotes = "Monetize Pro tiers using Lemon Squeezy or Freemius license keys",
                manualOwnerSteps = "Verify GPLv2+ headers & sanitization -> Submit ZIP to wordpress.org/plugins/developers/add/.",
            ),
            MarketplaceBlueprint(
                id = "chrome_web_store",
                name = "Chrome Web Store",
                category = MarketplaceCategory.SAAS_SOFTWARE,
                officialApiAvailable = true,
                apiEndpoint = "https://www.googleapis.com/chromewebstore/v1.1/",
                apiAuthType = "Google OAuth2 Publish API",
                supportedPaymentMethods = "External Billing (Lemon Squeezy / ExtensionPay / Stripe License Key)",
                commissionSummary = "$5 one-time developer fee; external checkout via Lemon Squeezy (~5%)",
                commissionRatePercent = 5.0,
                productRestrictions = "Manifest V3 strictly enforced; single-purpose & minimal host permissions required",
                verificationRequirements = "Google Chrome Developer verification + Privacy Policy URL + Store review",
                taxAndPayoutNotes = "Chrome Web Store removed built-in payments; pair with Lemon Squeezy license activation",
                manualOwnerSteps = "Pay $5 Chrome Developer registration -> Package MV3 ZIP -> Submit privacy disclosures in Developer Dashboard.",
            ),

            // 3. FREELANCING (7)
            MarketplaceBlueprint(
                id = "fiverr",
                name = "Fiverr",
                category = MarketplaceCategory.FREELANCING,
                officialApiAvailable = false,
                apiEndpoint = "Manual Seller Dashboard Only (No Public Bid API)",
                apiAuthType = "KYC Seller Verification",
                supportedPaymentMethods = "Cards, PayPal, Apple Pay (Payout: Payoneer, Bank)",
                commissionSummary = "20% seller service fee on all completed gigs & tips",
                commissionRatePercent = 20.0,
                productRestrictions = "Original services only; never share off-platform contact details in inbox",
                verificationRequirements = "Government ID selfie KYC + W-8BEN/tax profile + Payoneer/Bank link",
                taxAndPayoutNotes = "14-day clearing (7 days Top Rated); Payoneer & direct local bank payouts in 190+ countries",
                manualOwnerSteps = "Complete Fiverr KYC & skills profile -> Create AI Automation/Android/SaaS Gig packages manually.",
            ),
            MarketplaceBlueprint(
                id = "upwork",
                name = "Upwork",
                category = MarketplaceCategory.FREELANCING,
                officialApiAvailable = true,
                apiEndpoint = "https://www.upwork.com/api/graphql",
                apiAuthType = "OAuth2 (Strictly Authorized Partner Apps; No Auto-Bidding Bots)",
                supportedPaymentMethods = "Direct Local Bank, Payoneer, Wise, Wire",
                commissionSummary = "10% flat freelancer service fee (plus Connects cost to bid)",
                commissionRatePercent = 10.0,
                productRestrictions = "Human-authored proposals; automated scraping or mass spam bidding banned",
                verificationRequirements = "Government ID & video verification + W-8BEN/local tax ID",
                taxAndPayoutNotes = "Direct USD/PKR bank withdrawal, Payoneer & Wise; Upwork issues payment protection",
                manualOwnerSteps = "Verify Upwork ID -> Paste NOVA-drafted proposal into job manually after checking Connects & client payment verified status.",
            ),
            MarketplaceBlueprint(
                id = "freelancer",
                name = "Freelancer",
                category = MarketplaceCategory.FREELANCING,
                officialApiAvailable = true,
                apiEndpoint = "https://www.freelancer.com/api/projects/0.1/",
                apiAuthType = "OAuth2 (Read Projects; Owner Approves Bids)",
                supportedPaymentMethods = "Express Withdrawal, Payoneer, Skrill, Wire",
                commissionSummary = "10% or $5 minimum project fee (hourly 10%)",
                commissionRatePercent = 10.0,
                productRestrictions = "Milestone payments must stay inside Freelancer Escrow",
                verificationRequirements = "KYC ID & phone/payment verification required prior to withdrawal",
                taxAndPayoutNotes = "15-day first-withdrawal hold; direct bank & Payoneer supported worldwide",
                manualOwnerSteps = "Complete KYC on Freelancer.com -> Review milestone escrow before starting client code.",
            ),
            MarketplaceBlueprint(
                id = "peopleperhour",
                name = "PeoplePerHour",
                category = MarketplaceCategory.FREELANCING,
                officialApiAvailable = false,
                apiEndpoint = "Manual Freelancer Dashboard Only",
                apiAuthType = "ID Verification",
                supportedPaymentMethods = "Payoneer, Bank Transfer, PayPal (where eligible)",
                commissionSummary = "Tiered 20% under £250, 7.5% £250–£5,000, 3.5% above £5,000",
                commissionRatePercent = 15.0,
                productRestrictions = "Offers/Hourlies & curated proposals reviewed on UK/EU/Global marketplace",
                verificationRequirements = "Seller application approval + KYC photo ID + billing setup",
                taxAndPayoutNotes = "Strong GBP/EUR buyer demand; payouts via Payoneer & local bank wire",
                manualOwnerSteps = "Submit PeoplePerHour freelancer application -> Publish clear GBP/USD/EUR fixed-price Hourlies.",
            ),
            MarketplaceBlueprint(
                id = "contra",
                name = "Contra",
                category = MarketplaceCategory.FREELANCING,
                officialApiAvailable = false,
                apiEndpoint = "Manual Independent Network",
                apiAuthType = "Stripe/KYC Payout Verification",
                supportedPaymentMethods = "Stripe Payouts / Direct Bank / USDC (Commission-free)",
                commissionSummary = "0% commission on freelance services (optional Pro subscription)",
                commissionRatePercent = 0.0,
                productRestrictions = "Portfolio-backed digital, AI, design & software engineering contracts",
                verificationRequirements = "Bank/Stripe Express payout eligibility checks by country",
                taxAndPayoutNotes = "0% freelancer cut makes margins high; verify country payout availability in Contra Settings",
                manualOwnerSteps = "Publish portfolio projects on Contra -> Verify supported bank payout method for your country.",
                requiresForeignEntityForPk = true,
            ),
            MarketplaceBlueprint(
                id = "guru",
                name = "Guru",
                category = MarketplaceCategory.FREELANCING,
                officialApiAvailable = false,
                apiEndpoint = "Manual WorkRoom Dashboard",
                apiAuthType = "SafePay & KYC",
                supportedPaymentMethods = "Payoneer, Direct Deposit, Wire, PayPal",
                commissionSummary = "5% to 9% job fee (depending on free vs paid membership)",
                commissionRatePercent = 9.0,
                productRestrictions = "Use SafePay milestones; off-site prepayments disallowed",
                verificationRequirements = "Government ID & Payoneer/Bank account verification",
                taxAndPayoutNotes = "Lower fee than Fiverr; Payoneer & Wire supported in Pakistan, India, US, EU",
                manualOwnerSteps = "Complete Guru ID verification -> List AI Engineering & Automation service packages.",
            ),
            MarketplaceBlueprint(
                id = "toptal",
                name = "Toptal",
                category = MarketplaceCategory.FREELANCING,
                officialApiAvailable = false,
                apiEndpoint = "Talent Screening Portal",
                apiAuthType = "Technical Vetting + Identity",
                supportedPaymentMethods = "Payoneer, Toptal Payments (Hyperwallet), Direct Bank Wire",
                commissionSummary = "0% cut deducted from agreed freelancer rate (Toptal bills client margin separately)",
                commissionRatePercent = 0.0,
                productRestrictions = "Strict 5-stage human technical & English communication screening",
                verificationRequirements = "Live algorithmic coding, system design interview, test project, KYC",
                taxAndPayoutNotes = "Available globally across US, EU, PK, IN, APAC; bi-weekly automated payouts",
                manualOwnerSteps = "Human applicant only — prepare portfolio & algorithmic readiness before applying at toptal.com.",
            ),

            // 4. E-COMMERCE (7)
            MarketplaceBlueprint(
                id = "shopify",
                name = "Shopify",
                category = MarketplaceCategory.E_COMMERCE,
                officialApiAvailable = true,
                apiEndpoint = "https://{shop}.myshopify.com/admin/api/2024-10/",
                apiAuthType = "Admin API Access Token",
                supportedPaymentMethods = "2Checkout/Verifone, Payoneer Checkout, Stripe (US/UK/EU/AE), PayPal",
                commissionSummary = "$29–$39/mo store plan + 0.6%–2% 3rd-party gateway fee (+gateway MDR)",
                commissionRatePercent = 4.5,
                productRestrictions = "Physical, digital downloads, or POD; valid privacy/refund/TOS pages mandatory",
                verificationRequirements = "Domain + verified third-party gateway or Shopify Payments in supported regions",
                taxAndPayoutNotes = "Global storefront available worldwide; connect Payoneer/Lemon Squeezy/2Checkout if Shopify Payments unavailable",
                manualOwnerSteps = "Create Shopify store -> Generate Custom App Admin API token -> Enter shop domain + token in NOVA.",
            ),
            MarketplaceBlueprint(
                id = "woocommerce",
                name = "WooCommerce",
                category = MarketplaceCategory.E_COMMERCE,
                officialApiAvailable = true,
                apiEndpoint = "{storeUrl}/wp-json/wc/v3/",
                apiAuthType = "Consumer Key & Secret (Basic / OAuth1)",
                supportedPaymentMethods = "Stripe, PayPal, Payoneer, Lemon Squeezy Checkout, JazzCash/PayFast",
                commissionSummary = "0% platform commission (only hosting + payment gateway ~2.9%–3.9%)",
                commissionRatePercent = 3.5,
                productRestrictions = "Self-hosted WordPress SSL required; PCI compliance via hosted gateway SDKs",
                verificationRequirements = "WordPress HTTPS domain + REST API keys (Read/Write)",
                taxAndPayoutNotes = "100% owner-controlled global store with multi-currency plugins & local/global gateways",
                manualOwnerSteps = "WooCommerce -> Settings -> Advanced -> REST API -> Generate Keys -> Add store URL & keys to NOVA.",
            ),
            MarketplaceBlueprint(
                id = "etsy",
                name = "Etsy",
                category = MarketplaceCategory.E_COMMERCE,
                officialApiAvailable = true,
                apiEndpoint = "https://openapi.etsy.com/v3/application/",
                apiAuthType = "OAuth2 PKCE + x-api-key",
                supportedPaymentMethods = "Etsy Payments",
                commissionSummary = "$0.20 listing + 6.5% transaction + ~3–4.5% payment processing + optional Offsite Ads",
                commissionRatePercent = 10.5,
                productRestrictions = "Digital downloads/templates, handmade or POD designs made by you (no mass reselling)",
                verificationRequirements = "Etsy Payments country eligibility + Government ID + Tax ID",
                taxAndPayoutNotes = "Etsy Payments currently excludes certain countries (incl. PK individuals without foreign entity).",
                manualOwnerSteps = "Verify Etsy Payments eligibility for your entity country before opening shop & requesting Etsy API key.",
                eligibleIndividualsInCountries = setOf("US", "GB", "CA", "AU", "DE", "FR", "NL", "AE", "IN", "JP", "SG", "MY"),
                requiresForeignEntityForPk = true,
            ),
            MarketplaceBlueprint(
                id = "ebay",
                name = "eBay",
                category = MarketplaceCategory.E_COMMERCE,
                officialApiAvailable = true,
                apiEndpoint = "https://api.ebay.com/sell/inventory/v1/",
                apiAuthType = "OAuth2 Developer App",
                supportedPaymentMethods = "eBay Managed Payments (Cards, Apple Pay, PayPal)",
                commissionSummary = "~13.25% final value fee + $0.30–$0.40 per order",
                commissionRatePercent = 13.6,
                productRestrictions = "Strict physical/licensed software authenticity; digital delivery prohibited on standard listings",
                verificationRequirements = "eBay Managed Payments KYC + Payoneer link in eligible cross-border regions",
                taxAndPayoutNotes = "Cross-border selling supports Payoneer in supported countries + VAT IOSS for EU",
                manualOwnerSteps = "Verify eBay Managed Payments country onboarding -> Link verified Payoneer / bank account.",
                requiresForeignEntityForPk = true,
            ),
            MarketplaceBlueprint(
                id = "amazon",
                name = "Amazon",
                category = MarketplaceCategory.E_COMMERCE,
                officialApiAvailable = true,
                apiEndpoint = "https://sellingpartnerapi-na.amazon.com/",
                apiAuthType = "SP-API LWA OAuth2",
                supportedPaymentMethods = "Amazon Pay, Cards (Payoneer / Wise / Hyperwallet Disbursement)",
                commissionSummary = "8%–15% referral fee (varies by category) + $39.99/mo Pro Seller (+FBA fees)",
                commissionRatePercent = 15.0,
                productRestrictions = "Gated categories & IP brand registry; Kindle KDP for e-books operates separately",
                verificationRequirements = "Passport/National ID, utility bill, video KYC verification & tax interview",
                taxAndPayoutNotes = "Available to sellers in 180+ countries (incl. Pakistan on Amazon Seller Central & KDP via Payoneer/Wise)",
                manualOwnerSteps = "Complete Amazon Seller Central / KDP video KYC -> Connect USD receiving account via Payoneer/Wise.",
            ),
            MarketplaceBlueprint(
                id = "printful",
                name = "Printful",
                category = MarketplaceCategory.E_COMMERCE,
                officialApiAvailable = true,
                apiEndpoint = "https://api.printful.com/",
                apiAuthType = "OAuth2 Bearer Token",
                supportedPaymentMethods = "Bills seller card/PayPal for fulfillment while connected store collects buyer payment",
                commissionSummary = "Base product manufacturing cost + shipping (0% monthly on Free plan)",
                commissionRatePercent = 0.0,
                productRestrictions = "No trademarked logos or copyrighted artwork",
                verificationRequirements = "Valid international card/billing method + connected Shopify/Woo/Etsy store",
                taxAndPayoutNotes = "Fulfillment centers in US, EU, UK, AU, JP reduce local VAT & shipping customs",
                manualOwnerSteps = "Connect Printful to Shopify/WooCommerce -> Verify billing card for fulfillment orders.",
            ),
            MarketplaceBlueprint(
                id = "printify",
                name = "Printify",
                category = MarketplaceCategory.E_COMMERCE,
                officialApiAvailable = true,
                apiEndpoint = "https://api.printify.com/v1/",
                apiAuthType = "Personal Access Token / OAuth2",
                supportedPaymentMethods = "Seller Card / PayPal Balance for manufacturing",
                commissionSummary = "Production cost per item (Printify Premium optional $29/mo reduces base cost ~20%)",
                commissionRatePercent = 0.0,
                productRestrictions = "Original designs only; brand IP compliance checks active",
                verificationRequirements = "Billing card + connected Shopify/WooCommerce/Etsy storefront",
                taxAndPayoutNotes = "Ships from US, UK, DE, CA, AU print providers worldwide",
                manualOwnerSteps = "Generate Printify API Token -> Link Shopify/WooCommerce store -> Test mockup & shipping zones.",
            ),

            // 5. CONTENT AND EDUCATION (6)
            MarketplaceBlueprint(
                id = "udemy",
                name = "Udemy",
                category = MarketplaceCategory.CONTENT_EDUCATION,
                officialApiAvailable = false,
                apiEndpoint = "Instructor Portal (Public Affiliate/Search API only)",
                apiAuthType = "Instructor KYC & Course Review",
                supportedPaymentMethods = "Payoneer, PayPal, Direct Deposit",
                commissionSummary = "Instructor keeps 97% (instructor coupon) or 37% (organic Udemy marketplace sale)",
                commissionRatePercent = 25.0,
                productRestrictions = "Minimum 30 mins video + 5 lectures + HD audio/video quality review",
                verificationRequirements = "Instructor ID verification + W-8BEN tax form (30% or treaty withholding on US organic sales)",
                taxAndPayoutNotes = "Global payout via Payoneer or PayPal; supports Pakistan, India, US, EU instructors",
                manualOwnerSteps = "Become Udemy Instructor -> Submit W-8BEN -> Upload course lessons & quizzes manually.",
            ),
            MarketplaceBlueprint(
                id = "skillshare",
                name = "Skillshare",
                category = MarketplaceCategory.CONTENT_EDUCATION,
                officialApiAvailable = false,
                apiEndpoint = "Teacher Portal Only",
                apiAuthType = "Teacher Review + Tipalti",
                supportedPaymentMethods = "PayPal, Payoneer / Local Bank via Tipalti",
                commissionSummary = "20% of membership pool allocated by watched minutes + referral bonuses",
                commissionRatePercent = 20.0,
                productRestrictions = "Project-based educational classes only (minimum 10 min video)",
                verificationRequirements = "Strict class curation review + Tipalti KYC & tax form",
                taxAndPayoutNotes = "Monthly payouts via Tipalti (Direct Bank, Payoneer, PayPal) globally",
                manualOwnerSteps = "Draft class syllabus & sample lesson -> Apply as Skillshare Teacher via portal.",
            ),
            MarketplaceBlueprint(
                id = "teachable",
                name = "Teachable",
                category = MarketplaceCategory.CONTENT_EDUCATION,
                officialApiAvailable = true,
                apiEndpoint = "https://developers.teachable.com/v1/",
                apiAuthType = "API Key (Students & Enrollments)",
                supportedPaymentMethods = "Teachable:Pay (Stripe/PayPal), Apple/Google Pay",
                commissionSummary = "Free/Basic fees 10%/$1+10%–5%; Pro $119/mo 0% transaction fee (+gateway ~2.9%)",
                commissionRatePercent = 5.0,
                productRestrictions = "Original courses, digital downloads, coaching",
                verificationRequirements = "Teachable:Pay verification OR supported Stripe/PayPal country",
                taxAndPayoutNotes = "Handles EU VAT/US tax on Teachable:Pay; check payout support or pair with Wise/US entity",
                manualOwnerSteps = "Configure school & BackOffice payout details -> Connect Teachable API key for enrollment sync.",
                requiresForeignEntityForPk = true,
            ),
            MarketplaceBlueprint(
                id = "patreon",
                name = "Patreon",
                category = MarketplaceCategory.CONTENT_EDUCATION,
                officialApiAvailable = true,
                apiEndpoint = "https://www.patreon.com/api/oauth2/v2/",
                apiAuthType = "OAuth2 (Read Memberships & Tiers)",
                supportedPaymentMethods = "Cards, Apple Pay, PayPal (Payout: Payoneer / Direct Bank)",
                commissionSummary = "8% Pro / 12% Premium platform fee + ~2.9%+$0.30 payment processing",
                commissionRatePercent = 11.0,
                productRestrictions = "Original creator content, exclusive tools/tutorials; adult rules restricted",
                verificationRequirements = "Creator Trust & Safety review + W-8BEN/W-9 + Payoneer payout",
                taxAndPayoutNotes = "Available globally via Payoneer; handles VAT collection cleanly for digital memberships",
                manualOwnerSteps = "Create Patreon Creator tiers -> Verify Payoneer payout & tax form in Creator Settings.",
            ),
            MarketplaceBlueprint(
                id = "youtube",
                name = "YouTube",
                category = MarketplaceCategory.CONTENT_EDUCATION,
                officialApiAvailable = true,
                apiEndpoint = "https://www.googleapis.com/youtube/v3/",
                apiAuthType = "YouTube Data API v3 / Analytics OAuth2",
                supportedPaymentMethods = "Google AdSense, Channel Memberships, Super Chat",
                commissionSummary = "AdSense shares ~55% watch-page ads to creator (~45% YT); 30% on memberships",
                commissionRatePercent = 30.0,
                productRestrictions = "Must meet YPP (1,000 subs + 4,000 watch hrs or 10M Shorts) & AdSense originality rules",
                verificationRequirements = "Google AdSense PIN postal verification + W-8BEN US tax form + 2FA",
                taxAndPayoutNotes = "Direct local USD/PKR/EUR/GBP wire payouts in 150+ countries once $100 threshold reached",
                manualOwnerSteps = "Publish original tutorials -> Add YouTube Data API key in NOVA -> Link Google AdSense when eligible.",
            ),
            MarketplaceBlueprint(
                id = "substack",
                name = "Substack",
                category = MarketplaceCategory.CONTENT_EDUCATION,
                officialApiAvailable = false,
                apiEndpoint = "Publisher Dashboard (RSS Feed Available)",
                apiAuthType = "Stripe Connect Express",
                supportedPaymentMethods = "Stripe (Cards, Apple Pay)",
                commissionSummary = "10% Substack fee + Stripe ~2.9% + $0.30",
                commissionRatePercent = 13.0,
                productRestrictions = "High-trust editorial newsletters; spam/AI slop newsletters suspended",
                verificationRequirements = "Paid subscriptions require Stripe Connect country (or link Lemon Squeezy externally)",
                taxAndPayoutNotes = "Free newsletter works anywhere globally; paid native tiers need Stripe country entity",
                manualOwnerSteps = "Launch free newsletter globally -> Use external Lemon Squeezy link OR verified Stripe entity for paid tier.",
                requiresForeignEntityForPk = true,
            ),
        )

        private val defaultHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .build()
        }
    }
}
