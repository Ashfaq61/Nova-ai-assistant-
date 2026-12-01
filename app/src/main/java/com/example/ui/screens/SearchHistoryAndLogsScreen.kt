package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.ManageSearch
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.background.FeatureAuditStatus
import com.example.data.model.DiagnosticStatus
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

private enum class LogsSectionTab(val label: String, val tag: String) {
    HEALTH("System Health (14)", "logs_tab_health"),
    SEARCH_HISTORY("Search History", "logs_tab_search_history"),
    RESEARCH_LOGS("Execution Logs", "logs_tab_research_logs"),
    EARNINGS("Earnings Tracker", "logs_tab_earnings"),
}

@Composable
fun SearchHistoryAndLogsScreen(
    state: DiscoveryUiState,
    onRunFullDiagnostic: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var activeTab by rememberSaveable { mutableStateOf(LogsSectionTab.HEALTH) }
    var showAuditBreakdown by rememberSaveable { mutableStateOf(true) }

    val runs = (state.runsState as? StreamState.Success)?.data.orEmpty()
    val tasks = (state.tasksState as? StreamState.Success)?.data.orEmpty()
    val completedRewardTasks = tasks.filter { it.status == WorkTaskStatus.COMPLETED.name }
    val audit = state.featureAuditSummary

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
                    LogsSectionTab.entries.forEach { tab ->
                        FilterChip(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            label = { Text(tab.label) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag(tab.tag),
                        )
                    }
                }
            }

            when (activeTab) {
                LogsSectionTab.HEALTH -> {
                    item {
                        NovaPanelCard(modifier = Modifier.testTag("live_feature_audit_dashboard")) {
                            SectionHeader(
                                title = "Live Feature Health & Audit Dashboard",
                                icon = Icons.Filled.HealthAndSafety,
                            )
                            Text(
                                text = "Live telemetry derived from Room DB, DataStore, runtime permissions, Accessibility, Firebase, and WorkManager.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                MetricTile(
                                    label = "Total Audited",
                                    value = "${audit.totalFeaturesAudited}",
                                    monoValue = true,
                                    accentColor = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f),
                                )
                                MetricTile(
                                    label = "Working",
                                    value = "${audit.workingCount}",
                                    monoValue = true,
                                    accentColor = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.weight(1f),
                                )
                                MetricTile(
                                    label = "Partial / Creds",
                                    value = "${audit.partiallyWorkingCount}/${audit.missingCredentialsCount}",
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
                                    label = "Broken / Perms",
                                    value = "${audit.brokenCount}/${audit.permissionProblemsCount}",
                                    monoValue = true,
                                    accentColor = if (audit.brokenCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                MetricTile(
                                    label = "APIs / Tools",
                                    value = "${audit.connectedServicesCount} API / ${audit.installedToolsCount}",
                                    monoValue = true,
                                    accentColor = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f),
                                )
                                MetricTile(
                                    label = "Failed Tasks",
                                    value = "${audit.failedTasksCount}",
                                    monoValue = true,
                                    accentColor = if (audit.failedTasksCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Text(
                                text = "Last Background Sync: ${if (audit.lastBackgroundExecutionMs > 0L) formatLogDate(audit.lastBackgroundExecutionMs) else "Not run yet"}" +
                                    " • Last Research Success: ${if (audit.lastSuccessfulResearchMs > 0L) formatLogDate(audit.lastSuccessfulResearchMs) else "None yet"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "Latest Platforms: ${audit.latestDiscoveredPlatforms.joinToString().ifBlank { "None discovered yet" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Agent Activity: ${audit.currentAgentActivities.joinToString()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Button(
                                    onClick = onRunFullDiagnostic,
                                    enabled = !state.isRunningDiagnostics,
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("run_full_system_diagnostic_button"),
                                ) {
                                    if (state.isRunningDiagnostics) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                        )
                                    } else {
                                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.diag_run_full))
                                }
                                OutlinedButton(
                                    onClick = { showAuditBreakdown = !showAuditBreakdown },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("toggle_audit_breakdown_button"),
                                ) {
                                    Text(if (showAuditBreakdown) "Hide List" else "Show Audit (${audit.auditItems.size})")
                                }
                            }
                        }
                    }

                    if (showAuditBreakdown) {
                        items(audit.auditItems, key = { it.id }) { item ->
                            val (bg, fg) = when (item.status) {
                                FeatureAuditStatus.WORKING -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.secondary
                                FeatureAuditStatus.PARTIALLY_WORKING,
                                FeatureAuditStatus.PERMISSION_REQUIRED,
                                -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.tertiary
                                FeatureAuditStatus.BLOCKED_BY_MISSING_CREDENTIALS,
                                FeatureAuditStatus.UNSUPPORTED_ON_DEVICE,
                                -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
                                FeatureAuditStatus.BROKEN -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.error
                            }
                            NovaPanelCard(
                                borderColor = fg.copy(alpha = 0.4f),
                                modifier = Modifier.testTag("audit_item_${item.id}"),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = item.featureName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f),
                                    )
                                    StatusPill(label = item.status.label, containerColor = bg, contentColor = fg)
                                }
                                Text(item.details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (item.actionHint.isNotBlank()) {
                                    Text(
                                        text = "Next: ${item.actionHint}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }

                    items(state.diagnostics, key = { it.id }) { check ->
                        val (bg, fg) = when (check.status) {
                            DiagnosticStatus.PASS -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.secondary
                            DiagnosticStatus.NOT_CONFIGURED -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
                            DiagnosticStatus.PERMISSION_REQUIRED -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.tertiary
                            DiagnosticStatus.FAIL -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.error
                        }
                        NovaPanelCard(
                            borderColor = fg.copy(alpha = 0.45f),
                            modifier = Modifier.testTag("diag_card_${check.id}"),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = check.componentName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f),
                                )
                                StatusPill(
                                    label = check.status.label,
                                    containerColor = bg,
                                    contentColor = fg,
                                )
                            }
                            Text(
                                text = check.details,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (!check.errorMessage.isNullOrBlank()) {
                                Text(
                                    text = "Error: ${check.errorMessage}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                            if (check.repairInstruction.isNotBlank()) {
                                Text(
                                    text = "Repair: ${check.repairInstruction}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }

                LogsSectionTab.SEARCH_HISTORY -> {
                    item {
                        SectionHeader(
                            title = "Search History (${state.searchHistory.size})",
                            icon = Icons.Filled.ManageSearch,
                        )
                    }
                    if (state.searchHistory.isEmpty()) {
                        item {
                            NovaPanelCard {
                                Text(
                                    text = "No searches executed yet. Run Discovery to record every query, source API, extracted count, and error.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    } else {
                        items(state.searchHistory, key = { it.id }) { rec ->
                            val hasError = rec.error.isNotBlank()
                            NovaPanelCard(
                                borderColor = if (hasError) {
                                    MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                                } else {
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                                },
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "${rec.source} • ${formatLogDate(rec.searchDateMs)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f),
                                    )
                                    StatusPill(
                                        label = rec.verificationStatus,
                                        containerColor = if (hasError) {
                                            MaterialTheme.colorScheme.errorContainer
                                        } else {
                                            MaterialTheme.colorScheme.secondaryContainer
                                        },
                                        contentColor = if (hasError) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.secondary
                                        },
                                    )
                                }
                                Text(
                                    text = "Query: ${rec.query}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                if (rec.extractedInfo.isNotBlank()) {
                                    Text(
                                        text = rec.extractedInfo,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                if (rec.resultUrl.isNotBlank()) {
                                    Text(
                                        text = rec.resultUrl,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (hasError) {
                                    Text(
                                        text = "Error: ${rec.error}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }

                LogsSectionTab.RESEARCH_LOGS -> {
                    item {
                        SectionHeader(
                            title = "Research Execution Logs (${runs.size})",
                            icon = Icons.Filled.History,
                        )
                    }
                    if (runs.isEmpty()) {
                        item {
                            NovaPanelCard {
                                Text(
                                    text = "No research cycles recorded yet.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    } else {
                        items(runs, key = { it.id.ifBlank { "${it.cyclePhase}_${it.executedAtMs}" } }) { run ->
                            NovaPanelCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = run.cyclePhase,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = formatLogDate(run.executedAtMs),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = "New: ${run.newPlatformsCount} | Free Approved: ${run.freePlatformsCount} | High-Risk: ${run.rejectedScamsCount} | Search OK: ${run.searchJobsCompleted} (Fail: ${run.searchFailuresCount}) | Telegram Posts: ${run.telegramPostsProcessed}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                if (run.urduDailySummary.isNotBlank()) {
                                    Text(
                                        text = run.urduDailySummary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                if (run.errorNotes.isNotBlank()) {
                                    Text(
                                        text = "Errors: ${run.errorNotes}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }

                LogsSectionTab.EARNINGS -> {
                    val totalUsd = completedRewardTasks.sumOf { it.verifiedRewardUsd }
                    item {
                        NovaPanelCard {
                            SectionHeader(
                                title = "Verified Earnings Tracker",
                                icon = Icons.Filled.AttachMoney,
                            )
                            Text(
                                text = "Tracks only confirmed, user-verified earnings from completed tasks. NOVA never projects or fabricates fake balances.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                MetricTile(
                                    label = "Verified Total (USD)",
                                    value = "$${String.format(Locale.US, "%.2f", totalUsd)}",
                                    monoValue = true,
                                    accentColor = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.weight(1f),
                                )
                                MetricTile(
                                    label = "Completed Tasks",
                                    value = "${completedRewardTasks.size}",
                                    monoValue = true,
                                    accentColor = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                    items(completedRewardTasks, key = { it.id }) { task ->
                        NovaPanelCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(task.platformName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(task.taskTitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(
                                    text = "$${String.format(Locale.US, "%.2f", task.verifiedRewardUsd)}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.secondary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatLogDate(ms: Long): String {
    if (ms <= 0L) return "Recorded"
    return SimpleDateFormat("MMM dd, HH:mm:ss", Locale.US).format(Date(ms))
}
