package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.model.DefaultDailySchedule
import com.example.data.model.DiscoveryUiState
import com.example.data.model.StreamState
import com.example.data.model.WorkTaskStatus
import com.example.ui.components.MetricTile
import com.example.ui.components.NovaPanelCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val researchTopicPresets = listOf(
    "AI evaluation & RLHF Pakistan",
    "remote freelance writing & translation",
    "microtask & data annotation free",
    "open source developer bug bounties",
    "Payoneer Wise remote jobs Pakistan",
)

@Composable
fun DiscoveryHomeScreen(
    state: DiscoveryUiState,
    onRunCycleNow: (phase: String, customFocus: String) -> Unit,
    onSaveSchedulePrefs: (autoEnabled: Boolean, customFocus: String, paymentMethods: String) -> Unit,
    onNavigateToPlatforms: () -> Unit,
    onNavigateToTasks: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var customFocus by rememberSaveable(state.profile.customSearchFocus) {
        mutableStateOf(state.profile.customSearchFocus)
    }
    var paymentMethods by rememberSaveable(state.profile.preferredPaymentMethods) {
        mutableStateOf(state.profile.preferredPaymentMethods)
    }
    var scheduleEnabled by rememberSaveable(state.profile.autoScheduleEnabled) {
        mutableStateOf(state.profile.autoScheduleEnabled)
    }

    var notificationsGranted by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            },
        )
    }
    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        notificationsGranted = granted
    }

    val tasks = (state.tasksState as? StreamState.Success)?.data.orEmpty()
    val runs = (state.runsState as? StreamState.Success)?.data.orEmpty()
    val latestRun = runs.firstOrNull()
    val dbMetrics = state.dashboardMetrics

    val pendingUserTasks = tasks.count { it.status == WorkTaskStatus.WAITING_FOR_APPROVAL.name }
    val verifiedEarnings = tasks.sumOf { it.verifiedRewardUsd }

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
            // 1. Live Autonomous Discovery Engine Controls
            item {
                NovaPanelCard(
                    borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                ) {
                    SectionHeader(
                        title = "Autonomous Earning Discovery",
                        icon = Icons.Filled.AutoAwesome,
                        trailing = {
                            StatusPill(
                                label = if (scheduleEnabled) "DAILY AUTO ON" else "MANUAL ONLY",
                                containerColor = if (scheduleEnabled) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                contentColor = if (scheduleEnabled) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        },
                    )

                    Text(
                        text = "Searches RemoteOK, Remotive, Arbeitnow, Jobicy, HN, GitHub, Reddit, DDG, optional Google Search, YouTube & Telegram channels for legitimate zero-fee opportunities in ${state.profile.targetRegion}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    OutlinedTextField(
                        value = customFocus,
                        onValueChange = { customFocus = it },
                        label = { Text("Research Focus (Optional, e.g. AI evaluation, translation)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("discovery_focus_input"),
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        researchTopicPresets.forEach { preset ->
                            FilterChip(
                                selected = customFocus.equals(preset, ignoreCase = true),
                                onClick = { customFocus = preset },
                                label = { Text(preset) },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            )
                        }
                    }

                    AnimatedVisibility(visible = state.isRunningCycle) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text(
                                text = state.activePhaseLabel.ifBlank { "Running autonomous cycle..." },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { onRunCycleNow("MANUAL_RUN_NOW", customFocus) },
                            enabled = !state.isRunningCycle,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("run_discovery_now_button"),
                        ) {
                            if (state.isRunningCycle) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            } else {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(if (state.isRunningCycle) "Running Cycle..." else "Run Full Cycle Now")
                        }
                    }
                }
            }

            // 2. Notification permission prompt (Android 13+)
            if (!notificationsGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                item {
                    NovaPanelCard(
                        borderColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f),
                    ) {
                        SectionHeader(
                            title = "Enable Daily & Failure Alerts",
                            icon = Icons.Filled.NotificationsActive,
                        )
                        Text(
                            text = "Allow notifications so NOVA can alert you with new verified opportunities, background failures, and daily Urdu reports.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FilledTonalButton(
                            onClick = { notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("request_notifications_button"),
                        ) {
                            Text("Allow Notifications")
                        }
                    }
                }
            }

            // 3. Live Database Metrics Grid (All 10 Real Counts from Room Registry)
            item {
                NovaPanelCard {
                    SectionHeader(
                        title = "Live Database Registry Telemetry",
                        icon = Icons.Filled.Insights,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MetricTile(
                            label = "Discovered / Saved",
                            value = "${dbMetrics.platformsSaved}",
                            monoValue = true,
                            accentColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                        MetricTile(
                            label = "Verified",
                            value = "${dbMetrics.verifiedPlatforms}",
                            monoValue = true,
                            accentColor = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.weight(1f),
                        )
                        MetricTile(
                            label = "Needs Review",
                            value = "${dbMetrics.needsReviewPlatforms}",
                            monoValue = true,
                            accentColor = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MetricTile(
                            label = "High Risk",
                            value = "${dbMetrics.highRiskPlatforms}",
                            monoValue = true,
                            accentColor = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f),
                        )
                        MetricTile(
                            label = "Telegram Posts",
                            value = "${dbMetrics.telegramPostsProcessed}",
                            monoValue = true,
                            accentColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                        MetricTile(
                            label = "Search OK / Fail",
                            value = "${dbMetrics.searchJobsCompleted}/${dbMetrics.searchFailures}",
                            monoValue = true,
                            accentColor = if (dbMetrics.searchFailures > 0 && dbMetrics.searchJobsCompleted == 0) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.secondary
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MetricTile(
                            label = "Pending Approvals",
                            value = "$pendingUserTasks",
                            monoValue = true,
                            accentColor = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.weight(1f),
                        )
                        MetricTile(
                            label = "Verified Earnings",
                            value = "$${String.format(Locale.US, "%.2f", verifiedEarnings)}",
                            monoValue = true,
                            accentColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    SyncDateRow("Last Successful Sync", formatEpoch(dbMetrics.lastSuccessfulSyncMs))
                    SyncDateRow("Next Scheduled Sync", formatEpoch(dbMetrics.nextScheduledSyncMs))
                }
            }

            // 4. Latest Daily Urdu Summary & Self-Improvement Card
            item {
                NovaPanelCard {
                    SectionHeader(
                        title = "Daily Urdu Summary & Self-Improvement",
                        icon = Icons.Filled.Translate,
                        trailing = {
                            latestRun?.let {
                                StatusPill(
                                    label = it.cyclePhase.take(18),
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.primary,
                                )
                            }
                        },
                    )
                    if (latestRun == null) {
                        Text(
                            text = "No daily research cycles logged yet. Tap 'Run Full Cycle Now' above to search live internet, Telegram & YouTube sources.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Text(
                            text = latestRun.urduDailySummary.ifBlank { "No Urdu summary recorded for this run." },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (latestRun.selfImprovementNotes.isNotBlank()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Text(
                                text = latestRun.selfImprovementNotes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (latestRun.errorNotes.isNotBlank()) {
                            Text(
                                text = "Run Errors: ${latestRun.errorNotes}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onNavigateToPlatforms,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize(),
                        ) {
                            Text("View Platforms")
                        }
                        OutlinedButton(
                            onClick = onNavigateToTasks,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize(),
                        ) {
                            Text("Task Queue")
                        }
                    }
                }
            }

            // 5. Configurable Daily Schedule (WorkManager)
            item {
                NovaPanelCard {
                    SectionHeader(
                        title = "Daily WorkManager Schedule",
                        icon = Icons.Filled.Schedule,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Automatic Daily Research Cycle",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = "Runs automatically within Android battery & network constraints",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = scheduleEnabled,
                            onCheckedChange = { enabled ->
                                scheduleEnabled = enabled
                                onSaveSchedulePrefs(enabled, customFocus, paymentMethods)
                            },
                            modifier = Modifier.testTag("daily_schedule_switch"),
                        )
                    }

                    OutlinedTextField(
                        value = paymentMethods,
                        onValueChange = { paymentMethods = it },
                        label = { Text("Preferred Pakistan Payout Methods") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    FilledTonalButton(
                        onClick = { onSaveSchedulePrefs(scheduleEnabled, customFocus, paymentMethods) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("save_schedule_prefs_button"),
                    ) {
                        Icon(Icons.Filled.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Save Schedule & Region Preferences")
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    DefaultDailySchedule.forEach { slot ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            StatusPill(
                                label = slot.timeLabel,
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.primary,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = slot.title, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = slot.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            OutlinedButton(
                                onClick = { onRunCycleNow(slot.phaseId, customFocus) },
                                enabled = !state.isRunningCycle,
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Text("Run")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncDateRow(label: String, value: String) {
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

private fun formatEpoch(ms: Long): String {
    if (ms <= 0L) return "Not recorded yet"
    return SimpleDateFormat("MMM dd, HH:mm", Locale.US).format(Date(ms))
}
