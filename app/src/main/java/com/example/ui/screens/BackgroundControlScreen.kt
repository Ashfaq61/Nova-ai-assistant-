package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.background.BackgroundEngineUiState
import com.example.background.GlobalEngineMode
import com.example.background.ReliabilityDisposition
import com.example.data.local.ResearchCredentialsConfig
import com.example.ui.components.MetricTile
import com.example.ui.components.NovaPanelCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BackgroundControlScreen(
    state: BackgroundEngineUiState,
    onStartAll: () -> Unit,
    onPauseAll: () -> Unit,
    onResumeAll: () -> Unit,
    onStopAll: () -> Unit,
    onSaveSettings: (wifiOnly: Boolean, telegramChannels: String, backendUrl: String, intervalHours: Int, failureNotifs: Boolean) -> Unit,
    onRunReliabilityCheck: () -> Unit,
    credsConfig: ResearchCredentialsConfig = ResearchCredentialsConfig(),
    onSaveSearchCredentials: (googleKey: String, cx: String, youtubeKey: String) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val cfg = state.config
    var wifiOnly by rememberSaveable(cfg.wifiOnlyResearch) { mutableStateOf(cfg.wifiOnlyResearch) }
    var telegramChannels by rememberSaveable(cfg.telegramChannels) { mutableStateOf(cfg.telegramChannels) }
    var backendUrl by rememberSaveable(cfg.backendSchedulerUrl) { mutableStateOf(cfg.backendSchedulerUrl) }
    var intervalHours by rememberSaveable(cfg.researchIntervalHours) { mutableIntStateOf(cfg.researchIntervalHours.coerceIn(6, 24)) }
    var failureNotifs by rememberSaveable(cfg.failureNotificationsEnabled) { mutableStateOf(cfg.failureNotificationsEnabled) }

    var googleSearchKey by rememberSaveable(credsConfig.hasGoogleSearchKey) { mutableStateOf("") }
    var googleSearchCx by rememberSaveable(credsConfig.googleSearchCx) { mutableStateOf(credsConfig.googleSearchCx) }
    var youtubeApiKey by rememberSaveable(credsConfig.hasYouTubeApiKey) { mutableStateOf("") }
    var showKeys by rememberSaveable { mutableStateOf(false) }

    val (modeBg, modeFg) = when (cfg.globalMode) {
        GlobalEngineMode.RUNNING -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.secondary
        GlobalEngineMode.PAUSED -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.tertiary
        GlobalEngineMode.STOPPED -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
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
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 1. Background Control Dashboard Status & Global Controls (Section H)
            item {
                NovaPanelCard(
                    borderColor = modeFg.copy(alpha = 0.5f),
                ) {
                    SectionHeader(
                        title = "24/7 Background Control Dashboard",
                        icon = Icons.Filled.PowerSettingsNew,
                        trailing = {
                            StatusPill(
                                label = cfg.globalMode.label,
                                containerColor = modeBg,
                                contentColor = modeFg,
                            )
                        },
                    )

                    Text(
                        text = "Service Status: ${cfg.serviceStatusLabel}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Current Task: ${cfg.currentBackgroundTask}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    // Global Controls: START ALL, PAUSE ALL, RESUME ALL, STOP ALL
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onStartAll,
                            enabled = cfg.globalMode != GlobalEngineMode.RUNNING,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("engine_start_all_button"),
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("START ALL")
                        }
                        FilledTonalButton(
                            onClick = onPauseAll,
                            enabled = cfg.globalMode == GlobalEngineMode.RUNNING,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("engine_pause_all_button"),
                        ) {
                            Icon(Icons.Filled.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("PAUSE ALL")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilledTonalButton(
                            onClick = onResumeAll,
                            enabled = cfg.globalMode == GlobalEngineMode.PAUSED,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("engine_resume_all_button"),
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("RESUME ALL")
                        }
                        OutlinedButton(
                            onClick = onStopAll,
                            enabled = cfg.globalMode != GlobalEngineMode.STOPPED,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("engine_stop_all_button"),
                        ) {
                            Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("STOP ALL")
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Required Dashboard Telemetry Metrics (10 items)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MetricTile(
                            label = "Pending Tasks",
                            value = "${state.pendingTaskCount + state.runningTaskCount}",
                            monoValue = true,
                            accentColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                        MetricTile(
                            label = "Completed",
                            value = "${state.completedTaskCount}",
                            monoValue = true,
                            accentColor = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.weight(1f),
                        )
                        MetricTile(
                            label = "Failed",
                            value = "${state.failedTaskCount}",
                            monoValue = true,
                            accentColor = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MetricTile(
                            label = "Network Status",
                            value = state.network.transportLabel,
                            accentColor = if (state.network.isOnline) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.error
                            },
                            modifier = Modifier.weight(1f),
                        )
                        MetricTile(
                            label = "Battery Status",
                            value = "${state.battery.batteryPercent}%${if (state.battery.isCharging) " ⚡" else ""}${if (state.battery.isPowerSaveMode) " (Saver)" else ""}",
                            monoValue = true,
                            accentColor = if (state.battery.isPowerSaveMode) {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                MaterialTheme.colorScheme.secondary
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    EngineTimestampLine("Last Successful Research", formatTimeMs(cfg.lastSuccessfulResearchMs))
                    EngineTimestampLine("Last Synchronization", formatTimeMs(cfg.lastSyncMs))
                    EngineTimestampLine("Next Scheduled Research", formatTimeMs(cfg.nextScheduledResearchMs))
                    EngineTimestampLine("GitHub Build Monitor", cfg.lastGitHubMonitorSummary)
                }
            }

            // 2. Network & Battery Optimization Management (Section F)
            item {
                NovaPanelCard {
                    SectionHeader(
                        title = "Internet & Battery Management",
                        icon = Icons.Filled.Wifi,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Wi-Fi-Only Background Research",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = "Automatically pauses heavy research on mobile data and resumes on Wi-Fi.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = wifiOnly,
                            onCheckedChange = { checked ->
                                wifiOnly = checked
                                onSaveSettings(checked, telegramChannels, backendUrl, intervalHours, failureNotifs)
                            },
                            modifier = Modifier.testTag("wifi_only_switch"),
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Filled.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Background Research Interval",
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(6, 12, 24).forEach { hours ->
                            FilterChip(
                                selected = intervalHours == hours,
                                onClick = {
                                    intervalHours = hours
                                    onSaveSettings(wifiOnly, telegramChannels, backendUrl, hours, failureNotifs)
                                },
                                label = { Text("Every ${hours}h") },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("interval_chip_${hours}h"),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                Icons.Filled.NotificationsActive,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(18.dp),
                            )
                            Column {
                                Text(
                                    text = "Failure Alert Notifications",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    text = "Notify when scheduled background research fails repeatedly.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Switch(
                            checked = failureNotifs,
                            onCheckedChange = { checked ->
                                failureNotifs = checked
                                onSaveSettings(wifiOnly, telegramChannels, backendUrl, intervalHours, checked)
                            },
                            modifier = Modifier.testTag("failure_notifications_switch"),
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Filled.BatteryChargingFull,
                            contentDescription = null,
                            tint = if (state.battery.isIgnoringBatteryOptimizations) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.tertiary
                            },
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = if (state.battery.isIgnoringBatteryOptimizations) {
                                "Unrestricted battery mode enabled for NOVA."
                            } else {
                                "Standard Android Doze/Battery Optimization applies. For stronger background persistence, choose 'Unrestricted' in Android Battery settings."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    OutlinedButton(
                        onClick = { openBatterySettings(context) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("open_battery_settings_button"),
                    ) {
                        Text("Open Android Battery Optimization Settings")
                    }
                }
            }

            // 3. User-Authorized Accessibility Assistant (Section E)
            item {
                NovaPanelCard {
                    SectionHeader(
                        title = "Foreground App Automation (Accessibility)",
                        icon = Icons.Filled.AccessibilityNew,
                        trailing = {
                            StatusPill(
                                label = if (state.accessibilityEnabled) "ENABLED" else "OFF",
                                containerColor = if (state.accessibilityEnabled) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                contentColor = if (state.accessibilityEnabled) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        },
                    )
                    Text(
                        text = "AccessibilityService only runs when authorized by you and the screen is on. It never performs hidden clicks or bypasses Android security locks; if screen-off or another app requires interaction, NOVA pauses and requests a foreground session.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (state.activeForegroundAppPackage.isNotBlank()) {
                        Text(
                            text = "Observed foreground package: ${state.activeForegroundAppPackage}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    state.accessibilityPendingAppPrompt?.let { note ->
                        Text(
                            text = note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.tertiary,
                        )
                    }
                    OutlinedButton(
                        onClick = { openAccessibilitySettings(context) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("open_accessibility_settings_button"),
                    ) {
                        Text("Open Android Accessibility Settings")
                    }
                }
            }

            // 4. Telegram Monitoring & Optional Backend Scheduler (Sections B & I)
            item {
                NovaPanelCard {
                    SectionHeader(
                        title = "Telegram & Server-Side Scheduler Sync",
                        icon = Icons.Filled.CloudSync,
                    )
                    OutlinedTextField(
                        value = telegramChannels,
                        onValueChange = { telegramChannels = it },
                        label = { Text("Public Telegram Handles (comma-separated)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("telegram_channels_input"),
                    )
                    OutlinedTextField(
                        value = backendUrl,
                        onValueChange = { backendUrl = it },
                        label = { Text("Optional HTTPS Backend Scheduler Sync URL") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("backend_url_input"),
                    )
                    Text(
                        text = "Public channels use HTTPS web previews (no private keys stored). Server-side scheduled research also runs via GitHub Actions workflow `.github/workflows/daily-research-sync.yml` when pushed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FilledTonalButton(
                        onClick = {
                            onSaveSettings(wifiOnly, telegramChannels, backendUrl, intervalHours, failureNotifs)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("save_background_config_button"),
                    ) {
                        Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Save Background Channels & Sync Settings")
                    }
                }
            }

            // 4b. Optional Encrypted Search & YouTube API Credentials
            item {
                NovaPanelCard {
                    SectionHeader(
                        title = "Optional Research API Credentials",
                        icon = Icons.Filled.Key,
                        trailing = {
                            StatusPill(
                                label = if (credsConfig.hasGoogleSearchKey || credsConfig.hasYouTubeApiKey) "CONFIGURED" else "PUBLIC MODE",
                                containerColor = if (credsConfig.hasGoogleSearchKey || credsConfig.hasYouTubeApiKey) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                contentColor = if (credsConfig.hasGoogleSearchKey || credsConfig.hasYouTubeApiKey) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        },
                    )
                    Text(
                        text = "NOVA already searches live public endpoints (RemoteOK, Remotive, Arbeitnow, Jobicy, HN, Hugging Face, GitHub, Reddit, DuckDuckGo) without keys. Optionally add Google Custom Search API & YouTube Data API v3 keys (stored AES-GCM encrypted locally) to boost recall.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = googleSearchKey,
                        onValueChange = { googleSearchKey = it },
                        label = {
                            Text(
                                if (credsConfig.hasGoogleSearchKey) {
                                    "Google Custom Search API Key (saved — enter new to replace)"
                                } else {
                                    "Google Custom Search API Key (optional)"
                                },
                            )
                        },
                        singleLine = true,
                        visualTransformation = if (showKeys) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(
                                onClick = { showKeys = !showKeys },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Icon(
                                    imageVector = if (showKeys) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (showKeys) "Hide keys" else "Show keys",
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("google_search_key_input"),
                    )
                    OutlinedTextField(
                        value = googleSearchCx,
                        onValueChange = { googleSearchCx = it },
                        label = { Text("Google Search Engine CX ID (optional)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("google_search_cx_input"),
                    )
                    OutlinedTextField(
                        value = youtubeApiKey,
                        onValueChange = { youtubeApiKey = it },
                        label = {
                            Text(
                                if (credsConfig.hasYouTubeApiKey) {
                                    "YouTube Data API v3 Key (saved — enter new to replace)"
                                } else {
                                    "YouTube Data API v3 Key (optional)"
                                },
                            )
                        },
                        singleLine = true,
                        visualTransformation = if (showKeys) VisualTransformation.None else PasswordVisualTransformation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("youtube_api_key_input"),
                    )
                    FilledTonalButton(
                        onClick = {
                            onSaveSearchCredentials(googleSearchKey.trim(), googleSearchCx.trim(), youtubeApiKey.trim())
                            googleSearchKey = ""
                            youtubeApiKey = ""
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("save_search_credentials_button"),
                    ) {
                        Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Save Encrypted Research Keys")
                    }
                }
            }

            // 5. Background Reliability Testing Matrix (Section J)
            item {
                NovaPanelCard {
                    SectionHeader(
                        title = "Background Reliability Verification",
                        icon = Icons.Filled.Security,
                    )
                    Text(
                        text = "Honest real-time audit across all 8 Android lifecycle, connectivity, reboot, battery saver, and permission restriction scenarios.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = onRunReliabilityCheck,
                        enabled = !state.isRunningReliabilityCheck,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("run_reliability_test_button"),
                    ) {
                        if (state.isRunningReliabilityCheck) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Running Diagnostics...")
                        } else {
                            Text("Run Reliability Verification Suite")
                        }
                    }

                    state.reliabilityReports.forEach { report ->
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        val (bg, fg) = when (report.disposition) {
                            ReliabilityDisposition.CONTINUES ->
                                MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.secondary
                            ReliabilityDisposition.PAUSES ->
                                MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.tertiary
                            ReliabilityDisposition.REQUIRES_USER_INTERVENTION ->
                                MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.error
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = report.scenarioTitle,
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            StatusPill(
                                label = report.disposition.label,
                                containerColor = bg,
                                contentColor = fg,
                            )
                        }
                        Text(
                            text = report.details,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EngineTimestampLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

private fun formatTimeMs(ms: Long): String {
    if (ms <= 0L) return "Not recorded yet"
    return SimpleDateFormat("MMM dd, HH:mm", Locale.US).format(Date(ms))
}

private fun openBatterySettings(context: Context) {
    runCatching {
        val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}

private fun openAccessibilitySettings(context: Context) {
    runCatching {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
