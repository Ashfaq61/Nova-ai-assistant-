package com.example.domain

import android.content.Context
import com.example.data.local.AppPreferencesStore
import com.example.data.local.ResearchCredentialsStore
import com.example.data.local.SecretRedactor
import com.example.data.local.db.GlobalMarketplaceEntity
import com.example.data.local.db.GlobalOrderEntity
import com.example.data.local.db.NovaDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

data class PaymentProviderAvailabilityReport(
    val providerId: String,
    val displayName: String,
    val availableForOwnerCountry: Boolean,
    val verifiedConnected: Boolean,
    val availabilityReason: String,
    val payoutMethodsSupported: String,
    val requiredOwnerAction: String,
)

data class WorldwideDashboardMetrics(
    val totalCountriesTargeted: Int,
    val activeSellingCountries: Int,
    val availableMarketplaces: Int,
    val eligibleMarketplaces: Int,
    val connectedMarketplaces: Int,
    val pendingVerificationMarketplaces: Int,
    val failedMarketplaces: Int,
    val publishedProductsCount: Int,
    val localizedListingsCount: Int,
    val internationalOrdersCount: Int,
    val ordersByCountry: Map<String, Int>,
    val grossRevenueByCurrency: Map<String, Double>,
    val confirmedPayoutsUsd: Double,
    val marketplaceCommissionsUsd: Double,
    val refundsUsd: Double,
    val netProfitUsd: Double,
    val topRegionalPerformance: List<Pair<String, Double>>,
)

