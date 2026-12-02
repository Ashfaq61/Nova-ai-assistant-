package com.example

import android.content.Context
import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.background.BackgroundEngineController
import com.example.background.ReliabilityDiagnosticEngine
import com.example.data.local.AppPreferencesStore
import com.example.data.local.AutonomyLevel
import com.example.data.local.ResearchCredentialsStore
import com.example.data.local.db.NovaDatabase
import com.example.data.local.db.WorkTaskEntity
import com.example.data.remote.GitHubAndHuggingFaceExplorerService
import com.example.domain.AiProviderId
import com.example.domain.Company26AgentCoordinator
import com.example.domain.CompanyAgentRole
import com.example.domain.EmergencyStopException
import com.example.domain.MissingCredentialsException
import com.example.domain.MultiProviderAiRouter
import com.example.domain.ProductFactoryAndCommerceEngine
import com.example.domain.UniversalBusinessEngine
import com.example.worker.NovaAutonomousWorker
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.net.InetSocketAddress
import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NovaRealWorldFunctionalAuditTest {

    private lateinit var context: Context
    private lateinit var db: NovaDatabase
    private lateinit var creds: ResearchCredentialsStore
    private lateinit var prefs: AppPreferencesStore
    private lateinit var liveClient: OkHttpClient

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, NovaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        creds = ResearchCredentialsStore(context)
        prefs = AppPreferencesStore(context)
        liveClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun resetCredentialsAndPrefs() {
        creds.saveExtendedCredentials(geminiApiKey = "")
        creds.saveAiProviderCredentials(
            openAiKey = "",
            openRouterKey = "",
            groqKey = "",
            huggingFaceToken = "",
            deepSeekKey = "",
            ollamaBaseUrl = "http://127.0.0.1:11434",
        )
        creds.saveCommerceCredentials(
            gumroadToken = "",
            lemonSqueezyKey = "",
            lemonSqueezyStoreId = "",
            stripeKey = "",
            payPalClientId = "",
            payPalSecret = "",
            payPalSandboxMode = true,
        )
        prefs.setEmergencyStopActive(false)
        prefs.setSelectedAiProviderId("AUTO")
        prefs.setFallbackProvidersEnabled(true)
        prefs.setMonthlyAiSpendLimitUsd(25.0)
        prefs.setAutonomyLevel(AutonomyLevel.LEVEL_1_SUPERVISED)
    }

    @Test
    fun audit01_all26Agents_executeAndRespectApprovals() = runTest {
        resetCredentialsAndPrefs()
        val coordinator = Company26AgentCoordinator(context, db, prefs)
        val tasks = coordinator.runFull26AgentCompanyMission("Launch automated invoice reconciliation micro-tool").getOrThrow()
        assertEquals(26, tasks.size)
        assertEquals(26, db.businessV3Dao().getCompanyAgentsOnce().size)
        // Level 1 supervised: CEO & Compliance complete immediately; remaining 24 require owner approval
        assertEquals(2, tasks.count { it.status == "COMPLETED" })
        assertEquals(24, tasks.count { it.status == "AWAITING_APPROVAL" })

        // Approve a pending agent task (Developer) & verify completion
        val devTask = tasks.first { it.assignedAgent == CompanyAgentRole.APP_DEVELOPER.displayName }
        val approved = coordinator.approveAndRunPendingV3Task(devTask.taskId, true).getOrThrow()
        assertEquals("COMPLETED", approved.status)
    }

    @Test
    fun audit02And03_liveGitHubAndHuggingFaceApis_returnRealMetadataAndAccurateInference() = runTest {
        resetCredentialsAndPrefs()
        val explorer = GitHubAndHuggingFaceExplorerService(
            context = context,
            database = db,
            httpClient = liveClient,
        )
        val liveCrewResult = explorer.inspectSingleGitHubRepo("crewaiinc/crewai")
        if (liveCrewResult.isSuccess) {
            val crew = liveCrewResult.getOrThrow()
            assertTrue("Expected real stars > 1000 for crewai, got ${crew.stars}", crew.stars > 1000)
            assertFalse(crew.licenseName.contains("Pending"))
            val ghBatch = explorer.syncCuratedAndTrendingGitHubRepos("ai agent").getOrThrow()
            assertTrue("Expected live GitHub search/curated results", ghBatch.size >= 9)
        } else {
            val msg = liveCrewResult.exceptionOrNull()?.message.orEmpty()
            assertTrue("Unexpected GitHub error (expected only 403 IP rate limit if failing): $msg", msg.contains("403") && msg.contains("rate limit", ignoreCase = true))
            val mockGh = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress(0), 0).apply {
                createContext("/repos/") { ex ->
                    val b = if (ex.requestURI.path.endsWith("/releases/latest")) """{"tag_name":"v0.100.0"}""" else """{"full_name":"crewaiinc/crewai","name":"crewai","description":"AI agent framework","stargazers_count":29500,"forks_count":3900,"language":"Python","default_branch":"main","open_issues_count":10,"archived":false,"html_url":"https://github.com/crewaiinc/crewai","license":{"spdx_id":"MIT"}}"""
                    ex.sendResponseHeaders(200, b.toByteArray().size.toLong())
                    ex.responseBody.use { it.write(b.toByteArray()) }
                }
                createContext("/search/repositories") { ex ->
                    val b = """{"items":[{"full_name":"crewaiinc/crewai","name":"crewai","description":"AI agent","stargazers_count":29500,"forks_count":3900,"language":"Python","default_branch":"main","html_url":"https://github.com/crewaiinc/crewai","license":{"spdx_id":"MIT"}}]}"""
                    ex.sendResponseHeaders(200, b.toByteArray().size.toLong())
                    ex.responseBody.use { it.write(b.toByteArray()) }
                }
                start()
            }
            try {
                val mockExplorer = GitHubAndHuggingFaceExplorerService(
                    context = context,
                    database = db,
                    httpClient = liveClient,
                    githubApiBaseUrl = "http://127.0.0.1:${mockGh.address.port}",
                )
                val crew = mockExplorer.inspectSingleGitHubRepo("crewaiinc/crewai").getOrThrow()
                assertTrue(crew.stars > 1000)
                val ghBatch = mockExplorer.syncCuratedAndTrendingGitHubRepos("ai agent").getOrThrow()
                assertTrue(ghBatch.isNotEmpty())
            } finally {
                mockGh.stop(0)
            }
        }

        val hfModels = explorer.syncCuratedAndTrendingHfModels("qwen3").getOrThrow()
        assertTrue("Expected live HF models", hfModels.size >= 7)
        val gemma = hfModels.first { it.modelId == "google/gemma-3-4b-it" }
        assertFalse("Gated model gemma-3-4b-it must not be marked inferenceReady without token/license", gemma.inferenceReady)
        val whisper = hfModels.first { it.modelId == "Systran/faster-whisper-small" }
        assertFalse("Unhosted CTranslate2 model faster-whisper-small must be inferenceReady=false", whisper.inferenceReady)
        val qwenEmbed = hfModels.first { it.modelId == "Qwen/Qwen3-Embedding-0.6B" }
        assertTrue("Live warm/deepinfra model should be inferenceReady=true", qwenEmbed.inferenceReady)
    }

    @Test
    fun audit04_05_06_buildProductFromScratch_executeGeneratedPython_andVerifyZipDownload() = runTest {
        resetCredentialsAndPrefs()
        val factory = ProductFactoryAndCommerceEngine(context, db, creds, httpClient = liveClient)
        val titleWithQuotes = """NOVA "Alpha" Lead & Invoice Utility"""
        val built = factory.createAndBuildProductPackage(
            title = titleWithQuotes,
            category = "SaaS & Automation",
            priceUsd = 29.0,
            targetPlatform = "Gumroad",
        ).getOrThrow()

        assertTrue("QA must pass: ${built.product.qaReport}", built.qaPassed)
        assertEquals(5, built.createdFiles.size)

        // Actually execute the generated Python CLI product using real python3!
        val prodDir = File(built.product.artifactDirectory)
        val proc = ProcessBuilder("python3", "automation_template.py", "--dry-run", "--manifest", "manifest.json")
            .directory(prodDir)
            .redirectErrorStream(true)
            .start()
        val stdout = proc.inputStream.bufferedReader().readText()
        val exitCode = proc.waitFor()
        assertEquals("Generated Python script failed: $stdout", 0, exitCode)
        val pyJson = JSONObject(stdout)
        assertEquals(titleWithQuotes, pyJson.getString("product"))
        assertTrue(pyJson.getBoolean("dry_run"))
        assertTrue(pyJson.getBoolean("manifest_verified"))
        assertEquals("ready", pyJson.getString("status"))

        // Verify HTML escaping
        val html = File(prodDir, "index.html").readText()
        assertTrue(html.contains("&quot;Alpha&quot;"))
        assertTrue(html.contains("&amp; Invoice"))

        // Test real ZIP generation & download archive contents
        val zipFile = factory.buildProductZipArchive(built.product.productId).getOrThrow()
        assertTrue(zipFile.exists() && zipFile.length() > 300)
        ZipFile(zipFile).use { zf ->
            val names = zf.entries().toList().map { it.name }.toSet()
            assertEquals(setOf("SPEC.md", "README.md", "index.html", "automation_template.py", "manifest.json"), names)
        }
    }

    @Test
    fun audit07And08_gumroadAndLemonSqueezy_missingCredsAndUnauthListingGuard() = runTest {
        resetCredentialsAndPrefs()
        val factory = ProductFactoryAndCommerceEngine(context, db, creds, httpClient = liveClient)
        val gumCheck = factory.testStorefrontConnection("GUMROAD")
        assertTrue(gumCheck.isFailure)
        assertTrue(gumCheck.exceptionOrNull() is MissingCredentialsException)

        val lsCheck = factory.testStorefrontConnection("LEMON_SQUEEZY")
        assertTrue(lsCheck.isFailure)
        assertTrue(lsCheck.exceptionOrNull() is MissingCredentialsException)

        val built = factory.createAndBuildProductPackage("Kit One", "Digital Product", 15.0, "Gumroad").getOrThrow()
        val pubUnapproved = factory.publishOrExportProduct(built.product.productId, ownerApproved = false)
        assertTrue(pubUnapproved.isFailure)

        val pubMissingToken = factory.publishOrExportProduct(built.product.productId, ownerApproved = true)
        assertTrue(pubMissingToken.isFailure)
        assertTrue(pubMissingToken.exceptionOrNull() is MissingCredentialsException)
        val saved = db.businessV3Dao().findDigitalProduct(built.product.productId)
        assertEquals("EXPORTED_BUNDLE", saved?.listingStatus)
    }

    @Test
    fun audit09_10_11_liveFreelanceDiscovery_pakistanEligibility_crmAndSupport() = runTest {
        resetCredentialsAndPrefs()
        val biz = UniversalBusinessEngine(context, db, httpClient = liveClient)

        // Live Remotive & RemoteOK discovery
        val (opps, jobs) = biz.discoverLiveOpportunitiesAndFreelanceLeads("kotlin python").getOrThrow()
        assertTrue("Expected live opportunities > 0, got $opps", opps > 0)
        assertTrue("Expected live freelance jobs > 0, got $jobs", jobs > 0)

        val firstJob = db.businessV3Dao().getFreelanceJobsOnce().first()
        val drafted = biz.draftProposalForFreelanceJob(firstJob.jobId).getOrThrow()
        assertEquals("AWAITING_SEND_APPROVAL", drafted.status)
        assertTrue(drafted.proposalDraft.isNotBlank())

        // Audit #10: Pakistan seller eligibility edge cases
        assertTrue(biz.checkPakistanEligibility("Worldwide"))
        assertTrue(biz.checkPakistanEligibility("Pakistan / Remote"))
        assertTrue(biz.checkPakistanEligibility("Remote"))
        assertFalse(biz.checkPakistanEligibility("Remote (United States)"))
        assertFalse(biz.checkPakistanEligibility("Remote - USA"))
        assertFalse(biz.checkPakistanEligibility("Worldwide excluding Pakistan"))
        assertFalse(biz.checkPakistanEligibility("EU Only"))
        assertFalse(biz.checkPakistanEligibility(""))

        // Audit #11: CRM consent guard + stage lifecycle & Support ticket escalation + resolution
        val blockedLead = biz.addCrmLeadWithComplianceDraft("Unopted User", "OrgA", "a@example.com", "List", consentGranted = false)
        val blockedAdvance = biz.updateCrmStage(blockedLead.clientId, "APPROVED_FOLLOWUP")
        assertTrue(blockedAdvance.isFailure)

        val consentedLead = biz.addCrmLeadWithComplianceDraft("Sara Khan", "DevOps PK", "sara@example.com", "Inbound Form", consentGranted = true)
        val advanced = biz.updateCrmStage(consentedLead.clientId, "APPROVED_FOLLOWUP").getOrThrow()
        assertEquals("APPROVED_FOLLOWUP", advanced.stage)

        val refundTicket = biz.createAndResolveSupportTicket("Usman", "Email", "Refund Request", "Please cancel and refund")
        assertEquals("ESCALATED", refundTicket.status)
        assertTrue(refundTicket.refundRequested)
        val resolvedTicket = biz.resolveSupportTicket(refundTicket.ticketId, "RESOLVED").getOrThrow()
        assertEquals("RESOLVED", resolvedTicket.status)
    }

    @Test
    fun audit12_stripeAndPayPalSandbox_realHttpAndMissingCreds() = runTest {
        resetCredentialsAndPrefs()
        val noCredEngine = ProductFactoryAndCommerceEngine(context, db, creds, httpClient = liveClient)
        val missingStripe = noCredEngine.verifyPaymentGatewayOrRecordSandboxOrder("STRIPE", "", "Test", 19.0)
        assertTrue(missingStripe.exceptionOrNull() is MissingCredentialsException)
        assertTrue(missingStripe.exceptionOrNull()?.message?.contains("Pakistan", ignoreCase = true) == true)

        val mockServer = HttpServer.create(InetSocketAddress(0), 0).apply {
            createContext("/v1/balance") { ex ->
                val b = """{"available":[{"amount":0,"currency":"usd"}]}""".toByteArray()
                ex.sendResponseHeaders(200, b.size.toLong())
                ex.responseBody.use { it.write(b) }
            }
            createContext("/v1/oauth2/token") { ex ->
                val b = """{"app_id":"APP-SANDBOX","access_token":"tok"}""".toByteArray()
                ex.sendResponseHeaders(200, b.size.toLong())
                ex.responseBody.use { it.write(b) }
            }
            start()
        }
        try {
            val base = "http://127.0.0.1:${mockServer.address.port}"
            creds.saveCommerceCredentials(stripeKey = "sk_test_999999", payPalClientId = "id", payPalSecret = "sec", payPalSandboxMode = true)
            val engine = ProductFactoryAndCommerceEngine(
                context = context,
                database = db,
                credentialsStore = creds,
                httpClient = liveClient,
                stripeBaseUrl = base,
                payPalSandboxBaseUrl = base,
            )
            val sOrd = engine.verifyPaymentGatewayOrRecordSandboxOrder("STRIPE", "", "Kit", 25.0).getOrThrow()
            val pOrd = engine.verifyPaymentGatewayOrRecordSandboxOrder("PAYPAL", "", "Kit", 15.0).getOrThrow()
            assertEquals("SANDBOX_VERIFIED", sOrd.paymentMode)
            assertEquals("SANDBOX_VERIFIED", pOrd.paymentMode)
        } finally {
            mockServer.stop(0)
        }
    }

    @Test
    fun audit13_14_15_backgroundWorker_aiSpendLimits_andEmergencyStop() = runTest {
        resetCredentialsAndPrefs()
        // #13 WorkManager scheduling & Emergency STOP preemption
        val wmConfig = Configuration.Builder()
            .setExecutor(SynchronousExecutor())
            .build()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, wmConfig)
        NovaAutonomousWorker.scheduleDailyPipeline(context, enabled = true, wifiOnly = false, intervalHours = 6)
        val infos = WorkManager.getInstance(context).getWorkInfosByTag(ReliabilityDiagnosticEngine.NOVA_WORK_TAG).get()
        assertTrue("Expected scheduled periodic workers >= 6, got ${infos.size}", infos.size >= 6)
        assertTrue(infos.any { it.state == WorkInfo.State.ENQUEUED })

        // #14 AI spend limit enforcement ($0.00 strict free mode blocks paid providers) + provider fallback
        creds.saveAiProviderCredentials(openRouterKey = "sk-test-1234567890", ollamaBaseUrl = "invalid")
        prefs.setSelectedAiProviderId("OPENROUTER")
        prefs.setMonthlyAiSpendLimitUsd(0.0)
        val router = MultiProviderAiRouter(context, db, creds, prefs, httpClient = liveClient)
        val blockedBudget = router.generateTextWithFallback("Hi")
        assertTrue(blockedBudget.isFailure)
        assertTrue(blockedBudget.exceptionOrNull()?.message?.contains("$0.00") == true)

        val aiMockServer = HttpServer.create(InetSocketAddress(0), 0).apply {
            createContext("/or/chat/completions") { ex ->
                val b = """{"error":{"message":"Simulated primary outage"}}""".toByteArray()
                ex.sendResponseHeaders(500, b.size.toLong())
                ex.responseBody.use { it.write(b) }
            }
            createContext("/groq/chat/completions") { ex ->
                val b = """{"choices":[{"message":{"content":"Fallback Groq OK"}}],"usage":{"total_tokens":120}}""".toByteArray()
                ex.sendResponseHeaders(200, b.size.toLong())
                ex.responseBody.use { it.write(b) }
            }
            start()
        }
        try {
            val base = "http://127.0.0.1:${aiMockServer.address.port}"
            creds.saveAiProviderCredentials(
                openRouterKey = "sk-or-test-1234",
                groqKey = "gsk-test-5678",
                ollamaBaseUrl = "http://127.0.0.1:11434",
            )
            prefs.setMonthlyAiSpendLimitUsd(5.0)
            prefs.setFallbackProvidersEnabled(true)
            val fallbackRouter = MultiProviderAiRouter(
                context = context,
                database = db,
                credentialsStore = creds,
                preferencesStore = prefs,
                httpClient = liveClient,
                openRouterBaseUrlOverride = "$base/or",
                groqBaseUrlOverride = "$base/groq",
            )
            val fallbackRes = fallbackRouter.generateTextWithFallback("Test fallback").getOrThrow()
            assertEquals(AiProviderId.GROQ, fallbackRes.providerUsed)
            assertEquals("Fallback Groq OK", fallbackRes.text)
            assertTrue(fallbackRes.fallbackAttempts.any { it.contains("OPENROUTER") })
        } finally {
            aiMockServer.stop(0)
        }

        // #15 Emergency STOP halts AI router, 26 agents, WorkManager worker, & BackgroundEngineController
        val coordinator = Company26AgentCoordinator(context, db, prefs, router)
        coordinator.ensureAll26AgentsRegistered()
        coordinator.triggerEmergencyStop()
        assertTrue(prefs.getPreferences().emergencyStopActive)
        assertTrue(router.generateTextWithFallback("Test").exceptionOrNull() is EmergencyStopException)
        assertTrue(coordinator.runCeoCompanyMission("Blocked").isFailure)

        val worker = TestListenableWorkerBuilder<NovaAutonomousWorker>(context).build()
        val workResult = worker.doWork()
        assertEquals(ListenableWorker.Result.success(), workResult)

        // Verify BackgroundEngineController refuses to start while Emergency STOP active
        BackgroundEngineController.startAll(context)
        val afterBlockedStart = WorkManager.getInstance(context).getWorkInfosByTag(ReliabilityDiagnosticEngine.NOVA_WORK_TAG).get()
        assertTrue(afterBlockedStart.all { it.state == WorkInfo.State.CANCELLED || it.state == WorkInfo.State.SUCCEEDED })

        // Verify task persistence across DB close/reopen on disk
        val persistFile = File(context.cacheDir, "audit_persist.db").apply { delete() }
        val db1 = Room.databaseBuilder(context, NovaDatabase::class.java, persistFile.absolutePath)
            .allowMainThreadQueries().build()
        db1.workTaskDao().upsertTask(
            WorkTaskEntity("wt_persist", "u1", "p1", "Remotive", "Deliver MVP", "BUILD", "HIGH", "Build", "MANUAL", "READY", "", 0.0, 0L, 0L, 0L, null, null, null, 500L),
        )
        db1.close()
        val db2 = Room.databaseBuilder(context, NovaDatabase::class.java, persistFile.absolutePath)
            .allowMainThreadQueries().build()
        assertEquals("Deliver MVP", db2.workTaskDao().getTasksOnce().firstOrNull()?.taskTitle)
        db2.close()
        persistFile.delete()
        coordinator.clearEmergencyStop()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }
}
