package com.example.ui.screens.empire

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import com.example.domain.UniversalBusinessEngine
import com.example.ui.BusinessEmpireUiState
import com.example.ui.BusinessEmpireViewModel
import com.example.ui.components.NovaPanelCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill

@Composable
fun EmpireOpportunitiesPane(
    state: BusinessEmpireUiState,
    viewModel: BusinessEmpireViewModel,
    modifier: Modifier = Modifier,
) {
    var selectedCategory by rememberSaveable { mutableStateOf("ALL") }
    var customTitle by rememberSaveable { mutableStateOf("") }
    var customCatCode by rememberSaveable { mutableStateOf("K") }
    var customCatName by rememberSaveable { mutableStateOf("AI Data Audit Service") }
    var searchFocus by rememberSaveable { mutableStateOf("automation software") }

    val filtered = remember(state.opportunities, selectedCategory) {
        if (selectedCategory == "ALL") state.opportunities else state.opportunities.filter { it.categoryCode == selectedCategory }
    }

    LazyColumn(
        modifier = modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            NovaPanelCard {
                SectionHeader(
                    title = "Dynamic Online Earning Categories (A–K + Custom)",
                    icon = Icons.Filled.TrendingUp,
                )
                OutlinedTextField(
                    value = searchFocus,
                    onValueChange = { searchFocus = it },
                    label = { Text("Live Opportunity Discovery Query") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Button(
                    onClick = { viewModel.discoverLiveOpportunities(searchFocus) },
                    enabled = !state.isBusy,
                    modifier = Modifier.testTag("empire_scan_opps_btn"),
                ) {
                    Icon(Icons.Filled.Sync, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Scan Live Feeds (Remotive + RemoteOK)")
                }
                Text("Category Registry (Extensible):", style = MaterialTheme.typography.labelMedium)
                UniversalBusinessEngine.EARNING_CATEGORIES.take(6).forEach { cat ->
                    Text(
                        text = "• ${cat.code}: ${cat.title} — ${cat.pakistanPayoutHint}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item {
            NovaPanelCard {
                SectionHeader(title = "Add Custom Earning Niche / Category", icon = Icons.Filled.Add)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = customCatCode,
                        onValueChange = { customCatCode = it.take(4) },
                        label = { Text("Code") },
                        modifier = Modifier.weight(0.3f),
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = customCatName,
                        onValueChange = { customCatName = it },
                        label = { Text("Category Name") },
                        modifier = Modifier.weight(0.7f),
                        singleLine = true,
                    )
                }
                OutlinedTextField(
                    value = customTitle,
                    onValueChange = { customTitle = it },
                    label = { Text("Opportunity Title") },
                    modifier = Modifier.fillMaxWidth().testTag("opp_custom_title_input"),
                    singleLine = true,
                )
                OutlinedButton(
                    onClick = {
                        if (customTitle.isNotBlank()) {
                            viewModel.addCustomOpportunity(
                                code = customCatCode,
                                categoryName = customCatName,
                                title = customTitle,
                                desc = "Owner-defined opportunity evaluated for Pakistan eligibility & scam flags.",
                                costUsd = 0.0,
                                pkOk = true,
                            )
                            customTitle = ""
                        }
                    },
                    modifier = Modifier.testTag("opp_custom_add_btn"),
                ) {
                    Text("Evaluate & Save Opportunity")
                }
            }
        }

        item {
            FlowFilterChips(
                options = listOf("ALL", "A", "B", "C", "D", "E", "H", "K"),
                selected = selectedCategory,
                onSelect = { selectedCategory = it },
            )
        }

        items(filtered, key = { it.id }) { opp ->
            NovaPanelCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("[${opp.categoryCode}] ${opp.title}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(opp.categoryName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    StatusPill(
                        label = if (opp.pakistanEligible) "PK OK • ${opp.marginScore}%" else "Region Check",
                        containerColor = if (opp.pakistanEligible) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = if (opp.pakistanEligible) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary,
                    )
                }
                Text(opp.description, style = MaterialTheme.typography.bodySmall)
                Text(
                    text = "Demand=${opp.demandScore} • Competition=${opp.competitionScore} • Startup=$${opp.startupCostUsd} • Scam=${opp.scamFlags}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun EmpireGitHubAndHfPane(
    state: BusinessEmpireUiState,
    viewModel: BusinessEmpireViewModel,
    modifier: Modifier = Modifier,
) {
    var ghQuery by rememberSaveable { mutableStateOf("ai agent framework") }
    var customRepoSlug by rememberSaveable { mutableStateOf("") }
    var hfQuery by rememberSaveable { mutableStateOf("qwen3") }

    LazyColumn(
        modifier = modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            NovaPanelCard {
                SectionHeader(title = "GitHub AI Ecosystem Explorer (${state.githubRepos.size} Repos)", icon = Icons.Filled.Code)
                OutlinedTextField(
                    value = ghQuery,
                    onValueChange = { ghQuery = it },
                    label = { Text("GitHub Search Query") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.syncGitHubExplorer(ghQuery) },
                        enabled = !state.isBusy,
                        modifier = Modifier.testTag("sync_github_explorer_btn"),
                    ) {
                        Icon(Icons.Filled.Sync, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Sync 9 Core Repos + Search")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = customRepoSlug,
                        onValueChange = { customRepoSlug = it },
                        label = { Text("Inspect owner/repo") },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                    )
                    OutlinedButton(
                        onClick = { if (customRepoSlug.contains('/')) viewModel.inspectCustomGitHubRepo(customRepoSlug) },
                    ) {
                        Text("Inspect")
                    }
                }
            }
        }

        items(state.githubRepos, key = { it.fullName }) { repo ->
            NovaPanelCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${repo.displayName} (${repo.fullName})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(repo.roleInNova, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    StatusPill(
                        label = if (repo.stars > 0) "★ ${repo.stars}" else repo.integrationStatus,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(repo.description, style = MaterialTheme.typography.bodySmall)
                Text(
                    text = "License: ${repo.licenseName} • Tag: ${repo.latestReleaseTag.ifBlank { "N/A" }} • Lang: ${repo.language.ifBlank { "Mixed" }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text("Compatibility: ${repo.compatibilityNotes}", style = MaterialTheme.typography.bodySmall)
            }
        }

        item {
            NovaPanelCard {
                SectionHeader(title = "Hugging Face Model Hub (${state.hfModels.size} Models)", icon = Icons.Filled.Psychology)
                OutlinedTextField(
                    value = hfQuery,
                    onValueChange = { hfQuery = it },
                    label = { Text("Search Hugging Face Hub (e.g. qwen3, deepseek, gemma)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Button(
                    onClick = { viewModel.syncHuggingFaceModels(hfQuery) },
                    enabled = !state.isBusy,
                    modifier = Modifier.testTag("sync_hf_models_btn"),
                ) {
                    Icon(Icons.Filled.Search, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Sync Live HF Models")
                }
            }
        }

        items(state.hfModels, key = { it.modelId }) { model ->
            NovaPanelCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(model.modelId, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("${model.taskCategory} • ${model.hardwareTier}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                    }
                    StatusPill(
                        label = if (model.inferenceReady) "API Ready" else "Check Card",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.secondary,
                    )
                }
                Text(model.recommendedUse, style = MaterialTheme.typography.bodySmall)
                Text(
                    text = "Downloads: ${model.downloads} • Likes: ${model.likes} • License: ${model.licenseName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun EmpireBrowserSandboxPane(
    state: BusinessEmpireUiState,
    viewModel: BusinessEmpireViewModel,
    modifier: Modifier = Modifier,
) {
    var targetUrl by rememberSaveable { mutableStateOf("https://github.com/crewaiinc/crewai") }

    LazyColumn(
        modifier = modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            NovaPanelCard {
                SectionHeader(title = "Sandboxed Domain-Allowlisted Browser Inspector", icon = Icons.Filled.Language)
                Text(
                    text = "Inspects only allowlisted HTTPS domains (${UniversalBusinessEngine.ALLOWED_BROWSER_DOMAINS.take(6).joinToString(", ")}...). Automatically halts if login, MFA, or CAPTCHA walls appear — never bypasses security protections.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = targetUrl,
                    onValueChange = { targetUrl = it },
                    label = { Text("HTTPS URL to Inspect") },
                    modifier = Modifier.fillMaxWidth().testTag("browser_inspect_url_input"),
                    singleLine = true,
                )
                Button(
                    onClick = { viewModel.inspectBrowserUrl(targetUrl) },
                    enabled = !state.isBusy,
                    modifier = Modifier.testTag("browser_inspect_btn"),
                ) {
                    Text("Inspect URL Safely")
                }
            }
        }

        items(state.browserSessions, key = { it.sessionId }) { session ->
            NovaPanelCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(session.domain, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    StatusPill(
                        label = session.status,
                        containerColor = if (session.status == "INSPECTED") MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer,
                        contentColor = if (session.status == "INSPECTED") MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                    )
                }
                Text(session.pageTitle, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                Text(session.extractedSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
