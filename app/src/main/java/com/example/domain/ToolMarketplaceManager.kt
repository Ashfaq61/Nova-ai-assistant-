package com.example.domain

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import com.example.background.ConnectivityMonitor
import com.example.background.ReliabilityDiagnosticEngine
import com.example.data.local.ResearchCredentialsConfig
import com.example.data.local.ResearchCredentialsStore
import com.example.data.local.db.InstalledToolEntity
import com.example.data.local.db.NovaDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class ToolLiveStatus(val label: String) {
    INSTALLED_WORKING("Installed & Working"),
    AVAILABLE_TO_INSTALL("Available to Install"),
    REQUIRES_API_CREDENTIALS("Requires API Credentials"),
    REQUIRES_PERMISSION("Requires Permission"),
    UNSUPPORTED_ON_DEVICE("Unsupported on Device"),
    FAILED_INSTALLATION("Failed Installation"),
}

data class BuiltInToolSpec(
    val toolId: String,
    val displayName: String,
    val category: String,
    val version: String,
    val description: String,
    val defaultInstalled: Boolean,
)

data class ManagedToolItem(
    val spec: BuiltInToolSpec,
    val installed: Boolean,
    val status: ToolLiveStatus,
    val statusDetails: String,
    val updatedAtMs: Long,
)

data class LaunchableAppInfo(
    val appName: String,
    val packageName: String,
)

