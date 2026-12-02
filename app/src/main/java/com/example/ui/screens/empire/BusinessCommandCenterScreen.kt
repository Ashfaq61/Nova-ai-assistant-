package com.example.ui.screens.empire

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BusinessCenter
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AutonomyLevel
import com.example.ui.BusinessEmpireUiState
import com.example.ui.BusinessEmpireViewModel
import com.example.ui.components.MetricTile
import com.example.ui.components.NovaPanelCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BusinessCommandCenterScreen(
    state: BusinessEmpireUiState,
    viewModel: BusinessEmpireViewModel,
    modifier: Modifier = Modifier,
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf(
        "Command",
        "Opportunities",
        "26 Agents",
        "Product Factory",
        "GitHub & HF",
        "Freelance & CRM",
        "Finance & Mktg",
        "Browser",
        "AI & Keys",
        "Global Markets",
        "Global Pay & Loc",
    )

    Column(modifier = modifier.fillMaxSize()) {
        // Persistent Security & Emergency STOP Header
        NovaPanelCard(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            borderColor = if (state.preferences.emergencyStopActive) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
            },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "NOVA GLOBAL V4 EMPIRE (${state.preferences.ownerCountryCode}/${state.preferences.businessEntityType})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = if (state.preferences.emergencyStopActive) {
                            "EMERGENCY STOP ACTIVE — All autonomous execution halted"
                        } else {
                            state.preferences.autonomyLevel.label
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (state.preferences.emergencyStopActive) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                    )
                }

                if (state.preferences.emergencyStopActive) {
                    OutlinedButton(
                        onClick = { viewModel.toggleEmergencyStop(false) },
                        modifier = Modifier.testTag("empire_clear_stop_btn"),
                    ) {
                        Text("Resume System")
                    }
                } else {
                    Button(
                        onClick = { viewModel.toggleEmergencyStop(true) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                        modifier = Modifier.testTag("empire_emergency_stop_btn"),
                    ) {
                        Icon(Icons.Filled.StopCircle, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("STOP")
                    }
                }
            }
            if (state.isBusy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                if (state.busyLabel.isNotBlank()) {
                    Text(state.busyLabel, style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        PrimaryScrollableTabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.surface,
            edgePadding = 8.dp,
        ) {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    text = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("empire_tab_$index"),
                )
            }
        }

        when (selectedTab) {
            0 -> EmpireOverviewTab(
                state = state,
                viewModel = viewModel,
                onJumpToTab = { selectedTab = it },
                modifier = Modifier.weight(1f),
            )
            1 -> EmpireOpportunitiesPane(state, viewModel, Modifier.weight(1f))
            2 -> Empire26AgentsPane(state, viewModel, Modifier.weight(1f))
            3 -> EmpireProductFactoryPane(state, viewModel, Modifier.weight(1f))
            4 -> EmpireGitHubAndHfPane(state, viewModel, Modifier.weight(1f))
            5 -> EmpireFreelanceAndCrmPane(state, viewModel, Modifier.weight(1f))
            6 -> EmpireMarketingAndFinancePane(state, viewModel, Modifier.weight(1f))
            7 -> EmpireBrowserSandboxPane(state, viewModel, Modifier.weight(1f))
            8 -> EmpireAiProvidersAndCommerceKeysPane(state, viewModel, Modifier.weight(1f))
            9 -> GlobalMarketplacesAndDiscoveryPane(state, viewModel, Modifier.weight(1f))
            else -> GlobalStorePayCompliancePane(state, viewModel, Modifier.weight(1f))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmpireOverviewTab(
    state: BusinessEmpireUiState,
    viewModel: BusinessEmpireViewModel,
    onJumpToTab: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            val wm = state.globalState.worldwideMetrics
            NovaPanelCard {
                SectionHeader(title = "Worldwide Business Command Center", icon = Icons.Filled.BusinessCenter)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile("Targeted Countries", "${wm.totalCountriesTargeted}", Modifier.weight(1f), monoValue = true)
                    MetricTile("Active Verified", "${wm.activeSellingCountries}", Modifier.weight(1f), monoValue = true)
                    MetricTile("Marketplaces", "${wm.connectedMarketplaces}/${wm.availableMarketplaces}", Modifier.weight(1f), monoValue = true)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile("Eligible Markets", "${wm.eligibleMarketplaces}/${wm.availableMarketplaces}", Modifier.weight(1f), monoValue = true)
                    MetricTile("Published", "${wm.publishedProductsCount}", Modifier.weight(1f), monoValue = true)
                    MetricTile("Intl Orders", "${wm.internationalOrdersCount}", Modifier.weight(1f), monoValue = true)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile("Payouts USD", "$${"%.2f".format(wm.confirmedPayoutsUsd)}", Modifier.weight(1f), monoValue = true)
                    MetricTile("Commissions", "$${"%.2f".format(wm.marketplaceCommissionsUsd)}", Modifier.weight(1f), monoValue = true)
                    MetricTile("Global Net", "$${"%.2f".format(wm.netProfitUsd)}", Modifier.weight(1f), monoValue = true)
                }
                val currBreakdown = if (wm.grossRevenueByCurrency.isEmpty()) "None verified yet" else wm.grossRevenueByCurrency.entries.joinToString(", ") { "${it.key} ${"%.2f".format(it.value)}" }
                val countryBreakdown = if (wm.ordersByCountry.isEmpty()) "None" else wm.ordersByCountry.entries.joinToString(", ") { "${it.key}:${it.value}" }
                val regionalPerf = if (wm.topRegionalPerformance.isEmpty()) "None yet" else wm.topRegionalPerformance.take(3).joinToString(", ") { "${it.first} ($${"%.2f".format(it.second)})" }
                Text(
                    text = "• Targeted vs Verified Active: ${wm.totalCountriesTargeted} targeted vs ${wm.activeSellingCountries} active paid countries\n" +
                        "• Localized Stores: ${wm.localizedListingsCount} • Pending Verification: ${wm.pendingVerificationMarketplaces} • Failed: ${wm.failedMarketplaces} • Refunds: $${"%.2f".format(wm.refundsUsd)}\n" +
                        "• Customers/Orders by Country: $countryBreakdown\n" +
                        "• Revenue by Currency: $currBreakdown\n" +
                        "• Top Regional Performance: $regionalPerf",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            NovaPanelCard {
                SectionHeader(title = "Autonomous Business Telemetry (V3 + V4)", icon = Icons.Filled.BusinessCenter)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile("AI Agents", "${state.companyAgents.size}/26", Modifier.weight(1f), monoValue = true)
                    MetricTile("Opportunities", "${state.opportunities.size}", Modifier.weight(1f), monoValue = true)
                    MetricTile("Products", "${state.products.size}", Modifier.weight(1f), monoValue = true)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile("GitHub Repos", "${state.githubRepos.size}", Modifier.weight(1f), monoValue = true)
                    MetricTile("HF Models", "${state.hfModels.size}", Modifier.weight(1f), monoValue = true)
                    MetricTile("V3 Net", "$${"%.2f".format(state.financeSummary.netProfitUsd)}", Modifier.weight(1f), monoValue = true)
                }
            }
        }

        item {
            NovaPanelCard {
                SectionHeader(title = "Autonomy Level & Security Governance", icon = Icons.Filled.Security)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AutonomyLevel.entries.forEach { lvl ->
                        FilterChip(
                            selected = state.preferences.autonomyLevel == lvl,
                            onClick = { viewModel.setAutonomyLevel(lvl) },
                            label = { Text(lvl.label) },
                            modifier = Modifier.testTag("autonomy_chip_${lvl.levelNumber}"),
                        )
                    }
                }
                Text(
                    text = state.preferences.autonomyLevel.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            NovaPanelCard {
                SectionHeader(title = "Quick Launch Business Operations", icon = Icons.Filled.BusinessCenter)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(onClick = { onJumpToTab(9) }) { Text("34 Global Marketplaces & FX") }
                    OutlinedButton(onClick = { onJumpToTab(10) }) { Text("Multilingual, Pay & Legal") }
                    OutlinedButton(onClick = { onJumpToTab(1) }) { Text("Opportunities A–K") }
                    OutlinedButton(onClick = { onJumpToTab(2) }) { Text("26-Agent Org") }
                    OutlinedButton(onClick = { onJumpToTab(3) }) { Text("Product Factory") }
                    OutlinedButton(onClick = { onJumpToTab(4) }) { Text("GitHub & HF Hub") }
                    OutlinedButton(onClick = { onJumpToTab(5) }) { Text("Freelance & CRM") }
                    OutlinedButton(onClick = { onJumpToTab(6) }) { Text("Finance & Mktg") }
                    OutlinedButton(onClick = { onJumpToTab(7) }) { Text("Browser Sandbox") }
                    OutlinedButton(onClick = { onJumpToTab(8) }) { Text("AI & Commerce Keys") }
                }
            }
        }

        item {
            NovaPanelCard {
                SectionHeader(title = "Active Guardrails & Compliance", icon = Icons.Filled.Security)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusPill("Zero Fake Data", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.secondary)
                    StatusPill("Owner Approval Gates", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primary)
                }
                Text(
                    text = "• Encrypted local keys via Keystore + SecretRedactor scrubbing\n" +
                        "• Country & sanctions compliance enforced cleanly without false addresses\n" +
                        "• Allowlisted HTTPS browser inspector pauses immediately on login/CAPTCHA/MFA\n" +
                        "• Pending owner approvals: ${state.agentTasks.count { it.status == "AWAITING_APPROVAL" }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
