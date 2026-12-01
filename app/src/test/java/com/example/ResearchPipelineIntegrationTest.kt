package com.example

import android.content.Context
import android.util.Log
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.background.BackgroundEngineStateStore
import com.example.background.GlobalEngineMode
import com.example.background.ReliabilityDiagnosticEngine
import com.example.background.ResearchHealthDiagnosticEngine
import com.example.data.local.ResearchCredentialsStore
import com.example.data.local.db.NovaDatabase
import com.example.data.model.ApprovalStatus
import com.example.data.model.AutomationCapability
import com.example.data.model.PlatformLifecycleStatus
import com.example.data.model.RiskClassification
import com.example.data.model.TelegramConnectionState
import com.example.data.model.TelegramSourceRecord
import com.example.data.model.TelegramSourceType
import com.example.data.remote.InternetResearchService
import com.example.data.remote.RawWebDiscovery
import com.example.data.remote.SearchServiceEndpoints
import com.example.data.remote.TelegramIngestionService
import com.example.data.repository.ResearchFirestoreRepository
import com.example.domain.AutonomousCycleOrchestrator
import com.example.domain.PlatformExtractionEngine
import com.example.domain.PlatformVerificationEngine
import com.example.domain.UrlNormalizer
import com.example.worker.NovaAutonomousWorker
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetSocketAddress
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ResearchPipelineIntegrationTest {

    private lateinit var context: Context
    private lateinit var server: HttpServer
    private lateinit var baseUrl: String
    private val remoteOkAttempts = AtomicInteger(0)

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val port = server.address.port
        baseUrl = "http://127.0.0.1:$port"

        // Official landing page for discovered legitimate platform
        server.createContext("/official/alignerr-hub") { ex ->
            val html = """
                <html>
                  <head>
                    <title>Alignerr Hub - Free AI Training Tasks</title>
                    <meta name="description" content="Free AI evaluation and coding review tasks worldwide including Pakistan. Zero joining fee. Payout via Payoneer and Wise. Minimum withdrawal $10."/>
                  </head>
                  <body>
                    <h1>Alignerr Hub</h1>
                    <p>Join free with zero deposit required. Available worldwide including Pakistan. Earn $25/hr writing prompts.</p>
                    <p>Payments supported via Payoneer, Wise, and Stripe. API webhook integration available for approved evaluators.</p>
                    <a href="/official/alignerr-hub/register">Sign Up Free</a>
                    <a href="/terms">Terms of Service</a>
                    <a href="/privacy">Privacy Policy</a>
                  </body>
                </html>
            """.trimIndent()
            sendResponse(ex, 200, "text/html", html)
        }

        // Scam landing page with upfront deposit and APK indicator
        server.createContext("/official/vip-scam") { ex ->
            val html = """
                <html>
                  <head><title>VIP Fast Cash App</title></head>
                  <body>
                    <p>Guaranteed daily income $500! Pay VIP deposit to withdraw your balance. Download fastcash.apk now.</p>
                  </body>
                </html>
            """.trimIndent()
            sendResponse(ex, 200, "text/html", html)
        }

        // RemoteOK JSON (first call returns 503 to verify retry logic, second returns real payload)
        server.createContext("/api/remoteok") { ex ->
            if (remoteOkAttempts.incrementAndGet() == 1) {
                sendResponse(ex, 503, "application/json", """{"error":"busy"}""")
            } else {
                val json = """
                    [
                      {"legal":"ok"},
                      {
                        "position":"AI Evaluation Specialist (Free Remote)",
                        "company":"Alignerr Hub",
                        "location":"Worldwide Pakistan",
                        "url":"$baseUrl/official/alignerr-hub",
                        "tags":["ai","annotation","writing"],
                        "description":"Free remote AI data labeling and prompt evaluation with Payoneer payout."
                      }
                    ]
                """.trimIndent()
                sendResponse(ex, 200, "application/json", json)
            }
        }

        // Remotive JSON
        server.createContext("/api/remotive") { ex ->
            val json = """
                {
                  "jobs": [
                    {
                      "title":"Technical Writer Remote",
                      "company_name":"OpenDocs Studio",
                      "candidate_required_location":"Worldwide",
                      "url":"$baseUrl/official/alignerr-hub",
                      "description":"Zero fee remote technical writing microtasks with Wise payout."
                    }
                  ]
                }
            """.trimIndent()
            sendResponse(ex, 200, "application/json", json)
        }

        // Arbeitnow JSON
        server.createContext("/api/arbeitnow") { ex ->
            sendResponse(ex, 200, "application/json", """{"data":[]}""")
        }

        // Jobicy JSON
        server.createContext("/api/jobicy") { ex ->
            sendResponse(ex, 200, "application/json", """{"jobs":[]}""")
        }

        // HN Algolia JSON
        server.createContext("/api/hn") { ex ->
            val json = """
                {
                  "hits": [
                    {
                      "title":"Show HN: Open Bounty Microtasks",
                      "url":"$baseUrl/official/alignerr-hub",
                      "story_text":"Free open source bug bounties worldwide."
                    }
                  ]
                }
            """.trimIndent()
            sendResponse(ex, 200, "application/json", json)
        }

        // GitHub search JSON
        server.createContext("/api/github") { ex ->
            sendResponse(ex, 200, "application/json", """{"items":[]}""")
        }

        // HuggingFace datasets JSON
        server.createContext("/api/hf") { ex ->
            sendResponse(ex, 200, "application/json", """[]""")
        }

        // Reddit JSON
        server.createContext("/api/reddit") { ex ->
            sendResponse(ex, 200, "application/json", """{"data":{"children":[]}}""")
        }

        // DuckDuckGo HTML
        server.createContext("/api/ddg") { ex ->
            val html = """
                <html><body>
                  <a class="result__a" href="$baseUrl/official/vip-scam">VIP Fast Cash Guaranteed Income</a>
                  <div class="result__snippet">VIP deposit to withdraw guaranteed profit.</div>
                </body></html>
            """.trimIndent()
            sendResponse(ex, 200, "text/html", html)
        }

        // Google Custom Search JSON
        server.createContext("/api/google") { ex ->
            val json = """
                {
                  "items": [
                    {
                      "title":"Google Indexed AI Rater Platform",
                      "link":"$baseUrl/official/alignerr-hub",
                      "snippet":"Verified free AI evaluation tasks accessible in Pakistan."
                    }
                  ]
                }
            """.trimIndent()
            sendResponse(ex, 200, "application/json", json)
        }

        // YouTube Data API v3 Search & Videos
        server.createContext("/yt/v3/search") { ex ->
            val json = """
                {
                  "items": [
                    {
                      "id": {"videoId": "abc12345678"},
                      "snippet": {
                        "title": "Free AI Evaluation Work From Pakistan 2026",
                        "channelTitle": "Remote Work Guide",
                        "publishedAt": "2026-10-01T10:00:00Z"
                      }
                    }
                  ]
                }
            """.trimIndent()
            sendResponse(ex, 200, "application/json", json)
        }
        server.createContext("/yt/v3/videos") { ex ->
            val json = """
                {
                  "items": [
                    {
                      "id": "abc12345678",
                      "snippet": {
                        "title": "Free AI Evaluation Work From Pakistan 2026",
                        "channelTitle": "Remote Work Guide",
                        "publishedAt": "2026-10-01T10:00:00Z",
                        "description": "Register free at $baseUrl/official/alignerr-hub — zero fees, supports Payoneer!"
                      }
                    }
                  ]
                }
            """.trimIndent()
            sendResponse(ex, 200, "application/json", json)
        }
        server.createContext("/results") { ex ->
            val html = """<html><body><script>var x={"videoId":"fallbackV11"};</script></body></html>"""
            sendResponse(ex, 200, "text/html", html)
        }
        server.createContext("/watch") { ex ->
            val html = """
                <html><head>
                  <meta property="og:title" content="How to Join Alignerr Hub Free"/>
                  <meta itemprop="datePublished" content="2026-09-15"/>
                </head><body>
                  <script>{"author":"PakFreelance","publishDate":"2026-09-15","shortDescription":"Apply free here: $baseUrl/official/alignerr-hub"}</script>
                </body></html>
            """.trimIndent()
            sendResponse(ex, 200, "text/html", html)
        }

        // Telegram public channel preview (t.me/s/remotenova)
        server.createContext("/s/remotenova") { ex ->
            val html = """
                <html>
                  <head><title>Telegram: Contact @remotenova</title></head>
                  <body>
                    <div class="tgme_widget_message" data-post="remotenova/101">
                      <div class="tgme_widget_message_text">
                        New free AI writing platform Alignerr Hub open for Pakistan! No joining fee. Apply: <a href="$baseUrl/official/alignerr-hub">$baseUrl/official/alignerr-hub</a>
                      </div>
                      <a class="tgme_widget_message_document_wrap"><span class="tgme_widget_message_document_title">guide.pdf</span></a>
                      <time datetime="2026-11-30T08:00:00+00:00"></time>
                    </div>
                  </body>
                </html>
            """.trimIndent()
            sendResponse(ex, 200, "text/html", html)
        }

        // Telegram private / unavailable preview (t.me/s/privategroup)
        server.createContext("/s/privategroup") { ex ->
            val html = """
                <html><body>
                  <div class="tgme_page_title">Telegram</div>
                  <div class="tgme_page_description">If you have Telegram, you can view and join @privategroup</div>
                </body></html>
            """.trimIndent()
            sendResponse(ex, 200, "text/html", html)
        }

        // Telegram Bot API endpoints
        server.createContext("/botGOOD_TOKEN/getMe") { ex ->
            sendResponse(ex, 200, "application/json", """{"ok":true,"result":{"id":999,"is_bot":true,"username":"nova_ingest_bot"}}""")
        }
        server.createContext("/botGOOD_TOKEN/getChat") { ex ->
            val query = ex.requestURI.query.orEmpty()
            if (query.contains("privategroup")) {
                sendResponse(ex, 200, "application/json", """{"ok":true,"result":{"id":-100123456,"title":"Private Alpha Hub","type":"channel"}}""")
            } else {
                sendResponse(ex, 400, "application/json", """{"ok":false,"description":"Bad Request: chat not found"}""")
            }
        }
        server.createContext("/botGOOD_TOKEN/getChatMember") { ex ->
            val query = ex.requestURI.query.orEmpty()
            if (query.contains("-100123456")) {
                sendResponse(ex, 200, "application/json", """{"ok":true,"result":{"status":"administrator"}}""")
            } else {
                sendResponse(ex, 200, "application/json", """{"ok":true,"result":{"status":"member"}}""")
            }
        }
        server.createContext("/botGOOD_TOKEN/getUpdates") { ex ->
            val json = """
                {
                  "ok": true,
                  "result": [
                    {
                      "update_id": 5001,
                      "channel_post": {
                        "message_id": 77,
                        "date": 1796025600,
                        "chat": {"id": -100123456, "username": "privategroup", "title": "Private Alpha Hub"},
                        "text": "Verified free Alignerr Hub task batch open: $baseUrl/official/alignerr-hub (Zero deposit, Payoneer supported)."
                      }
                    }
                  ]
                }
            """.trimIndent()
            sendResponse(ex, 200, "application/json", json)
        }
        server.createContext("/botLIMITED_TOKEN/getMe") { ex ->
            sendResponse(ex, 200, "application/json", """{"ok":true,"result":{"id":998,"is_bot":true,"username":"nova_limited_bot"}}""")
        }
        server.createContext("/botLIMITED_TOKEN/getChat") { ex ->
            sendResponse(ex, 200, "application/json", """{"ok":true,"result":{"id":-100777888,"title":"No Admin Channel","type":"channel"}}""")
        }
        server.createContext("/botLIMITED_TOKEN/getChatMember") { ex ->
            sendResponse(ex, 200, "application/json", """{"ok":true,"result":{"status":"member"}}""")
        }
        server.createContext("/botLIMITED_TOKEN/getUpdates") { ex ->
            sendResponse(ex, 200, "application/json", """{"ok":true,"result":[]}""")
        }

        server.start()
    }

    @After
    fun tearDown() {
        server.stop(0)
    }

    private fun testEndpoints(): SearchServiceEndpoints = SearchServiceEndpoints(
        remoteOkUrl = "$baseUrl/api/remoteok",
        remotiveBaseUrl = "$baseUrl/api/remotive",
        arbeitnowUrl = "$baseUrl/api/arbeitnow",
        jobicyBaseUrl = "$baseUrl/api/jobicy",
        hnAlgoliaBaseUrl = "$baseUrl/api/hn",
        githubSearchBaseUrl = "$baseUrl/api/github",
        huggingFaceBaseUrl = "$baseUrl/api/hf",
        redditSearchBaseUrl = "$baseUrl/api/reddit",
        duckDuckGoBaseUrl = "$baseUrl/api/ddg",
        googleCustomSearchBaseUrl = "$baseUrl/api/google",
        youtubeDataApiBaseUrl = "$baseUrl/yt/v3",
        youtubeWebBaseUrl = baseUrl,
    )

    private fun testClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    // TEST A: Live HTTP Internet Research + Retry + Official Page Fetch + Search History Tracking
    @Test
    fun testA_internetSearch_retriesTransientErrors_andEnrichesOfficialPage() = runTest {
        val service = InternetResearchService(
            client = testClient(),
            endpoints = testEndpoints(),
            enforcePublicHttpsOnly = false,
        )

        val batch = service.searchInternetOpportunitiesDetailed(
            queries = listOf("free AI evaluation Pakistan"),
            googleApiKey = "test-google-key",
            googleSearchCx = "test-cx",
        )

        assertTrue("RemoteOK should have retried after 503", remoteOkAttempts.get() >= 2)
        assertTrue("Should discover candidates across sources", batch.discoveries.isNotEmpty())
        assertTrue("Should log search history attempts for every provider", batch.attempts.size >= 8)

        val legit = batch.discoveries.firstOrNull { it.url.contains("/official/alignerr-hub") }
        assertNotNull("Expected Alignerr Hub discovery", legit)
        assertTrue("Expected official landing page HTTP verification", legit!!.pageHttpVerified)
        assertTrue("Expected Terms/Privacy detection", legit.hasTermsOrPrivacyLink)
        assertTrue("Expected Payoneer/Wise detection", legit.detectedPaymentMethods.contains("Payoneer"))
        assertTrue("Expected Pakistan region detection", legit.detectedCountries.contains("Pakistan", ignoreCase = true))
    }

    // TEST B: Platform Extraction + Scam/Verification Classification
    @Test
    fun testB_extractionAndVerification_extractsAllFields_andFlagsScams() {
        val extractor = PlatformExtractionEngine()
        val verifier = PlatformVerificationEngine()

        val legitRaw = RawWebDiscovery(
            source = "Google Custom Search",
            sourceType = "GOOGLE_SEARCH",
            title = "Alignerr Hub",
            url = "https://alignerr.example.org/jobs?utm_source=nova",
            snippet = "Free AI training and data annotation platform open in Pakistan. Minimum withdrawal $10 via Payoneer.",
            fetchedPageTermsExcerpt = "Zero joining fee, no deposit required, API available. Terms of Service and Privacy Policy.",
            pageHttpVerified = true,
            hasHttps = true,
            detectedPaymentMethods = "Payoneer, Wise",
            detectedCountries = "Worldwide, Pakistan",
            hasTermsOrPrivacyLink = true,
        )
        val extracted = extractor.extractSinglePlatform(legitRaw, targetRegion = "Pakistan")
        assertNotNull(extracted)
        val verifiedLegit = verifier.verifyPlatform(extracted!!, legitRaw, isExistingPlatform = false)

        assertEquals("https://alignerr.example.org/jobs", verifiedLegit.normalizedUrl)
        assertTrue(verifiedLegit.zeroJoiningFee)
        assertTrue(verifiedLegit.noDepositRequired)
        assertTrue(verifiedLegit.availableInPakistan)
        assertTrue(verifiedLegit.apiAvailable)
        assertEquals(AutomationCapability.REQUIRES_HUMAN_APPROVAL.name, verifiedLegit.automationCapability)
        assertEquals(RiskClassification.VERIFIED.name, verifiedLegit.verificationStatus)
        assertEquals(ApprovalStatus.APPROVED.name, verifiedLegit.approvalStatus)
        assertEquals(PlatformLifecycleStatus.NEW_NEEDS_REVIEW.label, verifiedLegit.platformStatus)

        val apiBountyRaw = legitRaw.copy(
            title = "Open Bounty Hub",
            url = "https://bounties.example.org/program",
            snippet = "Open source bug bounty program with REST API and webhook payout notifications.",
            fetchedPageTermsExcerpt = "Zero joining fee, REST API webhook supported, Terms of Service.",
        )
        val extractedBounty = extractor.extractSinglePlatform(apiBountyRaw, targetRegion = "Pakistan")!!
        assertEquals(AutomationCapability.API_SUPPORTED.name, extractedBounty.automationCapability)

        val scamRaw = RawWebDiscovery(
            source = "DuckDuckGo",
            sourceType = "WEB_SEARCH",
            title = "VIP Fast Cash",
            url = "http://scam.example.org/cash.apk",
            snippet = "Guaranteed daily income $500! Pay VIP deposit to withdraw.",
            fetchedPageTermsExcerpt = "Pay activation fee first",
            pageHttpVerified = false,
            hasHttps = false,
        )
        val extractedScam = extractor.extractSinglePlatform(scamRaw)!!
        val verifiedScam = verifier.verifyPlatform(extractedScam, scamRaw, isExistingPlatform = false)

        assertEquals(RiskClassification.HIGH_RISK.name, verifiedScam.verificationStatus)
        assertEquals(ApprovalStatus.REJECTED_SCAM.name, verifiedScam.approvalStatus)
        assertEquals(PlatformLifecycleStatus.HIGH_RISK.label, verifiedScam.platformStatus)
        assertFalse(verifiedScam.zeroJoiningFee)
    }

    // TEST C: Room Persistence Across Close/Reopen + Duplicate Prevention
    @Test
    fun testC_roomPersistenceAcrossReopen_andUrlNameDeduplication() = runTest {
        val dbName = "test_persist_${System.currentTimeMillis()}.db"
        val db1 = Room.databaseBuilder(context, NovaDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        val repo1 = ResearchFirestoreRepository(
            context = context,
            forceGuestMode = true,
            database = db1,
            autoMigrateLegacy = false,
        )

        val extractor = PlatformExtractionEngine()
        val verifier = PlatformVerificationEngine()
        val raw1 = RawWebDiscovery(
            source = "RemoteOK",
            title = "Alignerr Hub",
            url = "https://www.Alignerr.example.org/apply/?utm_source=abc&ref=1",
            snippet = "Free AI tasks in Pakistan, Payoneer payout",
            pageHttpVerified = true,
            hasHttps = true,
            hasTermsOrPrivacyLink = true,
        )
        val p1 = verifier.verifyPlatform(extractor.extractSinglePlatform(raw1)!!, raw1, isExistingPlatform = false)
        val firstSave = repo1.saveOrUpdatePlatformWithResult(p1).getOrThrow()
        assertTrue("First insert should report isNew = true", firstSave.second)

        // Duplicate variant (no www, trailing slash removed, different UTM)
        val rawDup = raw1.copy(url = "https://alignerr.example.org/apply?fbclid=xyz")
        val pDup = verifier.verifyPlatform(extractor.extractSinglePlatform(rawDup)!!, rawDup, isExistingPlatform = true)
        val dupSave = repo1.saveOrUpdatePlatformWithResult(pDup).getOrThrow()
        assertFalse("Duplicate URL variant should update instead of inserting new", dupSave.second)
        assertEquals(1, repo1.getExistingPlatformsOnce().getOrThrow().size)
        db1.close()

        // Reopen database & verify record survived
        val db2 = Room.databaseBuilder(context, NovaDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        val repo2 = ResearchFirestoreRepository(
            context = context,
            forceGuestMode = true,
            database = db2,
            autoMigrateLegacy = false,
        )
        val reloaded = repo2.getExistingPlatformsOnce().getOrThrow()
        assertEquals(1, reloaded.size)
        assertEquals("Alignerr Hub", reloaded.first().platformName)
        assertEquals("https://alignerr.example.org/apply", reloaded.first().normalizedUrl)
        db2.close()
        context.deleteDatabase(dbName)
    }

    // TEST D: YouTube Data API v3 & HTML Fallback Metadata + Link Extraction
    @Test
    fun testD_youtubeResearch_extractsLinksDatesAndMentions() = runTest {
        val service = InternetResearchService(
            client = testClient(),
            endpoints = testEndpoints(),
            enforcePublicHttpsOnly = false,
        )

        val (apiResults, apiErrors) = service.searchYouTubeOpportunities(
            queries = listOf("free AI evaluation Pakistan"),
            youtubeApiKey = "test-yt-key",
        )
        assertTrue("Expected zero API errors, got: $apiErrors", apiErrors.isEmpty())
        assertEquals(1, apiResults.size)
        assertEquals("2026-10-01T10:00:00Z", apiResults.first().publishDate)
        assertTrue(apiResults.first().descriptionLinks.any { it.contains("/official/alignerr-hub") })

        val (fallbackResults, _) = service.searchYouTubeOpportunities(
            queries = listOf("free AI evaluation Pakistan"),
            youtubeApiKey = null,
        )
        assertEquals(1, fallbackResults.size)
        assertEquals("2026-09-15", fallbackResults.first().publishDate)
        assertTrue(fallbackResults.first().descriptionLinks.any { it.contains("/official/alignerr-hub") })
    }

    // TEST E & F: Telegram Public Channel Preview Parsing + Private/Bot API Admin Permission Verification
    @Test
    fun testEF_telegramIngestion_publicPreview_privateDetection_andBotApiAdminChecks() = runTest {
        val tgService = TelegramIngestionService(
            client = testClient(),
            telegramWebBaseUrl = baseUrl,
            telegramBotApiBaseUrl = baseUrl,
            enforcePublicHttpsOnly = false,
        )

        // 1. Public preview channel parsing
        val publicSource = TelegramSourceRecord(
            sourceId = "tg_remotenova",
            channelHandleOrId = "remotenova",
            displayName = "@remotenova",
            sourceType = TelegramSourceType.PUBLIC.name,
        )
        val publicOutcome = tgService.testTelegramSource(publicSource, botToken = null)
        assertTrue("Public channel preview should connect cleanly", publicOutcome.success)
        assertEquals(TelegramConnectionState.PUBLIC_PREVIEW.label, publicOutcome.updatedSource.connectionState)
        assertEquals(1, publicOutcome.samplePosts.size)
        assertTrue(publicOutcome.samplePosts.first().extractedLinks.contains("/official/alignerr-hub"))
        assertTrue(publicOutcome.samplePosts.first().documentInfo.contains("guide.pdf"))

        // 2. Private channel without bot token
        val privateSource = TelegramSourceRecord(
            sourceId = "tg_privategroup",
            channelHandleOrId = "privategroup",
            displayName = "Private Hub",
            sourceType = TelegramSourceType.PRIVATE.name,
        )
        val noBotOutcome = tgService.testTelegramSource(privateSource, botToken = null)
        assertFalse("Private channel without bot should fail cleanly", noBotOutcome.success)
        assertEquals(TelegramConnectionState.PRIVATE_AUTH_REQUIRED.label, noBotOutcome.updatedSource.connectionState)

        // 3. Private channel with Bot that lacks Admin permissions -> honest permission required state
        val limitedOutcome = tgService.testTelegramSource(privateSource, botToken = "LIMITED_TOKEN")
        assertFalse(limitedOutcome.success)
        assertEquals(TelegramConnectionState.WAITING_BOT_ADMIN.label, limitedOutcome.updatedSource.connectionState)
        assertTrue(limitedOutcome.statusMessage.contains("Admin", ignoreCase = true))

        // 4. Private channel with Bot as Administrator -> CONNECTED_LIVE + channel_post ingestion
        val adminOutcome = tgService.testTelegramSource(privateSource, botToken = "GOOD_TOKEN")
        assertTrue("Bot admin channel test should succeed: ${adminOutcome.statusMessage}", adminOutcome.success)
        assertEquals(TelegramConnectionState.CONNECTED_LIVE.label, adminOutcome.updatedSource.connectionState)
        assertEquals(1, adminOutcome.samplePosts.size)
        assertTrue(adminOutcome.samplePosts.first().textContent.contains("Alignerr Hub"))
    }

    // TEST G: WorkManager Background Scheduler + Worker Execution in Guest/Room Mode
    @Test
    fun testG_workManagerScheduling_andWorkerExecution() = runTest {
        val config = Configuration.Builder()
            .setMinimumLoggingLevel(Log.DEBUG)
            .setExecutor(SynchronousExecutor())
            .build()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, config)

        NovaAutonomousWorker.scheduleDailyPipeline(
            context = context,
            enabled = true,
            wifiOnly = false,
            intervalHours = 6,
        )

        val workInfos = WorkManager.getInstance(context)
            .getWorkInfosByTag(ReliabilityDiagnosticEngine.NOVA_WORK_TAG)
            .get()
        assertTrue("WorkManager should have enqueued periodic jobs", workInfos.isNotEmpty())
        assertTrue(workInfos.any { it.state == WorkInfo.State.ENQUEUED })

        // Verify worker runs cleanly with NO Firebase user (uses Room Guest fallback instead of silently skipping)
        BackgroundEngineStateStore(context).setGlobalMode(GlobalEngineMode.RUNNING, "Running")
        val worker = TestListenableWorkerBuilder<NovaAutonomousWorker>(context).build()
        val result = worker.doWork()
        assertTrue(
            "Worker should return success or retry cleanly without failing auth check: $result",
            result == ListenableWorker.Result.success() || result is ListenableWorker.Result.Retry,
        )
    }

    // TEST H-K: End-to-End Orchestrator Pipeline + 14-Point Health Diagnostics
    @Test
    fun testHK_fullEndToEndOrchestrator_savesPlatformsTelegramHistoryAndDiagnostics() = runTest {
        val dbName = "test_e2e_${System.currentTimeMillis()}.db"
        val db = Room.databaseBuilder(context, NovaDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        val repo = ResearchFirestoreRepository(
            context = context,
            forceGuestMode = true,
            database = db,
            autoMigrateLegacy = false,
        )
        val credsStore = ResearchCredentialsStore(context)
        credsStore.saveTelegramBotToken("GOOD_TOKEN")
        credsStore.saveSearchCredentials("test-google-key", "test-cx", "test-yt-key")

        repo.saveTelegramSource(
            TelegramSourceRecord(
                sourceId = "tg_remotenova",
                channelHandleOrId = "remotenova",
                displayName = "@remotenova",
                sourceType = TelegramSourceType.PUBLIC.name,
            ),
        )
        repo.saveTelegramSource(
            TelegramSourceRecord(
                sourceId = "tg_privategroup",
                channelHandleOrId = "privategroup",
                displayName = "Private Alpha Hub",
                sourceType = TelegramSourceType.BOT_ADMIN.name,
            ),
        )

        val internetService = InternetResearchService(
            client = testClient(),
            endpoints = testEndpoints(),
            enforcePublicHttpsOnly = false,
        )
        val tgService = TelegramIngestionService(
            client = testClient(),
            telegramWebBaseUrl = baseUrl,
            telegramBotApiBaseUrl = baseUrl,
            enforcePublicHttpsOnly = false,
        )
        val bgStore = BackgroundEngineStateStore(context)
        val orchestrator = AutonomousCycleOrchestrator(
            context = context,
            repository = repo,
            internetService = internetService,
            telegramService = tgService,
            credentialsStore = credsStore,
            bgStateStore = bgStore,
        )

        val cycleResult = orchestrator.executeCycle(
            cyclePhase = "MANUAL_RUN_NOW",
            customFocus = "AI evaluation remote Pakistan",
            targetRegion = "Pakistan",
        )
        assertTrue("Full E2E cycle should succeed", cycleResult.isSuccess)
        val log = cycleResult.getOrThrow()
        assertTrue("Should save at least 1 platform", log.newPlatformsCount >= 1)
        assertTrue("Should process Telegram posts", log.telegramPostsProcessed >= 2)
        assertTrue("Should complete search jobs", log.searchJobsCompleted >= 8)

        val savedPlatforms = repo.getExistingPlatformsOnce().getOrThrow()
        assertTrue("Room DB should contain discovered platforms", savedPlatforms.isNotEmpty())
        assertTrue("Room DB should flag high risk scams", savedPlatforms.any { it.verificationStatus == RiskClassification.HIGH_RISK.name })
        assertTrue("Room DB should contain approved zero-fee platforms", savedPlatforms.any { it.approvalStatus == ApprovalStatus.APPROVED.name })

        val history = db.searchHistoryDao().getSearchHistoryOnce()
        assertTrue("Search history table should be populated", history.isNotEmpty())

        val posts = db.telegramDao().getPostsOnce()
        assertTrue("Telegram posts table should be populated", posts.size >= 2)

        val ytFindings = db.youTubeDao().getFindingsOnce()
        assertTrue("YouTube findings table should be populated", ytFindings.isNotEmpty())

        val tasks = repo.getExistingTasksOnce().getOrThrow()
        assertTrue("Work tasks should be queued for approved platforms", tasks.isNotEmpty())

        val diagnostics = ResearchHealthDiagnosticEngine.runFullPipelineDiagnostics(
            context = context,
            repository = repo,
            config = bgStore.getConfig(),
        )
        assertEquals("Diagnostic engine must inspect all 14 checks", 14, diagnostics.size)

        db.close()
        context.deleteDatabase(dbName)
    }

    private fun sendResponse(
        ex: com.sun.net.httpserver.HttpExchange,
        code: Int,
        contentType: String,
        body: String,
    ) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        ex.responseHeaders.set("Content-Type", "$contentType; charset=utf-8")
        ex.sendResponseHeaders(code, bytes.size.toLong())
        ex.responseBody.use { it.write(bytes) }
    }
}
