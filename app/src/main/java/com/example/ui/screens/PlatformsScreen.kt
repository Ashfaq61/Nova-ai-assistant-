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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ApprovalStatus
import com.example.data.model.DiscoveryUiState
import com.example.data.model.EarningPlatform
import com.example.data.model.FreeStatus
import com.example.data.model.PlatformCategory
import com.example.data.model.StreamState
import com.example.ui.components.MetricTile
import com.example.ui.components.NovaPanelCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.openExternalHttpsUrl

private enum class PlatformFilter(val label: String, val tag: String) {
    ALL("All", "filter_platforms_all"),
    APPROVED_FREE("Approved Free", "filter_platforms_free"),
    PAKISTAN_READY("Pakistan Ready", "filter_platforms_pakistan"),
    REJECTED("Rejected / Risk", "filter_platforms_rejected"),
}

@Composable
fun PlatformsScreen(
    state: DiscoveryUiState,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var selectedFilter by rememberSaveable { mutableStateOf(PlatformFilter.ALL) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        when (val platformsState = state.platformsState) {
            StreamState.Loading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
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
                val filteredPlatforms = remember(allPlatforms, selectedFilter, searchQuery) {
                    allPlatforms.filter { item ->
                        val matchesFilter = when (selectedFilter) {
                            PlatformFilter.ALL -> true
                            PlatformFilter.APPROVED_FREE ->
                                item.approvalStatus == ApprovalStatus.APPROVED.name &&
                                    item.zeroJoiningFee && item.noDepositRequired
                            PlatformFilter.PAKISTAN_READY ->
                                item.availableInPakistan && item.zeroJoiningFee &&
                                    item.approvalStatus != ApprovalStatus.REJECTED_SCAM.name
                            PlatformFilter.REJECTED ->
                                item.approvalStatus == ApprovalStatus.REJECTED_SCAM.name ||
                                    item.riskScore >= 65L
                        }
                        val q = searchQuery.trim()
                        val matchesSearch = q.isBlank() ||
                            item.platformName.contains(q, ignoreCase = true) ||
                            item.category.contains(q, ignoreCase = true) ||
                            item.availableTasks.contains(q, ignoreCase = true) ||
                            item.supportedPaymentMethods.contains(q, ignoreCase = true)
                        matchesFilter && matchesSearch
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
                                title = "Discovered Platforms (${filteredPlatforms.size})",
                                icon = Icons.Filled.Public,
                            )
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                label = { Text("Search platform, category or payout method") },
                                leadingIcon = {
                                    Icon(Icons.Filled.Search, contentDescription = null)
                                },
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
                        }
                    }

                    if (filteredPlatforms.isEmpty()) {
                        item {
                            NovaPanelCard {
                                Text(
                                    text = if (allPlatforms.isEmpty()) {
                                        "No earning platforms analyzed yet. Run a Discovery cycle on the Discovery tab to evaluate live web sources."
                                    } else {
                                        "No platforms match the current filter or search query."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    } else {
                        items(filteredPlatforms, key = { it.id.ifBlank { it.platformName } }) { platform ->
                            PlatformDetailCard(
                                platform = platform,
                                onOpenWebsite = { url -> openExternalHttpsUrl(context, url) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlatformDetailCard(
    platform: EarningPlatform,
    onOpenWebsite: (String) -> Unit,
) {
    val approval = ApprovalStatus.fromRaw(platform.approvalStatus)
    val freeStatus = FreeStatus.fromRaw(platform.freeStatus)
    val category = PlatformCategory.fromRaw(platform.category)

    val (pillBg, pillFg) = when (approval) {
        ApprovalStatus.APPROVED -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.secondary
        ApprovalStatus.REJECTED_SCAM -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.error
        ApprovalStatus.NEEDS_USER_ACTION -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.tertiary
        ApprovalStatus.PENDING_REVIEW -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }

    NovaPanelCard(
        borderColor = when (approval) {
            ApprovalStatus.REJECTED_SCAM -> MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
            ApprovalStatus.APPROVED -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
            else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
        },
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
                    text = "${category.label} • ${freeStatus.label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            StatusPill(
                label = approval.label,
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
                label = "Risk Score",
                value = "${platform.riskScore}/100",
                monoValue = true,
                accentColor = if (platform.riskScore >= 60L) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.secondary
                },
                modifier = Modifier.weight(1f),
            )
            MetricTile(
                label = "Pakistan",
                value = if (platform.availableInPakistan) "Supported" else "Check",
                accentColor = if (platform.availableInPakistan) {
                    MaterialTheme.colorScheme.secondary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.weight(1f),
            )
        }

        if (!platform.rejectionReason.isNullOrBlank()) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "Risk / Rejection Note: ${platform.rejectionReason}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }

        PlatformDetailLine("Free Terms", if (platform.zeroJoiningFee && platform.noDepositRequired) "Zero joining fee & no deposit required" else "Fee or deposit check required")
        PlatformDetailLine("Available Tasks", platform.availableTasks)
        PlatformDetailLine("Estimated Time", platform.estimatedTaskTime)
        PlatformDetailLine("Advertised Reward", platform.advertisedReward)
        PlatformDetailLine("Payment Evidence", platform.actualPaymentEvidence)
        PlatformDetailLine("Min Withdrawal", platform.minimumWithdrawal)
        PlatformDetailLine("Payment Methods", platform.supportedPaymentMethods)
        PlatformDetailLine("Registration", platform.registrationRequirements)
        PlatformDetailLine("Automation Policy", platform.automationPolicy)
        PlatformDetailLine("Account Restrictions", platform.accountRestrictions)
        PlatformDetailLine("Country Coverage", platform.countryAvailability)
        PlatformDetailLine("Last Verified", platform.lastVerificationDate)

        if (platform.urduSummary.isNotBlank()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Filled.Translate, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                Text(
                    text = "Urdu Summary",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                text = platform.urduSummary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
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
            val appLink = platform.androidAppLink
            if (!appLink.isNullOrBlank() && appLink.startsWith("https://")) {
                OutlinedButton(
                    onClick = { onOpenWebsite(appLink) },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize(),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Android,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Android App")
                }
            }
        }
    }
}

@Composable
private fun PlatformDetailLine(label: String, value: String) {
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
