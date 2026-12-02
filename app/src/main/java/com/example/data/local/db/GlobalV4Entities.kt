package com.example.data.local.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "v4_global_marketplaces",
    indices = [Index(value = ["category"]), Index(value = ["connectionStatus"])],
)
data class GlobalMarketplaceEntity(
    @PrimaryKey val marketplaceId: String,
    val name: String,
    val category: String,
    val officialApiAvailable: Boolean,
    val apiEndpoint: String,
    val apiAuthType: String,
    val connectionStatus: String,
    val connectionDetails: String,
    val supportedPaymentMethodsCsv: String,
    val commissionSummary: String,
    val commissionRatePercent: Double,
    val productRestrictions: String,
    val verificationRequirements: String,
    val taxAndPayoutNotes: String,
    val ownerCountryEligible: Boolean,
    val eligibilityReason: String,
    val manualOwnerSteps: String,
    val lastCheckedMs: Long,
)

@Entity(
    tableName = "v4_global_opportunities",
    indices = [Index(value = ["countryCode"]), Index(value = ["productType"])],
)
data class GlobalMarketOpportunityEntity(
    @PrimaryKey val opportunityId: String,
    val countryCode: String,
    val countryName: String,
    val regionGroup: String,
    val niche: String,
    val customerProblem: String,
    val trendingProductIdea: String,
    val demandScore: Int,
    val competitorPriceUsd: Double,
    val recommendedPriceUsd: Double,
    val purchasingPreference: String,
    val sourcePlatform: String,
    val sourceUrl: String,
    val productType: String,
    val status: String,
    val createdAtMs: Long,
)

@Entity(tableName = "v4_exchange_rates")
data class ExchangeRateEntity(
    @PrimaryKey val currencyCode: String,
    val currencyName: String,
    val symbol: String,
    val ratePerUsd: Double,
    val sourceName: String,
    val isLiveVerified: Boolean,
    val fetchedAtMs: Long,
)

@Entity(
    tableName = "v4_localized_listings",
    indices = [Index(value = ["productId"]), Index(value = ["languageCode"]), Index(value = ["countryCode"])],
)
data class LocalizedProductListingEntity(
    @PrimaryKey val listingId: String,
    val productId: String,
    val languageCode: String,
    val languageName: String,
    val countryCode: String,
    val currencyCode: String,
    val localizedPrice: Double,
    val settlementCurrency: String,
    val fxRateUsed: Double,
    val fxSourceLabel: String,
    val localizedTitle: String,
    val localizedDescription: String,
    val seoKeywords: String,
    val marketingCampaign: String,
    val supportResponseTemplate: String,
    val documentationSummary: String,
    val requiresHumanLegalReview: Boolean,
    val legalReviewApproved: Boolean,
    val complianceNotes: String,
    val publishStatus: String,
    val updatedAtMs: Long,
)

@Entity(
    tableName = "v4_global_orders",
    indices = [Index(value = ["countryCode"]), Index(value = ["chargeCurrency"]), Index(value = ["paymentMode"])],
)
data class GlobalOrderEntity(
    @PrimaryKey val orderId: String,
    val productId: String,
    val productTitle: String,
    val marketplaceName: String,
    val countryCode: String,
    val customerLanguage: String,
    val paymentGateway: String,
    val chargeCurrency: String,
    val chargeAmount: Double,
    val settlementCurrency: String,
    val settlementAmountUsd: Double,
    val fxRateApplied: Double,
    val marketplaceFeeUsd: Double,
    val taxVatNote: String,
    val netProfitUsd: Double,
    val paymentMode: String,
    val isSubscription: Boolean,
    val subscriptionInterval: String,
    val invoiceNumber: String,
    val webhookVerified: Boolean,
    val payoutStatus: String,
    val refundStatus: String,
    val createdAtMs: Long,
)

@Entity(
    tableName = "v4_global_support_tickets",
    indices = [Index(value = ["languageCode"]), Index(value = ["status"])],
)
data class GlobalSupportTicketEntity(
    @PrimaryKey val ticketId: String,
    val customerName: String,
    val countryCode: String,
    val languageCode: String,
    val category: String,
    val subject: String,
    val customerMessage: String,
    val localizedAiReply: String,
    val englishSummaryForOwner: String,
    val orderId: String,
    val escalatedToOwner: Boolean,
    val status: String,
    val updatedAtMs: Long,
)

@Entity(
    tableName = "v4_global_compliance_audits",
    indices = [Index(value = ["targetCountryCode"])],
)
data class GlobalComplianceAuditEntity(
    @PrimaryKey val auditId: String,
    val targetCountryCode: String,
    val marketplaceName: String,
    val productTitle: String,
    val eligibleForOwnerCountry: Boolean,
    val sanctionsCleared: Boolean,
    val gdprApplicable: Boolean,
    val vatOrSalesTaxNote: String,
    val licenseType: String,
    val copyrightCleared: Boolean,
    val requiresOwnerLegalApproval: Boolean,
    val ownerApproved: Boolean,
    val summary: String,
    val createdAtMs: Long,
)