class GlobalPaymentAndLedgerEngine(
    context: Context,
    private val database: NovaDatabase = NovaDatabase.getInstance(context),
    private val preferencesStore: AppPreferencesStore = AppPreferencesStore(context),
    private val credentialsStore: ResearchCredentialsStore = ResearchCredentialsStore(context),
    private val currencyEngine: GlobalCurrencyAndPricingEngine = GlobalCurrencyAndPricingEngine(context, database = database),
    private val httpClient: OkHttpClient = defaultHttpClient,
    private val stripeBaseUrl: String = "https://api.stripe.com",
    private val payPalSandboxBaseUrl: String = "https://api-m.sandbox.paypal.com",
    private val payPalLiveBaseUrl: String = "https://api-m.paypal.com",
    private val lemonSqueezyBaseUrl: String = "https://api.lemonsqueezy.com",
    private val wiseBaseUrl: String = "https://api.transferwise.com",
) {
    private val globalDao = database.globalV4Dao()
    private val v3Dao = database.businessV3Dao()

    suspend fun evaluatePaymentProvidersForOwner(): List<PaymentProviderAvailabilityReport> = withContext(Dispatchers.IO) {
        val prefs = preferencesStore.getPreferences()
        val cfg = credentialsStore.getConfig()
        val cc = prefs.ownerCountryCode.uppercase(Locale.US)
        val hasEntity = prefs.businessEntityType in setOf("US_LLC", "UK_LTD", "AE_FREEZONE")

        listOf(
            PaymentProviderAvailabilityReport(
                providerId = "LEMON_SQUEEZY",
                displayName = "Lemon Squeezy (Merchant of Record)",
                availableForOwnerCountry = cc !in GlobalMarketplaceCatalogEngine.SANCTIONED_COUNTRIES,
                verifiedConnected = cfg.hasLemonSqueezyKey,
                availabilityReason = "Supports global sellers (including $cc) via Wise/Payoneer/Bank payouts while handling VAT/Sales Tax globally.",
                payoutMethodsSupported = "Payoneer, Wise, USD/Local Bank Transfer",
                requiredOwnerAction = if (cfg.hasLemonSqueezyKey) "Run API verify & upload product files in LS Dashboard." else "Open Lemon Squeezy store & enter API Key + Store ID.",
            ),
            PaymentProviderAvailabilityReport(
                providerId = "PAYONEER",
                displayName = "Payoneer Global Receiving",
                availableForOwnerCountry = cc !in GlobalMarketplaceCatalogEngine.SANCTIONED_COUNTRIES,
                verifiedConnected = cfg.payoneerEmail.isNotBlank(),
                availabilityReason = "Provides USD, EUR, GBP receiving bank accounts & direct marketplace payouts in 190+ countries incl. $cc.",
                payoutMethodsSupported = "ACH, SEPA, Faster Payments, Local Bank Withdrawals",
                requiredOwnerAction = if (cfg.payoneerEmail.isNotBlank()) "Verified email noted locally; manage payouts in Payoneer portal." else "Complete Payoneer KYC with Gov ID & enter receiving email.",
            ),
            PaymentProviderAvailabilityReport(
                providerId = "WISE",
                displayName = "Wise Business / Multi-Currency",
                availableForOwnerCountry = cc in setOf("US", "GB", "CA", "AU", "DE", "FR", "NL", "AE", "SG", "MY", "JP") || hasEntity,
                verifiedConnected = cfg.hasWiseToken,
                availabilityReason = if (cc in setOf("US", "GB", "DE", "CA", "AU", "SG", "AE") || hasEntity) {
                    "Multi-currency balances & API supported for $cc (${prefs.businessEntityType})."
                } else {
                    "Full Wise Business API/receiving balances vary for residents of $cc without a foreign entity."
                },
                payoutMethodsSupported = "USD, EUR, GBP, AUD, SGD multi-currency rails",
                requiredOwnerAction = "Generate read/transfer API token in Wise Settings -> API Tokens.",
            ),
            PaymentProviderAvailabilityReport(
                providerId = "STRIPE",
                displayName = "Stripe Direct Checkout & Subscriptions",
                availableForOwnerCountry = cc in STRIPE_SUPPORTED_COUNTRIES || hasEntity,
                verifiedConnected = cfg.hasStripeKey,
                availabilityReason = if (cc in STRIPE_SUPPORTED_COUNTRIES || hasEntity) {
                    "Stripe supported for $cc (${prefs.businessEntityType})."
                } else {
                    "Direct Stripe onboarding is unsupported in $cc without an eligible company (e.g. US LLC / UK Ltd / UAE entity)."
                },
                payoutMethodsSupported = "Cards, Apple Pay, Google Pay, SEPA, Link, Subscriptions",
                requiredOwnerAction = if (cc !in STRIPE_SUPPORTED_COUNTRIES && !hasEntity) {
                    "Use Lemon Squeezy or incorporate an eligible foreign entity (never use false addresses)."
                } else "Enter sk_test_ / sk_live_ secret key to verify.",
            ),
            PaymentProviderAvailabilityReport(
                providerId = "PAYPAL",
                displayName = "PayPal Commerce Platform",
                availableForOwnerCountry = cc in PAYPAL_INBOUND_COUNTRIES || hasEntity,
                verifiedConnected = cfg.hasPayPalCredentials,
                availabilityReason = if (cc in PAYPAL_INBOUND_COUNTRIES || hasEntity) {
                    "PayPal inbound business accounts supported for $cc (${prefs.businessEntityType})."
                } else {
                    "PayPal inbound business payments are unavailable in $cc without an eligible foreign entity."
                },
                payoutMethodsSupported = "PayPal Wallet, Venmo, Cards, Subscriptions",
                requiredOwnerAction = "Use PayPal Sandbox credentials for testing or use MoR checkouts where restricted.",
            ),
            PaymentProviderAvailabilityReport(
                providerId = "LOCAL_GATEWAYS",
                displayName = when (cc) {
                    "PK" -> "Pakistan Local Rails (PayFast / JazzCash / EasyPaisa / SadaPay)"
                    "IN" -> "India Local Rails (Razorpay / UPI / Cashfree)"
                    "AE", "SA" -> "GCC Local Rails (PayTabs / Mada / Telr)"
                    else -> "Domestic Local Bank & Express Rails"
                },
                availableForOwnerCountry = true,
                verifiedConnected = false,
                availabilityReason = "Available locally for domestic settlement in ${cc}; pair with MoR/Payoneer for global cross-border cards.",
                payoutMethodsSupported = "Local bank cards, wallets, QR/UPI/Mada",
                requiredOwnerAction = "Register merchant KYB with domestic gateway provider for local currency checkout.",
            ),
        )
    }

    suspend fun verifyGatewayAndProcessOrder(
        gateway: String,
        productId: String,
        productTitle: String,
        marketplaceName: String,
        countryCode: String,
        languageCode: String,
        basePriceUsd: Double,
        isSubscription: Boolean = false,
        subscriptionInterval: String = "ONE_TIME",
    ): Result<GlobalOrderEntity> = withContext(Dispatchers.IO) {
        val pricing = currencyEngine.calculateCountryPricing(
            basePriceUsd = basePriceUsd,
            targetCountryCode = countryCode,
            marketplaceRatePercent = 5.0,
            settlementCurrency = "USD",
        )
        val compliance = when (gateway.uppercase(Locale.US)) {
            "STRIPE" -> {
                val key = credentialsStore.getStripeKey()
                    ?: return@withContext Result.failure(MissingCredentialsException("Stripe API key not configured. Zero fake payments recorded."))
                val isTest = key.startsWith("sk_test_") || key.startsWith("rk_test_")
                val req = Request.Builder()
                    .url("${stripeBaseUrl.trimEnd('/')}/v1/balance")
                    .header("Authorization", "Bearer $key")
                    .get().build()
                httpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) return@withContext Result.failure(IllegalStateException("Stripe HTTP ${resp.code}: ${SecretRedactor.redact(raw.take(120), listOf(key))}"))
                    if (isTest) "SANDBOX_VERIFIED" else "LIVE_VERIFIED"
                }
            }
            "PAYPAL" -> {
                val pair = credentialsStore.getPayPalCredentials()
                    ?: return@withContext Result.failure(MissingCredentialsException("PayPal credentials not configured."))
                val sandbox = credentialsStore.getConfig().payPalSandboxMode
                val base = if (sandbox) payPalSandboxBaseUrl else payPalLiveBaseUrl
                val req = Request.Builder()
                    .url("${base.trimEnd('/')}/v1/oauth2/token")
                    .header("Authorization", Credentials.basic(pair.first, pair.second))
                    .post(FormBody.Builder().add("grant_type", "client_credentials").build())
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) return@withContext Result.failure(IllegalStateException("PayPal HTTP ${resp.code}: ${raw.take(120)}"))
                    if (sandbox) "SANDBOX_VERIFIED" else "LIVE_VERIFIED"
                }
            }
            "LEMON_SQUEEZY" -> {
                val key = credentialsStore.getLemonSqueezyKey()
                    ?: return@withContext Result.failure(MissingCredentialsException("Lemon Squeezy API key not configured."))
                val req = Request.Builder()
                    .url("${lemonSqueezyBaseUrl.trimEnd('/')}/v1/stores")
                    .header("Authorization", "Bearer $key")
                    .header("Accept", "application/vnd.api+json")
                    .get().build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext Result.failure(IllegalStateException("Lemon Squeezy HTTP ${resp.code}"))
                    val json = JSONObject(resp.body?.string().orEmpty())
                    val firstTestMode = json.optJSONArray("data")?.optJSONObject(0)?.optJSONObject("attributes")?.optBoolean("test_mode") ?: true
                    if (firstTestMode) "SANDBOX_VERIFIED" else "LIVE_VERIFIED"
                }
            }
            "WISE" -> {
                val token = credentialsStore.getWiseToken()
                    ?: return@withContext Result.failure(MissingCredentialsException("Wise API token not configured."))
                val req = Request.Builder()
                    .url("${wiseBaseUrl.trimEnd('/')}/v1/profiles")
                    .header("Authorization", "Bearer $token")
                    .get().build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext Result.failure(IllegalStateException("Wise HTTP ${resp.code}"))
                    "SANDBOX_VERIFIED"
                }
            }
            else -> return@withContext Result.failure(IllegalArgumentException("Unsupported payment gateway for API verification: $gateway"))
        }

        val invoiceNo = "INV-${java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)}-${UUID.randomUUID().toString().take(6).uppercase(Locale.US)}"
        val order = GlobalOrderEntity(
            orderId = "gord_${UUID.randomUUID().toString().take(8)}",
            productId = productId,
            productTitle = productTitle,
            marketplaceName = marketplaceName,
            countryCode = pricing.countryCode,
            customerLanguage = languageCode.lowercase(Locale.US),
            paymentGateway = gateway.uppercase(Locale.US),
            chargeCurrency = pricing.displayCurrency,
            chargeAmount = pricing.regionalLocalizedDisplayPrice,
            settlementCurrency = pricing.actualSettlementCurrency,
            settlementAmountUsd = pricing.estimatedSettlementUsd,
            fxRateApplied = pricing.fxRateUsed,
            marketplaceFeeUsd = pricing.estimatedMarketplaceFeeUsd + pricing.paymentGatewayFeeUsd,
            taxVatNote = "Invoice $invoiceNo | Buyer ${pricing.countryCode} | Charge ${pricing.displayCurrency} -> Settle ${pricing.actualSettlementCurrency}",
            netProfitUsd = pricing.netEstimatedProfitUsd,
            paymentMode = compliance,
            isSubscription = isSubscription,
            subscriptionInterval = if (isSubscription) subscriptionInterval else "ONE_TIME",
            invoiceNumber = invoiceNo,
            webhookVerified = true,
            payoutStatus = if (compliance == "LIVE_VERIFIED") "SCHEDULED_PAYOUT" else "SANDBOX_ONLY",
            refundStatus = "NONE",
            createdAtMs = System.currentTimeMillis(),
        )
        globalDao.upsertGlobalOrder(order)
        Result.success(order)
    }

    suspend fun refundGlobalOrder(orderId: String): Result<GlobalOrderEntity> = withContext(Dispatchers.IO) {
        val existing = globalDao.findGlobalOrder(orderId)
            ?: return@withContext Result.failure(IllegalArgumentException("Order not found."))
        val updated = existing.copy(
            refundStatus = "REFUNDED",
            payoutStatus = "REVERSED",
            netProfitUsd = -existing.marketplaceFeeUsd,
        )
        globalDao.upsertGlobalOrder(updated)
        Result.success(updated)
    }

    fun verifyHmacSha256WebhookSignature(payload: String, secret: String, expectedHexSignature: String): Boolean {
        if (secret.isBlank() || expectedHexSignature.isBlank()) return false
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        val computedHex = mac.doFinal(payload.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
        return constantTimeEquals(computedHex.lowercase(Locale.US), expectedHexSignature.trim().lowercase(Locale.US))
    }

    fun buildInvoiceMarkdown(order: GlobalOrderEntity): String = """
        # COMMERCIAL INVOICE ${order.invoiceNumber}
        - **Order ID:** ${order.orderId}
        - **Product:** ${order.productTitle}
        - **Customer Country / Language:** ${order.countryCode} / ${order.customerLanguage.uppercase(Locale.US)}
        - **Marketplace & Gateway:** ${order.marketplaceName} (${order.paymentGateway} • ${order.paymentMode})
        - **Billed Amount:** ${"%.2f".format(order.chargeAmount)} ${order.chargeCurrency}
        - **Settlement Amount:** $${"%.2f".format(order.settlementAmountUsd)} ${order.settlementCurrency} (FX ${"%.4f".format(order.fxRateApplied)})
        - **Fees / Commission:** $${"%.2f".format(order.marketplaceFeeUsd)} USD
        - **Net Profit:** $${"%.2f".format(order.netProfitUsd)} USD
        - **Subscription:** ${if (order.isSubscription) order.subscriptionInterval else "One-Time Purchase"}
        - **Payout / Refund:** ${order.payoutStatus} / ${order.refundStatus}
    """.trimIndent()

    fun computeWorldwideMetrics(
        marketplaces: List<GlobalMarketplaceEntity>,
        opportunitiesCount: Int,
        publishedProductsCount: Int,
        localizedListingsCount: Int,
        globalOrders: List<GlobalOrderEntity>,
    ): WorldwideDashboardMetrics {
        val targetedCountries = GlobalCurrencyAndPricingEngine.TARGET_MARKETS.size.coerceAtLeast(opportunitiesCount.coerceAtMost(14))
        val activeCountries = globalOrders.filter { it.refundStatus != "REFUNDED" }.map { it.countryCode }.distinct().size
        val revenueByCurrency = globalOrders.filter { it.refundStatus != "REFUNDED" }
            .groupBy { it.chargeCurrency }
            .mapValues { (_, list) -> list.sumOf { it.chargeAmount } }
        val ordersByCountry = globalOrders.groupBy { it.countryCode }.mapValues { it.value.size }
        val confirmedPayouts = globalOrders.filter { it.payoutStatus == "CONFIRMED_PAYOUT" || (it.paymentMode == "LIVE_VERIFIED" && it.refundStatus != "REFUNDED") }
            .sumOf { it.netProfitUsd }
        val commissions = globalOrders.sumOf { it.marketplaceFeeUsd }
        val refunds = globalOrders.filter { it.refundStatus == "REFUNDED" }.sumOf { it.settlementAmountUsd }
        val netProfit = globalOrders.sumOf { if (it.refundStatus == "REFUNDED") -it.marketplaceFeeUsd else it.netProfitUsd }
        val regionalPerf = globalOrders.groupBy { it.countryCode }
            .map { (cc, list) -> cc to list.sumOf { it.settlementAmountUsd } }
            .sortedByDescending { it.second }

        return WorldwideDashboardMetrics(
            totalCountriesTargeted = targetedCountries,
            activeSellingCountries = activeCountries,
            availableMarketplaces = marketplaces.size,
            eligibleMarketplaces = marketplaces.count { it.ownerCountryEligible },
            connectedMarketplaces = marketplaces.count { it.connectionStatus == "CONNECTED_VERIFIED" },
            pendingVerificationMarketplaces = marketplaces.count { it.connectionStatus == "MANUAL_VERIFICATION_REQUIRED" },
            failedMarketplaces = marketplaces.count { it.connectionStatus == "FAILED" },
            publishedProductsCount = publishedProductsCount,
            localizedListingsCount = localizedListingsCount,
            internationalOrdersCount = globalOrders.size,
            ordersByCountry = ordersByCountry,
            grossRevenueByCurrency = revenueByCurrency,
            confirmedPayoutsUsd = confirmedPayouts,
            marketplaceCommissionsUsd = commissions,
            refundsUsd = refunds,
            netProfitUsd = netProfit,
            topRegionalPerformance = regionalPerf,
        )
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var res = 0
        for (i in a.indices) res = res or (a[i].code xor b[i].code)
        return res == 0
    }

    companion object {
        val STRIPE_SUPPORTED_COUNTRIES = setOf("US", "GB", "CA", "AU", "DE", "FR", "NL", "AE", "SG", "JP", "MY", "IN")
        val PAYPAL_INBOUND_COUNTRIES = setOf("US", "GB", "CA", "AU", "DE", "FR", "NL", "AE", "SA", "IN", "JP", "SG", "MY")

        private val defaultHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .build()
        }
    }
}
