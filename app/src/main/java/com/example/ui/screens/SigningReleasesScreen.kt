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
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ConnectionStatus
import com.example.data.model.DashboardUiState
import com.example.ui.components.CodeBlockBox
import com.example.ui.components.MetricTile
import com.example.ui.components.NovaPanelCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.formatByteSize
import com.example.ui.components.openExternalHttpsUrl

@Composable
fun SigningReleasesScreen(
    state: DashboardUiState,
    onTriggerReleaseBuild: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val connected = state.connectionStatus as? ConnectionStatus.Connected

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
            // 1. Signing & Versioning Configuration Card
            item {
                NovaPanelCard(
                    borderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f),
                ) {
                    SectionHeader(
                        title = "Android Signing Configuration",
                        icon = Icons.Filled.Shield,
                        trailing = {
                            StatusPill(
                                label = "ENV SECRETS",
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.secondary,
                            )
                        },
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MetricTile(
                            label = "Version Name",
                            value = state.signingInfo.versionName,
                            monoValue = true,
                            modifier = Modifier.weight(1f),
                        )
                        MetricTile(
                            label = "Version Code",
                            value = "${state.signingInfo.versionCode}",
                            monoValue = true,
                            accentColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MetricTile(
                            label = "Application ID",
                            value = state.signingInfo.applicationId,
                            monoValue = true,
                            modifier = Modifier.weight(1.5f),
                        )
                        MetricTile(
                            label = "Key Alias",
                            value = state.signingInfo.releaseKeyAlias,
                            monoValue = true,
                            modifier = Modifier.weight(0.7f),
                        )
                    }

                    Text(
                        text = "Permanent release signing locks applicationId '${state.signingInfo.applicationId}' and monotonically increments versionCode in version.properties. Decode ONE permanent keystore from GitHub Secrets (KEYSTORE_BASE64, KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD). Note: if you previously installed a debug-signed APK, switching to a new permanent release keystore requires a one-time clean uninstall (export backup JSON first).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    CodeBlockBox(
                        text = """
                            # 1. Generate permanent release keystore ONCE (never regenerate)
                            keytool -genkeypair -v -keystore my-upload-key.jks \
                              -alias upload -keyalg RSA -keysize 2048 -validity 10000

                            # 2. Encode for GitHub Secret: KEYSTORE_BASE64
                            base64 -w 0 my-upload-key.jks

                            # 3. Verify APK signature & SHA-1/SHA-256 certificate pins
                            apksigner verify --verbose --print-certs app-release.apk
                        """.trimIndent(),
                        onCopied = { onShowMessage("Keytool & apksigner commands copied.") },
                    )

                    Button(
                        onClick = onTriggerReleaseBuild,
                        enabled = connected?.repo != null && !state.isTriggeringBuild,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("trigger_release_build_button"),
                    ) {
                        if (state.isTriggeringBuild) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(Modifier.width(8.dp))
                        } else {
                            Icon(Icons.Filled.RocketLaunch, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                        }
                        Text("Trigger Signed Release & Publish")
                    }
                }
            }

            // 2. GitHub Releases Section
            item {
                SectionHeader(
                    title = "Published GitHub Releases (${state.releases.size})",
                    icon = Icons.Filled.NewReleases,
                )
            }

            if (state.releases.isEmpty()) {
                item {
                    NovaPanelCard {
                        Text(
                            text = "No versioned GitHub Releases published yet. Add KEYSTORE_BASE64, KEYSTORE_PASSWORD, KEY_ALIAS, and KEY_PASSWORD in GitHub repository secrets and trigger a release build.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(state.releases, key = { it.id }) { release ->
                    val apkAsset = release.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
                    NovaPanelCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = release.name ?: release.tagName,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${release.tagName} • ${release.publishedAt?.take(10) ?: "Draft"} • ${release.targetCommitish?.take(7) ?: "main"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            StatusPill(
                                label = if (release.draft) "DRAFT" else "VERIFIED",
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.secondary,
                            )
                        }

                        if (!release.body.isNullOrBlank()) {
                            Text(
                                text = release.body,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        if (apkAsset != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                MetricTile(
                                    label = "Asset",
                                    value = apkAsset.name,
                                    monoValue = true,
                                    modifier = Modifier.weight(1.2f),
                                )
                                MetricTile(
                                    label = "APK Size",
                                    value = formatByteSize(apkAsset.size),
                                    monoValue = true,
                                    accentColor = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.weight(0.8f),
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (apkAsset != null) {
                                Button(
                                    onClick = { openExternalHttpsUrl(context, apkAsset.browserDownloadUrl) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize(),
                                ) {
                                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Download APK")
                                }
                            }
                            OutlinedButton(
                                onClick = { openExternalHttpsUrl(context, release.htmlUrl) },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize(),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Release URL")
                            }
                        }
                    }
                }
            }

            // 3. Release Gate Guarantee Note
            item {
                NovaPanelCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Verified,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                        )
                        Text(
                            text = "Failed unit tests, missing APK outputs, or invalid apksigner signatures block GitHub Release publication automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