class ToolMarketplaceManager(
    private val context: Context,
    private val database: NovaDatabase = NovaDatabase.getInstance(context),
    private val credentialsStore: ResearchCredentialsStore = ResearchCredentialsStore(context),
) {
    private val appContext = context.applicationContext

    suspend fun ensureDefaultToolsSeeded() = withContext(Dispatchers.IO) {
        val dao = database.installedToolDao()
        val existing = dao.getInstalledToolsOnce().associateBy { it.toolId }
        val now = System.currentTimeMillis()
        val toInsert = builtInCatalog.mapNotNull { spec ->
            if (existing.containsKey(spec.toolId)) null
            else InstalledToolEntity(
                toolId = spec.toolId,
                displayName = spec.displayName,
                category = spec.category,
                installed = spec.defaultInstalled,
                installedVersion = spec.version,
                lastCheckStatus = if (spec.defaultInstalled) ToolLiveStatus.INSTALLED_WORKING.name else ToolLiveStatus.AVAILABLE_TO_INSTALL.name,
                lastCheckDetails = spec.description,
                updatedAtMs = now,
            )
        }
        if (toInsert.isNotEmpty()) dao.upsertAll(toInsert)
    }

    suspend fun getResolvedTools(): List<ManagedToolItem> = withContext(Dispatchers.IO) {
        ensureDefaultToolsSeeded()
        val dbMap = database.installedToolDao().getInstalledToolsOnce().associateBy { it.toolId }
        val creds = runCatching { credentialsStore.getConfig() }.getOrDefault(ResearchCredentialsConfig())
        val aiStatus = NovaAiGateway(appContext).getBackendStatus()
        val net = ConnectivityMonitor.currentSnapshot(appContext)
        val hasMicPerm = ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        val sttSupported = runCatching { SpeechRecognizer.isRecognitionAvailable(appContext) }.getOrDefault(false)
        val a11yEnabled = runCatching { ReliabilityDiagnosticEngine.isAccessibilityServiceEnabled(appContext) }.getOrDefault(false)

        builtInCatalog.map { spec ->
            val entity = dbMap[spec.toolId]
            val isInstalled = entity?.installed ?: spec.defaultInstalled
            val (liveStatus, details) = evaluateToolStatus(
                spec = spec,
                installed = isInstalled,
                lastCheckStatus = entity?.lastCheckStatus,
                creds = creds,
                aiMode = aiStatus.mode,
                isOnline = net.isOnline,
                hasMicPerm = hasMicPerm,
                sttSupported = sttSupported,
                a11yEnabled = a11yEnabled,
            )
            ManagedToolItem(
                spec = spec,
                installed = isInstalled,
                status = liveStatus,
                statusDetails = details,
                updatedAtMs = entity?.updatedAtMs ?: 0L,
            )
        }
    }

    suspend fun installTool(toolId: String): Result<ManagedToolItem> = withContext(Dispatchers.IO) {
        ensureDefaultToolsSeeded()
        val spec = builtInCatalog.firstOrNull { it.toolId == toolId }
            ?: return@withContext Result.failure(IllegalArgumentException("Unknown tool ID: $toolId"))
        val now = System.currentTimeMillis()
        database.installedToolDao().upsertTool(
            InstalledToolEntity(
                toolId = spec.toolId,
                displayName = spec.displayName,
                category = spec.category,
                installed = true,
                installedVersion = spec.version,
                lastCheckStatus = ToolLiveStatus.INSTALLED_WORKING.name,
                lastCheckDetails = "Activated built-in verified module v${spec.version}.",
                updatedAtMs = now,
            ),
        )
        val resolved = getResolvedTools().first { it.spec.toolId == toolId }
        Result.success(resolved)
    }

    suspend fun uninstallTool(toolId: String): Result<ManagedToolItem> = withContext(Dispatchers.IO) {
        ensureDefaultToolsSeeded()
        val spec = builtInCatalog.firstOrNull { it.toolId == toolId }
            ?: return@withContext Result.failure(IllegalArgumentException("Unknown tool ID: $toolId"))
        val now = System.currentTimeMillis()
        database.installedToolDao().upsertTool(
            InstalledToolEntity(
                toolId = spec.toolId,
                displayName = spec.displayName,
                category = spec.category,
                installed = false,
                installedVersion = spec.version,
                lastCheckStatus = ToolLiveStatus.AVAILABLE_TO_INSTALL.name,
                lastCheckDetails = "Uninstalled/deactivated by user.",
                updatedAtMs = now,
            ),
        )
        val resolved = getResolvedTools().first { it.spec.toolId == toolId }
        Result.success(resolved)
    }

    suspend fun queryLaunchableDeviceApps(limit: Int = 40): List<LaunchableAppInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val pm = appContext.packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = pm.queryIntentActivities(intent, 0)
            resolved.mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == appContext.packageName) return@mapNotNull null
                val label = info.loadLabel(pm).toString().trim().ifBlank { pkg }
                LaunchableAppInfo(appName = label, packageName = pkg)
            }
                .distinctBy { it.packageName }
                .sortedBy { it.appName.lowercase() }
                .take(limit)
        }.getOrDefault(emptyList())
    }

    fun launchInstalledApp(packageName: String): Result<Unit> {
        return runCatching {
            val launchIntent = appContext.packageManager.getLaunchIntentForPackage(packageName)
                ?: error("App '$packageName' cannot be launched or is no longer installed.")
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            appContext.startActivity(launchIntent)
        }
    }

    private fun evaluateToolStatus(
        spec: BuiltInToolSpec,
        installed: Boolean,
        lastCheckStatus: String?,
        creds: ResearchCredentialsConfig,
        aiMode: AiProviderMode,
        isOnline: Boolean,
        hasMicPerm: Boolean,
        sttSupported: Boolean,
        a11yEnabled: Boolean,
    ): Pair<ToolLiveStatus, String> {
        if (lastCheckStatus == ToolLiveStatus.FAILED_INSTALLATION.name) {
            return ToolLiveStatus.FAILED_INSTALLATION to "Previous activation reported failure. Tap Install to retry."
        }
        if (!installed) {
            return ToolLiveStatus.AVAILABLE_TO_INSTALL to "${spec.description} (Ready to activate locally — no external DEX download.)"
        }

        return when (spec.toolId) {
            "tool_ai_chat_memory" -> {
                if (aiMode == AiProviderMode.BLOCKED_MISSING_CREDENTIALS) {
                    ToolLiveStatus.REQUIRES_API_CREDENTIALS to "Requires google-services.json (Firebase AI) OR user Gemini API key."
                } else {
                    ToolLiveStatus.INSTALLED_WORKING to "Active (${aiMode.label}) + Room persistent memory."
                }
            }

            "tool_vision_ocr" -> {
                if (aiMode == AiProviderMode.BLOCKED_MISSING_CREDENTIALS) {
                    ToolLiveStatus.REQUIRES_API_CREDENTIALS to "Photo Picker works locally; AI image understanding needs Firebase AI OR Gemini API key."
                } else {
                    ToolLiveStatus.INSTALLED_WORKING to "Active (${aiMode.label}) + zero-permission Android Photo Picker."
                }
            }

            "tool_telegram_bot" -> {
                if (!creds.hasTelegramBotToken) {
                    ToolLiveStatus.REQUIRES_API_CREDENTIALS to "Requires BotFather token in Credentials Manager for private/admin channels."
                } else {
                    ToolLiveStatus.INSTALLED_WORKING to "Encrypted Telegram Bot token stored and ready."
                }
            }

            "tool_youtube_api" -> {
                if (!creds.hasYouTubeApiKey) {
                    ToolLiveStatus.REQUIRES_API_CREDENTIALS to "YouTube Data API v3 key missing (public HTML fallback stays active separately)."
                } else {
                    ToolLiveStatus.INSTALLED_WORKING to "Encrypted YouTube Data API v3 key configured."
                }
            }

            "tool_google_search" -> {
                if (!creds.hasGoogleSearchKey || creds.googleSearchCx.isBlank()) {
                    ToolLiveStatus.REQUIRES_API_CREDENTIALS to "Requires Google Custom Search API Key + CX ID."
                } else {
                    ToolLiveStatus.INSTALLED_WORKING to "Custom Search API Key & CX configured."
                }
            }

            "tool_voice_stt" -> {
                when {
                    !sttSupported -> ToolLiveStatus.UNSUPPORTED_ON_DEVICE to "Android SpeechRecognizer service is not present on this device."
                    !hasMicPerm -> ToolLiveStatus.REQUIRES_PERMISSION to "Microphone (RECORD_AUDIO) permission needed when starting voice input."
                    else -> ToolLiveStatus.INSTALLED_WORKING to "On-device SpeechRecognizer active with microphone permission."
                }
            }

            "tool_a11y_inspector" -> {
                if (!a11yEnabled) {
                    ToolLiveStatus.REQUIRES_PERMISSION to "Enable NOVA Foreground Task Assistant in Android Accessibility Settings."
                } else {
                    ToolLiveStatus.INSTALLED_WORKING to "Accessibility visibility monitor connected."
                }
            }

            "tool_web_research", "tool_telegram_preview" -> {
                if (!isOnline) {
                    ToolLiveStatus.INSTALLED_WORKING to "Installed — currently offline (will run when network returns)."
                } else {
                    ToolLiveStatus.INSTALLED_WORKING to "${spec.description} Online & ready."
                }
            }

            else -> ToolLiveStatus.INSTALLED_WORKING to spec.description
        }
    }

    companion object {
        val builtInCatalog: List<BuiltInToolSpec> = listOf(
            BuiltInToolSpec(
                toolId = "tool_ai_chat_memory",
                displayName = "AI Chat & Memory Engine",
                category = "AI Assistant",
                version = "2.0.0",
                description = "Multi-language (English / Roman Urdu / Urdu) assistant with Room-backed user memories and approval gates.",
                defaultInstalled = true,
            ),
            BuiltInToolSpec(
                toolId = "tool_web_research",
                displayName = "Web & Earning Discovery",
                category = "Research",
                version = "2.1.0",
                description = "Live RemoteOK, Remotive, Arbeitnow, Jobicy, HN, GitHub, Reddit & DDG scraper with scam filtering.",
                defaultInstalled = true,
            ),
            BuiltInToolSpec(
                toolId = "tool_telegram_preview",
                displayName = "Telegram Public Channel Reader",
                category = "Telegram",
                version = "1.5.0",
                description = "Ingests public t.me channel posts & links directly over HTTPS without private keys.",
                defaultInstalled = true,
            ),
            BuiltInToolSpec(
                toolId = "tool_telegram_bot",
                displayName = "Telegram Bot API Connector",
                category = "Telegram",
                version = "1.4.0",
                description = "Official Telegram Bot API getUpdates/getChat ingestion for bot-managed channels.",
                defaultInstalled = false,
            ),
            BuiltInToolSpec(
                toolId = "tool_youtube_api",
                displayName = "YouTube Data API v3 Tool",
                category = "Research",
                version = "1.3.0",
                description = "Structured YouTube search & metadata lookup using official Google Data API v3.",
                defaultInstalled = false,
            ),
            BuiltInToolSpec(
                toolId = "tool_google_search",
                displayName = "Google Custom Search Engine",
                category = "Research",
                version = "1.2.0",
                description = "Programmable Google Custom Search API integration for higher-recall discovery.",
                defaultInstalled = false,
            ),
            BuiltInToolSpec(
                toolId = "tool_voice_stt",
                displayName = "Voice Speech-to-Text (Mic)",
                category = "Voice & Accessibility",
                version = "1.1.0",
                description = "Permission-gated Android SpeechRecognizer voice input in Chat.",
                defaultInstalled = true,
            ),
            BuiltInToolSpec(
                toolId = "tool_tts_speaker",
                displayName = "Voice Text-to-Speech Reader",
                category = "Voice & Accessibility",
                version = "1.1.0",
                description = "Android TextToSpeech audio playback for English, Roman Urdu, and Urdu replies.",
                defaultInstalled = true,
            ),
            BuiltInToolSpec(
                toolId = "tool_vision_ocr",
                displayName = "Multimodal Photo & Screen Vision",
                category = "Vision",
                version = "1.5.0",
                description = "Zero-permission Photo Picker + Gemini multimodal image/screen inspection.",
                defaultInstalled = true,
            ),
            BuiltInToolSpec(
                toolId = "tool_a11y_inspector",
                displayName = "Accessibility Foreground Monitor",
                category = "Voice & Accessibility",
                version = "1.2.0",
                description = "User-authorized Android AccessibilityService observing active app state safely.",
                defaultInstalled = false,
            ),
            BuiltInToolSpec(
                toolId = "tool_multi_agent",
                displayName = "Multi-Agent Coordinator",
                category = "Automation",
                version = "2.0.0",
                description = "Supervisor + Web Researcher + Telegram + Verifier + Work Prep agents with retries & verification.",
                defaultInstalled = true,
            ),
            BuiltInToolSpec(
                toolId = "tool_backup_restore",
                displayName = "Database Backup & Restore",
                category = "Storage & Sync",
                version = "2.0.0",
                description = "Exports & restores all 12 Room tables + preferences cleanly via Android SAF.",
                defaultInstalled = true,
            ),
        )
    }
}
