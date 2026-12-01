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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Translate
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ApprovalStatus
import com.example.data.model.AutomationCapability
import com.example.data.model.DiscoveryUiState
import com.example.data.model.EarningPlatform
import com.example.data.model.FreeStatus
import com.example.data.model.PlatformCategory
import com.example.data.model.PlatformLifecycleStatus
import com.example.data.model.RiskClassification
import com.example.data.model.StreamState
import com.example.ui.components.MetricTile
import com.example.ui.components.NovaPanelCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.openExternalHttpsUrl

private enum class PlatformFilter(val label: String, val tag: String) {
    ALL("All", "filter_platforms_all"),
    NEW_DISCOVERIES("New Discoveries", "filter_platforms_new"),
    VERIFIED("Verified", "filter_platforms_verified"),
    NEEDS_REVIEW("Needs Review", "filter_platforms_needs_review"),
    PAKISTAN_READY("Pakistan Ready", "filter_platforms_pakistan"),
    AUTOMATION("Automation Ready", "filter_platforms_automation"),
    HIGH_RISK("High Risk", "filter_platforms_rejected"),
    ARCHIVED("Archived", "filter_platforms_archived"),
}

@Composable
fun PlatformsScreen(
    state: DiscoveryUiState,
    onUpdateStatus: (platformId: String, status: PlatformLifecycleStatus) -> Unit = { _, _ -> },
    onReverifyPlatform: (EarningPlatform) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var selectedFilter by rememberSaveable { mutableStateOf(PlatformFilter.ALL) }
    var selectedCategory by rememberSaveable { mutableStateOf<String?>(null) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var inspectedPlatform by remember { mutableStateOf<EarningPlatform?>(null) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        when (val platformsState = state.platformsState) {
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
                        SectionHeader(title = "Unable to Load Platforms", icon = Icons.Filled.WarningAmber)
                        Text(
                            text = platformsState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }

            is StreamState.Success -> {
                val allPlatforms = platformsState.data
                val filteredPlatforms = remember(allPlatforms, selectedFilter, selectedCategory, searchQuery) {
                    allPlatforms.filter { item ->
                        val matchesFilter = when (selectedFilter) {
                            PlatformFilter.ALL ->
                                item.platformStatus != PlatformLifecycleStatus.ARCHIVED.label
                            PlatformFilter.NEW_DISCOVERIES ->
                                item.platformStatus == PlatformLifecycleStatus.NEW_NEEDS_REVIEW.label
                            PlatformFilter.VERIFIED ->
                                item.platformStatus == PlatformLifecycleStatus.VERIFIED.label ||
                                    item.approvalStatus == ApprovalStatus.APPROVED.name
                            PlatformFilter.NEEDS_REVIEW ->
                                item.verificationStatus == RiskClassification.NEEDS_REVIEW.name ||
                                    item.platformStatus.contains("NEEDS REVIEW", ignoreCase = true)
                            PlatformFilter.PAKISTAN_READY ->
                                item.availableInPakistan && item.zeroJoiningFee &&
                                    item.approvalStatus != ApprovalStatus.REJECTED_SCAM.name
                            PlatformFilter.AUTOMATION ->
                                item.automatedWorkAllowed || item.apiAvailable
                            PlatformFilter.HIGH_RISK ->
                                item.approvalStatus == ApprovalStatus.REJECTED_SCAM.name ||
                                    item.riskLevel in setOf(RiskClassification.HIGH_RISK.name, RiskClassification.SUSPICIOUS.name) ||
                                    item.riskScore >= 65L
                            PlatformFilter.ARCHIVED ->
                                item.platformStatus == PlatformLifecycleStatus.ARCHIVED.label
                        }
                        val matchesCategory = selectedCategory == null || item.category.equals(selectedCategory, ignoreCase = true)
                        val q = searchQuery.trim()
                        val matchesSearch = q.isBlank() ||
                            item.platformName.contains(q, ignoreCase = true) ||
                            item.category.contains(q, ignoreCase = true) ||
                            item.earningMethod.contains(q, ignoreCase = true) ||
                            item.availableTasks.contains(q, ignoreCase = true) ||
                            item.supportedPaymentMethods.contains(q, ignoreCase = true)
                        matchesFilter && matchesCategory && matchesSearch
                    }
                }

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
                                title = "Platform Marketplace & Registry (${filteredPlatforms.size})",
                                icon = Icons.Filled.Public,
                            )
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                label = { Text("Search platform, skill, category or payout") },
                                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("platforms_search_input"),
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                PlatformFilter.entries.forEach { filter ->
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
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FilterChip(
                                    selected = selectedCategory == null,
                                    onClick = { selectedCategory = null },
                                    label = { Text("All Categories") },
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                )
                                PlatformCategory.entries.take(10).forEach { cat ->
                                    FilterChip(
                                        selected = selectedCategory == cat.name,
                                        onClick = {
                                            selectedCategory = if (selectedCategory == cat.name) null else cat.name
                                        },
                                        label = { Text(cat.label) },
                                        modifier = Modifier.minimumInteractiveComponentSize(),
                                    )
                                }
                            }
                        }
                    }

                    if (filteredPlatforms.isEmpty()) {
                        item {
                            NovaPanelCard {
                                Text(
                                    text = if (allPlatforms.isEmpty()) {
                                        "No earning platforms saved in database yet. Run Discovery on the Discovery tab to search web APIs and Telegram."
                                    } else {
                                        "No platforms match the current filter or category."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    } else {
                        items(filteredPlatforms, key = { it.id.ifBlank { it.platformName } }) { platform ->
                            PlatformSummaryCard(
                                platform = platform,
                                onViewDetails = { inspectedPlatform = platform },
                                onOpenWebsite = { url -> openExternalHttpsUrl(context, url) },
                            )
                        }
                    }
                }
            }
        }
    }

    inspectedPlatform?.let { platform ->
        PlatformDetailsDialog(
            platform = platform,
            onDismiss = { inspectedPlatform = null },
            onOpenUrl = { url -> openExternalHttpsUrl(context, url) },
            onVerify = {
                onUpdateStatus(platform.id, PlatformLifecycleStatus.VERIFIED)
                inspectedPlatform = null
            },
            onFlagHighRisk = {
                onUpdateStatus(platform.id, PlatformLifecycleStatus.HIGH_RISK)
                inspectedPlatform = null
            },
            onArchive = {
                onUpdateStatus(platform.id, PlatformLifecycleStatus.ARCHIVED)
                inspectedPlatform = null
            },
            onReverify = {
                onReverifyPlatform(platform)
                inspectedPlatform = null
            },
        )
    }
}

@Composable
private fun PlatformSummaryCard(
    platform: EarningPlatform,
    onViewDetails: () -> Unit,
    onOpenWebsite: (String) -> Unit,
) {
    val approval = ApprovalStatus.fromRaw(platform.approvalStatus)
    val category = PlatformCategory.fromRaw(platform.category)
    val cap = AutomationCapability.fromRaw(platform.automationCapability)

    val (pillBg, pillFg) = when {
        approval == ApprovalStatus.REJECTED_SCAM || platform.riskLevel == RiskClassification.HIGH_RISK.name ->
            MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.error
        platform.platformStatus == PlatformLifecycleStatus.VERIFIED.label || approval == ApprovalStatus.APPROVED ->
            MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.tertiary
    }

    NovaPanelCard(
        borderColor = pillFg.copy(alpha = 0.45f),
        modifier = Modifier.testTag("platform_card_${platform.id.ifBlank { platform.platformName }}"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = platform.platformName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "${category.label} • ${FreeStatus.fromRaw(platform.freeStatus).label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            StatusPill(
                label = platform.platformStatus.ifBlank { approval.label },
                containerColor = pillBg,
                contentColor = pillFg,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MetricTile(
                label = "Opportunity",
                value = "${platform.opportunityScore}/100",
                monoValue = true,
                accentColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
            MetricTile(
                label = "Risk",
                value = "${platform.riskScore}/100",
                monoValue = true,
                accentColor = if (platform.riskScore >= 60L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                modifier = Modifier.weight(1f),
            )
            MetricTile(
                label = "Pakistan",
                value = if (platform.availableInPakistan) "Yes" else "Check",
                accentColor = if (platform.availableInPakistan) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
        }

        if (!platform.rejectionReason.isNullOrBlank()) {
            Text(
                text = "Risk Warning: ${platform.rejectionReason}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        Text(
            text = platform.description.ifBlank { platform.availableTasks },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "Automation: ${cap.label} • Source: ${platform.sourceType} (${platform.discoveryDate.ifBlank { platform.lastVerificationDate }})",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
        )

        if (platform.urduSummary.isNotBlank()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Filled.Translate, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                Text(
                    text = platform.urduSummary,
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
                onClick = onViewDetails,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("platform_details_${platform.id}"),
            ) {
                Icon(Icons.Filled.Info, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Full 22-Field Details")
            }
            if (platform.officialWebsite.startsWith("https://")) {
                OutlinedButton(
                    onClick = { onOpenWebsite(platform.officialWebsite) },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize(),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = stringResource(R.string.cd_open_external),
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Official Site")
                }
            }
        }
    }
}

@Composable
private fun PlatformDetailsDialog(
    platform: EarningPlatform,
    onDismiss: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onVerify: () -> Unit,
    onFlagHighRisk: () -> Unit,
    onArchive: () -> Unit,
    onReverify: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(platform.platformName) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DetailRow("1. Platform ID", platform.id)
                DetailRow("2. Platform Name", platform.platformName)
                DetailRow("3. Official URL", platform.officialWebsite)
                DetailRow("4. Category", PlatformCategory.fromRaw(platform.category).label)
                DetailRow("5. Description", platform.description)
                DetailRow("6. Earning Method", platform.earningMethod)
                DetailRow("7. Supported Countries", platform.countryAvailability)
                DetailRow("8. Pakistan Availability", if (platform.availableInPakistan) "Supported / Remote Eligible" else "Check restrictions")
                DetailRow("9. Registration URL", platform.registrationUrl.ifBlank { platform.officialWebsite })
                DetailRow("10. Payment Methods", platform.supportedPaymentMethods)
                DetailRow("11. Minimum Withdrawal", platform.minimumWithdrawal)
                DetailRow("12. Required Skills", platform.requiredSkills)
                DetailRow("13. Registration Requirements", platform.registrationRequirements)
                DetailRow("14. Fees / Deposits", platform.fees.ifBlank { if (platform.zeroJoiningFee && platform.noDepositRequired) "Zero fee / No deposit" else platform.freeStatus })
                DetailRow("15. Automation Policy", "${platform.automationPolicy} (${AutomationCapability.fromRaw(platform.automationCapability).label})")
                DetailRow("16. API Available", if (platform.apiAvailable) "Yes" else "No / Not stated")
                DetailRow("17. Source Type", platform.sourceType)
                DetailRow("18. Source URL", platform.sourceUrl.ifBlank { platform.researchSourceLinks })
                DetailRow("19. Discovery Date", platform.discoveryDate)
                DetailRow("20. Last Verified", platform.lastVerificationDate)
                DetailRow("21. Verification Status", platform.verificationStatus)
                DetailRow("22. Risk / Lifecycle Status", "${platform.riskLevel} | ${platform.platformStatus}")

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(onClick = onVerify, modifier = Modifier.weight(1f).minimumInteractiveComponentSize()) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Verify")
                    }
                    OutlinedButton(onClick = onFlagHighRisk, modifier = Modifier.weight(1f).minimumInteractiveComponentSize()) {
                        Icon(Icons.Filled.Flag, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("High Risk")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(onClick = onReverify, modifier = Modifier.weight(1f).minimumInteractiveComponentSize()) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Re-verify")
                    }
                    OutlinedButton(onClick = onArchive, modifier = Modifier.weight(1f).minimumInteractiveComponentSize()) {
                        Icon(Icons.Filled.Archive, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Archive")
                    }
                }
                val appLink = platform.androidAppLink
                if (!appLink.isNullOrBlank() && appLink.startsWith("https://")) {
                    OutlinedButton(onClick = { onOpenUrl(appLink) }, modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()) {
                        Icon(Icons.Filled.Android, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open Android App Listing")
                    }
                }
            }
        },
        confirmButton = {
            if (platform.officialWebsite.startsWith("https://")) {
                Button(onClick = { onOpenUrl(platform.officialWebsite) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Text("Open Website")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.minimumInteractiveComponentSize()) {
                Text("Close")
            }
        },
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    if (value.isBlank()) return
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
