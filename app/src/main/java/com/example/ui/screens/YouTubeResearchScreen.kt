package com.example.ui.screens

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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.DiscoveryUiState
import com.example.data.model.StreamState
import com.example.data.model.YouTubeResearchItem
import com.example.data.model.YouTubeVerificationStatus
import com.example.ui.components.NovaPanelCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.openExternalHttpsUrl

@Composable
fun YouTubeResearchScreen(
    state: DiscoveryUiState,
    onRunYouTubeResearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        when (val ytState = state.youtubeState) {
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
                        SectionHeader(title = "Unable to Load YouTube Research", icon = Icons.Filled.WarningAmber)
                        Text(
                            text = ytState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }

            is StreamState.Success -> {
                val videos = ytState.data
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
                                title = "Autonomous YouTube Research (${videos.size})",
                                icon = Icons.Filled.VideoLibrary,
                            )
                            Text(
                                text = "Analyzes titles, descriptions, official website links, registration & payout conditions, and captions/transcripts when accessible. Unverified screenshots or payment proofs are flagged for independent verification, with a clear Urdu explanation.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FilledTonalButton(
                                onClick = onRunYouTubeResearch,
                                enabled = !state.isRunningCycle,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("run_youtube_research_button"),
                            ) {
                                Icon(Icons.Filled.PlayCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (state.isRunningCycle) "Research Running..." else "Run YouTube Research Scan Now")
                            }
                        }
                    }

                    if (videos.isEmpty()) {
                        item {
                            NovaPanelCard {
                                Text(
                                    text = "No YouTube videos researched yet. Tap 'Run YouTube Research Scan Now' above or run the 07:00 schedule phase.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    } else {
                        items(videos, key = { it.id.ifBlank { it.videoUrl } }) { video ->
                            YouTubeFindingCard(
                                item = video,
                                onOpenUrl = { url -> openExternalHttpsUrl(context, url) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun YouTubeFindingCard(
    item: YouTubeResearchItem,
    onOpenUrl: (String) -> Unit,
) {
    val verification = YouTubeVerificationStatus.fromRaw(item.verificationStatus)
    val (pillBg, pillFg) = when (verification) {
        YouTubeVerificationStatus.VERIFIED_FREE -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.secondary
        YouTubeVerificationStatus.FLAGGED_MISLEADING -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.error
        YouTubeVerificationStatus.UNVERIFIED_CLAIM -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.tertiary
    }

    NovaPanelCard(
        borderColor = pillFg.copy(alpha = 0.45f),
        modifier = Modifier.testTag("youtube_card_${item.id.ifBlank { item.platformName }}"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.videoTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "${item.channelName} • Platform: ${item.platformName}" +
                        if (item.publishDate.isNotBlank()) " • ${item.publishDate.take(10)}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            StatusPill(
                label = verification.label,
                containerColor = pillBg,
                contentColor = pillFg,
            )
        }

        if (item.transcriptAnalyzed) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Filled.Subtitles, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                Text(
                    text = "Captions / transcript analyzed",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
        }

        YouTubeDetailLine("Mentioned Platforms", item.mentionedPlatforms)
        YouTubeDetailLine("Description Links", item.descriptionLinks)
        YouTubeDetailLine("Registration Requirements", item.registrationRequirements)
        YouTubeDetailLine("Tasks & Payment Conditions", item.tasksAndPaymentConditions)
        YouTubeDetailLine("Claims Needing Independent Verification", item.claimsNeedingVerification)

        if (item.urduExplanation.isNotBlank()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Filled.Translate, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                Text(
                    text = "Urdu Explanation (اردو وضاحت)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                text = item.urduExplanation,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (item.videoUrl.startsWith("https://")) {
                OutlinedButton(
                    onClick = { onOpenUrl(item.videoUrl) },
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
                    Text("Source Video")
                }
            }
            if (item.officialWebsite.startsWith("https://")) {
                OutlinedButton(
                    onClick = { onOpenUrl(item.officialWebsite) },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize(),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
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
private fun YouTubeDetailLine(label: String, value: String) {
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
