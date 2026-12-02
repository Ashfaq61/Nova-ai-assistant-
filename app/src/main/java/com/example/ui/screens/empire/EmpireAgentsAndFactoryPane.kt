package com.example.ui.screens.empire

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Factory
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Publish
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import com.example.ui.BusinessEmpireUiState
import com.example.ui.BusinessEmpireViewModel
import com.example.ui.components.NovaPanelCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill

@Composable
fun Empire26AgentsPane(
    state: BusinessEmpireUiState,
    viewModel: BusinessEmpireViewModel,
    modifier: Modifier = Modifier,
) {
    var missionInput by rememberSaveable {
        mutableStateOf("Research a low-cost Pakistan-eligible AI Micro-SaaS product and prepare launch plan")
    }
    var selectedDept by rememberSaveable { mutableStateOf("ALL") }
    val departments = remember(state.companyAgents) {
        listOf("ALL") + state.companyAgents.map { it.department }.distinct()
    }
    val filteredAgents = remember(state.companyAgents, selectedDept) {
        if (selectedDept == "ALL") state.companyAgents else state.companyAgents.filter { it.department == selectedDept }
    }
    val pendingApprovals = remember(state.agentTasks) {
        state.agentTasks.filter { it.status == "AWAITING_APPROVAL" }
    }

    LazyColumn(
        modifier = modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            NovaPanelCard {
                SectionHeader(
                    title = "CEO Mission & 26-Agent Workforce (${state.companyAgents.size})",
                    icon = Icons.Filled.Groups,
                )
                OutlinedTextField(
                    value = missionInput,
                    onValueChange = { missionInput = it },
                    label = { Text("Business Goal for CEO Orchestrator") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("empire_ceo_mission_input"),
                    minLines = 2,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = { viewModel.runCeoMission(missionInput) },
                        enabled = !state.isBusy && !state.preferences.emergencyStopActive,
                        modifier = Modifier.testTag("empire_run_ceo_mission_btn"),
                    ) {
                        androidx.compose.material3.Icon(Icons.Filled.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Run CEO Mission")
                    }
                    OutlinedButton(
                        onClick = { viewModel.runAll26AgentsMission(missionInput) },
                        enabled = !state.isBusy && !state.preferences.emergencyStopActive,
                        modifier = Modifier.testTag("empire_run_all26_btn"),
                    ) {
                        Text("Run All 26")
                    }
                }
                StatusPill(
                    label = state.preferences.autonomyLevel.label,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.primary,
                )
            }
        }

        if (pendingApprovals.isNotEmpty()) {
            item {
                NovaPanelCard(borderColor = MaterialTheme.colorScheme.tertiary) {
                    SectionHeader(
                        title = "Pending Owner Approvals (${pendingApprovals.size})",
                        icon = Icons.Filled.Verified,
                    )
                    pendingApprovals.take(6).forEach { task ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "${task.assignedAgent}: ${task.title}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = task.resultSummary.ifBlank { task.verificationNotes },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { viewModel.resolveAgentTask(task.taskId, true) },
                                    modifier = Modifier.testTag("approve_agent_${task.taskId}"),
                                ) {
                                    Text("Approve & Run")
                                }
                                OutlinedButton(
                                    onClick = { viewModel.resolveAgentTask(task.taskId, false) },
                                    modifier = Modifier.testTag("reject_agent_${task.taskId}"),
                                ) {
                                    Text("Reject")
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            FlowFilterChips(
                options = departments,
                selected = selectedDept,
                onSelect = { selectedDept = it },
            )
        }

        items(filteredAgents, key = { it.roleId }) { agent ->
            NovaPanelCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = agent.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "${agent.department} • Runs: ${agent.executionCount} • Tokens: ${agent.totalTokensUsed}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    val (bg, fg) = when (agent.status) {
                        "STOPPED" -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.error
                        "AWAITING_APPROVAL" -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.tertiary
                        "RUNNING" -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.secondary
                        else -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    StatusPill(label = agent.status, containerColor = bg, contentColor = fg)
                }
                Text(agent.mission, style = MaterialTheme.typography.bodySmall)
                if (agent.sharedContextNotes.isNotBlank()) {
                    Text(
                        text = "Latest Output: ${agent.sharedContextNotes}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
fun EmpireProductFactoryPane(
    state: BusinessEmpireUiState,
    viewModel: BusinessEmpireViewModel,
    modifier: Modifier = Modifier,
) {
    var prodTitle by rememberSaveable { mutableStateOf("NOVA Python Lead Automation Kit") }
    var prodCategory by rememberSaveable { mutableStateOf("Digital Product / Automation Template") }
    var prodPrice by rememberSaveable { mutableStateOf("19.00") }
    var prodPlatform by rememberSaveable { mutableStateOf("Gumroad") }
    var pendingZipProductId by rememberSaveable { mutableStateOf<String?>(null) }
    var previewFiles by remember { mutableStateOf<Map<String, String>?>(null) }

    val zipExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri: Uri? ->
        val prodId = pendingZipProductId
        if (uri != null && prodId != null) {
            viewModel.exportProductZip(prodId, uri)
        }
        pendingZipProductId = null
    }

    LazyColumn(
        modifier = modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            NovaPanelCard {
                SectionHeader(
                    title = "AI Product Development Factory (18-Step Pipeline)",
                    icon = Icons.Filled.Factory,
                )
                OutlinedTextField(
                    value = prodTitle,
                    onValueChange = { prodTitle = it },
                    label = { Text("Product Name") },
                    modifier = Modifier.fillMaxWidth().testTag("factory_title_input"),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = prodCategory,
                    onValueChange = { prodCategory = it },
                    label = { Text("Category") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = prodPrice,
                        onValueChange = { prodPrice = it },
                        label = { Text("Price (USD)") },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = prodPlatform,
                        onValueChange = { prodPlatform = it },
                        label = { Text("Target Platform") },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                    )
                }
                Button(
                    onClick = {
                        viewModel.buildProductPackage(
                            title = prodTitle,
                            category = prodCategory,
                            priceUsd = prodPrice.toDoubleOrNull() ?: 19.0,
                            targetPlatform = prodPlatform,
                        )
                    },
                    enabled = !state.isBusy,
                    modifier = Modifier.testTag("factory_build_button"),
                ) {
                    androidx.compose.material3.Icon(Icons.Filled.Build, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Generate Files, Landing Page & Run QA")
                }
            }
        }

        if (state.products.isEmpty()) {
            item {
                NovaPanelCard {
                    Text(
                        text = "No products built yet. Enter a title and tap Generate to write real SPEC.md, README.md, index.html, automation_template.py, and manifest.json artifacts with automated QA.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            items(state.products, key = { it.productId }) { product ->
                NovaPanelCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(product.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = "${product.category} • $${"%.2f".format(product.priceUsd)} • ${product.targetPlatform}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        StatusPill(
                            label = product.listingStatus,
                            containerColor = if (product.qaPassed) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer,
                            contentColor = if (product.qaPassed) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                        )
                    }
                    Text(product.stepLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    Text("Files: ${product.generatedFilesCsv}", style = MaterialTheme.typography.labelSmall)
                    Text("Path: ${product.artifactDirectory}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (product.qaReport.isNotBlank()) {
                        Text(product.qaReport, style = MaterialTheme.typography.bodySmall)
                    }
                    if (product.listingUrl.isNotBlank()) {
                        Text("Live URL: ${product.listingUrl}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = { viewModel.publishProduct(product.productId, ownerApproved = true) },
                            enabled = !state.isBusy && product.qaPassed,
                            modifier = Modifier.testTag("publish_prod_${product.productId}"),
                        ) {
                            androidx.compose.material3.Icon(Icons.Filled.Publish, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Approve & List")
                        }
                        OutlinedButton(
                            onClick = {
                                pendingZipProductId = product.productId
                                val safeName = product.title.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
                                zipExportLauncher.launch("${safeName.ifBlank { product.productId }}.zip")
                            },
                            enabled = !state.isBusy,
                            modifier = Modifier.testTag("download_zip_${product.productId}"),
                        ) {
                            androidx.compose.material3.Icon(Icons.Filled.Download, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Download ZIP")
                        }
                        OutlinedButton(
                            onClick = {
                                viewModel.loadProductPreview(product.productId) { previewFiles = it }
                            },
                            enabled = !state.isBusy,
                            modifier = Modifier.testTag("preview_prod_${product.productId}"),
                        ) {
                            androidx.compose.material3.Icon(Icons.Filled.Visibility, contentDescription = "Preview Files")
                        }
                    }
                }
            }
        }
    }

    previewFiles?.let { filesMap ->
        AlertDialog(
            onDismissRequest = { previewFiles = null },
            title = { Text("Generated Product Package") },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    filesMap.forEach { (name, content) ->
                        Text(name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(content.take(800), style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { previewFiles = null }) { Text("Close") }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FlowFilterChips(
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { opt ->
            FilterChip(
                selected = opt == selected,
                onClick = { onSelect(opt) },
                label = { Text(opt) },
                leadingIcon = if (opt == selected) {
                    { androidx.compose.material3.Icon(Icons.Filled.CheckCircle, contentDescription = null) }
                } else {
                    null
                },
            )
        }
    }
}
