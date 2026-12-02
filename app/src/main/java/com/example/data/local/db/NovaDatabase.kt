package com.example.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PlatformRegistryEntity::class,
        SearchHistoryEntity::class,
        TelegramSourceEntity::class,
        TelegramPostEntity::class,
        YouTubeFindingEntity::class,
        WorkTaskEntity::class,
        ResearchLogEntity::class,
        ChatMessageEntity::class,
        AiMemoryEntity::class,
        AgentTaskEntity::class,
        AgentHandoffLogEntity::class,
        InstalledToolEntity::class,
        AiProviderConfigEntity::class,
        EarningOpportunityEntity::class,
        GitHubRepoDiscoveryEntity::class,
        HuggingFaceModelEntity::class,
        CompanyAgentEntity::class,
        DigitalProductEntity::class,
        FreelanceJobEntity::class,
        ClientCrmEntity::class,
        FinancialOrderEntity::class,
        MarketingCampaignEntity::class,
        SupportTicketEntity::class,
        BrowserSessionLogEntity::class,
        GlobalMarketplaceEntity::class,
        GlobalMarketOpportunityEntity::class,
        ExchangeRateEntity::class,
        LocalizedProductListingEntity::class,
        GlobalOrderEntity::class,
        GlobalSupportTicketEntity::class,
        GlobalComplianceAuditEntity::class,
    ],
    version = 4,
    exportSchema = false,
)
abstract class NovaDatabase : RoomDatabase() {
    abstract fun platformDao(): PlatformRegistryDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun telegramDao(): TelegramDao
    abstract fun youTubeDao(): YouTubeDao
    abstract fun workTaskDao(): WorkTaskDao
    abstract fun researchLogDao(): ResearchLogDao
    abstract fun chatMessageDao(): ChatMessageDao
    abstract fun aiMemoryDao(): AiMemoryDao
    abstract fun agentOrchestrationDao(): AgentOrchestrationDao
    abstract fun installedToolDao(): InstalledToolDao
    abstract fun businessV3Dao(): BusinessV3Dao
    abstract fun globalV4Dao(): GlobalV4Dao

