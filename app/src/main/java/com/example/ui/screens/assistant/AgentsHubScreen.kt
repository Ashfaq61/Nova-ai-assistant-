package com.example.ui.screens.assistant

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import com.example.data.local.db.AgentTaskEntity
import com.example.domain.NovaAgentRole
import com.example.ui.AssistantHubUiState
import com.example.ui.components.MetricTile
import com.example.ui.components.NovaPanelCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AgentsHubScreen(
    state: AssistantHubUiState,
    onRunGoal: (String, Boolean) -> Unit,
    onResolveTaskApproval: (String, Boolean) -> Unit,
    onRetryTask: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var goalInput by rememberSaveable { mutableStateOf("Find legitimate zero-fee remote microtask and AI evaluation platforms for Pakistan") }
    var requireApprovalGate by rememberSaveable { mutableStateOf(true) }

    val verifiedCount = state.agentTasks.count { it.verificationPassed }
    val pendingApprovalCount = state.agentTasks.count { it.status == "AWAITING_APPROVAL" }
    val failedCount = state.agentTasks.count { it.status == "FAILED" }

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
                NovaPanelCard {
                    SectionHeader(
                        title = "Multi-Agent Coordinator",
                        icon = Icons.Filled.AccountTree,
                    )
                    Text(
                        text = "Coordinates specialized Web Research, Telegram Ingestion, Scam Verification, and Work Prep agents with persistent Room queues, automatic retries, explicit user approval gates, and strict output verification.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MetricTile(
                            label = "Verified",
                            value = "$verifiedCount",
                            monoValue = true,
                            accentColor = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.weight(1f),
                        )
                        MetricTile(
                            label = "Awaiting Gate",
                            value = "$pendingApprovalCount",
                            monoValue = true,
                            accentColor = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.weight(1f),
                        )
                        MetricTile(
                            label = "Failed",
                            value = "$failedCount",
                            monoValue = true,
                            accentColor = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    OutlinedTextField(
                        value = goalInput,
                        onValueChange = { goalInput = it },
                        label = { Text("Research Goal") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("agent_goal_input"),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Require Approval before writing to Registry",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = requireApprovalGate,
                            onCheckedChange = { requireApprovalGate = it },
                            modifier = Modifier.testTag("agent_require_approval_switch"),
                        )
                    }

                    Button(
                        onClick = { onRunGoal(goalInput, requireApprovalGate) },
                        enabled = !state.isRunningAgents && goalInput.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("launch_multi_agent_button"),
                    ) {
                        if (state.isRunningAgents) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(if (state.isRunningAgents) "Executing Agent Pipeline..." else "Launch Multi-Agent Team")
                    }
                }
            }

            item {
                NovaPanelCard {
                    SectionHeader(
                        title = "Active Agent Roles (${NovaAgentRole.entries.size})",
                        icon = Icons.Filled.SwapHoriz,
                    )
                    NovaAgentRole.entries.forEach { role ->
                        Text(
                            text = "• ${role.displayName}: ${role.responsibility}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (state.agentTasks.isNotEmpty()) {
                item {
                    Text(
                        text = "Agent Task Queue & Verification (${state.agentTasks.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                items(state.agentTasks, key = { it.taskId }) { task ->
                    AgentTaskCard(
                        task = task,
                        busy = state.isRunningAgents,
                        onApprove = { onResolveTaskApproval(task.taskId, true) },
                        onReject = { onResolveTaskApproval(task.taskId, false) },
                        onRetry = { onRetryTask(task.taskId) },
                    )
                }
            }

            if (state.handoffLogs.isNotEmpty()) {
                item {
                    Text(
                        text = "Inter-Agent Handoff Logs (${state.handoffLogs.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                items(state.handoffLogs.take(25), key = { it.id }) { log ->
                    NovaPanelCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "${log.fromAgent} → ${log.toAgent}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = formatAgentTime(log.createdAtMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = log.message,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            text = "Status: ${log.status}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AgentTaskCard(
    task: AgentTaskEntity,
    busy: Boolean,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    onRetry: () -> Unit,
) {
    val (bg, fg) = when (task.status) {
        "COMPLETED" -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.secondary
        "AWAITING_APPROVAL" -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.tertiary
        "FAILED", "REJECTED" -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.primary
    }

    NovaPanelCard(
        borderColor = fg.copy(alpha = 0.45f),
        modifier = Modifier.testTag("agent_task_card_${task.taskId}"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.assignedAgent,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.width(8.dp))
            StatusPill(label = task.status, containerColor = bg, contentColor = fg)
        }

        if (task.resultSummary.isNotBlank()) {
            Text(task.resultSummary, style = MaterialTheme.typography.bodySmall)
        }
        Text(
            text = "Verified: ${if (task.verificationPassed) "YES" else "NO"} • Retries: ${task.retryCount}" +
                if (task.verificationNotes.isNotBlank()) " • ${task.verificationNotes}" else "",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (task.errorDetails.isNotBlank()) {
            Text(
                text = "Error: ${task.errorDetails}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        if (task.status == "AWAITING_APPROVAL") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onApprove,
                    enabled = !busy,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("approve_agent_task_${task.taskId}"),
                ) {
                    Text("Approve & Execute")
                }
                OutlinedButton(
                    onClick = onReject,
                    enabled = !busy,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("reject_agent_task_${task.taskId}"),
                ) {
                    Text("Reject")
                }
            }
        } else if (task.status == "FAILED") {
            OutlinedButton(
                onClick = onRetry,
                enabled = !busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("retry_agent_task_${task.taskId}"),
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Retry Agent Task")
            }
        }
    }
}

private fun formatAgentTime(ms: Long): String {
    if (ms <= 0L) return ""
    return SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(ms))
}
