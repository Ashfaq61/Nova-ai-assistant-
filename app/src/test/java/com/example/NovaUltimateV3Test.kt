package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppPreferencesStore
import com.example.data.local.AutonomyLevel
import com.example.data.local.DatabaseBackupManager
import com.example.data.local.ResearchCredentialsStore
import com.example.data.local.SecretRedactor
import com.example.data.local.db.NovaDatabase
import com.example.data.local.db.PlatformRegistryEntity
import com.example.data.remote.GitHubAndHuggingFaceExplorerService
import com.example.domain.AiProviderId
import com.example.domain.Company26AgentCoordinator
import com.example.domain.CompanyAgentRole
import com.example.domain.EmergencyStopException
import com.example.domain.MultiProviderAiRouter
import com.example.domain.ProductFactoryAndCommerceEngine
import com.example.domain.UniversalBusinessEngine
import com.example.ui.BusinessEmpireUiState
import com.example.ui.BusinessEmpireViewModel
import com.example.ui.screens.empire.BusinessCommandCenterScreen
import com.example.ui.theme.NovaEarningTheme
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.InetSocketAddress
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-420dpi")
class NovaUltimateV3Test {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: NovaDatabase
    private lateinit var server: HttpServer
    private lateinit var baseUrl: String
    private lateinit var httpClient: OkHttpClient

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, NovaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        httpClient = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .build()
        server = HttpServer.create(InetSocketAddress(0), 0)
        server.start()
        baseUrl = "http://127.0.0.1:${server.address.port}"
    }

    @After
    fun tearDown() {
        server.stop(0)
        db.close()
    }

    @Test
    fun roomMigration2To3_preservesExistingV2RowsAndCreatesV3Tables() = runTest {
        val dbFile = File(context.cacheDir, "mig_v2_to_v3_test.db").apply { delete() }
        SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { sdb ->
            sdb.execSQL(
                "CREATE TABLE IF NOT EXISTS `platform_registry` (`platformId` TEXT NOT NULL PRIMARY KEY, `userId` TEXT NOT NULL, `platformName` TEXT NOT NULL, `normalizedName` TEXT NOT NULL, `officialUrl` TEXT NOT NULL, `normalizedUrl` TEXT NOT NULL, `category` TEXT NOT NULL, `description` TEXT NOT NULL, `earningMethod` TEXT NOT NULL, `supportedCountries` TEXT NOT NULL, `pakistanAvailable` INTEGER NOT NULL, `registrationUrl` TEXT NOT NULL, `paymentMethods` TEXT NOT NULL, `minimumWithdrawal` TEXT NOT NULL, `requiredSkills` TEXT NOT NULL, `registrationRequirements` TEXT NOT NULL, `fees` TEXT NOT NULL, `automationPolicy` TEXT NOT NULL, `automationCapability` TEXT NOT NULL, `apiAvailable` INTEGER NOT NULL, `automatedWorkAllowed` INTEGER NOT NULL, `sourceType` TEXT NOT NULL, `sourceUrl` TEXT NOT NULL, `discoveryDate` TEXT NOT NULL, `lastVerified` TEXT NOT NULL, `verificationStatus` TEXT NOT NULL, `riskLevel` TEXT NOT NULL, `platformStatus` TEXT NOT NULL, `androidAppLink` TEXT, `availableTasks` TEXT NOT NULL, `freeStatus` TEXT NOT NULL, `zeroJoiningFee` INTEGER NOT NULL, `noDepositRequired` INTEGER NOT NULL, `estimatedTaskTime` TEXT NOT NULL, `advertisedReward` TEXT NOT NULL, `actualPaymentEvidence` TEXT NOT NULL, `accountRestrictions` TEXT NOT NULL, `riskScore` INTEGER NOT NULL, `opportunityScore` INTEGER NOT NULL, `approvalStatus` TEXT NOT NULL, `rejectionReason` TEXT, `researchSourceLinks` TEXT NOT NULL, `urduSummary` TEXT NOT NULL, `updatedAtMs` INTEGER NOT NULL)",
            )
            sdb.execSQL("INSERT INTO `platform_registry` (`platformId`, `userId`, `platformName`, `normalizedName`, `officialUrl`, `normalizedUrl`, `category`, `description`, `earningMethod`, `supportedCountries`, `pakistanAvailable`, `registrationUrl`, `paymentMethods`, `minimumWithdrawal`, `requiredSkills`, `registrationRequirements`, `fees`, `automationPolicy`, `automationCapability`, `apiAvailable`, `automatedWorkAllowed`, `sourceType`, `sourceUrl`, `discoveryDate`, `lastVerified`, `verificationStatus`, `riskLevel`, `platformStatus`, `androidAppLink`, `availableTasks`, `freeStatus`, `zeroJoiningFee`, `noDepositRequired`, `estimatedTaskTime`, `advertisedReward`, `actualPaymentEvidence`, `accountRestrictions`, `riskScore`, `opportunityScore`, `approvalStatus`, `rejectionReason`, `researchSourceLinks`, `urduSummary`, `updatedAtMs`) VALUES ('p_v2_keep', 'u1', 'Alignerr', 'alignerr', 'https://alignerr.com', 'alignerr.com', 'AI', 'd', 'm', 'PK', 1, '', 'PayPal', '$10', '', '', 'Free', '', 'MANAGED', 0, 0, 'WEB', '', '', '', 'VERIFIED', 'LOW', 'VERIFIED', NULL, '', 'FREE', 1, 1, '', '', '', '', 10, 90, 'APPROVED', NULL, '', 'Urdu', 123)")
            sdb.execSQL("CREATE TABLE IF NOT EXISTS `search_history` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `cycleId` TEXT NOT NULL, `query` TEXT NOT NULL, `source` TEXT NOT NULL, `searchDateMs` INTEGER NOT NULL, `resultUrl` TEXT NOT NULL, `extractedInfo` TEXT NOT NULL, `verificationStatus` TEXT NOT NULL, `error` TEXT NOT NULL)")
            sdb.execSQL("CREATE TABLE IF NOT EXISTS `telegram_sources` (`sourceId` TEXT NOT NULL PRIMARY KEY, `channelHandleOrId` TEXT NOT NULL, `displayName` TEXT NOT NULL, `sourceType` TEXT NOT NULL, `connectionState` TEXT NOT NULL, `lastSyncMs` INTEGER NOT NULL, `lastMessageDate` TEXT NOT NULL, `lastMessageExcerpt` TEXT NOT NULL, `lastError` TEXT NOT NULL, `postsFetchedCount` INTEGER NOT NULL)")
            sdb.execSQL("CREATE TABLE IF NOT EXISTS `telegram_posts` (`postId` TEXT NOT NULL PRIMARY KEY, `sourceHandle` TEXT NOT NULL, `originalPostUrl` TEXT NOT NULL, `messageDate` TEXT NOT NULL, `textContent` TEXT NOT NULL, `extractedLinks` TEXT NOT NULL, `mediaInfo` TEXT NOT NULL, `documentInfo` TEXT NOT NULL, `extractedPlatformName` TEXT NOT NULL, `processed` INTEGER NOT NULL, `fetchedAtMs` INTEGER NOT NULL)")
            sdb.execSQL("CREATE TABLE IF NOT EXISTS `youtube_findings` (`id` TEXT NOT NULL PRIMARY KEY, `userId` TEXT NOT NULL, `videoTitle` TEXT NOT NULL, `channelName` TEXT NOT NULL, `videoUrl` TEXT NOT NULL, `publishDate` TEXT NOT NULL, `descriptionLinks` TEXT NOT NULL, `mentionedPlatforms` TEXT NOT NULL, `platformName` TEXT NOT NULL, `officialWebsite` TEXT NOT NULL, `registrationRequirements` TEXT NOT NULL, `tasksAndPaymentConditions` TEXT NOT NULL, `claimsNeedingVerification` TEXT NOT NULL, `urduExplanation` TEXT NOT NULL, `verificationStatus` TEXT NOT NULL, `transcriptAnalyzed` INTEGER NOT NULL, `createdAtMs` INTEGER NOT NULL)")
            sdb.execSQL("CREATE TABLE IF NOT EXISTS `work_tasks` (`id` TEXT NOT NULL PRIMARY KEY, `userId` TEXT NOT NULL, `platformId` TEXT NOT NULL, `platformName` TEXT NOT NULL, `taskTitle` TEXT NOT NULL, `taskType` TEXT NOT NULL, `priority` TEXT NOT NULL, `taskInstructions` TEXT NOT NULL, `executionMode` TEXT NOT NULL, `status` TEXT NOT NULL, `aiPrepOutput` TEXT NOT NULL, `verifiedRewardUsd` REAL NOT NULL, `startTimeMs` INTEGER NOT NULL, `completionTimeMs` INTEGER NOT NULL, `retryCount` INTEGER NOT NULL, `errorDetails` TEXT, `verificationResult` TEXT, `failureReason` TEXT, `updatedAtMs` INTEGER NOT NULL)")
            sdb.execSQL("CREATE TABLE IF NOT EXISTS `research_logs` (`id` TEXT NOT NULL PRIMARY KEY, `userId` TEXT NOT NULL, `cyclePhase` TEXT NOT NULL, `queriesUsed` TEXT NOT NULL, `newPlatformsCount` INTEGER NOT NULL, `freePlatformsCount` INTEGER NOT NULL, `rejectedScamsCount` INTEGER NOT NULL, `availableTasksCount` INTEGER NOT NULL, `completedTasksCount` INTEGER NOT NULL, `verifiedEarningsUsd` REAL NOT NULL, `pendingApprovalsCount` INTEGER NOT NULL, `searchJobsCompleted` INTEGER NOT NULL, `searchFailuresCount` INTEGER NOT NULL, `telegramPostsProcessed` INTEGER NOT NULL, `executedAtMs` INTEGER NOT NULL, `errorNotes` TEXT NOT NULL, `urduDailySummary` TEXT NOT NULL, `selfImprovementNotes` TEXT NOT NULL)")
            sdb.execSQL("CREATE TABLE IF NOT EXISTS `chat_messages` (`id` TEXT NOT NULL PRIMARY KEY, `threadId` TEXT NOT NULL, `role` TEXT NOT NULL, `content` TEXT NOT NULL, `language` TEXT NOT NULL, `toolUsed` TEXT NOT NULL, `requiresApproval` INTEGER NOT NULL, `approvalStatus` TEXT NOT NULL, `proposedActionJson` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL)")
            sdb.execSQL("CREATE TABLE IF NOT EXISTS `ai_memories` (`id` TEXT NOT NULL PRIMARY KEY, `category` TEXT NOT NULL, `memoryKey` TEXT NOT NULL, `memoryValue` TEXT NOT NULL, `isPinned` INTEGER NOT NULL, `isActive` INTEGER NOT NULL, `source` TEXT NOT NULL, `updatedAtMs` INTEGER NOT NULL)")
            sdb.execSQL("CREATE TABLE IF NOT EXISTS `agent_tasks` (`taskId` TEXT NOT NULL PRIMARY KEY, `goalId` TEXT NOT NULL, `assignedAgent` TEXT NOT NULL, `delegatedBy` TEXT NOT NULL, `title` TEXT NOT NULL, `inputPayload` TEXT NOT NULL, `status` TEXT NOT NULL, `retryCount` INTEGER NOT NULL, `resultSummary` TEXT NOT NULL, `verificationPassed` INTEGER NOT NULL, `verificationNotes` TEXT NOT NULL, `requiresApproval` INTEGER NOT NULL, `approvedByUser` INTEGER NOT NULL, `errorDetails` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL)")
            sdb.execSQL("CREATE TABLE IF NOT EXISTS `agent_handoff_logs` (`id` TEXT NOT NULL PRIMARY KEY, `goalId` TEXT NOT NULL, `fromAgent` TEXT NOT NULL, `toAgent` TEXT NOT NULL, `message` TEXT NOT NULL, `status` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL)")
            sdb.execSQL("CREATE TABLE IF NOT EXISTS `installed_tools` (`toolId` TEXT NOT NULL PRIMARY KEY, `displayName` TEXT NOT NULL, `category` TEXT NOT NULL, `installed` INTEGER NOT NULL, `installedVersion` TEXT NOT NULL, `lastCheckStatus` TEXT NOT NULL, `lastCheckDetails` TEXT NOT NULL, `updatedAtMs` INTEGER NOT NULL)")
            sdb.execSQL("CREATE INDEX IF NOT EXISTS `index_platform_registry_normalizedUrl` ON `platform_registry` (`normalizedUrl`)")
            sdb.execSQL("CREATE INDEX IF NOT EXISTS `index_platform_registry_normalizedName` ON `platform_registry` (`normalizedName`)")
            sdb.execSQL("CREATE INDEX IF NOT EXISTS `index_platform_registry_platformStatus` ON `platform_registry` (`platformStatus`)")
            sdb.execSQL("CREATE INDEX IF NOT EXISTS `index_telegram_posts_sourceHandle` ON `telegram_posts` (`sourceHandle`)")
            sdb.execSQL("CREATE INDEX IF NOT EXISTS `index_telegram_posts_fetchedAtMs` ON `telegram_posts` (`fetchedAtMs`)")
            sdb.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_messages_threadId` ON `chat_messages` (`threadId`)")
            sdb.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_messages_createdAtMs` ON `chat_messages` (`createdAtMs`)")
            sdb.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_memories_memoryKey` ON `ai_memories` (`memoryKey`)")
            sdb.execSQL("CREATE INDEX IF NOT EXISTS `index_agent_tasks_goalId` ON `agent_tasks` (`goalId`)")
            sdb.execSQL("CREATE INDEX IF NOT EXISTS `index_agent_tasks_status` ON `agent_tasks` (`status`)")
            sdb.execSQL("CREATE INDEX IF NOT EXISTS `index_agent_handoff_logs_goalId` ON `agent_handoff_logs` (`goalId`)")
            sdb.execSQL("PRAGMA user_version = 2")
        }

        val migratedDb = Room.databaseBuilder(context, NovaDatabase::class.java, dbFile.absolutePath)
            .addMigrations(NovaDatabase.MIGRATION_1_2, NovaDatabase.MIGRATION_2_3, NovaDatabase.MIGRATION_3_4)
            .allowMainThreadQueries()
            .build()

        val preserved = migratedDb.platformDao().findById("p_v2_keep")
        assertEquals("Alignerr", preserved?.platformName)
        assertTrue(migratedDb.businessV3Dao().getCompanyAgentsOnce().isEmpty())
        migratedDb.close()
        dbFile.delete()
    }

    @Test
    fun multiProviderRouter_fallsBackOnFailure_tracksTokens_andEnforcesEmergencyStop() = runTest {
        server.createContext("/openrouter/chat/completions") { ex ->
            sendJson(ex, 500, """{"error":{"message":"sk-secretkey1234567890 upstream error"}}""")
        }
        server.createContext("/groq/chat/completions") { ex ->
            sendJson(ex, 200, """{"choices":[{"message":{"content":"Groq fallback response OK"}}],"usage":{"total_tokens":120}}""")
        }

        val prefsStore = AppPreferencesStore(context)
        val credsStore = ResearchCredentialsStore(context)
        clearAiAndCommerceCredentials(credsStore)
        prefsStore.setEmergencyStopActive(false)
        prefsStore.setSelectedAiProviderId("OPENROUTER")
        prefsStore.setFallbackProvidersEnabled(true)
        prefsStore.setMonthlyAiSpendLimitUsd(25.0)
        credsStore.saveAiProviderCredentials(
            openRouterKey = "sk-secretkey1234567890",
            groqKey = "gsk_test_groq_1234567890",
        )

        val router = MultiProviderAiRouter(
            context = context,
            database = db,
            credentialsStore = credsStore,
            preferencesStore = prefsStore,
            httpClient = httpClient,
            openRouterBaseUrlOverride = "$baseUrl/openrouter",
            groqBaseUrlOverride = "$baseUrl/groq",
        )
        val res = router.generateTextWithFallback("Hello")
        assertTrue(res.isSuccess)
        val payload = res.getOrThrow()
        assertEquals(AiProviderId.GROQ, payload.providerUsed)
        assertEquals(1, payload.fallbackAttempts.size)
        assertFalse(payload.fallbackAttempts.first().contains("sk-secretkey1234567890"))
        assertTrue(payload.fallbackAttempts.first().contains("[REDACTED]"))

        // Verify Emergency Stop halts AI calls
        prefsStore.setEmergencyStopActive(true)
        val blocked = router.generateTextWithFallback("Should fail")
        assertTrue(blocked.isFailure)
        assertTrue(blocked.exceptionOrNull() is EmergencyStopException)
        prefsStore.setEmergencyStopActive(false)
    }

    @Test
    fun gitHubAndHuggingFaceExplorers_parseLiveJsonIntoRoom() = runTest {
        server.createContext("/repos/") { ex ->
            val path = ex.requestURI.path
            if (path.endsWith("/releases/latest")) {
                sendJson(ex, 200, """{"tag_name":"v1.9.0"}""")
            } else {
                val repoName = path.removePrefix("/repos/")
                sendJson(
                    ex,
                    200,
                    """{"full_name":"$repoName","name":"$repoName","description":"Production agent repo","stargazers_count":28400,"forks_count":3100,"language":"Python","default_branch":"main","open_issues_count":42,"archived":false,"html_url":"https://github.com/$repoName","license":{"spdx_id":"MIT"}}""",
                )
            }
        }
        server.createContext("/search/repositories") { ex ->
            sendJson(ex, 200, """{"items":[{"full_name":"trending/agent-kit","name":"agent-kit","description":"Trending","stargazers_count":9900,"forks_count":800,"language":"Kotlin","default_branch":"main","html_url":"https://github.com/trending/agent-kit","license":{"spdx_id":"Apache-2.0"}}]}""")
        }
        server.createContext("/api/models") { ex ->
            val path = ex.requestURI.path
            if (path == "/api/models") {
                sendJson(ex, 200, """[{"id":"Qwen/Qwen3-Coder-30B-A3B-Instruct","downloads":450000,"likes":920,"pipeline_tag":"text-generation","tags":["license:apache-2.0"],"gated":false}]""")
            } else {
                val id = path.removePrefix("/api/models/")
                sendJson(ex, 200, """{"id":"$id","downloads":120000,"likes":410,"pipeline_tag":"text-generation","tags":["license:mit"],"gated":false,"inference":"warm"}""")
            }
        }

        val explorer = GitHubAndHuggingFaceExplorerService(
            context = context,
            database = db,
            httpClient = httpClient,
            githubApiBaseUrl = baseUrl,
            hfApiBaseUrl = baseUrl,
        )
        val ghRes = explorer.syncCuratedAndTrendingGitHubRepos("agent")
        assertTrue(ghRes.isSuccess)
        val repos = db.businessV3Dao().getGitHubReposOnce()
        assertTrue(repos.any { it.fullName == "crewaiinc/crewai" && it.stars == 28400 && it.latestReleaseTag == "v1.9.0" })
        assertTrue(repos.any { it.fullName == "paperclipai/paperclip" })
        assertTrue(repos.any { it.fullName == "trending/agent-kit" })

        val hfRes = explorer.syncCuratedAndTrendingHfModels("qwen3")
        assertTrue(hfRes.isSuccess)
        val models = db.businessV3Dao().getHuggingFaceModelsOnce()
        assertTrue(models.any { it.modelId == "Qwen/Qwen3-Coder-30B-A3B-Instruct" && it.downloads == 450000L })
        assertTrue(models.any { it.modelId == "deepseek-ai/DeepSeek-R1" })
    }

    @Test
    fun company26Agents_registersAll26Roles_respectsAutonomyGates_andEmergencyStop() = runTest {
        val prefs = AppPreferencesStore(context)
        clearAiAndCommerceCredentials(ResearchCredentialsStore(context))
        prefs.setEmergencyStopActive(false)
        prefs.setSelectedAiProviderId("AUTO")
        prefs.setMonthlyAiSpendLimitUsd(25.0)
        prefs.setAutonomyLevel(AutonomyLevel.LEVEL_1_SUPERVISED)

        val coordinator = Company26AgentCoordinator(context, db, prefs)
        coordinator.ensureAll26AgentsRegistered()
        val roster = db.businessV3Dao().getCompanyAgentsOnce()
        assertEquals(26, roster.size)

        val mission = coordinator.runCeoCompanyMission(
            objective = "Launch Python Lead Kit",
            selectedRoles = listOf(CompanyAgentRole.CEO, CompanyAgentRole.MARKETPLACE_MANAGER, CompanyAgentRole.CFO_AGENT),
        )
        assertTrue(mission.isSuccess)
        val tasks = mission.getOrThrow()
        assertTrue(tasks.any { it.assignedAgent == CompanyAgentRole.CEO.displayName && it.status == "COMPLETED" })
        assertTrue(tasks.any { it.assignedAgent == CompanyAgentRole.MARKETPLACE_MANAGER.displayName && it.status == "AWAITING_APPROVAL" })

        val pendingTask = tasks.first { it.status == "AWAITING_APPROVAL" }
        val approved = coordinator.approveAndRunPendingV3Task(pendingTask.taskId, true).getOrThrow()
        assertEquals("COMPLETED", approved.status)

        coordinator.triggerEmergencyStop()
        assertTrue(prefs.getPreferences().emergencyStopActive)
        val haltedRoster = db.businessV3Dao().getCompanyAgentsOnce()
        assertTrue(haltedRoster.all { it.status == "STOPPED" })
        val blockedMission = coordinator.runCeoCompanyMission("Blocked goal")
        assertTrue(blockedMission.isFailure)
        coordinator.clearEmergencyStop()
    }

    @Test
    fun productFactory_andPaymentEngine_generatesRealFiles_publishesGumroad_andTracksNetProfit() = runTest {
        server.createContext("/v2/user") { ex -> sendJson(ex, 200, """{"success":true,"user":{"name":"Nova"}}""") }
        server.createContext("/v2/products") { ex ->
            sendJson(ex, 200, """{"success":true,"product":{"short_url":"https://gum.co/novakit"}}""")
        }
        server.createContext("/v1/balance") { ex -> sendJson(ex, 200, """{"available":[{"amount":0,"currency":"usd"}]}""") }
        server.createContext("/v1/oauth2/token") { ex -> sendJson(ex, 200, """{"app_id":"PP-SANDBOX-1","access_token":"tok"}""") }

        val creds = ResearchCredentialsStore(context)
        creds.saveCommerceCredentials(
            gumroadToken = "gum_tok_123",
            stripeKey = "sk_test_123456",
            payPalClientId = "pp_id",
            payPalSecret = "pp_sec",
            payPalSandboxMode = true,
        )

        val engine = ProductFactoryAndCommerceEngine(
            context = context,
            database = db,
            credentialsStore = creds,
            httpClient = httpClient,
            gumroadBaseUrl = baseUrl,
            stripeBaseUrl = baseUrl,
            payPalSandboxBaseUrl = baseUrl,
        )

        val built = engine.createAndBuildProductPackage(
            title = "Nova Lead Kit",
            category = "Digital Product",
            priceUsd = 29.0,
            targetPlatform = "Gumroad",
        ).getOrThrow()
        assertTrue(built.qaPassed)
        assertEquals(5, built.createdFiles.size)
        assertTrue(built.createdFiles.all { it.exists() && it.length() > 20 })

        val published = engine.publishOrExportProduct(built.product.productId, ownerApproved = true).getOrThrow()
        assertEquals("PUBLISHED_LIVE", published.listingStatus)
        assertEquals("https://gum.co/novakit", published.listingUrl)

        val stripeOrder = engine.verifyPaymentGatewayOrRecordSandboxOrder("STRIPE", built.product.productId, "Nova Lead Kit", 29.0).getOrThrow()
        assertEquals("SANDBOX_VERIFIED", stripeOrder.paymentMode)
        val ppOrder = engine.verifyPaymentGatewayOrRecordSandboxOrder("PAYPAL", built.product.productId, "Nova Lead Kit", 19.0).getOrThrow()
        assertEquals("SANDBOX_VERIFIED", ppOrder.paymentMode)

        engine.recordVerifiedRefund(ppOrder.orderId).getOrThrow()
        val summary = engine.computeFinanceSummary(db.businessV3Dao().getFinancialOrdersOnce(), aiSpendUsd = 0.50)
        assertTrue(summary.totalGrossUsd > 0.0)
        assertTrue(summary.totalRefundsUsd == 19.0)
        assertEquals(0, summary.liveVerifiedOrdersCount)
    }

    @Test
    fun universalBusinessEngine_opportunities_crm_support_browser_andBackupV3() = runTest {
        server.createContext("/api/remote-jobs") { ex ->
            sendJson(ex, 200, """{"jobs":[{"id":501,"title":"Remote Python Automation","company_name":"Acme","candidate_required_location":"Worldwide","url":"https://remotive.com/job/501","salary":"$50/hr","description":"Build automation"}]}""")
        }
        server.createContext("/api") { ex ->
            sendJson(ex, 200, """[{"id":"101","position":"AI Workflow Dev","company":"Beta","location":"Pakistan / Remote","url":"https://remoteok.com/101"}]""")
        }
        server.createContext("/ok-page") { ex ->
            val html = "<html><head><title>GitHub Agent Docs</title></head><body>Hello</body></html>"
            ex.responseHeaders.add("Content-Type", "text/html")
            ex.sendResponseHeaders(200, html.length.toLong())
            ex.responseBody.use { it.write(html.toByteArray()) }
        }
        server.createContext("/captcha-page") { ex ->
            val html = "<html><head><title>Just a moment</title></head><body>Please verify you are human cf-challenge</body></html>"
            ex.responseHeaders.add("Content-Type", "text/html")
            ex.sendResponseHeaders(403, html.length.toLong())
            ex.responseBody.use { it.write(html.toByteArray()) }
        }

        val biz = UniversalBusinessEngine(
            context = context,
            database = db,
            httpClient = httpClient,
            remoteOkBaseUrl = baseUrl,
            remotiveBaseUrl = baseUrl,
        )
        val (oppsCount, jobsCount) = biz.discoverLiveOpportunitiesAndFreelanceLeads().getOrThrow()
        assertTrue(oppsCount >= 1 && jobsCount >= 1)

        val scamOpp = biz.addCustomOpportunity("K", "Other", "Guaranteed $1000 Crypto Registration Fee", "Pay to join now", 50.0, true)
        assertEquals("REJECTED", scamOpp.status)

        val firstJob = db.businessV3Dao().getFreelanceJobsOnce().first()
        val drafted = biz.draftProposalForFreelanceJob(firstJob.jobId).getOrThrow()
        assertEquals("AWAITING_SEND_APPROVAL", drafted.status)

        val noConsentLead = biz.addCrmLeadWithComplianceDraft("Bob", "Corp", "bob@example.com", "Scraped", consentGranted = false)
        assertTrue(noConsentLead.outreachDraft.contains("BLOCKED BY PRIVACY GUARD"))

        val refundTicket = biz.createAndResolveSupportTicket("Ali", "Email", "Refund Request", "Please refund my order")
        assertEquals("ESCALATED", refundTicket.status)

        val blockedUrl = biz.inspectAllowlistedUrl("https://untrusted-spam-domain.xyz/login")
        assertTrue(blockedUrl.isFailure)

        val backupMgr = DatabaseBackupManager(context, db)
        val (json, stats) = backupMgr.exportToJson().getOrThrow()
        assertEquals(3, stats.schemaVersion)
        assertTrue(json.contains("v3Opportunities"))
        assertTrue(SecretRedactor.redact("Bearer ghp_abcdefghijklmnopqrstuv").contains("[REDACTED]"))
    }

    @Test
    fun businessCommandCenterUi_rendersTabsAndTriggersEmergencyStop() {
        val vm = BusinessEmpireViewModel(context)
        composeRule.setContent {
            NovaEarningTheme(darkTheme = true) {
                BusinessCommandCenterScreen(
                    state = BusinessEmpireUiState(),
                    viewModel = vm,
                )
            }
        }
        composeRule.onNodeWithText("NOVA GLOBAL V4 EMPIRE", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("empire_emergency_stop_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("empire_tab_2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("empire_run_ceo_mission_btn").assertIsDisplayed()
    }

    private suspend fun clearAiAndCommerceCredentials(credsStore: ResearchCredentialsStore) {
        credsStore.saveExtendedCredentials(geminiApiKey = "")
        credsStore.saveAiProviderCredentials(
            openAiKey = "",
            openRouterKey = "",
            groqKey = "",
            huggingFaceToken = "",
            deepSeekKey = "",
            ollamaBaseUrl = "http://127.0.0.1:11434",
        )
        credsStore.saveCommerceCredentials(
            gumroadToken = "",
            lemonSqueezyKey = "",
            lemonSqueezyStoreId = "",
            stripeKey = "",
            payPalClientId = "",
            payPalSecret = "",
        )
    }

    private fun sendJson(ex: HttpExchange, code: Int, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        ex.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
        ex.sendResponseHeaders(code, bytes.size.toLong())
        ex.responseBody.use { it.write(bytes) }
    }
}
