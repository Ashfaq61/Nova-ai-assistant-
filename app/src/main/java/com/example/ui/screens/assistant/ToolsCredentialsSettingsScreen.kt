package com.example.ui.screens.assistant

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.local.AppThemeMode
import com.example.data.remote.ConnectionProbeResult
import com.example.domain.ManagedToolItem
import com.example.domain.ToolLiveStatus
import com.example.ui.AssistantHubUiState
import com.example.ui.components.NovaPanelCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.openExternalHttpsUrl

private enum class ToolsSubSection(val label: String, val tag: String) {
    TOOLS("Tool Marketplace & Apps", "subtab_tools_market"),
    CREDENTIALS("API Keys & Live Tests", "subtab_api_credentials"),
    SYSTEM("Theme, Backup & Updates", "subtab_theme_backup"),
}

@Composable
fun ToolsCredentialsSettingsScreen(
    state: AssistantHubUiState,
    onInstallTool: (String) -> Unit,
    onUninstallTool: (String) -> Unit,
    onRefreshTools: () -> Unit,
    onLoadDeviceApps: () -> Unit,
    onLaunchDeviceApp: (String) -> Unit,
    onSaveCredentials: (
        geminiKey: String?,
        googleKey: String?,
        googleCx: String?,
        youtubeKey: String?,
        youtubeOAuthClientId: String?,
        telegramBotToken: String?,
        backendUrl: String?,
        backendToken: String?,
    ) -> Unit,
    onTestConnection: (
        serviceId: String,
        geminiKey: String,
        googleKey: String,
        googleCx: String,
        youtubeKey: String,
        youtubeOAuth: String,
        telegramToken: String,
        githubToken: String,
        backendUrl: String,
        backendToken: String,
    ) -> Unit,
    onSelectTheme: (AppThemeMode) -> Unit,
    onExportBackupUri: (Uri) -> Unit,
    onSaveInternalSnapshot: () -> Unit,
    onImportBackupUri: (Uri) -> Unit,
    onRestoreInternalSnapshot: () -> Unit,
    onSaveUpdateRepoSlug: (String) -> Unit,
    onCheckUpdates: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var activeSection by rememberSaveable { mutableStateOf(ToolsSubSection.TOOLS) }
    var showAppLauncherDialog by rememberSaveable { mutableStateOf(false) }

    // Credential input fields (blank means keep existing encrypted secret unless explicitly cleared)
    var geminiKeyInput by rememberSaveable { mutableStateOf("") }
    var googleKeyInput by rememberSaveable { mutableStateOf("") }
    var googleCxInput by rememberSaveable(state.credentialsConfig.googleSearchCx) {
        mutableStateOf(state.credentialsConfig.googleSearchCx)
    }
    var youtubeKeyInput by rememberSaveable { mutableStateOf("") }
    var youtubeOAuthInput by rememberSaveable(state.credentialsConfig.youtubeOAuthClientId) {
        mutableStateOf(state.credentialsConfig.youtubeOAuthClientId)
    }
    var telegramTokenInput by rememberSaveable { mutableStateOf("") }
    var githubTestTokenInput by rememberSaveable { mutableStateOf("") }
    var backendUrlInput by rememberSaveable(state.backgroundConfig.backendSchedulerUrl) {
        mutableStateOf(state.backgroundConfig.backendSchedulerUrl)
    }
    var backendTokenInput by rememberSaveable { mutableStateOf("") }

    var repoSlugInput by rememberSaveable(state.preferences.updateRepoSlug, state.githubConfig.ownerLogin, state.githubConfig.repoName) {
        mutableStateOf(
            state.preferences.updateRepoSlug.ifBlank {
                if (state.githubConfig.ownerLogin.isNotBlank() && state.githubConfig.repoName.isNotBlank()) {
                    "${state.githubConfig.ownerLogin}/${state.githubConfig.repoName}"
                } else {
                    ""
                }
            },
        )
    }

    val exportDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) onExportBackupUri(uri)
    }

    val importDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onImportBackupUri(uri)
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 780.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ToolsSubSection.entries.forEach { sec ->
                        FilterChip(
                            selected = activeSection == sec,
                            onClick = { activeSection = sec },
                            label = { Text(sec.label) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag(sec.tag),
                        )
                    }
                }
            }

            when (activeSection) {
                ToolsSubSection.TOOLS -> {
                    item {
                        NovaPanelCard {
                            SectionHeader(
                                title = "Verified Tool Marketplace & App Launcher",
                                icon = Icons.Filled.Build,
                            )
                            Text(
                                text = "Every tool below is a compiled, policy-compliant built-in module — zero dynamic code download. Statuses reflect live credentials, permissions, and device capability.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Button(
                                    onClick = {
                                        onLoadDeviceApps()
                                        showAppLauncherDialog = true
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("open_device_app_launcher_button"),
                                ) {
                                    Icon(Icons.Filled.Apps, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Launch Installed Apps")
                                }
                                OutlinedButton(
                                    onClick = onRefreshTools,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("refresh_tools_status_button"),
                                ) {
                                    Text("Re-check All")
                                }
                            }
                        }
                    }

                    items(state.tools, key = { it.spec.toolId }) { item ->
                        ToolMarketplaceCard(
                            item = item,
                            onInstall = { onInstallTool(item.spec.toolId) },
                            onUninstall = { onUninstallTool(item.spec.toolId) },
                            onConfigureCredentials = { activeSection = ToolsSubSection.CREDENTIALS },
                        )
                    }
                }

                ToolsSubSection.CREDENTIALS -> {
                    item {
                        NovaPanelCard {
                            SectionHeader(
                                title = "API Credentials & Live Connection Tests",
                                icon = Icons.Filled.Key,
                            )
                            Text(
                                text = "Secrets are encrypted locally and never bundled into backups or logged in clear text. Tap \"Test Live Connection\" to run a real network/SDK probe against the service.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    item {
                        CredentialServiceCard(
                            serviceId = "ai_service",
                            title = "Firebase AI Logic / Gemini API",
                            configuredSummary = "Firebase AI ready=${state.aiBackendStatus.firebaseAppInitialized} • Encrypted Gemini Key saved=${state.credentialsConfig.hasGeminiApiKey}",
                            probing = state.probingServiceId == "ai_service",
                            probeResult = state.probeResults["ai_service"],
                            onSave = {
                                onSaveCredentials(geminiKeyInput, null, null, null, null, null, null, null)
                                geminiKeyInput = ""
                            },
                            onClear = {
                                onSaveCredentials("", null, null, null, null, null, null, null)
                                geminiKeyInput = ""
                            },
                            onTest = {
                                onTestConnection(
                                    "ai_service",
                                    geminiKeyInput, googleKeyInput, googleCxInput,
                                    youtubeKeyInput, youtubeOAuthInput, telegramTokenInput,
                                    githubTestTokenInput, backendUrlInput, backendTokenInput,
                                )
                            },
                            fieldsContent = {
                                OutlinedTextField(
                                    value = geminiKeyInput,
                                    onValueChange = { geminiKeyInput = it },
                                    label = { Text("Optional Gemini API Key (for Guest/Local builds)") },
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("cred_gemini_key_input"),
                                )
                            },
                        )
                    }

                    item {
                        CredentialServiceCard(
                            serviceId = "telegram_bot",
                            title = "Telegram Bot API Token",
                            configuredSummary = if (state.credentialsConfig.hasTelegramBotToken) {
                                "Encrypted BotFather token saved (Bot API active)."
                            } else {
                                "Public preview works without token; Bot Admin / Private requires BotFather token."
                            },
                            probing = state.probingServiceId == "telegram_bot",
                            probeResult = state.probeResults["telegram_bot"],
                            onSave = {
                                onSaveCredentials(null, null, null, null, null, telegramTokenInput, null, null)
                                telegramTokenInput = ""
                            },
                            onClear = {
                                onSaveCredentials(null, null, null, null, null, "", null, null)
                                telegramTokenInput = ""
                            },
                            onTest = {
                                onTestConnection(
                                    "telegram_bot",
                                    geminiKeyInput, googleKeyInput, googleCxInput,
                                    youtubeKeyInput, youtubeOAuthInput, telegramTokenInput,
                                    githubTestTokenInput, backendUrlInput, backendTokenInput,
                                )
                            },
                            fieldsContent = {
                                OutlinedTextField(
                                    value = telegramTokenInput,
                                    onValueChange = { telegramTokenInput = it },
                                    label = { Text("BotFather Token (e.g. 123456:ABC...)") },
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("cred_telegram_token_input"),
                                )
                            },
                        )
                    }

                    item {
                        CredentialServiceCard(
                            serviceId = "google_search",
                            title = "Google Custom Search API",
                            configuredSummary = "API Key saved=${state.credentialsConfig.hasGoogleSearchKey} • CX=${state.credentialsConfig.googleSearchCx.ifBlank { "Not set" }}",
                            probing = state.probingServiceId == "google_search",
                            probeResult = state.probeResults["google_search"],
                            onSave = {
                                onSaveCredentials(null, googleKeyInput, googleCxInput, null, null, null, null, null)
                                googleKeyInput = ""
                            },
                            onClear = {
                                onSaveCredentials(null, "", "", null, null, null, null, null)
                                googleKeyInput = ""
                                googleCxInput = ""
                            },
                            onTest = {
                                onTestConnection(
                                    "google_search",
                                    geminiKeyInput, googleKeyInput, googleCxInput,
                                    youtubeKeyInput, youtubeOAuthInput, telegramTokenInput,
                                    githubTestTokenInput, backendUrlInput, backendTokenInput,
                                )
                            },
                            fieldsContent = {
                                OutlinedTextField(
                                    value = googleKeyInput,
                                    onValueChange = { googleKeyInput = it },
                                    label = { Text("Google Custom Search API Key") },
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("cred_google_key_input"),
                                )
                                OutlinedTextField(
                                    value = googleCxInput,
                                    onValueChange = { googleCxInput = it },
                                    label = { Text("Search Engine CX ID") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("cred_google_cx_input"),
                                )
                            },
                        )
                    }

                    item {
                        CredentialServiceCard(
                            serviceId = "youtube_api",
                            title = "YouTube Data API v3 & OAuth Client ID",
                            configuredSummary = "API Key saved=${state.credentialsConfig.hasYouTubeApiKey} • OAuth Client ID=${state.credentialsConfig.youtubeOAuthClientId.ifBlank { "Not set" }}",
                            probing = state.probingServiceId == "youtube_api",
                            probeResult = state.probeResults["youtube_api"],
                            onSave = {
                                onSaveCredentials(null, null, null, youtubeKeyInput, youtubeOAuthInput, null, null, null)
                                youtubeKeyInput = ""
                            },
                            onClear = {
                                onSaveCredentials(null, null, null, "", "", null, null, null)
                                youtubeKeyInput = ""
                                youtubeOAuthInput = ""
                            },
                            onTest = {
                                onTestConnection(
                                    "youtube_api",
                                    geminiKeyInput, googleKeyInput, googleCxInput,
                                    youtubeKeyInput, youtubeOAuthInput, telegramTokenInput,
                                    githubTestTokenInput, backendUrlInput, backendTokenInput,
                                )
                            },
                            fieldsContent = {
                                OutlinedTextField(
                                    value = youtubeKeyInput,
                                    onValueChange = { youtubeKeyInput = it },
                                    label = { Text("YouTube Data API v3 Key") },
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("cred_youtube_key_input"),
                                )
                                OutlinedTextField(
                                    value = youtubeOAuthInput,
                                    onValueChange = { youtubeOAuthInput = it },
                                    label = { Text("Optional YouTube OAuth Client ID") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("cred_youtube_oauth_input"),
                                )
                            },
                        )
                    }

                    item {
                        CredentialServiceCard(
                            serviceId = "github_pat",
                            title = "GitHub CI/CD PAT Connection Probe",
                            configuredSummary = "Saved in CI/CD Store=${!state.githubConfig.encryptedToken.isNullOrBlank()} (owner: ${state.githubConfig.ownerLogin.ifBlank { "Not connected" }})",
                            probing = state.probingServiceId == "github_pat",
                            probeResult = state.probeResults["github_pat"],
                            showSaveClear = false,
                            onSave = {},
                            onClear = {},
                            onTest = {
                                onTestConnection(
                                    "github_pat",
                                    geminiKeyInput, googleKeyInput, googleCxInput,
                                    youtubeKeyInput, youtubeOAuthInput, telegramTokenInput,
                                    githubTestTokenInput, backendUrlInput, backendTokenInput,
                                )
                            },
                            fieldsContent = {
                                OutlinedTextField(
                                    value = githubTestTokenInput,
                                    onValueChange = { githubTestTokenInput = it },
                                    label = { Text("Optional PAT to test (leave blank to test stored CI/CD PAT)") },
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("cred_github_pat_test_input"),
                                )
                            },
                        )
                    }

                    item {
                        CredentialServiceCard(
                            serviceId = "backend_scheduler",
                            title = "Backend Scheduler / Sync Endpoint",
                            configuredSummary = "URL=${state.backgroundConfig.backendSchedulerUrl.ifBlank { "Not set" }} • Bearer token saved=${state.credentialsConfig.hasBackendBearerToken}",
                            probing = state.probingServiceId == "backend_scheduler",
                            probeResult = state.probeResults["backend_scheduler"],
                            onSave = {
                                onSaveCredentials(null, null, null, null, null, null, backendUrlInput, backendTokenInput)
                                backendTokenInput = ""
                            },
                            onClear = {
                                onSaveCredentials(null, null, null, null, null, null, "", "")
                                backendUrlInput = ""
                                backendTokenInput = ""
                            },
                            onTest = {
                                onTestConnection(
                                    "backend_scheduler",
                                    geminiKeyInput, googleKeyInput, googleCxInput,
                                    youtubeKeyInput, youtubeOAuthInput, telegramTokenInput,
                                    githubTestTokenInput, backendUrlInput, backendTokenInput,
                                )
                            },
                            fieldsContent = {
                                OutlinedTextField(
                                    value = backendUrlInput,
                                    onValueChange = { backendUrlInput = it },
                                    label = { Text("HTTPS Backend Sync URL") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("cred_backend_url_input"),
                                )
                                OutlinedTextField(
                                    value = backendTokenInput,
                                    onValueChange = { backendTokenInput = it },
                                    label = { Text("Optional Bearer Auth Token") },
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("cred_backend_token_input"),
                                )
                            },
                        )
                    }
                }

                ToolsSubSection.SYSTEM -> {
                    item {
                        NovaPanelCard {
                            SectionHeader(
                                title = "Appearance & Theme",
                                icon = Icons.Filled.DarkMode,
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                AppThemeMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = state.preferences.themeMode == mode,
                                        onClick = { onSelectTheme(mode) },
                                        label = { Text(mode.label) },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("theme_mode_${mode.name.lowercase()}"),
                                    )
                                }
                            }
                        }
                    }

                    item {
                        NovaPanelCard {
                            SectionHeader(
                                title = "Full Database Backup & Restore (JSON v2)",
                                icon = Icons.Filled.Backup,
                            )
                            Text(
                                text = "Exports and restores all 12 Room tables (platforms, memories, chat history, agents, tools, tasks, Telegram sources, YouTube findings, search logs) + preferences safely. API secrets are omitted from exports.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Button(
                                    onClick = {
                                        exportDocLauncher.launch("nova_backup_${System.currentTimeMillis()}.json")
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("export_backup_file_button"),
                                ) {
                                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Export JSON")
                                }
                                OutlinedButton(
                                    onClick = {
                                        importDocLauncher.launch(arrayOf("application/json", "*/*"))
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("import_backup_file_button"),
                                ) {
                                    Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Import JSON")
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = onSaveInternalSnapshot,
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("save_internal_snapshot_button"),
                                ) {
                                    Text("Save App Snapshot")
                                }
                                OutlinedButton(
                                    onClick = onRestoreInternalSnapshot,
                                    enabled = state.hasInternalBackup,
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("restore_internal_snapshot_button"),
                                ) {
                                    Text("Restore Snapshot")
                                }
                            }
                            state.lastBackupNote?.let { note ->
                                Text(
                                    text = note,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                )
                            }
                        }
                    }

                    item {
                        NovaPanelCard {
                            SectionHeader(
                                title = "GitHub Releases App Update Checker",
                                icon = Icons.Filled.SystemUpdate,
                            )
                            Text(
                                text = "Installed Version: v${BuildConfig.VERSION_NAME} (Code ${BuildConfig.VERSION_CODE})",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            OutlinedTextField(
                                value = repoSlugInput,
                                onValueChange = { repoSlugInput = it },
                                label = { Text("GitHub Repository (owner/repo)") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("update_repo_slug_input"),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Button(
                                    onClick = {
                                        onSaveUpdateRepoSlug(repoSlugInput)
                                        onCheckUpdates(repoSlugInput)
                                    },
                                    enabled = !state.isCheckingUpdates,
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("check_app_updates_button"),
                                ) {
                                    if (state.isCheckingUpdates) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                        )
                                    } else {
                                        Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    Text("Check GitHub Releases")
                                }
                            }

                            state.updateCheckResult?.let { res ->
                                Text(
                                    text = res.notes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (res.updateAvailable) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                val openUrl = res.downloadApkUrl ?: res.releaseHtmlUrl
                                if (!openUrl.isNullOrBlank()) {
                                    OutlinedButton(
                                        onClick = { openExternalHttpsUrl(context, openUrl) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .minimumInteractiveComponentSize()
                                            .testTag("open_release_apk_button"),
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (res.downloadApkUrl != null) "Open APK Release Download" else "Open Releases Page")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAppLauncherDialog) {
        AlertDialog(
            onDismissRequest = { showAppLauncherDialog = false },
            title = { Text("Installed Device Apps (${state.launchableApps.size})") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (state.isLoadingApps) {
                        CircularProgressIndicator()
                    } else if (state.launchableApps.isEmpty()) {
                        Text(
                            text = "No external launcher apps returned by PackageManager.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(state.launchableApps, key = { it.packageName }) { app ->
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(app.appName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                            Text(app.packageName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        TextButton(
                                            onClick = {
                                                showAppLauncherDialog = false
                                                onLaunchDeviceApp(app.packageName)
                                            },
                                            modifier = Modifier.minimumInteractiveComponentSize(),
                                        ) {
                                            Text("Launch")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showAppLauncherDialog = false },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Text("Close")
                }
            },
        )
    }
}

@Composable
private fun ToolMarketplaceCard(
    item: ManagedToolItem,
    onInstall: () -> Unit,
    onUninstall: () -> Unit,
    onConfigureCredentials: () -> Unit,
) {
    val (bg, fg) = when (item.status) {
        ToolLiveStatus.INSTALLED_WORKING -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.secondary
        ToolLiveStatus.AVAILABLE_TO_INSTALL -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.primary
        ToolLiveStatus.REQUIRES_API_CREDENTIALS,
        ToolLiveStatus.REQUIRES_PERMISSION,
        -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.tertiary
        ToolLiveStatus.UNSUPPORTED_ON_DEVICE,
        ToolLiveStatus.FAILED_INSTALLATION,
        -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.error
    }

    NovaPanelCard(
        borderColor = fg.copy(alpha = 0.4f),
        modifier = Modifier.testTag("tool_card_${item.spec.toolId}"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${item.spec.category} • v${item.spec.version}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = item.spec.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.width(8.dp))
            StatusPill(label = item.status.label, containerColor = bg, contentColor = fg)
        }

        Text(
            text = item.statusDetails,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!item.installed) {
                Button(
                    onClick = onInstall,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("install_tool_${item.spec.toolId}"),
                ) {
                    Text("Install")
                }
            } else {
                OutlinedButton(
                    onClick = onUninstall,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("uninstall_tool_${item.spec.toolId}"),
                ) {
                    Text("Uninstall")
                }
            }
            if (item.status == ToolLiveStatus.REQUIRES_API_CREDENTIALS) {
                Button(
                    onClick = onConfigureCredentials,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize(),
                ) {
                    Text("Add Key")
                }
            }
        }
    }
}

@Composable
private fun CredentialServiceCard(
    serviceId: String,
    title: String,
    configuredSummary: String,
    probing: Boolean,
    probeResult: ConnectionProbeResult?,
    showSaveClear: Boolean = true,
    onSave: () -> Unit,
    onClear: () -> Unit,
    onTest: () -> Unit,
    fieldsContent: @Composable () -> Unit,
) {
    NovaPanelCard(modifier = Modifier.testTag("cred_card_$serviceId")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            probeResult?.let { res ->
                StatusPill(
                    label = res.statusLabel,
                    containerColor = if (res.connected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer,
                    contentColor = if (res.connected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                )
            }
        }

        Text(
            text = configuredSummary,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        fieldsContent()

        probeResult?.let { res ->
            Text(
                text = "${res.details} (${res.latencyMs}ms)",
                style = MaterialTheme.typography.bodySmall,
                color = if (res.connected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (showSaveClear) {
                Button(
                    onClick = onSave,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("save_cred_$serviceId"),
                ) {
                    Text("Save")
                }
                OutlinedButton(
                    onClick = onClear,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("clear_cred_$serviceId"),
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = "Clear credential", modifier = Modifier.size(16.dp))
                }
            }
            OutlinedButton(
                onClick = onTest,
                enabled = !probing,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("test_cred_$serviceId"),
            ) {
                if (probing) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Filled.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(4.dp))
                Text("Test Connection")
            }
        }
    }
}
