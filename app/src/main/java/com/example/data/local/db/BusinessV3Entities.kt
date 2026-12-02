package com.example.data.local.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "v3_ai_providers")
data class AiProviderConfigEntity(
    @PrimaryKey val providerId: String,
    val displayName: String,
    val baseUrl: String,
    val modelName: String,
    val priorityOrder: Int,
    val enabled: Boolean,
    val lastStatus: String,
    val lastLatencyMs: Long,
    val totalTokensUsed: Long,
    val estimatedCostUsd: Double,
    val updatedAtMs: Long,
)

@Entity(
    tableName = "v3_earning_opportunities",
    indices = [Index(value = ["categoryCode"]), Index(value = ["status"])],
)
data class EarningOpportunityEntity(
    @PrimaryKey val id: String,
    val categoryCode: String,
    val categoryName: String,
    val title: String,
    val description: String,
    val sourceType: String,
    val sourceUrl: String,
    val demandScore: Int,
    val competitionScore: Int,
    val startupCostUsd: Double,
    val marginScore: Int,
    val pakistanEligible: Boolean,
    val riskLevel: String,
    val scamFlags: String,
    val status: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

@Entity(tableName = "v3_github_repos")
data class GitHubRepoDiscoveryEntity(
    @PrimaryKey val fullName: String,
    val displayName: String,
    val roleInNova: String,
    val description: String,
    val stars: Int,
    val forks: Int,
    val licenseName: String,
    val defaultBranch: String,
    val latestReleaseTag: String,
    val htmlUrl: String,
    val language: String,
    val securityNotes: String,
    val compatibilityNotes: String,
    val integrationStatus: String,
    val lastSyncedMs: Long,
)

@Entity(tableName = "v3_hf_models")
data class HuggingFaceModelEntity(
    @PrimaryKey val modelId: String,
    val taskCategory: String,
    val downloads: Long,
    val likes: Int,
    val licenseName: String,
    val inferenceReady: Boolean,
    val hardwareTier: String,
    val recommendedUse: String,
    val evaluationNotes: String,
    val lastSyncedMs: Long,
)

@Entity(tableName = "v3_company_agents")
data class CompanyAgentEntity(
    @PrimaryKey val roleId: String,
    val displayName: String,
    val department: String,
    val mission: String,
    val status: String,
    val currentTask: String,
    val sharedContextNotes: String,
    val executionCount: Int,
    val totalTokensUsed: Long,
    val lastRunMs: Long,
)

@Entity(
    tableName = "v3_digital_products",
    indices = [Index(value = ["listingStatus"])],
)
data class DigitalProductEntity(
    @PrimaryKey val productId: String,
    val opportunityId: String,
    val title: String,
    val category: String,
    val summary: String,
    val currentStep: Int,
    val stepLabel: String,
    val specMarkdown: String,
    val artifactDirectory: String,
    val generatedFilesCsv: String,
    val qaReport: String,
    val qaPassed: Boolean,
    val priceUsd: Double,
    val targetPlatform: String,
    val listingUrl: String,
    val listingStatus: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

@Entity(tableName = "v3_freelance_jobs")
data class FreelanceJobEntity(
    @PrimaryKey val jobId: String,
    val platform: String,
    val title: String,
    val clientInfo: String,
    val budgetText: String,
    val budgetUsd: Double,
    val pakistanEligible: Boolean,
    val scamFlags: String,
    val feasibilityScore: Int,
    val proposalDraft: String,
    val deliverableNotes: String,
    val status: String,
    val sourceUrl: String,
    val updatedAtMs: Long,
)

@Entity(tableName = "v3_client_crm")
data class ClientCrmEntity(
    @PrimaryKey val clientId: String,
    val nameOrHandle: String,
    val organization: String,
    val emailOrContact: String,
    val leadSource: String,
    val consentGranted: Boolean,
    val complianceNote: String,
    val stage: String,
    val outreachDraft: String,
    val followUpNote: String,
    val updatedAtMs: Long,
)

@Entity(
    tableName = "v3_financial_orders",
    indices = [Index(value = ["status"]), Index(value = ["paymentMode"])],
)
data class FinancialOrderEntity(
    @PrimaryKey val orderId: String,
    val productId: String,
    val productTitle: String,
    val platform: String,
    val grossAmountUsd: Double,
    val platformFeeUsd: Double,
    val aiExpenseUsd: Double,
    val netProfitUsd: Double,
    val currency: String,
    val paymentMode: String,
    val externalTransactionId: String,
    val webhookVerified: Boolean,
    val status: String,
    val createdAtMs: Long,
)

@Entity(tableName = "v3_marketing_campaigns")
data class MarketingCampaignEntity(
    @PrimaryKey val campaignId: String,
    val campaignType: String,
    val title: String,
    val targetChannel: String,
    val affiliateProgram: String,
    val destinationUrl: String,
    val contentDraft: String,
    val seoKeywords: String,
    val approvalStatus: String,
    val clicksOrConversionsNote: String,
    val updatedAtMs: Long,
)

@Entity(tableName = "v3_support_tickets")
data class SupportTicketEntity(
    @PrimaryKey val ticketId: String,
    val customerName: String,
    val sourceChannel: String,
    val subject: String,
    val customerMessage: String,
    val aiSuggestedReply: String,
    val faqMatched: String,
    val refundRequested: Boolean,
    val status: String,
    val updatedAtMs: Long,
)

@Entity(tableName = "v3_browser_sessions")
data class BrowserSessionLogEntity(
    @PrimaryKey val sessionId: String,
    val url: String,
    val domain: String,
    val allowlisted: Boolean,
    val status: String,
    val pageTitle: String,
    val extractedSummary: String,
    val authOrCaptchaDetected: Boolean,
    val createdAtMs: Long,
)