    companion object {
        const val DB_NAME = "nova_research_registry.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `chat_messages` (
                        `id` TEXT NOT NULL,
                        `threadId` TEXT NOT NULL,
                        `role` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `language` TEXT NOT NULL,
                        `toolUsed` TEXT NOT NULL,
                        `requiresApproval` INTEGER NOT NULL,
                        `approvalStatus` TEXT NOT NULL,
                        `proposedActionJson` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_messages_threadId` ON `chat_messages` (`threadId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_messages_createdAtMs` ON `chat_messages` (`createdAtMs`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ai_memories` (
                        `id` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `memoryKey` TEXT NOT NULL,
                        `memoryValue` TEXT NOT NULL,
                        `isPinned` INTEGER NOT NULL,
                        `isActive` INTEGER NOT NULL,
                        `source` TEXT NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_memories_memoryKey` ON `ai_memories` (`memoryKey`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `agent_tasks` (
                        `taskId` TEXT NOT NULL,
                        `goalId` TEXT NOT NULL,
                        `assignedAgent` TEXT NOT NULL,
                        `delegatedBy` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `inputPayload` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `retryCount` INTEGER NOT NULL,
                        `resultSummary` TEXT NOT NULL,
                        `verificationPassed` INTEGER NOT NULL,
                        `verificationNotes` TEXT NOT NULL,
                        `requiresApproval` INTEGER NOT NULL,
                        `approvedByUser` INTEGER NOT NULL,
                        `errorDetails` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`taskId`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_agent_tasks_goalId` ON `agent_tasks` (`goalId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_agent_tasks_status` ON `agent_tasks` (`status`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `agent_handoff_logs` (
                        `id` TEXT NOT NULL,
                        `goalId` TEXT NOT NULL,
                        `fromAgent` TEXT NOT NULL,
                        `toAgent` TEXT NOT NULL,
                        `message` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_agent_handoff_logs_goalId` ON `agent_handoff_logs` (`goalId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `installed_tools` (
                        `toolId` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `installed` INTEGER NOT NULL,
                        `installedVersion` TEXT NOT NULL,
                        `lastCheckStatus` TEXT NOT NULL,
                        `lastCheckDetails` TEXT NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`toolId`)
                    )
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `v3_ai_providers` (
                        `providerId` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `baseUrl` TEXT NOT NULL,
                        `modelName` TEXT NOT NULL,
                        `priorityOrder` INTEGER NOT NULL,
                        `enabled` INTEGER NOT NULL,
                        `lastStatus` TEXT NOT NULL,
                        `lastLatencyMs` INTEGER NOT NULL,
                        `totalTokensUsed` INTEGER NOT NULL,
                        `estimatedCostUsd` REAL NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`providerId`)
                    )
                    """.trimIndent(),
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `v3_earning_opportunities` (
                        `id` TEXT NOT NULL,
                        `categoryCode` TEXT NOT NULL,
                        `categoryName` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `sourceType` TEXT NOT NULL,
                        `sourceUrl` TEXT NOT NULL,
                        `demandScore` INTEGER NOT NULL,
                        `competitionScore` INTEGER NOT NULL,
                        `startupCostUsd` REAL NOT NULL,
                        `marginScore` INTEGER NOT NULL,
                        `pakistanEligible` INTEGER NOT NULL,
                        `riskLevel` TEXT NOT NULL,
                        `scamFlags` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_v3_earning_opportunities_categoryCode` ON `v3_earning_opportunities` (`categoryCode`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_v3_earning_opportunities_status` ON `v3_earning_opportunities` (`status`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `v3_github_repos` (
                        `fullName` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `roleInNova` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `stars` INTEGER NOT NULL,
                        `forks` INTEGER NOT NULL,
                        `licenseName` TEXT NOT NULL,
                        `defaultBranch` TEXT NOT NULL,
                        `latestReleaseTag` TEXT NOT NULL,
                        `htmlUrl` TEXT NOT NULL,
                        `language` TEXT NOT NULL,
                        `securityNotes` TEXT NOT NULL,
                        `compatibilityNotes` TEXT NOT NULL,
                        `integrationStatus` TEXT NOT NULL,
                        `lastSyncedMs` INTEGER NOT NULL,
                        PRIMARY KEY(`fullName`)
                    )
                    """.trimIndent(),
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `v3_hf_models` (
                        `modelId` TEXT NOT NULL,
                        `taskCategory` TEXT NOT NULL,
                        `downloads` INTEGER NOT NULL,
                        `likes` INTEGER NOT NULL,
                        `licenseName` TEXT NOT NULL,
                        `inferenceReady` INTEGER NOT NULL,
                        `hardwareTier` TEXT NOT NULL,
                        `recommendedUse` TEXT NOT NULL,
                        `evaluationNotes` TEXT NOT NULL,
                        `lastSyncedMs` INTEGER NOT NULL,
                        PRIMARY KEY(`modelId`)
                    )
                    """.trimIndent(),
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `v3_company_agents` (
                        `roleId` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `department` TEXT NOT NULL,
                        `mission` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `currentTask` TEXT NOT NULL,
                        `sharedContextNotes` TEXT NOT NULL,
                        `executionCount` INTEGER NOT NULL,
                        `totalTokensUsed` INTEGER NOT NULL,
                        `lastRunMs` INTEGER NOT NULL,
                        PRIMARY KEY(`roleId`)
                    )
                    """.trimIndent(),
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `v3_digital_products` (
                        `productId` TEXT NOT NULL,
                        `opportunityId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `summary` TEXT NOT NULL,
                        `currentStep` INTEGER NOT NULL,
                        `stepLabel` TEXT NOT NULL,
                        `specMarkdown` TEXT NOT NULL,
                        `artifactDirectory` TEXT NOT NULL,
                        `generatedFilesCsv` TEXT NOT NULL,
                        `qaReport` TEXT NOT NULL,
                        `qaPassed` INTEGER NOT NULL,
                        `priceUsd` REAL NOT NULL,
                        `targetPlatform` TEXT NOT NULL,
                        `listingUrl` TEXT NOT NULL,
                        `listingStatus` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`productId`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_v3_digital_products_listingStatus` ON `v3_digital_products` (`listingStatus`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `v3_freelance_jobs` (
                        `jobId` TEXT NOT NULL,
                        `platform` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `clientInfo` TEXT NOT NULL,
                        `budgetText` TEXT NOT NULL,
                        `budgetUsd` REAL NOT NULL,
                        `pakistanEligible` INTEGER NOT NULL,
                        `scamFlags` TEXT NOT NULL,
                        `feasibilityScore` INTEGER NOT NULL,
                        `proposalDraft` TEXT NOT NULL,
                        `deliverableNotes` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `sourceUrl` TEXT NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`jobId`)
                    )
                    """.trimIndent(),
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `v3_client_crm` (
                        `clientId` TEXT NOT NULL,
                        `nameOrHandle` TEXT NOT NULL,
                        `organization` TEXT NOT NULL,
                        `emailOrContact` TEXT NOT NULL,
                        `leadSource` TEXT NOT NULL,
                        `consentGranted` INTEGER NOT NULL,
                        `complianceNote` TEXT NOT NULL,
                        `stage` TEXT NOT NULL,
                        `outreachDraft` TEXT NOT NULL,
                        `followUpNote` TEXT NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`clientId`)
                    )
                    """.trimIndent(),
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `v3_financial_orders` (
                        `orderId` TEXT NOT NULL,
                        `productId` TEXT NOT NULL,
                        `productTitle` TEXT NOT NULL,
                        `platform` TEXT NOT NULL,
                        `grossAmountUsd` REAL NOT NULL,
                        `platformFeeUsd` REAL NOT NULL,
                        `aiExpenseUsd` REAL NOT NULL,
                        `netProfitUsd` REAL NOT NULL,
                        `currency` TEXT NOT NULL,
                        `paymentMode` TEXT NOT NULL,
                        `externalTransactionId` TEXT NOT NULL,
                        `webhookVerified` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`orderId`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_v3_financial_orders_status` ON `v3_financial_orders` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_v3_financial_orders_paymentMode` ON `v3_financial_orders` (`paymentMode`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `v3_marketing_campaigns` (
                        `campaignId` TEXT NOT NULL,
                        `campaignType` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `targetChannel` TEXT NOT NULL,
                        `affiliateProgram` TEXT NOT NULL,
                        `destinationUrl` TEXT NOT NULL,
                        `contentDraft` TEXT NOT NULL,
                        `seoKeywords` TEXT NOT NULL,
                        `approvalStatus` TEXT NOT NULL,
                        `clicksOrConversionsNote` TEXT NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`campaignId`)
                    )
                    """.trimIndent(),
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `v3_support_tickets` (
                        `ticketId` TEXT NOT NULL,
                        `customerName` TEXT NOT NULL,
                        `sourceChannel` TEXT NOT NULL,
                        `subject` TEXT NOT NULL,
                        `customerMessage` TEXT NOT NULL,
                        `aiSuggestedReply` TEXT NOT NULL,
                        `faqMatched` TEXT NOT NULL,
                        `refundRequested` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`ticketId`)
                    )
                    """.trimIndent(),
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `v3_browser_sessions` (
                        `sessionId` TEXT NOT NULL,
                        `url` TEXT NOT NULL,
                        `domain` TEXT NOT NULL,
                        `allowlisted` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `pageTitle` TEXT NOT NULL,
                        `extractedSummary` TEXT NOT NULL,
                        `authOrCaptchaDetected` INTEGER NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`sessionId`)
                    )
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `v4_global_marketplaces` (
                        `marketplaceId` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `officialApiAvailable` INTEGER NOT NULL,
                        `apiEndpoint` TEXT NOT NULL,
                        `apiAuthType` TEXT NOT NULL,
                        `connectionStatus` TEXT NOT NULL,
                        `connectionDetails` TEXT NOT NULL,
                        `supportedPaymentMethodsCsv` TEXT NOT NULL,
                        `commissionSummary` TEXT NOT NULL,
                        `commissionRatePercent` REAL NOT NULL,
                        `productRestrictions` TEXT NOT NULL,
                        `verificationRequirements` TEXT NOT NULL,
                        `taxAndPayoutNotes` TEXT NOT NULL,
                        `ownerCountryEligible` INTEGER NOT NULL,
                        `eligibilityReason` TEXT NOT NULL,
                        `manualOwnerSteps` TEXT NOT NULL,
                        `lastCheckedMs` INTEGER NOT NULL,
                        PRIMARY KEY(`marketplaceId`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_v4_global_marketplaces_category` ON `v4_global_marketplaces` (`category`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_v4_global_marketplaces_connectionStatus` ON `v4_global_marketplaces` (`connectionStatus`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `v4_global_opportunities` (
                        `opportunityId` TEXT NOT NULL,
                        `countryCode` TEXT NOT NULL,
                        `countryName` TEXT NOT NULL,
                        `regionGroup` TEXT NOT NULL,
                        `niche` TEXT NOT NULL,
                        `customerProblem` TEXT NOT NULL,
                        `trendingProductIdea` TEXT NOT NULL,
                        `demandScore` INTEGER NOT NULL,
                        `competitorPriceUsd` REAL NOT NULL,
                        `recommendedPriceUsd` REAL NOT NULL,
                        `purchasingPreference` TEXT NOT NULL,
                        `sourcePlatform` TEXT NOT NULL,
                        `sourceUrl` TEXT NOT NULL,
                        `productType` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`opportunityId`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_v4_global_opportunities_countryCode` ON `v4_global_opportunities` (`countryCode`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_v4_global_opportunities_productType` ON `v4_global_opportunities` (`productType`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `v4_exchange_rates` (
                        `currencyCode` TEXT NOT NULL,
                        `currencyName` TEXT NOT NULL,
                        `symbol` TEXT NOT NULL,
                        `ratePerUsd` REAL NOT NULL,
                        `sourceName` TEXT NOT NULL,
                        `isLiveVerified` INTEGER NOT NULL,
                        `fetchedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`currencyCode`)
                    )
                    """.trimIndent(),
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `v4_localized_listings` (
                        `listingId` TEXT NOT NULL,
                        `productId` TEXT NOT NULL,
                        `languageCode` TEXT NOT NULL,
                        `languageName` TEXT NOT NULL,
                        `countryCode` TEXT NOT NULL,
                        `currencyCode` TEXT NOT NULL,
                        `localizedPrice` REAL NOT NULL,
                        `settlementCurrency` TEXT NOT NULL,
                        `fxRateUsed` REAL NOT NULL,
                        `fxSourceLabel` TEXT NOT NULL,
                        `localizedTitle` TEXT NOT NULL,
                        `localizedDescription` TEXT NOT NULL,
                        `seoKeywords` TEXT NOT NULL,
                        `marketingCampaign` TEXT NOT NULL,
                        `supportResponseTemplate` TEXT NOT NULL,
                        `documentationSummary` TEXT NOT NULL,
                        `requiresHumanLegalReview` INTEGER NOT NULL,
                        `legalReviewApproved` INTEGER NOT NULL,
                        `complianceNotes` TEXT NOT NULL,
                        `publishStatus` TEXT NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`listingId`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_v4_localized_listings_productId` ON `v4_localized_listings` (`productId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_v4_localized_listings_languageCode` ON `v4_localized_listings` (`languageCode`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_v4_localized_listings_countryCode` ON `v4_localized_listings` (`countryCode`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `v4_global_orders` (
                        `orderId` TEXT NOT NULL,
                        `productId` TEXT NOT NULL,
                        `productTitle` TEXT NOT NULL,
                        `marketplaceName` TEXT NOT NULL,
                        `countryCode` TEXT NOT NULL,
                        `customerLanguage` TEXT NOT NULL,
                        `paymentGateway` TEXT NOT NULL,
                        `chargeCurrency` TEXT NOT NULL,
                        `chargeAmount` REAL NOT NULL,
                        `settlementCurrency` TEXT NOT NULL,
                        `settlementAmountUsd` REAL NOT NULL,
                        `fxRateApplied` REAL NOT NULL,
                        `marketplaceFeeUsd` REAL NOT NULL,
                        `taxVatNote` TEXT NOT NULL,
                        `netProfitUsd` REAL NOT NULL,
                        `paymentMode` TEXT NOT NULL,
                        `isSubscription` INTEGER NOT NULL,
                        `subscriptionInterval` TEXT NOT NULL,
                        `invoiceNumber` TEXT NOT NULL,
                        `webhookVerified` INTEGER NOT NULL,
                        `payoutStatus` TEXT NOT NULL,
                        `refundStatus` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`orderId`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_v4_global_orders_countryCode` ON `v4_global_orders` (`countryCode`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_v4_global_orders_chargeCurrency` ON `v4_global_orders` (`chargeCurrency`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_v4_global_orders_paymentMode` ON `v4_global_orders` (`paymentMode`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `v4_global_support_tickets` (
                        `ticketId` TEXT NOT NULL,
                        `customerName` TEXT NOT NULL,
                        `countryCode` TEXT NOT NULL,
                        `languageCode` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `subject` TEXT NOT NULL,
                        `customerMessage` TEXT NOT NULL,
                        `localizedAiReply` TEXT NOT NULL,
                        `englishSummaryForOwner` TEXT NOT NULL,
                        `orderId` TEXT NOT NULL,
                        `escalatedToOwner` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`ticketId`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_v4_global_support_tickets_languageCode` ON `v4_global_support_tickets` (`languageCode`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_v4_global_support_tickets_status` ON `v4_global_support_tickets` (`status`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `v4_global_compliance_audits` (
                        `auditId` TEXT NOT NULL,
                        `targetCountryCode` TEXT NOT NULL,
                        `marketplaceName` TEXT NOT NULL,
                        `productTitle` TEXT NOT NULL,
                        `eligibleForOwnerCountry` INTEGER NOT NULL,
                        `sanctionsCleared` INTEGER NOT NULL,
                        `gdprApplicable` INTEGER NOT NULL,
                        `vatOrSalesTaxNote` TEXT NOT NULL,
                        `licenseType` TEXT NOT NULL,
                        `copyrightCleared` INTEGER NOT NULL,
                        `requiresOwnerLegalApproval` INTEGER NOT NULL,
                        `ownerApproved` INTEGER NOT NULL,
                        `summary` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`auditId`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_v4_global_compliance_audits_targetCountryCode` ON `v4_global_compliance_audits` (`targetCountryCode`)")
            }
        }

        @Volatile
        private var instance: NovaDatabase? = null

        fun getInstance(context: Context): NovaDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    NovaDatabase::class.java,
                    DB_NAME,
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
