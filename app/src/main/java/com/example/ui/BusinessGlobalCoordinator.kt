package com.example.ui

import android.content.Context
import com.example.data.local.AppPreferencesStore
import com.example.data.local.ResearchCredentialsStore
import com.example.data.local.db.ExchangeRateEntity
import com.example.data.local.db.GlobalComplianceAuditEntity
import com.example.data.local.db.GlobalMarketOpportunityEntity
import com.example.data.local.db.GlobalMarketplaceEntity
import com.example.data.local.db.GlobalOrderEntity
import com.example.data.local.db.GlobalSupportTicketEntity
import com.example.data.local.db.LocalizedProductListingEntity
import com.example.data.local.db.NovaDatabase
import com.example.domain.CountryPricingBreakdown
import com.example.domain.GlobalAiProductType
import com.example.domain.GlobalComplianceAndSupportEngine
import com.example.domain.GlobalCurrencyAndPricingEngine
import com.example.domain.GlobalLocalizationAndSeoEngine
import com.example.domain.GlobalMarketplaceCatalogEngine
import com.example.domain.GlobalPaymentAndLedgerEngine
import com.example.domain.MultiProviderAiRouter
import com.example.domain.PaymentProviderAvailabilityReport
import com.example.domain.ProductFactoryAndCommerceEngine
import com.example.domain.WorldwideDashboardMetrics
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine

data class GlobalV4StateSlice(
    val globalMarketplaces: List<GlobalMarketplaceEntity> = emptyList(),
    val globalOpportunities: List<GlobalMarketOpportunityEntity> = emptyList(),
    val exchangeRates: List<ExchangeRateEntity> = emptyList(),
    val localizedListings: List<LocalizedProductListingEntity> = emptyList(),
    val globalOrders: List<GlobalOrderEntity> = emptyList(),
    val globalSupportTickets: List<GlobalSupportTicketEntity> = emptyList(),
    val globalComplianceAudits: List<GlobalComplianceAuditEntity> = emptyList(),
    val paymentProviderReports: List<PaymentProviderAvailabilityReport> = emptyList(),
    val worldwideMetrics: WorldwideDashboardMetrics = WorldwideDashboardMetrics(
        totalCountriesTargeted = 14,
        activeSellingCountries = 0,
        availableMarketplaces = 34,
        eligibleMarketplaces = 0,
        connectedMarketplaces = 0,
        pendingVerificationMarketplaces = 0,
        failedMarketplaces = 0,
        publishedProductsCount = 0,
        localizedListingsCount = 0,
        internationalOrdersCount = 0,
        ordersByCountry = emptyMap(),
        grossRevenueByCurrency = emptyMap(),
        confirmedPayoutsUsd = 0.0,
        marketplaceCommissionsUsd = 0.0,
        refundsUsd = 0.0,
        netProfitUsd = 0.0,
        topRegionalPerformance = emptyList(),
    ),
    val latestPricingPreview: CountryPricingBreakdown? = null,
)

