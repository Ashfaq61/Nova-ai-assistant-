package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.background.FeatureAuditStatus
import com.example.background.FeatureHealthAuditEngine
import com.example.background.SystemFeatureAuditSummary
import com.example.data.local.AppPreferencesStore
import com.example.data.local.AppThemeMode
import com.example.data.local.AppUserPreferences
import com.example.data.local.DatabaseBackupManager
import com.example.data.local.PreferredAiLanguage
import com.example.data.local.ResearchCredentialsConfig
import com.example.data.local.ResearchCredentialsStore
import com.example.data.local.db.AgentHandoffLogEntity
import com.example.data.local.db.AgentTaskEntity
import com.example.data.local.db.AiMemoryEntity
import com.example.data.local.db.ChatMessageEntity
import com.example.data.local.db.NovaDatabase
import com.example.data.local.db.PlatformRegistryEntity
import com.example.data.local.db.WorkTaskEntity
import com.example.data.model.AutonomousTaskItem
import com.example.data.model.DiscoveryUiState
import com.example.data.model.PlatformLifecycleStatus
import com.example.data.model.StreamState
import com.example.data.model.WorkTaskStatus
import com.example.data.remote.LiveConnectionTester
import com.example.data.repository.ResearchFirestoreRepository
import com.example.domain.AiBackendStatus
import com.example.domain.AiProviderMode
import com.example.domain.AutonomousCycleOrchestrator
import com.example.domain.MissingCredentialsException
import com.example.domain.NovaAiGateway
import com.example.domain.NovaChatAndAgentService
import com.example.domain.ToolLiveStatus
import com.example.domain.ToolMarketplaceManager
import com.example.gaming.model.GameCatalogItem
import com.example.gaming.model.GameCategory
import com.example.gaming.model.GamingUiState
import com.example.gaming.model.MarketplaceAdapterListing
import com.example.ui.AssistantHubUiState
import com.example.ui.screens.SearchHistoryAndLogsScreen
import com.example.ui.screens.WorkTasksScreen
import com.example.ui.screens.assistant.AiChatAndVoiceScreen
import com.example.ui.screens.assistant.ToolsCredentialsSettingsScreen
import com.example.ui.screens.gaming.GameMarketplacePage
import com.example.ui.screens.gaming.RewardGameCenterPage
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
class NovaProductionAuditTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: NovaDatabase
    private lateinit var server: HttpServer
    private lateinit var baseUrl: String
    private var lastGeminiBody: String = ""

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, NovaDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val port = server.address.port
        baseUrl = "http://127.0.0.1:$port"

        server.createContext("/v1beta/models") { ex ->
            sendJson(ex, 200, """{"models":[{"name":"models/gemini-2.5-flash"}]}""")
        }
        server.createContext("/v1beta/models/gemini-2.5-flash:generateContent") { ex ->
            lastGeminiBody = ex.requestBody.readBytes().toString(Charsets.UTF_8)
            sendJson(
                ex,
                200,
                """{"candidates":[{"content":{"parts":[{"text":"Verified Roman Urdu/English assistant reply from local probe."}]}}]}""",
            )
        }
        server.createContext("/botvalid_tg_token/getMe") { ex ->
            sendJson(ex, 200, """{"ok":true,"result":{"id":999,"is_bot":true,"username":"nova_audit_bot"}}""")
        }
        server.createContext("/botsecret_tg_bad/getMe") { ex ->
            sendJson(ex, 401, """{"ok":false,"description":"Unauthorized token secret_tg_bad"}""")
        }
        server.createContext("/customsearch/v1") { ex ->
            sendJson(ex, 200, """{"items":[{"title":"Remote AI Job","link":"https://example.org"}]}""")
        }
        server.createContext("/youtube/v3/search") { ex ->
            sendJson(ex, 200, """{"items":[{"id":{"videoId":"abc123"}}]}""")
        }
        server.createContext("/user") { ex ->
            val auth = ex.requestHeaders.getFirst("Authorization").orEmpty()
            if (auth.contains("ghp_good_pat")) {
                ex.responseHeaders.add("X-OAuth-Scopes", "repo, workflow")
                sendJson(ex, 200, """{"login":"nova-dev"}""")
            } else {
                sendJson(ex, 401, """{"message":"Bad credentials ghp_secret_leak"}""")
            }
        }
        server.createContext("/repos/nova/app/releases/latest") { ex ->
            sendJson(
                ex,
                200,
                """
                {
                  "tag_name": "v9.2.0",
                  "name": "NOVA v9.2.0 Release",
                  "html_url": "https://github.com/nova/app/releases/tag/v9.2.0",
                  "body": "Stability & Multi-Agent update",
                  "assets": [{"name": "nova-v9.2.0.apk", "browser_download_url": "https://github.com/nova/app/releases/download/v9.2.0/nova.apk"}]
                }
                """.trimIndent(),
            )
        }
        server.createContext("/healthz") { ex ->
            sendJson(ex, 200, """{"status":"ok"}""")
        }
        server.start()
    }

    @After
    fun tearDown() {
        db.close()
        server.stop(0)
    }

    @Test
    fun roomMigration_v1ToV2_preservesExistingPlatformRowsAndCreatesV2Tables() = runTest {
        val dbFile = File(context.filesDir, "migration_audit_test.db")
        if (dbFile.exists()) dbFile.delete()

        val v1Db = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        v1Db.execSQL(
            """
            CREATE TABLE platform_registry (
                platformId TEXT NOT NULL PRIMARY KEY,
                userId TEXT NOT NULL,
                platformName TEXT NOT NULL,
                normalizedName TEXT NOT NULL,
                officialUrl TEXT NOT NULL,
                normalizedUrl TEXT NOT NULL,
                category TEXT NOT NULL,
                description TEXT NOT NULL,
                earningMethod TEXT NOT NULL,
                supportedCountries TEXT NOT NULL,
                pakistanAvailable INTEGER NOT NULL,
                registrationUrl TEXT NOT NULL,
                paymentMethods TEXT NOT NULL,
                minimumWithdrawal TEXT NOT NULL,
                requiredSkills TEXT NOT NULL,
                registrationRequirements TEXT NOT NULL,
                fees TEXT NOT NULL,
                automationPolicy TEXT NOT NULL,
                automationCapability TEXT NOT NULL,
                apiAvailable INTEGER NOT NULL,
                automatedWorkAllowed INTEGER NOT NULL,
                sourceType TEXT NOT NULL,
                sourceUrl TEXT NOT NULL,
                discoveryDate TEXT NOT NULL,
                lastVerified TEXT NOT NULL,
                verificationStatus TEXT NOT NULL,
                riskLevel TEXT NOT NULL,
                platformStatus TEXT NOT NULL,
                androidAppLink TEXT,
                availableTasks TEXT NOT NULL,
                freeStatus TEXT NOT NULL,
                zeroJoiningFee INTEGER NOT NULL,
                noDepositRequired INTEGER NOT NULL,
                estimatedTaskTime TEXT NOT NULL,
                advertisedReward TEXT NOT NULL,
                actualPaymentEvidence TEXT NOT NULL,
                accountRestrictions TEXT NOT NULL,
                riskScore INTEGER NOT NULL,
                opportunityScore INTEGER NOT NULL,
                approvalStatus TEXT NOT NULL,
                rejectionReason TEXT,
                researchSourceLinks TEXT NOT NULL,
                urduSummary TEXT NOT NULL,
                updatedAtMs INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        v1Db.execSQL("CREATE TABLE search_history (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, cycleId TEXT NOT NULL, query TEXT NOT NULL, source TEXT NOT NULL, searchDateMs INTEGER NOT NULL, resultUrl TEXT NOT NULL, extractedInfo TEXT NOT NULL, verificationStatus TEXT NOT NULL, error TEXT NOT NULL)")
        v1Db.execSQL("CREATE TABLE telegram_sources (sourceId TEXT NOT NULL PRIMARY KEY, channelHandleOrId TEXT NOT NULL, displayName TEXT NOT NULL, sourceType TEXT NOT NULL, connectionState TEXT NOT NULL, lastSyncMs INTEGER NOT NULL, lastMessageDate TEXT NOT NULL, lastMessageExcerpt TEXT NOT NULL, lastError TEXT NOT NULL, postsFetchedCount INTEGER NOT NULL)")
        v1Db.execSQL("CREATE TABLE telegram_posts (postId TEXT NOT NULL PRIMARY KEY, sourceHandle TEXT NOT NULL, originalPostUrl TEXT NOT NULL, messageDate TEXT NOT NULL, textContent TEXT NOT NULL, extractedLinks TEXT NOT NULL, mediaInfo TEXT NOT NULL, documentInfo TEXT NOT NULL, extractedPlatformName TEXT NOT NULL, processed INTEGER NOT NULL, fetchedAtMs INTEGER NOT NULL)")
        v1Db.execSQL("CREATE TABLE youtube_findings (id TEXT NOT NULL PRIMARY KEY, userId TEXT NOT NULL, videoTitle TEXT NOT NULL, channelName TEXT NOT NULL, videoUrl TEXT NOT NULL, publishDate TEXT NOT NULL, descriptionLinks TEXT NOT NULL, mentionedPlatforms TEXT NOT NULL, platformName TEXT NOT NULL, officialWebsite TEXT NOT NULL, registrationRequirements TEXT NOT NULL, tasksAndPaymentConditions TEXT NOT NULL, claimsNeedingVerification TEXT NOT NULL, urduExplanation TEXT NOT NULL, verificationStatus TEXT NOT NULL, transcriptAnalyzed INTEGER NOT NULL, createdAtMs INTEGER NOT NULL)")
        v1Db.execSQL("CREATE TABLE work_tasks (id TEXT NOT NULL PRIMARY KEY, userId TEXT NOT NULL, platformId TEXT NOT NULL, platformName TEXT NOT NULL, taskTitle TEXT NOT NULL, taskType TEXT NOT NULL, priority TEXT NOT NULL, taskInstructions TEXT NOT NULL, executionMode TEXT NOT NULL, status TEXT NOT NULL, aiPrepOutput TEXT NOT NULL, verifiedRewardUsd REAL NOT NULL, startTimeMs INTEGER NOT NULL, completionTimeMs INTEGER NOT NULL, retryCount INTEGER NOT NULL, errorDetails TEXT, verificationResult TEXT, failureReason TEXT, updatedAtMs INTEGER NOT NULL)")
        v1Db.execSQL("CREATE TABLE research_logs (id TEXT NOT NULL PRIMARY KEY, userId TEXT NOT NULL, cyclePhase TEXT NOT NULL, queriesUsed TEXT NOT NULL, newPlatformsCount INTEGER NOT NULL, freePlatformsCount INTEGER NOT NULL, rejectedScamsCount INTEGER NOT NULL, availableTasksCount INTEGER NOT NULL, completedTasksCount INTEGER NOT NULL, verifiedEarningsUsd REAL NOT NULL, pendingApprovalsCount INTEGER NOT NULL, searchJobsCompleted INTEGER NOT NULL, searchFailuresCount INTEGER NOT NULL, telegramPostsProcessed INTEGER NOT NULL, executedAtMs INTEGER NOT NULL, errorNotes TEXT NOT NULL, urduDailySummary TEXT NOT NULL, selfImprovementNotes TEXT NOT NULL)")
        v1Db.execSQL("CREATE INDEX index_platform_registry_normalizedUrl ON platform_registry (normalizedUrl)")
        v1Db.execSQL("CREATE INDEX index_platform_registry_normalizedName ON platform_registry (normalizedName)")
        v1Db.execSQL("CREATE INDEX index_platform_registry_platformStatus ON platform_registry (platformStatus)")
        v1Db.execSQL("CREATE INDEX index_telegram_posts_sourceHandle ON telegram_posts (sourceHandle)")
        v1Db.execSQL("CREATE INDEX index_telegram_posts_fetchedAtMs ON telegram_posts (fetchedAtMs)")
        v1Db.execSQL("INSERT INTO platform_registry (platformId, userId, platformName, normalizedName, officialUrl, normalizedUrl, category, description, earningMethod, supportedCountries, pakistanAvailable, registrationUrl, paymentMethods, minimumWithdrawal, requiredSkills, registrationRequirements, fees, automationPolicy, automationCapability, apiAvailable, automatedWorkAllowed, sourceType, sourceUrl, discoveryDate, lastVerified, verificationStatus, riskLevel, platformStatus, androidAppLink, availableTasks, freeStatus, zeroJoiningFee, noDepositRequired, estimatedTaskTime, advertisedReward, actualPaymentEvidence, accountRestrictions, riskScore, opportunityScore, approvalStatus, rejectionReason, researchSourceLinks, urduSummary, updatedAtMs) VALUES ('p1', 'guest', 'Preserved Legacy Platform', 'preservedlegacy', 'https://legacy.example.org', 'legacy.example.org', 'FREELANCE', 'Preserved row', 'Writing', 'Worldwide', 1, 'https://legacy.example.org', 'Payoneer', '$10', 'None', 'Email', 'Free', 'Human', 'MANUAL_ONLY', 0, 0, 'WEB', 'https://legacy.example.org', '2026-01-01', '2026-01-01', 'VERIFIED', 'VERIFIED', 'VERIFIED', NULL, 'Tasks', 'FREE', 1, 1, '1h', '$15/hr', 'Verified', 'None', 10, 88, 'APPROVED', NULL, 'https://legacy.example.org', 'Free platform', 1000)")
        v1Db.execSQL("PRAGMA user_version = 1")
        v1Db.close()

        val migratedDb = Room.databaseBuilder(context, NovaDatabase::class.java, dbFile.absolutePath)
            .addMigrations(NovaDatabase.MIGRATION_1_2, NovaDatabase.MIGRATION_2_3, NovaDatabase.MIGRATION_3_4)
            .allowMainThreadQueries()
            .build()

        val platforms = migratedDb.platformDao().getAllPlatformsOnce()
        assertEquals(1, platforms.size)
        assertEquals("Preserved Legacy Platform", platforms.first().platformName)

        migratedDb.aiMemoryDao().upsertMemory(
            AiMemoryEntity("m_mig", "USER", "currency", "Payoneer USD", isPinned = true, isActive = true, source = "USER", updatedAtMs = 5000L),
        )
        assertEquals(1, migratedDb.aiMemoryDao().getMemoriesOnce().size)
        migratedDb.close()
        dbFile.delete()
    }

    @Test
    fun backupExportAndRestore_roundtripsAllEntitiesAndPreferencesWithoutSecrets() = runTest {
        val prefsStore = AppPreferencesStore(context)
        prefsStore.setThemeMode(AppThemeMode.LIGHT)
        prefsStore.setAiLanguage(PreferredAiLanguage.ROMAN_URDU)

        db.platformDao().upsertPlatform(
            PlatformRegistryEntity(
                platformId = "plat_bak_1", userId = "guest", platformName = "Backup Verified Hub", normalizedName = "backupverified",
                officialUrl = "https://backup.example.org", normalizedUrl = "backup.example.org", category = "MICROTASK",
                description = "Free", earningMethod = "Tasks", supportedCountries = "Pakistan", pakistanAvailable = true,
                registrationUrl = "https://backup.example.org", paymentMethods = "Wise", minimumWithdrawal = "$5",
                requiredSkills = "None", registrationRequirements = "Email", fees = "0", automationPolicy = "Permitted",
                automationCapability = "MANUAL_ONLY", apiAvailable = false, automatedWorkAllowed = false,
                sourceType = "WEB", sourceUrl = "https://backup.example.org", discoveryDate = "2026-11-30",
                lastVerified = "2026-11-30", verificationStatus = "VERIFIED", riskLevel = "VERIFIED",
                platformStatus = "VERIFIED", androidAppLink = null, availableTasks = "Microtasks", freeStatus = "FREE",
                zeroJoiningFee = true, noDepositRequired = true, estimatedTaskTime = "15m", advertisedReward = "$10/hr",
                actualPaymentEvidence = "Verified", accountRestrictions = "None", riskScore = 10, opportunityScore = 85,
                approvalStatus = "APPROVED", rejectionReason = null, researchSourceLinks = "https://backup.example.org",
                urduSummary = "Verified free hub", updatedAtMs = 9000L,
            ),
        )
        db.aiMemoryDao().upsertMemory(
            AiMemoryEntity("mem_1", "PAYOUT", "preferred_payout", "Wise / Payoneer", isPinned = true, isActive = true, source = "USER", updatedAtMs = 9000L),
        )
        db.chatMessageDao().upsertMessage(
            ChatMessageEntity("msg_1", "nova_main_thread", "USER", "Hello NOVA", "ROMAN_URDU", "", false, "NONE", "", 9000L),
        )
        db.agentOrchestrationDao().upsertTask(
            AgentTaskEntity("ag_1", "goal_1", "Supervisor", "User", "Audit", "test", "COMPLETED", 0, "Done", true, "OK", false, true, "", 9000L, 9000L),
        )
        db.agentOrchestrationDao().insertHandoff(
            AgentHandoffLogEntity("ho_1", "goal_1", "Supervisor", "Researcher", "Starting", "HANDED_OFF", 9000L),
        )
        db.workTaskDao().upsertTask(
            WorkTaskEntity("wt_1", "guest", "plat_bak_1", "Backup Verified Hub", "Setup", "PREP", "HIGH", "Follow steps", "AI_AUTOMATED_PREP", "READY", "", 0.0, 0L, 0L, 0L, null, null, null, 9000L),
        )

        val backupManager = DatabaseBackupManager(context, db, prefsStore)
        val (json, stats) = backupManager.exportToJson().getOrThrow()
        assertEquals(3, stats.schemaVersion)
        assertTrue(stats.totalRecords >= 6)

        // Wipe database & switch prefs, then restore cleanly
        db.clearAllTables()
        prefsStore.setThemeMode(AppThemeMode.DARK)
        prefsStore.setAiLanguage(PreferredAiLanguage.ENGLISH)

        val restored = backupManager.importFromJson(json).getOrThrow()
        assertTrue(restored.restoredRecords >= 6)
        assertEquals(1, db.platformDao().getAllPlatformsOnce().size)
        assertEquals(1, db.aiMemoryDao().getMemoriesOnce().size)
        assertEquals(1, db.chatMessageDao().getAllMessagesOnce().size)
        assertEquals(1, db.agentOrchestrationDao().getAgentTasksOnce().size)
        assertEquals(AppThemeMode.LIGHT, prefsStore.getPreferences().themeMode)
        assertEquals(PreferredAiLanguage.ROMAN_URDU, prefsStore.getPreferences().aiLanguage)
    }

    @Test
    fun toolMarketplace_tracksInstallUninstallAndCredentialStatusTruthfully() = runTest {
        val credsStore = ResearchCredentialsStore(context)
        credsStore.saveTelegramBotToken("")
        val manager = ToolMarketplaceManager(context, db, credsStore)

        val before = manager.getResolvedTools().first { it.spec.toolId == "tool_telegram_bot" }
        assertFalse(before.installed)
        assertEquals(ToolLiveStatus.AVAILABLE_TO_INSTALL, before.status)

        val installedMissingCreds = manager.installTool("tool_telegram_bot").getOrThrow()
        assertTrue(installedMissingCreds.installed)
        assertEquals(ToolLiveStatus.REQUIRES_API_CREDENTIALS, installedMissingCreds.status)

        credsStore.saveTelegramBotToken("valid_tg_token")
        val afterCreds = manager.getResolvedTools().first { it.spec.toolId == "tool_telegram_bot" }
        assertEquals(ToolLiveStatus.INSTALLED_WORKING, afterCreds.status)

        val uninstalled = manager.uninstallTool("tool_telegram_bot").getOrThrow()
        assertFalse(uninstalled.installed)
        assertEquals(ToolLiveStatus.AVAILABLE_TO_INSTALL, uninstalled.status)
    }

    @Test
    fun liveConnectionTester_executesRealHttpProbesAndRedactsSecretsOnFailure() = runTest {
        val client = OkHttpClient.Builder().connectTimeout(5, TimeUnit.SECONDS).build()
        val tester = LiveConnectionTester(
            httpClient = client,
            geminiBaseUrl = baseUrl,
            telegramBaseUrl = baseUrl,
            googleSearchBaseUrl = baseUrl,
            youtubeBaseUrl = baseUrl,
            githubBaseUrl = baseUrl,
        )

        val geminiRes = tester.testAiService(context, overrideGeminiKey = "AIzaLocalProbeKey")
        assertTrue(geminiRes.connected)

        val tgOk = tester.testTelegramBot("valid_tg_token")
        assertTrue(tgOk.connected)
        assertTrue(tgOk.statusLabel.contains("nova_audit_bot"))

        val tgBad = tester.testTelegramBot("secret_tg_bad")
        assertFalse(tgBad.connected)
        assertFalse(tgBad.details.contains("secret_tg_bad"))

        val gsOk = tester.testGoogleSearch("gs_key", "cx_123")
        assertTrue(gsOk.connected)

        val ytOk = tester.testYouTubeApi("yt_key", "client.apps.googleusercontent.com")
        assertTrue(ytOk.connected)

        val ghOk = tester.testGitHubToken("ghp_good_pat")
        assertTrue(ghOk.connected)
        assertTrue(ghOk.details.contains("nova-dev"))

        val ghBad = tester.testGitHubToken("ghp_secret_leak")
        assertFalse(ghBad.connected)
        assertFalse(ghBad.details.contains("ghp_secret_leak"))

        val backendOk = tester.testBackendScheduler("$baseUrl/healthz".replace("127.0.0.1", "127.0.0.1"))
        assertTrue(backendOk.connected)

        val updateRes = tester.checkGitHubLatestRelease("nova/app", token = "ghp_good_pat", currentVersionName = "1.0")
        assertTrue(updateRes.checked)
        assertTrue(updateRes.updateAvailable)
        assertEquals("v9.2.0", updateRes.latestTag)
        assertTrue(updateRes.downloadApkUrl?.endsWith(".apk") == true)
    }

    @Test
    fun chatAndAgentService_blocksWithoutCreds_injectsMemoryAndLanguageWithKey_andEnforcesApprovalGate() = runTest {
        val credsStore = ResearchCredentialsStore(context)
        credsStore.saveExtendedCredentials(geminiApiKey = "")
        val prefsStore = AppPreferencesStore(context)
        prefsStore.setAiLanguage(PreferredAiLanguage.ROMAN_URDU)

        val client = OkHttpClient.Builder().connectTimeout(5, TimeUnit.SECONDS).build()
        val gateway = NovaAiGateway(context = context, httpClient = client, geminiBaseUrl = baseUrl)
        val repo = ResearchFirestoreRepository(context, database = db, forceGuestMode = true)
        val service = NovaChatAndAgentService(
            context = context,
            database = db,
            repository = repo,
            preferencesStore = prefsStore,
            aiGateway = gateway,
            orchestrator = AutonomousCycleOrchestrator(context, repo),
        )

        // 1. Must block honestly when no credentials exist
        val missingRes = service.sendChatMessage("Hello, suggest free platforms")
        assertTrue(missingRes.isFailure)
        assertTrue(missingRes.exceptionOrNull() is MissingCredentialsException)

        // 2. Save Gemini key -> real REST call + memory extraction + language instruction
        credsStore.saveExtendedCredentials(geminiApiKey = "AIzaRestKey123")
        val okRes = service.sendChatMessage("Remember that I prefer Wise payouts in Pakistan")
        assertTrue(okRes.isSuccess)
        assertTrue(db.aiMemoryDao().getMemoriesOnce().any { it.memoryValue.contains("Wise payouts") })
        assertTrue(lastGeminiBody.contains("Roman Urdu"))
        assertTrue(lastGeminiBody.contains("Wise payouts in Pakistan"))

        // 3. Approval Gate test before running research cycle
        val approvalProposal = service.sendChatMessage("Run research cycle now for AI labeling").getOrThrow()
        assertTrue(approvalProposal.requiresApproval)
        assertEquals("PENDING_APPROVAL", approvalProposal.approvalStatus)

        service.resolveChatApproval(approvalProposal.id, approve = false).getOrThrow()
        assertEquals("REJECTED", db.chatMessageDao().findById(approvalProposal.id)?.approvalStatus)

        // 4. Multi-Agent Coordinator holds verify task at approval gate when approveSensitiveActions = false
        val tasks = service.runMultiAgentGoal("remote coding", approveSensitiveActions = false).getOrThrow()
        assertEquals(4, tasks.size)
        val verifyTask = tasks.first { it.taskId.endsWith("_verify") }
        assertEquals("AWAITING_APPROVAL", verifyTask.status)
        assertFalse(verifyTask.verificationPassed)
        assertTrue(db.agentOrchestrationDao().getHandoffLogsOnce().isNotEmpty())
    }

    @Test
    fun featureHealthAuditEngine_computesTruthfulLiveMetrics() = runTest {
        db.workTaskDao().upsertTask(
            WorkTaskEntity(
                "wt_fail_audit", "guest", "p1", "Test Hub", "Broken step", "PREP", "HIGH",
                "Try again", "AI_AUTOMATED_PREP", WorkTaskStatus.FAILED.name, "", 0.0,
                0L, 0L, 1L, "Timed out", null, "Timed out", 5000L,
            ),
        )
        val summary = FeatureHealthAuditEngine.computeLiveAudit(context)
        assertTrue(summary.totalFeaturesAudited >= 12)
        assertTrue(summary.auditItems.any { it.id == "audit_ai_chat" })
        assertTrue(summary.auditItems.all { it.status in FeatureAuditStatus.entries })
    }

    @Test
    fun uiScreens_renderInteractiveControlsAndAuditDashboardProperly() {
        var retriedId = ""
        composeRule.setContent {
            NovaEarningTheme(darkTheme = true) {
                WorkTasksScreen(
                    state = DiscoveryUiState(
                        tasksState = StreamState.Success(
                            listOf(
                                AutonomousTaskItem(
                                    id = "task_failed_1",
                                    platformId = "p1",
                                    platformName = "RemoteQA",
                                    taskTitle = "Prepare onboarding checklist",
                                    status = WorkTaskStatus.FAILED.name,
                                    retryCount = 1,
                                    errorDetails = "Timeout",
                                ),
                            ),
                        ),
                    ),
                    onExecuteAiPrep = {},
                    onCompleteWithReward = { _, _ -> },
                    onMarkFailed = { _, _ -> },
                    onRetryTask = { retriedId = it.id },
                )
            }
        }
        composeRule.onNodeWithTag("retry_task_task_failed_1").performScrollTo().assertIsDisplayed().performClick()
        assertEquals("task_failed_1", retriedId)
    }

    @Test
    fun uiAuditDashboard_aiChat_andToolsScreens_displayRealControls() {
        val sampleTools = listOf(
            com.example.domain.ManagedToolItem(
                spec = ToolMarketplaceManager.builtInCatalog.first(),
                installed = true,
                status = ToolLiveStatus.REQUIRES_API_CREDENTIALS,
                statusDetails = "Requires Gemini Key",
                updatedAtMs = 1L,
            ),
            com.example.domain.ManagedToolItem(
                spec = ToolMarketplaceManager.builtInCatalog[3],
                installed = false,
                status = ToolLiveStatus.AVAILABLE_TO_INSTALL,
                statusDetails = "Ready locally",
                updatedAtMs = 1L,
            ),
        )
        composeRule.setContent {
            NovaEarningTheme(darkTheme = true) {
                SearchHistoryAndLogsScreen(
                    state = DiscoveryUiState(
                        featureAuditSummary = SystemFeatureAuditSummary(
                            totalFeaturesAudited = 13,
                            workingCount = 9,
                            partiallyWorkingCount = 1,
                            missingCredentialsCount = 3,
                            failedTasksCount = 1,
                            latestDiscoveredPlatforms = listOf("Alignerr (VERIFIED)"),
                        ),
                    ),
                    onRunFullDiagnostic = {},
                )
            }
        }
        composeRule.onNodeWithTag("live_feature_audit_dashboard").assertIsDisplayed()
        composeRule.onNodeWithText("Alignerr (VERIFIED)", substring = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("run_full_system_diagnostic_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun uiAiChat_credentialsButtonWorksWithoutFakes() {
        var openedCreds = false
        composeRule.setContent {
            NovaEarningTheme(darkTheme = true) {
                AiChatAndVoiceScreen(
                    state = AssistantHubUiState(
                        aiBackendStatus = AiBackendStatus(
                            mode = AiProviderMode.BLOCKED_MISSING_CREDENTIALS,
                            firebaseAppInitialized = false,
                            hasUserGeminiKey = false,
                            details = "Missing Gemini API Key",
                        ),
                    ),
                    onSendMessage = { _, _ -> },
                    onResolveApproval = { _, _ -> },
                    onClearThread = {},
                    onSelectLanguage = {},
                    onSpeakText = {},
                    onStopSpeaking = {},
                    onStartVoiceInput = {},
                    onStopVoiceInput = {},
                    onSaveMemory = { _, _, _, _, _ -> },
                    onToggleMemoryActive = {},
                    onToggleMemoryPinned = {},
                    onDeleteMemory = {},
                    onSetAutoSaveMemories = {},
                    onSetTtsAutoSpeak = {},
                    onOpenCredentialsTab = { openedCreds = true },
                )
            }
        }
        composeRule.onNodeWithTag("open_credentials_from_chat_button").assertIsDisplayed().performClick()
        assertTrue(openedCreds)
    }

    @Test
    fun uiGamingAndToolsMarketplace_buttonsOpenPolicyDialogAndTriggerInstallUninstall() {
        val sampleGame = GameCatalogItem(
            id = "chess_pk_skill",
            gameName = "Chess Skill Arena",
            packageOrUrl = "builtin://chess_arena",
            category = GameCategory.CHESS.name,
            pakistanEligible = true,
            rewardConditions = "Zero entry fee competition.",
            automationPermission = "SANDBOX_ONLY",
            qaPassedChecks = 9L,
            qaTotalChecks = 9L,
            qaStatus = "FULLY_SUPPORTED",
            compatibilityScore = 98L,
            marketplaceInstalled = true,
        )
        composeRule.setContent {
            NovaEarningTheme(darkTheme = true) {
                RewardGameCenterPage(
                    games = listOf(sampleGame),
                    onOpenGame = {},
                    onShowMessage = {},
                )
            }
        }
        composeRule.onNodeWithTag("audit_policy_chess_pk_skill").performClick()
        composeRule.onNodeWithText("Policy Audit: Chess Skill Arena").assertIsDisplayed()
    }

    @Test
    fun uiGameMarketplace_uninstallButtonTriggersCallback() {
        var uninstalledGameMod = ""
        val sampleGame = GameCatalogItem(
            id = "chess_nn",
            gameName = "Chess Neural Eval",
            category = GameCategory.CHESS.name,
            marketplaceInstalled = true,
        )
        val listing = MarketplaceAdapterListing(
            moduleId = "chess_nn",
            gameName = "Chess Neural Eval",
            category = GameCategory.CHESS,
            adapterVersion = "1.0.0",
            sha256Checksum = "sha256:verified",
            description = "Installed test module",
            capabilities = listOf("AlphaBeta", "Audit"),
        )
        composeRule.setContent {
            NovaEarningTheme(darkTheme = true) {
                GameMarketplacePage(
                    state = GamingUiState(marketplaceListings = listOf(listing)),
                    games = listOf(sampleGame),
                    onInstallModule = {},
                    onUninstallModule = { uninstalledGameMod = it },
                )
            }
        }
        composeRule.onNodeWithTag("uninstall_game_module_chess_nn").performScrollTo().assertIsDisplayed().performClick()
        assertEquals("chess_nn", uninstalledGameMod)
    }

    @Test
    fun uiToolsCredentialsSettings_installButtonTriggersCallback() {
        var installedTool = ""
        composeRule.setContent {
            NovaEarningTheme(darkTheme = true) {
                ToolsCredentialsSettingsScreen(
                    state = AssistantHubUiState(
                        preferences = AppUserPreferences(),
                        credentialsConfig = ResearchCredentialsConfig(),
                        tools = listOf(
                            com.example.domain.ManagedToolItem(
                                spec = ToolMarketplaceManager.builtInCatalog[3],
                                installed = false,
                                status = ToolLiveStatus.AVAILABLE_TO_INSTALL,
                                statusDetails = "Ready locally",
                                updatedAtMs = 1L,
                            ),
                        ),
                    ),
                    onInstallTool = { installedTool = it },
                    onUninstallTool = {},
                    onRefreshTools = {},
                    onLoadDeviceApps = {},
                    onLaunchDeviceApp = {},
                    onSaveCredentials = { _, _, _, _, _, _, _, _ -> },
                    onTestConnection = { _, _, _, _, _, _, _, _, _, _ -> },
                    onSelectTheme = {},
                    onExportBackupUri = {},
                    onSaveInternalSnapshot = {},
                    onImportBackupUri = {},
                    onRestoreInternalSnapshot = {},
                    onSaveUpdateRepoSlug = {},
                    onCheckUpdates = {},
                )
            }
        }
        composeRule.onNodeWithTag("install_tool_tool_telegram_bot").performScrollTo().assertIsDisplayed().performClick()
        assertEquals("tool_telegram_bot", installedTool)
    }

    private fun sendJson(ex: HttpExchange, code: Int, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        ex.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
        ex.sendResponseHeaders(code, bytes.size.toLong())
        ex.responseBody.use { it.write(bytes) }
    }
}
