package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.DashboardUiState
import com.example.data.model.WorkflowRun
import com.example.ui.components.CodeBlockBox
import com.example.ui.components.MetricTile
import com.example.ui.components.NovaPanelCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import java.util.Locale

@Composable
fun LogsRecoveryScreen(
    state: DashboardUiState,
    onSelectRun: (WorkflowRun) -> Unit,
    onFetchLogs: () -> Unit,
    onRerunFailedJobs: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var errorsOnlyFilter by rememberSaveable { mutableStateOf(true) }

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
            // 1. Failure Recovery Diagnosis Card
            item {
                val diag = state.failureDiagnosis
                NovaPanelCard(
                    borderColor = if (diag != null) {
                        MaterialTheme.colorScheme.error.copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
                    },
                ) {
                    SectionHeader(
                        title = "Automatic Build Failure Recovery",
                        icon = Icons.Filled.AutoFixHigh,
                        trailing = {
                            StatusPill(
                                label = "RETRIES ${state.autoRecoveryRetries}/${state.maxAutoRecoveryRetries}",
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.primary,
                            )
                        },
                    )
                    if (diag == null) {
                        Text(
                            text = if (state.selectedRun?.conclusion == "success") {
                                "Latest workflow run #${state.selectedRun.runNumber} passed all unit tests and APK verification."
                            } else {
                                "Select a failed workflow run and fetch logs to run root-cause diagnostics and recovery."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        StatusPill(
                            label = diag.category.uppercase(Locale.US),
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.error,
                        )
                        Text(
                            text = diag.summary,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MetricTile(
                                label = "Suspected File",
                                value = diag.suspectedFile ?: "See build log",
                                monoValue = true,
                                modifier = Modifier.weight(1f),
                            )
                            MetricTile(
                                label = "Location / Hint",
                                value = diag.lineHint ?: "CI Runner",
                                monoValue = true,
                                modifier = Modifier.weight(0.8f),
                            )
                        }
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = "Recommended Recovery Fix",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = diag.suggestedFix,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = onRerunFailedJobs,
                                enabled = state.selectedRun != null &&
                                    state.autoRecoveryRetries < state.maxAutoRecoveryRetries &&
                                    !state.isTriggeringBuild,
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("rerun_failed_jobs_button"),
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (state.autoRecoveryRetries >= state.maxAutoRecoveryRetries) {
                                        "Retry Limit Reached"
                                    } else {
                                        "Retry Failed Jobs"
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // 2. Build Error Logs Console
            item {
                NovaPanelCard {
                    SectionHeader(
                        title = "Build Error Logs",
                        icon = Icons.Filled.Terminal,
                        trailing = {
                            OutlinedButton(
                                onClick = onFetchLogs,
                                enabled = state.selectedRun != null && !state.isLoadingLogs,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("fetch_logs_button"),
                            ) {
                                if (state.isLoadingLogs) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Filled.BugReport, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text("Fetch Logs")
                            }
                        },
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = errorsOnlyFilter,
                            onClick = { errorsOnlyFilter = true },
                            label = { Text("Errors & Failures") },
                            leadingIcon = { Icon(Icons.Filled.FilterAlt, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.testTag("filter_errors_chip"),
                        )
                        FilterChip(
                            selected = !errorsOnlyFilter,
                            onClick = { errorsOnlyFilter = false },
                            label = { Text("Full Tail (120 lines)") },
                            modifier = Modifier.testTag("filter_full_logs_chip"),
                        )
                    }

                    val displayedLogs = when {
                        state.rawErrorLogs.isBlank() -> {
                            "No workflow logs loaded yet.\nSelect a workflow run below and tap 'Fetch Logs' once connected to GitHub."
                        }
                        errorsOnlyFilter && state.failureDiagnosis != null -> {
                            state.failureDiagnosis.errorExcerpt
                        }
                        else -> {
                            state.rawErrorLogs.lines().takeLast(120).joinToString("\n")
                        }
                    }

                    CodeBlockBox(
                        text = displayedLogs,
                        onCopied = { onShowMessage("Build logs copied to clipboard.") },
                    )
                }
            }

            // 3. Workflow Runs History
            item {
                SectionHeader(
                    title = "Workflow Runs (${state.workflowRuns.size})",
                    icon = Icons.Filled.History,
                )
            }

            if (state.workflowRuns.isEmpty()) {
                item {
                    NovaPanelCard {
                        Text(
                            text = "No GitHub Actions runs recorded yet for ${state.repoName}.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(state.workflowRuns, key = { it.id }) { run ->
                    val isSelected = state.selectedRun?.id == run.id
                    val (bg, fg, statusText) = when (run.conclusion) {
                        "success" -> Triple(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.secondary, "SUCCESS")
                        "failure" -> Triple(MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.error, "FAILURE")
                        null -> Triple(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primary, (run.status ?: "RUNNING").uppercase(Locale.US))
                        else -> Triple(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant, run.conclusion.uppercase(Locale.US))
                    }

                    NovaPanelCard(
                        borderColor = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                        },
                        modifier = Modifier.clickable { onSelectRun(run) },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${run.name ?: "APK Builder"} #${run.runNumber}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${run.headBranch ?: "main"} • ${run.headSha?.take(7) ?: "unknown"} • ${run.event ?: "push"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            StatusPill(label = statusText, containerColor = bg, contentColor = fg)
                        }
                    }
                }
            }
        }
    }
}
