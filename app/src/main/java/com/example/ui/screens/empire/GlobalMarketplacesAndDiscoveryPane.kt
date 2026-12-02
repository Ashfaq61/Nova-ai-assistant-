package com.example.ui.screens.empire

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import com.example.domain.GlobalAiProductType
import com.example.domain.GlobalCurrencyAndPricingEngine
import com.example.domain.MarketplaceCategory
import com.example.ui.BusinessEmpireUiState
import com.example.ui.BusinessEmpireViewModel
import com.example.ui.components.NovaPanelCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GlobalMarketplacesAndDiscoveryPane(
    state: BusinessEmpireUiState,
    viewModel: BusinessEmpireViewModel,
    modifier: Modifier = Modifier,
) {
    val g = state.globalState
    var selectedCategory by rememberSaveable { mutableStateOf("ALL") }
    var sellerCountry by rememberSaveable { mutableStateOf(state.preferences.ownerCountryCode) }
    var entityType by rememberSaveable { mutableStateOf(state.preferences.businessEntityType) }
    var discoveryQuery by rememberSaveable { mutableStateOf("ai automation") }

    var calcPriceUsd by rememberSaveable { mutableStateOf("29.00") }
    var calcTargetCountry by rememberSaveable { mutableStateOf("DE") }

    var prodTitle by rememberSaveable { mutableStateOf("NOVA Global Workflow Copilot") }
    var selectedProdType by rememberSaveable { mutableStateOf(GlobalAiProductType.AI_AUTOMATION_TOOL.code) }
    var prodMarketplace by rememberSaveable { mutableStateOf("Lemon Squeezy") }

    val filteredMarketplaces = remember(g.globalMarketplaces, selectedCategory) {
        if (selectedCategory == "ALL") g.globalMarketplaces else g.globalMarketplaces.filter { it.category == selectedCategory }
    }

    LazyColumn(
        modifier = modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            NovaPanelCard {
                SectionHeader(title = "Owner Seller Profile & Country Eligibility", icon = Icons.Filled.Public)
                Text(
                    text = "Global engine targets customers worldwide without geographic lock. Select your legal seller residence & entity so marketplace/payment eligibility reflects real compliance.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("PK", "US", "GB", "AE", "DE", "CA", "SG", "IN").forEach { cc ->
                        FilterChip(
                            selected = sellerCountry == cc,
                            onClick = { sellerCountry = cc },
                            label = { Text(cc) },
                        )
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("INDIVIDUAL", "US_LLC", "UK_LTD", "AE_FREEZONE").forEach { ent ->
                        FilterChip(
                            selected = entityType == ent,
                            onClick = { entityType = ent },
                            label = { Text(ent) },
                        )
                    }
                }
                Button(
                    onClick = { viewModel.updateGlobalSellerProfile(sellerCountry, entityType) },
                    enabled = !state.isBusy,
                    modifier = Modifier.testTag("v4_save_seller_profile_btn"),
                ) {
                    Text("Apply Seller Country & Re-Evaluate 34 Platforms")
                }
            }
        }

        item {
            NovaPanelCard {
                SectionHeader(title = "Global AI Product Suite Builder (14 Types)", icon = Icons.Filled.Build)
                OutlinedTextField(
                    value = prodTitle,
                    onValueChange = { prodTitle = it },
                    label = { Text("Global Product Name") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    GlobalAiProductType.entries.take(8).forEach { pt ->
                        FilterChip(
                            selected = selectedProdType == pt.code,
                            onClick = { selectedProdType = pt.code },
                            label = { Text(pt.label) },
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = calcPriceUsd, onValueChange = { calcPriceUsd = it }, label = { Text("Base USD") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = prodMarketplace, onValueChange = { prodMarketplace = it }, label = { Text("Marketplace") }, modifier = Modifier.weight(1f), singleLine = true)
                }
                Button(
                    onClick = {
                        val typeEnum = GlobalAiProductType.entries.firstOrNull { it.code == selectedProdType } ?: GlobalAiProductType.AI_AUTOMATION_TOOL
                        viewModel.buildGlobalProductSuite(prodTitle, typeEnum, calcPriceUsd.toDoubleOrNull() ?: 29.0, prodMarketplace)
                    },
                    enabled = !state.isBusy,
                    modifier = Modifier.testTag("v4_build_global_product_btn"),
                ) {
                    Text("Build Product + Docs + Pricing Plans + 5 Languages")
                }
            }
        }

        item {
            NovaPanelCard {
                SectionHeader(title = "Multi-Currency & Regional Pricing Engine (${g.exchangeRates.size} Currencies)", icon = Icons.Filled.CurrencyExchange)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    GlobalCurrencyAndPricingEngine.TARGET_MARKETS.forEach { m ->
                        FilterChip(
                            selected = calcTargetCountry == m.countryCode,
                            onClick = { calcTargetCountry = m.countryCode },
                            label = { Text("${m.countryCode} (${m.currencyCode})") },
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { viewModel.refreshGlobalExchangeRates() },
                        enabled = !state.isBusy,
                        modifier = Modifier.testTag("v4_refresh_fx_btn"),
                    ) { Text("Sync Live FX Rates") }
                    Button(
                        onClick = { viewModel.previewCountryPricing(calcPriceUsd.toDoubleOrNull() ?: 29.0, calcTargetCountry) },
                        enabled = !state.isBusy,
                        modifier = Modifier.testTag("v4_calc_pricing_btn"),
                    ) { Text("Calculate Regional Price") }
                }
                g.latestPricingPreview?.let { p ->
                    Text(
                        text = "${p.countryName} (${p.displayCurrency}): Display ${p.currencySymbol}${"%.2f".format(p.regionalLocalizedDisplayPrice)} | FX=${"%.4f".format(p.fxRateUsed)} (${p.fxSourceName})\nSettlement: ${p.actualSettlementCurrency} $${"%.2f".format(p.estimatedSettlementUsd)} | Est Fees: $${"%.2f".format(p.estimatedMarketplaceFeeUsd + p.paymentGatewayFeeUsd)} | Est Net: $${"%.2f".format(p.netEstimatedProfitUsd)}\n${p.pricingStrategyNote}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        item {
            NovaPanelCard {
                SectionHeader(title = "Worldwide Customer Discovery (${g.globalOpportunities.size})", icon = Icons.Filled.Language)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = discoveryQuery,
                        onValueChange = { discoveryQuery = it },
                        label = { Text("Global Demand Topic") },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                    )
                    Button(
                        onClick = { viewModel.discoverWorldwideMarkets(discoveryQuery) },
                        enabled = !state.isBusy,
                        modifier = Modifier.testTag("v4_discover_worldwide_btn"),
                    ) { Text("Scan Global") }
                }
                g.globalOpportunities.take(5).forEach { opp ->
                    Text(
                        text = "• [${opp.countryCode}] ${opp.trendingProductIdea} — Demand ${opp.demandScore}/100 | Comp ~$${"%.0f".format(opp.competitorPriceUsd)} | Pay: ${opp.purchasingPreference}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        item {
            NovaPanelCard {
                SectionHeader(title = "34 Global Selling Marketplaces (${filteredMarketplaces.size}/${g.globalMarketplaces.size})", icon = Icons.Filled.Storefront)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(selected = selectedCategory == "ALL", onClick = { selectedCategory = "ALL" }, label = { Text("ALL (34)") })
                    MarketplaceCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat.code,
                            onClick = { selectedCategory = cat.code },
                            label = { Text(cat.label) },
                        )
                    }
                }
            }
        }

        items(filteredMarketplaces, key = { it.marketplaceId }) { m ->
            NovaPanelCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(m.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("${m.category} • API: ${if (m.officialApiAvailable) m.apiAuthType else "Manual Dashboard"}", style = MaterialTheme.typography.labelSmall)
                    }
                    StatusPill(
                        label = m.connectionStatus,
                        containerColor = if (m.connectionStatus == "CONNECTED_VERIFIED") MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (m.connectionStatus == "CONNECTED_VERIFIED") MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = "Eligibility (${state.preferences.ownerCountryCode}): ${if (m.ownerCountryEligible) "ELIGIBLE" else "ENTITY/ALT REQUIRED"} — ${m.eligibilityReason}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (m.ownerCountryEligible) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                )
                Text("Fees: ${m.commissionSummary} | Payments: ${m.supportedPaymentMethodsCsv}", style = MaterialTheme.typography.labelSmall)
                Text("Restrictions: ${m.productRestrictions}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Owner Action: ${m.manualOwnerSteps}", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { viewModel.verifyGlobalMarketplace(m.marketplaceId) },
                        enabled = !state.isBusy,
                        modifier = Modifier.testTag("verify_mkt_${m.marketplaceId}"),
                    ) {
                        Spacer(Modifier.width(2.dp))
                        Text(if (m.officialApiAvailable) "Verify API Connection" else "Check Onboarding Status")
                    }
                }
            }
        }
    }
}
