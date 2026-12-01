package com.example.ui.screens.gaming

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.gaming.model.GameCatalogItem
import com.example.gaming.model.GameCategory
import com.example.gaming.model.GameOutcome
import com.example.gaming.model.GameSessionRecord
import com.example.gaming.model.GamingSettingsConfig
import com.example.gaming.model.GamingUiState
import com.example.ui.components.NovaPanelCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.openExternalHttpsUrl
import kotlin.math.roundToInt

@Composable
fun RewardGameCenterPage(
    games: List<GameCatalogItem>,
    onOpenGame: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var pakistanOnly by rememberSaveable { mutableStateOf(true) }
    val context = LocalContext.current
    val filtered = games.filter { g ->
        val isSkillOrReward = g.category == GameCategory.REWARD_SKILL.name ||
            g.category == GameCategory.QUIZ.name ||
            g.category == GameCategory.CHESS.name
        isSkillOrReward && (!pakistanOnly || g.pakistanEligible)
    }

    var auditedGame by remember { mutableStateOf<GameCatalogItem?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            NovaPanelCard {
                SectionHeader(title = "Reward & Skill Game Center", icon = Icons.Filled.EmojiEvents)
                Text(
                    text = "Evaluates legitimate skill competitions & educational games for zero-fee terms, Pakistan eligibility, payout rules, and strict automation restrictions. Never generates fake clicks, views, or referrals.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FilterChip(
                    selected = pakistanOnly,
                    onClick = { pakistanOnly = !pakistanOnly },
                    label = { Text(if (pakistanOnly) "Pakistan Eligible Only: ON" else "Showing All Regions") },
                )
            }
        }

        items(filtered, key = { it.id }) { game ->
            NovaPanelCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(game.gameName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    StatusPill(
                        label = if (game.pakistanEligible) "PK ELIGIBLE" else "RESTRICTED",
                        containerColor = if (game.pakistanEligible) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer,
                        contentColor = if (game.pakistanEligible) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                    )
                }
                Text("Terms & Rewards: ${game.rewardConditions}", style = MaterialTheme.typography.bodySmall)
                Text("Automation Policy: ${game.automationPermission}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onOpenGame(game.id) },
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                    ) {
                        Text("Study / Practice")
                    }
                    if (game.packageOrUrl.startsWith("https://")) {
                        OutlinedButton(
                            onClick = { openExternalHttpsUrl(context, game.packageOrUrl) },
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                        ) {
                            Text("Official Site")
                        }
                    } else {
                        OutlinedButton(
                            onClick = { auditedGame = game },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("audit_policy_${game.id}"),
                        ) {
                            Text("Audit Policy")
                        }
                    }
                }
            }
        }
    }

    auditedGame?.let { g ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { auditedGame = null },
            title = { Text("Policy Audit: ${g.gameName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Category: ${g.category} | Version: ${g.moduleVersion}", style = MaterialTheme.typography.labelMedium)
                    Text("Pakistan Eligible: ${if (g.pakistanEligible) "Yes" else "Restricted"}", style = MaterialTheme.typography.bodySmall)
                    Text("Terms & Payout Rules: ${g.rewardConditions}", style = MaterialTheme.typography.bodySmall)
                    Text("Automation Rule: ${g.automationPermission}", style = MaterialTheme.typography.bodySmall)
                    Text(
                        "QA Verification: ${g.qaPassedChecks}/${g.qaTotalChecks} checks (${g.qaStatus}, ${g.compatibilityScore}% compatibility).",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onShowMessage("Policy audit reviewed for ${g.gameName} (${g.qaStatus}).")
                        auditedGame = null
                    },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Text("Done")
                }
            },
        )
    }
}

