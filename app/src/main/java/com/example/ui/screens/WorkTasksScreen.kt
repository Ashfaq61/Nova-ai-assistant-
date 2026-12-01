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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AutonomousTaskItem
import com.example.data.model.DiscoveryUiState
import com.example.data.model.StreamState
import com.example.data.model.TaskExecutionMode
import com.example.data.model.WorkTaskStatus
import com.example.ui.components.MetricTile
import com.example.ui.components.NovaPanelCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import java.util.Locale

private enum class TaskFilter(val label: String, val tag: String) {
    ALL("All", "filter_tasks_all"),
    AI_PREP("AI Permitted Prep", "filter_tasks_ai"),
    HUMAN_REQUIRED("Human / Approval", "filter_tasks_human"),
    COMPLETED("Completed", "filter_tasks_completed"),
}

@Composable
fun WorkTasksScreen(
    state: DiscoveryUiState,
    onExecuteAiPrep: (AutonomousTaskItem) -> Unit,
    onCompleteWithReward: (AutonomousTaskItem, Double) -> Unit,
    onMarkFailed: (AutonomousTaskItem, String) -> Unit,
    onRetryTask: (AutonomousTaskItem) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var selectedFilter by rememberSaveable { mutableStateOf(TaskFilter.ALL) }
    var rewardDialogTask by remember { mutableStateOf<AutonomousTaskItem?>(null) }
    var rewardInputText by remember { mutableStateOf("0.00") }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        when (val tasksState = state.tasksState) {
            StreamState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            is StreamState.Error -> {
                Box(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    NovaPanelCard(borderColor = MaterialTheme.colorScheme.error) {
                        SectionHeader(title = "Unable to Load Work Queue", icon = Icons.Filled.WarningAmber)
                        Text(
                            text = tasksState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }

            is StreamState.Success -> {
                val allTasks = tasksState.data
                val filteredTasks = remember(allTasks, selectedFilter) {
                    allTasks.filter { task ->
                        when (selectedFilter) {
                            TaskFilter.ALL -> true
                            TaskFilter.AI_PREP ->
                                task.executionMode == TaskExecutionMode.AI_AUTOMATED_PREP.name &&
                                    task.status != WorkTaskStatus.COMPLETED.name
                            TaskFilter.HUMAN_REQUIRED ->
                                task.status == WorkTaskStatus.WAITING_FOR_APPROVAL.name ||
                                    task.executionMode == TaskExecutionMode.USER_HUMAN_REQUIRED.name
                            TaskFilter.COMPLETED ->
                                task.status == WorkTaskStatus.COMPLETED.name
                        }
                    }
                }
                val totalEarned = allTasks.sumOf { it.verifiedRewardUsd }
                val completedCount = allTasks.count { it.status == WorkTaskStatus.COMPLETED.name }
                val awaitingUserCount = allTasks.count { it.status == WorkTaskStatus.WAITING_FOR_APPROVAL.name }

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
                                title = "Autonomous Work & Approval Queue",
                                icon = Icons.AutoMirrored.Filled.FactCheck,
                            )
                            Text(
                                text = "NOVA prepares checklists for AI-permitted tasks and isolates surveys, human opinions, assessments, and KYC sign-ups for you. Rewards are recorded only when verified.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                MetricTile(
                                    label = "Awaiting You",
                                    value = "$awaitingUserCount",
                                    monoValue = true,
                                    accentColor = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.weight(1f),
                                )
                                MetricTile(
                                    label = "Completed",
                                    value = "$completedCount",
                                    monoValue = true,
                                    accentColor = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.weight(1f),
                                )
                                MetricTile(
                                    label = "Verified USD",
                                    value = "$${String.format(Locale.US, "%.2f", totalEarned)}",
                                    monoValue = true,
                                    accentColor = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f),
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                TaskFilter.entries.forEach { filter ->
                                    FilterChip(
                                        selected = selectedFilter == filter,
                                        onClick = { selectedFilter = filter },
                                        label = { Text(filter.label) },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag(filter.tag),
                                    )
                                }
                            }
                        }
                    }

                    if (filteredTasks.isEmpty()) {
                        item {
                            NovaPanelCard {
                                Text(
                                    text = if (allTasks.isEmpty()) {
                                        "No tasks queued yet. Approved free platforms automatically generate safe tasks during discovery runs."
                                    } else {
                                        "No tasks match the selected filter."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    } else {
                        items(filteredTasks, key = { it.id.ifBlank { "${it.platformName}_${it.taskTitle}" } }) { task ->
                            WorkTaskCard(
                                task = task,
                                isBusy = state.runningTaskId == task.id,
                                anyBusy = state.runningTaskId != null,
                                onPrepareWithAi = { onExecuteAiPrep(task) },
                                onOpenRewardDialog = {
                                    rewardInputText = "0.00"
                                    rewardDialogTask = task
                                },
                                onMarkFailed = { onMarkFailed(task, "Marked incomplete or expired by user") },
                                onRetryTask = { onRetryTask(task) },
                            )
                        }
                    }
                }
            }
        }
    }

    rewardDialogTask?.let { task ->
        AlertDialog(
            onDismissRequest = { rewardDialogTask = null },
            title = { Text("Record Verified Earnings") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Enter only confirmed, earned reward amount in USD for ${task.platformName}. Enter 0.00 if completed as onboarding/setup without immediate payout.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedTextField(
                        value = rewardInputText,
                        onValueChange = { rewardInputText = it },
                        label = { Text("Verified Reward (USD)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("verified_reward_input"),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amount = rewardInputText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                        onCompleteWithReward(task, amount)
                        rewardDialogTask = null
                    },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Text("Save & Complete")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { rewardDialogTask = null },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun WorkTaskCard(
    task: AutonomousTaskItem,
    isBusy: Boolean,
    anyBusy: Boolean,
    onPrepareWithAi: () -> Unit,
    onOpenRewardDialog: () -> Unit,
    onMarkFailed: () -> Unit,
    onRetryTask: () -> Unit,
) {
    val mode = TaskExecutionMode.fromRaw(task.executionMode)
    val status = WorkTaskStatus.fromRaw(task.status)
    val isTerminal = status == WorkTaskStatus.COMPLETED || status == WorkTaskStatus.FAILED

    val (statusBg, statusFg) = when (status) {
        WorkTaskStatus.COMPLETED -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.secondary
        WorkTaskStatus.FAILED -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.error
        WorkTaskStatus.WAITING_FOR_APPROVAL, WorkTaskStatus.SUSPENDED -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.primary
    }

    NovaPanelCard(
        modifier = Modifier.testTag("task_card_${task.id.ifBlank { task.platformName }}"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${task.platformName} • ${task.taskType} • ${task.priority}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = task.taskTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.width(8.dp))
            StatusPill(
                label = status.label,
                containerColor = statusBg,
                contentColor = statusFg,
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = if (mode == TaskExecutionMode.AI_AUTOMATED_PREP) {
                    Icons.Filled.AutoAwesome
                } else {
                    Icons.Filled.Person
                },
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = mode.label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Text(
            text = task.taskInstructions,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (task.aiPrepOutput.isNotBlank()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                text = "AI Prepared Checklist / Draft",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = task.aiPrepOutput,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        if (task.retryCount > 0L || !task.verificationResult.isNullOrBlank()) {
            Text(
                text = "Retries: ${task.retryCount} • Verification: ${task.verificationResult ?: "Pending"}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (status == WorkTaskStatus.COMPLETED) {
            Text(
                text = "Verified Earned Reward: $${String.format(Locale.US, "%.2f", task.verifiedRewardUsd)} USD",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary,
            )
        } else if (!task.errorDetails.isNullOrBlank() || !task.failureReason.isNullOrBlank()) {
            Text(
                text = "Error Note: ${task.errorDetails ?: task.failureReason}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        if (!isTerminal) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (mode == TaskExecutionMode.AI_AUTOMATED_PREP && task.aiPrepOutput.isBlank()) {
                    Button(
                        onClick = onPrepareWithAi,
                        enabled = !anyBusy,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("prepare_task_ai_${task.id}"),
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(if (isBusy) "Preparing..." else "Prepare with AI")
                    }
                } else {
                    Button(
                        onClick = onOpenRewardDialog,
                        enabled = !anyBusy,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("complete_task_${task.id}"),
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Complete & Log USD")
                    }
                }

                OutlinedButton(
                    onClick = onMarkFailed,
                    enabled = !anyBusy,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("fail_task_${task.id}"),
                ) {
                    Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Fail")
                }
            }
        } else if (status == WorkTaskStatus.FAILED) {
            OutlinedButton(
                onClick = onRetryTask,
                enabled = !anyBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("retry_task_${task.id}"),
            ) {
                Text("Retry Failed Task")
            }
        }
    }
}
