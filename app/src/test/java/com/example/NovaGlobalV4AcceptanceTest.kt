package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppPreferencesStore
import com.example.data.local.ResearchCredentialsStore
import com.example.data.local.db.NovaDatabase
import com.example.domain.GlobalAiProductType
import com.example.domain.GlobalComplianceAndSupportEngine
import com.example.domain.GlobalCurrencyAndPricingEngine
import com.example.domain.GlobalLocalizationAndSeoEngine
import com.example.domain.GlobalMarketplaceCatalogEngine
import com.example.domain.GlobalPaymentAndLedgerEngine
import com.example.domain.MissingCredentialsException
import com.example.domain.MultiProviderAiRouter
import com.example.domain.ProductFactoryAndCommerceEngine
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.InetSocketAddress
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NovaGlobalV4AcceptanceTest {

    private lateinit var context: Context
    private lateinit var db: NovaDatabase
    private lateinit var creds: ResearchCredentialsStore
    private lateinit var prefs: AppPreferencesStore
    private lateinit var httpClient: OkHttpClient

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, NovaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        creds = ResearchCredentialsStore(context)
        prefs = AppPreferencesStore(context)
        httpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun resetState() {
        prefs.setEmergencyStopActive(false)
        prefs.setGlobalSellerProfile("PK", "INDIVIDUAL", "USD")
        creds.saveCommerceCredentials(
            gumroadToken = "",
            lemonSqueezyKey = "",
            lemonSqueezyStoreId = "",
            stripeKey = "",
            payPalClientId = "",
            payPalSecret = "",
            payPalSandboxMode = true,
        )
        creds.saveGlobalCommerceCredentials(
            payhipKey = "",
            kofiToken = "",
            shopifyDomain = "",
            shopifyToken = "",
            wooStoreUrl = "",
            wooKey = "",
            wooSecret = "",
            itchIoKey = "",
            wiseToken = "",
            payoneerEmail = "",
            etsyKey = "",
        )
    }

    @Test
    fun v4Test01_globalMarketplaceCatalog34PlatformsAndCountryEligibility() = runTest {
        resetState()
        val catalog = GlobalMarketplaceCatalogEngine(context, db, creds, prefs, httpClient)
        val pkIndividual = catalog.syncCatalogForOwnerProfile()
        assertEquals(34, pkIndividual.size)
        // Zero fake connections on unconfigured keys
        assertEquals(0, pkIndividual.count { it.connectionStatus == "CONNECTED_VERIFIED" })

        val etsyPk = pkIndividual.first { it.marketplaceId == "etsy" }
        assertFalse(etsyPk.ownerCountryEligible)
        val gumroadPk = pkIndividual.first { it.marketplaceId == "gumroad" }
        assertTrue(gumroadPk.ownerCountryEligible)

        // Switching entity to US_LLC enables foreign-entity marketplaces without faking addresses
        prefs.setGlobalSellerProfile("PK", "US_LLC", "USD")
        val pkLlc = catalog.syncCatalogForOwnerProfile()
        assertTrue(pkLlc.first { it.marketplaceId == "etsy" }.ownerCountryEligible)
        assertTrue(pkLlc.first { it.marketplaceId == "github_marketplace" }.ownerCountryEligible)

        // Sanctioned country blocked across marketplaces
        prefs.setGlobalSellerProfile("KP", "INDIVIDUAL", "USD")
        val sanctioned = catalog.syncCatalogForOwnerProfile()
        assertTrue(sanctioned.none { it.ownerCountryEligible })

        // Unconfigured Shopify API fails honestly with MissingCredentialsException
        val unauthShopify = catalog.verifyPlatformConnection("shopify")
        assertTrue(unauthShopify.exceptionOrNull() is MissingCredentialsException)
    }

    @Test
    fun v4Test02_liveExchangeRatesAndInternationalPricing() = runTest {
        resetState()
        val fxEngine = GlobalCurrencyAndPricingEngine(context, db, httpClient)
        val rates = fxEngine.refreshLiveExchangeRates().getOrThrow()
        assertEquals(12, rates.size)
        val usd = rates.first { it.currencyCode == "USD" }
        val eur = rates.first { it.currencyCode == "EUR" }
        val pkr = rates.first { it.currencyCode == "PKR" }
        assertEquals(1.0, usd.ratePerUsd, 0.001)
        assertTrue("Expected live EUR rate > 0.4, got ${eur.ratePerUsd}", eur.ratePerUsd > 0.4)
        assertTrue("Expected live PKR rate > 100, got ${pkr.ratePerUsd}", pkr.ratePerUsd > 100.0)
        assertTrue(eur.isLiveVerified)

        val dePricing = fxEngine.calculateCountryPricing(29.0, "DE", marketplaceRatePercent = 6.5, settlementCurrency = "USD")
        assertEquals("EUR", dePricing.displayCurrency)
        assertEquals("USD", dePricing.actualSettlementCurrency)
        assertTrue(dePricing.netEstimatedProfitUsd > 0.0)

        val jpPricing = fxEngine.calculateCountryPricing(29.0, "JP", marketplaceRatePercent = 10.0, settlementCurrency = "USD")
        assertEquals("JPY", jpPricing.displayCurrency)
        assertEquals(0.0, jpPricing.regionalLocalizedDisplayPrice % 100.0, 0.001)

        val pkPricing = fxEngine.calculateCountryPricing(29.0, "PK", marketplaceRatePercent = 10.0, settlementCurrency = "USD")
        assertEquals("PKR", pkPricing.displayCurrency)
        assertTrue(pkPricing.pricingStrategyNote.contains("USD"))
    }

    @Test
    fun v4Test03_multilingual10LanguagesSeoAndGlobalProductListingCreation() = runTest {
        resetState()
        val fxEngine = GlobalCurrencyAndPricingEngine(context, db, httpClient)
        val aiRouter = MultiProviderAiRouter(context, db, creds, prefs, httpClient = httpClient)
        val factory = ProductFactoryAndCommerceEngine(context, db, creds, aiRouter, httpClient)
        val locEngine = GlobalLocalizationAndSeoEngine(context, db, aiRouter, fxEngine)
        val complianceEngine = GlobalComplianceAndSupportEngine(
            context, db, prefs, aiRouter,
            GlobalMarketplaceCatalogEngine(context, db, creds, prefs, httpClient),
            factory, locEngine, httpClient,
        )

        val built = complianceEngine.createGlobalProductWithSalesSuite(
            title = "NOVA Global Invoice & Tax Automator",
            productType = GlobalAiProductType.SAAS_SUBSCRIPTION,
            priceUsd = 39.0,
            targetMarketplace = "Lemon Squeezy",
            languages = emptyList(),
        ).getOrThrow()

        val prodDir = File(built.product.artifactDirectory)
        assertTrue(File(prodDir, "PRICING_PLANS.md").exists())
        assertTrue(File(prodDir, "SUPPORT_GUIDE.md").exists())
        assertTrue(File(prodDir, "preview_card.svg").exists())

        val all10 = locEngine.generateAll10LanguagesForProduct(
            productId = built.product.productId,
            productTitle = built.product.title,
            productSummary = built.product.summary,
            basePriceUsd = built.product.priceUsd,
        )
        assertEquals(10, all10.size)
        assertTrue(all10.all { it.requiresHumanLegalReview && !it.legalReviewApproved })
        assertTrue(all10.all { it.seoKeywords.isNotBlank() && it.marketingCampaign.isNotBlank() })
        assertTrue(File(prodDir, "landing_es_ES.html").readText().contains("hreflang=\"es-ES\""))

        val approved = locEngine.approveLegalReviewForListing(all10.first().listingId, true).getOrThrow()
        assertTrue(approved.legalReviewApproved)
        assertEquals("READY_FOR_AUTHORIZED_PUBLISH", approved.publishStatus)

        // Verify International SEO marketing campaigns created
        val seoCampaigns = db.businessV3Dao().getMarketingCampaignsOnce()
        assertTrue(seoCampaigns.any { it.campaignType == "INTERNATIONAL_SEO" })
    }

    @Test
    fun v4Test04_worldwideCustomerDiscovery_support_compliance_and_paymentSandbox() = runTest {
        resetState()
        val fxEngine = GlobalCurrencyAndPricingEngine(context, db, httpClient)
        val aiRouter = MultiProviderAiRouter(context, db, creds, prefs, httpClient = httpClient)
        val catalog = GlobalMarketplaceCatalogEngine(context, db, creds, prefs, httpClient)
        val complianceEngine = GlobalComplianceAndSupportEngine(
            context, db, prefs, aiRouter, catalog,
            ProductFactoryAndCommerceEngine(context, db, creds, aiRouter, httpClient),
            GlobalLocalizationAndSeoEngine(context, db, aiRouter, fxEngine),
            httpClient,
        )

        val opps = complianceEngine.seedAndDiscoverWorldwideMarkets("ai tool").getOrThrow()
        val targetedCountries = opps.map { it.countryCode }.toSet()
        assertTrue(targetedCountries.containsAll(listOf("US", "GB", "DE", "AE", "SA", "PK", "IN", "JP", "SG")))

        // Multilingual support + refund escalation
        val deTicket = complianceEngine.triageMultilingualSupportTicket(
            "Lukas Weber", "DE", "de", "REFUND", "Rückerstattung bitte", "Bitte erstatten Sie meine Bestellung", "INV-1",
        )
        assertTrue(deTicket.escalatedToOwner)
        assertEquals("ESCALATED_TO_OWNER", deTicket.status)
        assertTrue(deTicket.localizedAiReply.isNotBlank())

        val urTicket = complianceEngine.triageMultilingualSupportTicket(
            "Ali Raza", "PK", "ur", "TECHNICAL", "Setup help", "How to run python script?", "",
        )
        assertFalse(urTicket.escalatedToOwner)
        assertEquals("AI_DRAFTED", urTicket.status)

        // International Compliance checks
        val deAudit = complianceEngine.runInternationalComplianceAudit("DE", "lemon_squeezy", "NOVA Copilot")
        assertTrue(deAudit.gdprApplicable)
        assertTrue(deAudit.sanctionsCleared)
        assertTrue(deAudit.vatOrSalesTaxNote.contains("Merchant of Record"))
        assertFalse(deAudit.ownerApproved)
        val signedAudit = complianceEngine.approveComplianceAudit(deAudit.auditId).getOrThrow()
        assertTrue(signedAudit.ownerApproved)

        val blockedAudit = complianceEngine.runInternationalComplianceAudit("KP", "gumroad", "NOVA Copilot")
        assertFalse(blockedAudit.sanctionsCleared)
        assertFalse(blockedAudit.eligibleForOwnerCountry)

        // Payment sandbox & HMAC webhook signature & Worldwide metrics
        val payServer = HttpServer.create(InetSocketAddress(0), 0).apply {
            createContext("/v1/balance") { ex ->
                val b = """{"available":[{"amount":0,"currency":"usd"}]}""".toByteArray()
                ex.sendResponseHeaders(200, b.size.toLong())
                ex.responseBody.use { it.write(b) }
            }
            createContext("/v1/stores") { ex ->
                val b = """{"data":[{"id":"1","attributes":{"name":"NOVA Store","test_mode":true}}]}""".toByteArray()
                ex.sendResponseHeaders(200, b.size.toLong())
                ex.responseBody.use { it.write(b) }
            }
            createContext("/admin/api/2024-10/shop.json") { ex ->
                val b = """{"shop":{"name":"NOVA Global Shopify"}}""".toByteArray()
                ex.sendResponseHeaders(200, b.size.toLong())
                ex.responseBody.use { it.write(b) }
            }
            start()
        }
        try {
            val base = "http://127.0.0.1:${payServer.address.port}"
            creds.saveCommerceCredentials(stripeKey = "sk_test_mock_v4", lemonSqueezyKey = "ls_test_key")
            creds.saveGlobalCommerceCredentials(shopifyDomain = "127.0.0.1:${payServer.address.port}", shopifyToken = "shpat_test")

            val payEngine = GlobalPaymentAndLedgerEngine(
                context, db, prefs, creds, fxEngine, httpClient,
                stripeBaseUrl = base, lemonSqueezyBaseUrl = base,
            )
            // PK individual sees Stripe unavailable directly until foreign entity configured
            val pkProviders = payEngine.evaluatePaymentProvidersForOwner()
            assertFalse(pkProviders.first { it.providerId == "STRIPE" }.availableForOwnerCountry)
            assertTrue(pkProviders.first { it.providerId == "LEMON_SQUEEZY" }.availableForOwnerCountry)

            // Sandbox orders verified across multiple countries & currencies
            val deOrder = payEngine.verifyGatewayAndProcessOrder("LEMON_SQUEEZY", "p1", "Copilot", "Lemon Squeezy", "DE", "de", 29.0, isSubscription = true).getOrThrow()
            val jpOrder = payEngine.verifyGatewayAndProcessOrder("STRIPE", "p1", "Copilot", "Stripe", "JP", "ja", 29.0, isSubscription = false).getOrThrow()
            assertEquals("EUR", deOrder.chargeCurrency)
            assertEquals("JPY", jpOrder.chargeCurrency)
            assertTrue(payEngine.buildInvoiceMarkdown(deOrder).contains(deOrder.invoiceNumber))

            // HMAC-SHA256 webhook verification test (positive & negative)
            val payload = """{"event":"order_created","amount":2900}"""
            val secret = "whsec_nova_test_secret"
            val mac = javax.crypto.Mac.getInstance("HmacSHA256").apply {
                init(javax.crypto.spec.SecretKeySpec(secret.toByteArray(), "HmacSHA256"))
            }
            val validHex = mac.doFinal(payload.toByteArray()).joinToString("") { "%02x".format(it) }
            assertTrue(payEngine.verifyHmacSha256WebhookSignature(payload, secret, validHex))
            assertFalse(payEngine.verifyHmacSha256WebhookSignature(payload, secret, "0000badhash"))

            // Verify Shopify live check via mock
            val verifiedShopify = catalog.verifyPlatformConnection("shopify").getOrThrow()
            assertEquals("CONNECTED_VERIFIED", verifiedShopify.connectionStatus)

            // Refund updates net profit honestly
            payEngine.refundGlobalOrder(jpOrder.orderId).getOrThrow()

            val metrics = payEngine.computeWorldwideMetrics(
                marketplaces = db.globalV4Dao().getGlobalMarketplacesOnce(),
                opportunitiesCount = opps.size,
                publishedProductsCount = 1,
                localizedListingsCount = 10,
                globalOrders = db.globalV4Dao().getGlobalOrdersOnce(),
            )
            assertEquals(14, metrics.totalCountriesTargeted)
            assertEquals(1, metrics.activeSellingCountries) // DE active, JP refunded
            assertEquals(34, metrics.availableMarketplaces)
            assertEquals(1, metrics.connectedMarketplaces)
            assertEquals(2, metrics.internationalOrdersCount)
            assertTrue(metrics.refundsUsd > 0.0)
        } finally {
            payServer.stop(0)
        }
    }

    @Test
    fun v4Test05_databaseMigrationV3ToV4PreservesExistingData() = runTest {
        val dbFile = File(context.cacheDir, "v3_to_v4_mig_test.db").apply { delete() }
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(3) {
                    override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS `platform_registry` (`platformId` TEXT NOT NULL, `userId` TEXT NOT NULL, `platformName` TEXT NOT NULL, `normalizedName` TEXT NOT NULL, `officialUrl` TEXT NOT NULL, `normalizedUrl` TEXT NOT NULL, `category` TEXT NOT NULL, `description` TEXT NOT NULL, `earningMethod` TEXT NOT NULL, `supportedCountries` TEXT NOT NULL, `pakistanAvailable` INTEGER NOT NULL, `registrationUrl` TEXT NOT NULL, `paymentMethods` TEXT NOT NULL, `minimumWithdrawal` TEXT NOT NULL, `requiredSkills` TEXT NOT NULL, `registrationRequirements` TEXT NOT NULL, `fees` TEXT NOT NULL, `automationPolicy` TEXT NOT NULL, `automationCapability` TEXT NOT NULL, `apiAvailable` INTEGER NOT NULL, `automatedWorkAllowed` INTEGER NOT NULL, `sourceType` TEXT NOT NULL, `sourceUrl` TEXT NOT NULL, `discoveryDate` TEXT NOT NULL, `lastVerified` TEXT NOT NULL, `verificationStatus` TEXT NOT NULL, `riskLevel` TEXT NOT NULL, `platformStatus` TEXT NOT NULL, `androidAppLink` TEXT, `availableTasks` TEXT NOT NULL, `freeStatus` TEXT NOT NULL, `zeroJoiningFee` INTEGER NOT NULL, `noDepositRequired` INTEGER NOT NULL, `estimatedTaskTime` TEXT NOT NULL, `advertisedReward` TEXT NOT NULL, `actualPaymentEvidence` TEXT NOT NULL, `accountRestrictions` TEXT NOT NULL, `riskScore` INTEGER NOT NULL, `opportunityScore` INTEGER NOT NULL, `approvalStatus` TEXT NOT NULL, `rejectionReason` TEXT, `researchSourceLinks` TEXT NOT NULL, `urduSummary` TEXT NOT NULL, `updatedAtMs` INTEGER NOT NULL, PRIMARY KEY(`platformId`))")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_platform_registry_normalizedUrl` ON `platform_registry` (`normalizedUrl`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_platform_registry_normalizedName` ON `platform_registry` (`normalizedName`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_platform_registry_platformStatus` ON `platform_registry` (`platformStatus`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `search_history` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `cycleId` TEXT NOT NULL, `query` TEXT NOT NULL, `source` TEXT NOT NULL, `searchDateMs` INTEGER NOT NULL, `resultUrl` TEXT NOT NULL, `extractedInfo` TEXT NOT NULL, `verificationStatus` TEXT NOT NULL, `error` TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `telegram_sources` (`sourceId` TEXT NOT NULL, `channelHandleOrId` TEXT NOT NULL, `displayName` TEXT NOT NULL, `sourceType` TEXT NOT NULL, `connectionState` TEXT NOT NULL, `lastSyncMs` INTEGER NOT NULL, `lastMessageDate` TEXT NOT NULL, `lastMessageExcerpt` TEXT NOT NULL, `lastError` TEXT NOT NULL, `postsFetchedCount` INTEGER NOT NULL, PRIMARY KEY(`sourceId`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `telegram_posts` (`postId` TEXT NOT NULL, `sourceHandle` TEXT NOT NULL, `originalPostUrl` TEXT NOT NULL, `messageDate` TEXT NOT NULL, `textContent` TEXT NOT NULL, `extractedLinks` TEXT NOT NULL, `mediaInfo` TEXT NOT NULL, `documentInfo` TEXT NOT NULL, `extractedPlatformName` TEXT NOT NULL, `processed` INTEGER NOT NULL, `fetchedAtMs` INTEGER NOT NULL, PRIMARY KEY(`postId`))")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_telegram_posts_sourceHandle` ON `telegram_posts` (`sourceHandle`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_telegram_posts_fetchedAtMs` ON `telegram_posts` (`fetchedAtMs`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `youtube_findings` (`id` TEXT NOT NULL, `userId` TEXT NOT NULL, `videoTitle` TEXT NOT NULL, `channelName` TEXT NOT NULL, `videoUrl` TEXT NOT NULL, `publishDate` TEXT NOT NULL, `descriptionLinks` TEXT NOT NULL, `mentionedPlatforms` TEXT NOT NULL, `platformName` TEXT NOT NULL, `officialWebsite` TEXT NOT NULL, `registrationRequirements` TEXT NOT NULL, `tasksAndPaymentConditions` TEXT NOT NULL, `claimsNeedingVerification` TEXT NOT NULL, `urduExplanation` TEXT NOT NULL, `verificationStatus` TEXT NOT NULL, `transcriptAnalyzed` INTEGER NOT NULL, `createdAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `work_tasks` (`id` TEXT NOT NULL, `userId` TEXT NOT NULL, `platformId` TEXT NOT NULL, `platformName` TEXT NOT NULL, `taskTitle` TEXT NOT NULL, `taskType` TEXT NOT NULL, `priority` TEXT NOT NULL, `taskInstructions` TEXT NOT NULL, `executionMode` TEXT NOT NULL, `status` TEXT NOT NULL, `aiPrepOutput` TEXT NOT NULL, `verifiedRewardUsd` REAL NOT NULL, `startTimeMs` INTEGER NOT NULL, `completionTimeMs` INTEGER NOT NULL, `retryCount` INTEGER NOT NULL, `errorDetails` TEXT, `verificationResult` TEXT, `failureReason` TEXT, `updatedAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `research_logs` (`id` TEXT NOT NULL, `userId` TEXT NOT NULL, `cyclePhase` TEXT NOT NULL, `queriesUsed` TEXT NOT NULL, `newPlatformsCount` INTEGER NOT NULL, `freePlatformsCount` INTEGER NOT NULL, `rejectedScamsCount` INTEGER NOT NULL, `availableTasksCount` INTEGER NOT NULL, `completedTasksCount` INTEGER NOT NULL, `verifiedEarningsUsd` REAL NOT NULL, `pendingApprovalsCount` INTEGER NOT NULL, `searchJobsCompleted` INTEGER NOT NULL, `searchFailuresCount` INTEGER NOT NULL, `telegramPostsProcessed` INTEGER NOT NULL, `executedAtMs` INTEGER NOT NULL, `errorNotes` TEXT NOT NULL, `urduDailySummary` TEXT NOT NULL, `selfImprovementNotes` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        NovaDatabase.MIGRATION_1_2.migrate(db)
                        NovaDatabase.MIGRATION_2_3.migrate(db)
                        db.execSQL("INSERT INTO v3_company_agents VALUES ('CEO','CEO Agent','Exec','Lead','IDLE','','PreservedNote',3,150,1000)")
                    }
                    override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                }).build(),
        )
        helper.writableDatabase.close()
        helper.close()

        val upgradedDb = Room.databaseBuilder(context, NovaDatabase::class.java, dbFile.absolutePath)
            .addMigrations(NovaDatabase.MIGRATION_1_2, NovaDatabase.MIGRATION_2_3, NovaDatabase.MIGRATION_3_4)
            .allowMainThreadQueries()
            .build()
        val agents = upgradedDb.businessV3Dao().getCompanyAgentsOnce()
        assertEquals(1, agents.size)
        assertEquals("PreservedNote", agents.first().sharedContextNotes)
        assertEquals(0, upgradedDb.globalV4Dao().getGlobalMarketplacesOnce().size)
        upgradedDb.close()
        dbFile.delete()
    }
}