@Composable
fun GameMarketplacePage(
    state: GamingUiState,
    games: List<GameCatalogItem>,
    onInstallModule: (String) -> Unit,
    onUninstallModule: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val installedMap = games.associateBy { it.id }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            NovaPanelCard {
                SectionHeader(title = "Verified Adapter Marketplace", icon = Icons.Filled.Extension)
                Text(
                    text = "Activates or uninstalls checksum-verified, built-in Nova game adapters and QA profiles. Complies with Google Play Integrity by never downloading external DEX/APK code.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        items(state.marketplaceListings, key = { it.moduleId }) { item ->
            val current = installedMap[item.moduleId]
            val active = current?.marketplaceInstalled == true
            NovaPanelCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.gameName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text("v${item.adapterVersion} • ${item.category.label}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    StatusPill(
                        label = if (active) "INSTALLED & WORKING" else "AVAILABLE TO INSTALL",
                        containerColor = if (active) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primaryContainer,
                        contentColor = if (active) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                    )
                }
                Text(item.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Digest: ${item.sha256Checksum}", style = MaterialTheme.typography.labelSmall)
                Text("Capabilities: ${item.capabilities.joinToString(" • ")}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = { onInstallModule(item.moduleId) },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("activate_game_module_${item.moduleId}"),
                    ) {
                        Text(if (active) "Re-Verify Adapter" else "Activate Adapter")
                    }
                    if (active) {
                        OutlinedButton(
                            onClick = { onUninstallModule(item.moduleId) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("uninstall_game_module_${item.moduleId}"),
                        ) {
                            Text("Uninstall")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SessionHistoryPage(
    sessions: List<GameSessionRecord>,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            NovaPanelCard {
                SectionHeader(title = "Game Session History (${sessions.size})", icon = Icons.Filled.History)
                Text(
                    text = "Every recorded autonomous episode, demo analysis, and offline training simulation stored in Firestore.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (sessions.isEmpty()) {
            item {
                NovaPanelCard {
                    Text(
                        text = "No game sessions recorded yet. Run any adapter in Autonomous Player or Learning Lab.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            items(sessions, key = { it.id.ifBlank { "${it.gameId}_${it.durationMs}_${it.score}" } }) { s ->
                val isWin = s.outcome == GameOutcome.WIN.name || s.outcome == GameOutcome.COMPLETED.name
                NovaPanelCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(s.gameName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text("${s.mode} • Strategy: ${s.strategyUsed}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                        StatusPill(
                            label = "${s.outcome} (${"%.1f".format(s.score)})",
                            containerColor = if (isWin) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer,
                            contentColor = if (isWin) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                        )
                    }
                    Text(
                        text = "Actions: ${s.actionsTaken} • Mistakes: ${s.mistakesCount} • Duration: ${s.durationMs}ms",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (s.verificationNote.isNotBlank()) {
                        Text(s.verificationNote, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
fun GamingSettingsPage(
    settings: GamingSettingsConfig,
    onSaveSettings: (GamingSettingsConfig) -> Unit,
    modifier: Modifier = Modifier,
) {
    var fairPlay by remember(settings) { mutableStateOf(settings.fairPlayModeEnforced) }
    var bgLearn by remember(settings) { mutableStateOf(settings.backgroundOfflineLearningEnabled) }
    var bgDiscover by remember(settings) { mutableStateOf(settings.backgroundGameDiscoveryEnabled) }
    var wifiOnly by remember(settings) { mutableStateOf(settings.wifiOnlyExternalApis) }
    var maxActions by remember(settings) { mutableFloatStateOf(settings.maxActionsPerEpisode.toFloat()) }
    var minConf by remember(settings) { mutableFloatStateOf(settings.minVisionConfidencePercent.toFloat()) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            NovaPanelCard {
                SectionHeader(title = "Fair-Play & Anti-Cheat Lock", icon = Icons.Filled.Security)
                Text(
                    text = "Anti-cheat bypass protection and real-money Crash/Aviator wagering locks are permanently enforced ON.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
                SettingSwitchRow(
                    title = "Fair-Play Mode Enforced",
                    subtitle = "Restricts external apps to read-only Vision/Analysis",
                    checked = fairPlay,
                    onCheckedChange = { fairPlay = it },
                )
                SettingSwitchRow(
                    title = "Crash / Aviator Demo-Only Lock",
                    subtitle = "Real-money wagering permanently locked OFF",
                    checked = true,
                    enabled = false,
                    onCheckedChange = {},
                )
            }
        }

        item {
            NovaPanelCard {
                SectionHeader(title = "Background Gaming & Thresholds", icon = Icons.Filled.Settings)
                SettingSwitchRow(
                    title = "Background Offline Self-Learning",
                    subtitle = "Runs offline simulation tuning during 24/7 idle windows",
                    checked = bgLearn,
                    onCheckedChange = { bgLearn = it },
                )
                SettingSwitchRow(
                    title = "Background Game Discovery",
                    subtitle = "Refreshes open-source & official API game listings",
                    checked = bgDiscover,
                    onCheckedChange = { bgDiscover = it },
                )
                SettingSwitchRow(
                    title = "Wi-Fi Only External APIs",
                    subtitle = "Defers OpenTDB / GitHub / Lichess fetches on mobile data",
                    checked = wifiOnly,
                    onCheckedChange = { wifiOnly = it },
                )

                Text(
                    text = "Max Actions Per Episode: ${maxActions.roundToInt()}",
                    style = MaterialTheme.typography.labelLarge,
                )
                Slider(
                    value = maxActions,
                    onValueChange = { maxActions = it },
                    valueRange = 10f..120f,
                )

                Text(
                    text = "Min Vision Confidence Gate: ${minConf.roundToInt()}%",
                    style = MaterialTheme.typography.labelLarge,
                )
                Slider(
                    value = minConf,
                    onValueChange = { minConf = it },
                    valueRange = 55f..95f,
                )

                Button(
                    onClick = {
                        onSaveSettings(
                            settings.copy(
                                fairPlayModeEnforced = fairPlay,
                                blockAntiCheatBypass = true,
                                demoOnlyForCrashGames = true,
                                realMoneyBettingUnlocked = false,
                                backgroundOfflineLearningEnabled = bgLearn,
                                backgroundGameDiscoveryEnabled = bgDiscover,
                                wifiOnlyExternalApis = wifiOnly,
                                maxActionsPerEpisode = maxActions.roundToInt(),
                                minVisionConfidencePercent = minConf.roundToInt(),
                            )
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("gaming_save_settings_btn"),
                ) {
                    Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Save Gaming Settings")
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}