class BusinessGlobalCoordinator(
    context: Context,
    private val database: NovaDatabase,
    private val preferencesStore: AppPreferencesStore,
    private val credentialsStore: ResearchCredentialsStore,
    aiRouter: MultiProviderAiRouter,
    factoryEngine: ProductFactoryAndCommerceEngine,
) {
    private val v4Dao = database.globalV4Dao()
    val catalogEngine = GlobalMarketplaceCatalogEngine(context, database, credentialsStore, preferencesStore)
    val currencyEngine = GlobalCurrencyAndPricingEngine(context, database)
    val localizationEngine = GlobalLocalizationAndSeoEngine(context, database, aiRouter, currencyEngine)
    val complianceAndSupportEngine = GlobalComplianceAndSupportEngine(
        context = context,
        database = database,
        preferencesStore = preferencesStore,
        aiRouter = aiRouter,
        catalogEngine = catalogEngine,
        factoryEngine = factoryEngine,
        localizationEngine = localizationEngine,
    )
    val paymentEngine = GlobalPaymentAndLedgerEngine(context, database, preferencesStore, credentialsStore, currencyEngine)

    val globalTablesFlow: Flow<GlobalV4StateSlice> = combine(
        v4Dao.observeGlobalMarketplaces().catch { emit(emptyList()) },
        v4Dao.observeGlobalOpportunities().catch { emit(emptyList()) },
        v4Dao.observeExchangeRates().catch { emit(emptyList()) },
        v4Dao.observeLocalizedListings().catch { emit(emptyList()) },
        v4Dao.observeGlobalOrders().catch { emit(emptyList()) },
        v4Dao.observeGlobalSupportTickets().catch { emit(emptyList()) },
        v4Dao.observeGlobalComplianceAudits().catch { emit(emptyList()) },
    ) { arr: Array<Any?> ->
        @Suppress("UNCHECKED_CAST")
        GlobalV4StateSlice(
            globalMarketplaces = arr[0] as List<GlobalMarketplaceEntity>,
            globalOpportunities = arr[1] as List<GlobalMarketOpportunityEntity>,
            exchangeRates = arr[2] as List<ExchangeRateEntity>,
            localizedListings = arr[3] as List<LocalizedProductListingEntity>,
            globalOrders = arr[4] as List<GlobalOrderEntity>,
            globalSupportTickets = arr[5] as List<GlobalSupportTicketEntity>,
            globalComplianceAudits = arr[6] as List<GlobalComplianceAuditEntity>,
        )
    }

    suspend fun bootstrapInitialCatalogAndRates() {
        catalogEngine.syncCatalogForOwnerProfile()
        currencyEngine.ensureRatesSeeded()
        complianceAndSupportEngine.seedAndDiscoverWorldwideMarkets()
    }

    suspend fun evaluatePayments(): List<PaymentProviderAvailabilityReport> =
        paymentEngine.evaluatePaymentProvidersForOwner()

    suspend fun saveGlobalSellerProfile(countryCode: String, entityType: String): String {
        preferencesStore.setGlobalSellerProfile(countryCode, entityType)
        val mkts = catalogEngine.syncCatalogForOwnerProfile()
        val eligibleCount = mkts.count { it.ownerCountryEligible }
        return "Seller profile set to ${countryCode.uppercase()} ($entityType): $eligibleCount/${mkts.size} global marketplaces eligible."
    }

    suspend fun verifyMarketplace(marketplaceId: String): String {
        val updated = catalogEngine.verifyPlatformConnection(marketplaceId).getOrThrow()
        return "${updated.name}: ${updated.connectionStatus} — ${updated.connectionDetails}"
    }

    suspend fun discoverWorldwide(query: String): String {
        val list = complianceAndSupportEngine.seedAndDiscoverWorldwideMarkets(query).getOrThrow()
        return "Discovered ${list.size} worldwide market opportunities across 14+ target countries."
    }

    suspend fun refreshLiveFx(): String {
        val list = currencyEngine.refreshLiveExchangeRates().getOrThrow()
        val liveCount = list.count { it.isLiveVerified }
        return "Refreshed FX rates: $liveCount/${list.size} live verified."
    }

    suspend fun calculatePricingPreview(priceUsd: Double, countryCode: String, commissionPercent: Double): CountryPricingBreakdown =
        currencyEngine.calculateCountryPricing(priceUsd, countryCode, commissionPercent)

    suspend fun createGlobalProduct(title: String, type: GlobalAiProductType, priceUsd: Double, marketplace: String): String {
        val res = complianceAndSupportEngine.createGlobalProductWithSalesSuite(title, type, priceUsd, marketplace).getOrThrow()
        return "Global ${type.label} built + localized across 5 starter languages (${res.product.listingStatus})."
    }

    suspend fun localizeProduct(productId: String, title: String, priceUsd: Double, langCode: String, countryCode: String): String {
        val listing = localizationEngine.generateLocalizedListing(productId, title, "", priceUsd, langCode, countryCode).getOrThrow()
        return "Localized '${listing.localizedTitle}' (${listing.currencyCode} ${"%.2f".format(listing.localizedPrice)}) — human legal review pending."
    }

    suspend fun approveLocalizedListing(listingId: String): String {
        val updated = localizationEngine.approveLegalReviewForListing(listingId, true).getOrThrow()
        return "Legal review approved for ${updated.languageName} (${updated.countryCode})."
    }

    suspend fun verifyGlobalGatewayOrder(gateway: String, productTitle: String, countryCode: String, langCode: String, priceUsd: Double, isSub: Boolean): String {
        val order = paymentEngine.verifyGatewayAndProcessOrder(
            gateway = gateway,
            productId = "",
            productTitle = productTitle,
            marketplaceName = gateway,
            countryCode = countryCode,
            languageCode = langCode,
            basePriceUsd = priceUsd,
            isSubscription = isSub,
            subscriptionInterval = if (isSub) "MONTHLY" else "ONE_TIME",
        ).getOrThrow()
        return "${order.invoiceNumber}: ${order.paymentGateway} (${order.paymentMode}) ${order.chargeCurrency} ${"%.2f".format(order.chargeAmount)} -> Settle $${"%.2f".format(order.settlementAmountUsd)}"
    }

    suspend fun refundGlobalOrder(orderId: String): String {
        val refunded = paymentEngine.refundGlobalOrder(orderId).getOrThrow()
        return "Order ${refunded.invoiceNumber} marked REFUNDED."
    }

    suspend fun triageSupport(name: String, countryCode: String, langCode: String, category: String, subject: String, msg: String): String {
        val t = complianceAndSupportEngine.triageMultilingualSupportTicket(name, countryCode, langCode, category, subject, msg)
        return "Ticket ${t.ticketId} [${t.status}]: ${t.englishSummaryForOwner}"
    }

    suspend fun auditCompliance(countryCode: String, marketplace: String, productTitle: String): String {
        val a = complianceAndSupportEngine.runInternationalComplianceAudit(countryCode, marketplace, productTitle)
        return "Compliance Audit (${a.targetCountryCode}): ${a.summary}"
    }

    suspend fun approveComplianceAudit(auditId: String): String {
        val a = complianceAndSupportEngine.approveComplianceAudit(auditId).getOrThrow()
        return "Owner approved compliance audit for ${a.targetCountryCode} (${a.marketplaceName})."
    }
}
