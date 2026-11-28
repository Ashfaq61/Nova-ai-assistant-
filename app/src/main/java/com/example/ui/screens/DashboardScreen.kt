package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Commit
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ConnectionStatus
import com.example.data.model.DashboardUiState
import com.example.ui.components.MetricTile
import com.example.ui.components.NovaPanelCard
import com.example.ui.components.PipelineStepRow
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.formatByteSize
import com.example.ui.components.openExternalHttpsUrl
import java.util.Locale

@Composable
fun DashboardScreen(
    state: DashboardUiState,
    onSyncNow: () -> Unit,
    onTriggerDebugBuild: () -> Unit,
    onNavigateToRepoSetup: () -> Unit,
    onNavigateToLogs: () -> Unit,
    onNavigateToReleases: () -> Unit,
    onRerunFailedJobs: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val connected = state.connectionStatus as? ConnectionStatus.Connected
    val repo = connected?.repo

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
            // 1. Hero Pipeline Card + Connection Status
            item {
                NovaPanelCard(
                    borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(136.dp)
                            .clip(MaterialTheme.shapes.small),
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_nova_pipeline_hero),
                            contentDescription = stringResource(R.string.cd_nova_hero),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            MaterialTheme.colorScheme.background.copy(alpha = 0.15f),
                                            MaterialTheme.colorScheme.background.copy(alpha = 0.92f),
                                        ),
                                    ),
                                ),
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "NOVA EARNING AI",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                when (state.connectionStatus) {
                                    is ConnectionStatus.Connected -> StatusPill(
                                        label = if (repo != null) "CONNECTED" else "REPO PENDING",
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.secondary,
                                    )
                                    ConnectionStatus.Connecting -> StatusPill(
                                        label = "CONNECTING",
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.primary,
                                    )
                                    is ConnectionStatus.Error -> StatusPill(
                                        label = "AUTH ERROR",
                                        containerColor = MaterialTheme.colorScheme.errorContainer,
                                        contentColor = MaterialTheme.colorScheme.error,
                                    )
                                    ConnectionStatus.Disconnected -> StatusPill(
                                        label = "NOT CONNECTED",
                                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                        contentColor = MaterialTheme.colorScheme.tertiary,
                                    )
                                }
                            }
                            Text(
                                text = repo?.htmlUrl
                                    ?: "github.com/<account>/${state.repoName} • GitHub Actions APK Builder",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MetricTile(
                            label = "Repository",
                            value = repo?.fullName ?: state.repoName,
                            monoValue = true,
                            modifier = Modifier.weight(1f),
                        )
                        MetricTile(
                            label = "Visibility",
                            value = if (repo?.private ?: state.isPrivateRepo) "Private" else "Public",
                            accentColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(0.65f),
                        )
                    }

                    // Primary Actions
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (connected == null || repo == null) {
                            Button(
                                onClick = onNavigateToRepoSetup,
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("dashboard_connect_github_button"),
                            ) {
                                Icon(
                                    imageVector = if (connected == null) Icons.Filled.CloudOff else Icons.Filled.CloudDone,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(if (connected == null) "Connect GitHub" else "Create Private Repo")
                            }
                        } else {
                            Button(
                                onClick = onTriggerDebugBuild,
                                enabled = !state.isTriggeringBuild,
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("trigger_debug_build_button"),
                            ) {
                                if (state.isTriggeringBuild) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                                } else {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text("Build APK")
                            }
                            FilledTonalButton(
                                onClick = onSyncNow,
                                enabled = !state.isSyncing,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("sync_dashboard_button"),
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.cd_refresh), modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Sync")
                            }
                            IconButton(
                                onClick = { openExternalHttpsUrl(context, repo.htmlUrl) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("open_repo_url_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = stringResource(R.string.cd_open_external),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }

                    state.lastSyncedTimestamp?.let { synced ->
                        Text(
                            text = "Last synced: $synced",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // 2. GitHub Access Requirement Banner when disconnected
            if (connected == null) {
                item {
                    NovaPanelCard(
                        borderColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f),
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.25f),
                    ) {
                        SectionHeader(
                            title = "GitHub Authorization Required",
                            icon = Icons.Filled.Lock,
                        )
                        Text(
                            text = "This offline build sandbox has no pre-authorized GitHub CLI session. Connect your GitHub Personal Access Token (repo + workflow scopes) in Repo & Push to create the private NOVA-EARNING-AI repo, push the workflow, and track live APK builds.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        OutlinedButton(
                            onClick = onNavigateToRepoSetup,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("banner_open_repo_setup_button"),
                        ) {
                            Icon(Icons.Filled.RocketLaunch, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Open Repo & Push Setup")
                        }
                    }
                }
            }

            // 3. Latest Commit Card
            item {
                NovaPanelCard {
                    SectionHeader(
                        title = "Latest Commit",
                        icon = Icons.Filled.Commit,
                        trailing = {
                            state.latestCommit?.let { commit ->
                                StatusPill(
                                    label = commit.sha.take(7),
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.primary,
                                )
                            }
                        },
                    )
                    val commit = state.latestCommit
                    if (commit == null) {
                        Text(
                            text = "No commits synced yet. Push source files to main to trigger the first automated APK build.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Text(
                            text = commit.commit.message.lines().firstOrNull().orEmpty(),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${commit.commit.author?.name ?: "Author"} • ${commit.commit.author?.date?.take(10) ?: ""}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FilledTonalButton(
                                onClick = { openExternalHttpsUrl(context, commit.htmlUrl) },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Text("Commit")
                                Spacer(Modifier.width(4.dp))
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }

            // 4. Latest Workflow Run & Live Build Progress
            item {
                val run = state.selectedRun
                val isFailed = run?.conclusion == "failure"
                val isSuccess = run?.conclusion == "success"
                val isRunning = run?.status == "queued" || run?.status == "in_progress"

                NovaPanelCard(
                    borderColor = when {
                        isFailed -> MaterialTheme.colorScheme.error.copy(alpha = 0.65f)
                        isSuccess -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)
                        isRunning -> MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
                    },
                ) {
                    SectionHeader(
                        title = "Latest Workflow Run",
                        icon = Icons.Filled.Build,
                        trailing = {
                            if (run != null) {
                                val (bg, fg, label) = when {
                                    isSuccess -> Triple(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.secondary, "SUCCESS")
                                    isFailed -> Triple(MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.error, "FAILED")
                                    isRunning -> Triple(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primary, run.status.uppercase(Locale.US))
                                    else -> Triple(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant, (run.conclusion ?: run.status ?: "UNKNOWN").uppercase(Locale.US))
                                }
                                StatusPill(label = label, containerColor = bg, contentColor = fg)
                            }
                        },
                    )

                    if (run == null) {
                        Text(
                            text = "No GitHub Actions runs detected yet. Push .github/workflows/build-apk.yml and trigger a build.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MetricTile(
                                label = "Run #",
                                value = "#${run.runNumber} (try ${run.runAttempt})",
                                monoValue = true,
                                modifier = Modifier.weight(1f),
                            )
                            MetricTile(
                                label = "Branch / Event",
                                value = "${run.headBranch ?: "main"} • ${run.event ?: "push"}",
                                monoValue = true,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        // Build progress indicator across steps
                        val allSteps = state.selectedRunJobs.flatMap { it.steps }
                        val completedSteps = allSteps.count { it.status == "completed" }
                        val progress = if (allSteps.isNotEmpty()) {
                            completedSteps.toFloat() / allSteps.size.toFloat()
                        } else if (isSuccess) {
                            1f
                        } else {
                            0f
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Build Progress",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = if (allSteps.isNotEmpty()) "$completedSteps / ${allSteps.size} steps" else (run.status ?: "ready"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            if (isRunning && allSteps.isEmpty()) {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            } else {
                                LinearProgressIndicator(
                                    progress = { progress },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = if (isFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                                )
                            }
                        }

                        if (allSteps.isNotEmpty()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            allSteps.take(8).forEach { step ->
                                PipelineStepRow(
                                    stepName = step.name,
                                    status = step.status,
                                    conclusion = step.conclusion,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { openExternalHttpsUrl(context, run.htmlUrl) },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("open_workflow_run_button"),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Run URL")
                            }
                            if (isFailed) {
                                Button(
                                    onClick = onRerunFailedJobs,
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("dashboard_recover_build_button"),
                                ) {
                                    Icon(Icons.Filled.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Retry (${state.autoRecoveryRetries}/${state.maxAutoRecoveryRetries})")
                                }
                            }
                        }
                    }
                }
            }

            // 5. APK Version, Size, Artifact Download Link & Release URL
            item {
                val apkArtifact = state.selectedRunArtifacts.firstOrNull {
                    it.name.contains("apk", ignoreCase = true)
                } ?: state.selectedRunArtifacts.firstOrNull()
                val latestRelease = state.releases.firstOrNull()
                val releaseApkAsset = latestRelease?.assets?.firstOrNull {
                    it.name.endsWith(".apk", ignoreCase = true)
                }

                NovaPanelCard {
                    SectionHeader(
                        title = "APK Artifact & GitHub Release",
                        icon = Icons.Filled.NewReleases,
                        trailing = {
                            FilledTonalButton(
                                onClick = onNavigateToReleases,
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Text("All Releases")
                            }
                        },
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MetricTile(
                            label = "APK Version",
                            value = "v${state.signingInfo.versionName} (${state.signingInfo.versionCode})",
                            monoValue = true,
                            modifier = Modifier.weight(1f),
                        )
                        MetricTile(
                            label = "APK Size",
                            value = when {
                                releaseApkAsset != null -> formatByteSize(releaseApkAsset.size)
                                apkArtifact != null -> formatByteSize(apkArtifact.sizeInBytes)
                                else -> "Pending CI"
                            },
                            monoValue = true,
                            accentColor = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    val downloadUrl = releaseApkAsset?.browserDownloadUrl
                        ?: state.selectedRun?.htmlUrl
                        ?: repo?.htmlUrl?.let { "$it/actions" }

                    val releaseUrl = latestRelease?.htmlUrl

                    if (apkArtifact != null || latestRelease != null) {
                        Text(
                            text = buildString {
                                if (apkArtifact != null) {
                                    append("Artifact: ${apkArtifact.name} (${formatByteSize(apkArtifact.sizeInBytes)})")
                                }
                                if (latestRelease != null) {
                                    if (isNotEmpty()) append("\n")
                                    append("Release: ${latestRelease.tagName} • ${latestRelease.name ?: "Release"}")
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                downloadUrl?.let { openExternalHttpsUrl(context, it) }
                            },
                            enabled = downloadUrl != null,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("download_apk_button"),
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (releaseApkAsset != null) "Download APK" else "Artifact Page")
                        }
                        OutlinedButton(
                            onClick = {
                                releaseUrl?.let { openExternalHttpsUrl(context, it) } ?: onNavigateToReleases()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("release_url_button"),
                        ) {
                            Icon(Icons.Filled.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (releaseUrl != null) "Release URL" else "Signing Info")
                        }
                    }
                }
            }

            // 6. Build Error Logs Summary (visible when failure diagnosis exists)
            item {
                AnimatedVisibility(visible = state.failureDiagnosis != null || state.rawErrorLogs.isNotBlank()) {
                    val diag = state.failureDiagnosis
                    NovaPanelCard(
                        borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.65f),
                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f),
                    ) {
                        SectionHeader(
                            title = diag?.category ?: "Build Error Logs",
                            icon = Icons.Filled.WarningAmber,
                        )
                        if (diag != null) {
                            Text(
                                text = diag.summary,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Recovery Action: ${diag.suggestedFix}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        FilledTonalButton(
                            onClick = onNavigateToLogs,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("open_error_logs_button"),
                        ) {
                            Icon(Icons.Filled.Terminal, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Inspect Full Error Logs & Auto-Recovery")
                        }
                    }
                }
            }
        }
    }
}
