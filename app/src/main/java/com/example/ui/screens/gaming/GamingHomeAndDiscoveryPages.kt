package com.example.ui.screens.gaming

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddToQueue
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Games
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.gaming.model.GameCatalogItem
import com.example.gaming.model.GameCategory
import com.example.gaming.model.GameMemoryProfile
import com.example.gaming.model.GameSessionRecord
import com.example.gaming.model.GamingPage
import com.example.gaming.model.GamingUiState
import com.example.gaming.model.QaSupportStatus
import com.example.ui.components.MetricTile
import com.example.ui.components.NovaPanelCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.openExternalHttpsUrl

@Composable
fun GamingHomePage(
    state: GamingUiState,
    games: List<GameCatalogItem>,
    memories: List<GameMemoryProfile>,
    sessions: List<GameSessionRecord>,
    selectedGame: GameCatalogItem?,
    onSelectGame: (String) -> Unit,
    onDiscover: () -> Unit,
    onPlaySelected: () -> Unit,
    onOpenQa: () -> Unit,
    onNavigatePage: (GamingPage) -> Unit,
    modifier: Modifier = Modifier,
) {
    val fullySupported = games.count { it.qaStatus == QaSupportStatus.FULLY_SUPPORTED.name }
    val bestScore = sessions.maxOfOrNull { it.score }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            NovaPanelCard {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(144.dp)
                        .clip(MaterialTheme.shapes.medium),
                ) {
                    Image(
                        painter = painterResource(R.drawable.img_nova_gaming_hero),
                        contentDescription = stringResource(R.string.cd_gaming_hero),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Text(
                    text = "NOVA UNIVERSAL GAMING AI V5.0",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Multi-game discovery, multimodal screen vision, 7 specialized intelligence engines, controlled self-learning, and truthful QA verification.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onPlaySelected,
                        enabled = selectedGame != null,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("gaming_home_play_btn"),
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Launch Player")
                    }
                    OutlinedButton(
                        onClick = onDiscover,
                        enabled = !state.isDiscovering,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("gaming_home_discover_btn"),
                    ) {
                        if (state.isDiscovering) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.Explore, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text("Discover Games")
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MetricTile(
                    label = "Discovered Games",
                    value = games.size.toString(),
                    modifier = Modifier.weight(1f),
                    accentColor = MaterialTheme.colorScheme.primary,
                )
                MetricTile(
                    label = "Full QA Passed",
                    value = fullySupported.toString(),
                    modifier = Modifier.weight(1f),
                    accentColor = MaterialTheme.colorScheme.secondary,
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MetricTile(
                    label = "Recorded Sessions",
                    value = sessions.size.toString(),
                    modifier = Modifier.weight(1f),
                )
                MetricTile(
                    label = "Best Real Score",
                    value = if (bestScore == null) "No runs yet" else "%.1f".format(bestScore),
                    modifier = Modifier.weight(1f),
                    accentColor = MaterialTheme.colorScheme.tertiary,
                )
            }
        }

        item {
            NovaPanelCard {
                SectionHeader(
                    title = "Active Game Target",
                    icon = Icons.Filled.Games,
                    trailing = {
                        OutlinedButton(
                            onClick = onOpenQa,
                            enabled = selectedGame != null,
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Verify QA")
                        }
                    },
                )
                if (selectedGame == null) {
                    Text(
                        text = "Loading verified built-in game adapters and scanning installed packages...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        text = selectedGame.gameName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "${selectedGame.aiEngineName} • Compat ${selectedGame.compatibilityScore}% • QA ${selectedGame.qaPassedChecks}/${selectedGame.qaTotalChecks}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = selectedGame.rulesSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onNavigatePage(GamingPage.AI_GAME_VISION) },
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                        ) {
                            Icon(Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Vision")
                        }
                        OutlinedButton(
                            onClick = { onNavigatePage(GamingPage.GAME_LEARNING_LAB) },
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                        ) {
                            Icon(Icons.Filled.Psychology, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Learn (${memories.size})")
                        }
                    }
                }
            }
        }

        if (games.isNotEmpty()) {
            item {
                Text(
                    text = "Quick Switch Engine",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(games.take(6), key = { it.id }) { game ->
                val isSelected = game.id == selectedGame?.id
                NovaPanelCard(
                    borderColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(game.gameName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${GameCategory.fromRaw(game.category).label} • ${QaSupportStatus.fromRaw(game.qaStatus).label}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        OutlinedButton(
                            onClick = { onSelectGame(game.id) },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Text(if (isSelected) "Selected" else "Select")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiscoverGamesPage(
    state: GamingUiState,
    games: List<GameCatalogItem>,
    onDiscover: () -> Unit,
    onSelectAndOpen: (String) -> Unit,
    onRunQa: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var sourceFilter by rememberSaveable { mutableStateOf("ALL") }
    val context = LocalContext.current

    val filtered = games.filter { g ->
        when (sourceFilter) {
            "BUILTIN" -> g.sourceType == "BUILTIN_ADAPTER"
            "INSTALLED" -> g.sourceType == "INSTALLED_ANDROID_APP"
            "GITHUB" -> g.sourceType == "GITHUB_OPEN_SOURCE"
            "APIS" -> g.sourceType == "OFFICIAL_API" || g.sourceType == "WEB_PLATFORM"
            else -> true
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            NovaPanelCard {
                SectionHeader(title = "Universal Game Discovery", icon = Icons.Filled.Explore)
                Text(
                    text = "Scans compliant installed launcher games, built-in engines, GitHub open-source Android games, and official public APIs (Lichess, Open Trivia DB). Never auto-installs unknown packages.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = onDiscover,
                    enabled = !state.isDiscovering,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("discover_games_scan_btn"),
                ) {
                    if (state.isDiscovering) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Scanning Installed, GitHub & APIs...")
                    } else {
                        Icon(Icons.Filled.Explore, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Run Universal Game Discovery")
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "ALL" to "All (${games.size})",
                        "BUILTIN" to "Built-in",
                        "INSTALLED" to "Installed Apps",
                        "GITHUB" to "GitHub OS",
                        "APIS" to "APIs/Web",
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = sourceFilter == key,
                            onClick = { sourceFilter = key },
                            label = { Text(label) },
                        )
                    }
                }
            }
        }

        items(filtered, key = { it.id }) { game ->
            NovaPanelCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(game.gameName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "${game.sourceType} • ${game.packageOrUrl}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    StatusPill(
                        label = "${game.compatibilityScore}%",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(
                    text = "Rules: ${game.rulesSummary}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Controls: ${game.supportedControls} | Permission: ${game.automationPermission} | Demo: ${if (game.hasDemoMode) "Yes" else "No"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onSelectAndOpen(game.id) },
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                    ) {
                        Text("Open Player")
                    }
                    OutlinedButton(
                        onClick = { onRunQa(game.id) },
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                    ) {
                        Text("Run QA")
                    }
                }
                if (game.packageOrUrl.startsWith("https://")) {
                    OutlinedButton(
                        onClick = { openExternalHttpsUrl(context, game.packageOrUrl) },
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
                    ) {
                        Text("Open Official URL")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AllGamesPage(
    state: GamingUiState,
    games: List<GameCatalogItem>,
    selectedGame: GameCatalogItem?,
    onSelectGame: (String) -> Unit,
    onPlayGame: (String) -> Unit,
    onQueueGame: (String) -> Unit,
    onRunQa: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var categoryFilter by rememberSaveable { mutableStateOf("ALL") }
    val filtered = games.filter { categoryFilter == "ALL" || it.category == categoryFilter }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            NovaPanelCard {
                SectionHeader(title = "All Managed Games (${filtered.size})", icon = Icons.Filled.Games)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = categoryFilter == "ALL",
                        onClick = { categoryFilter = "ALL" },
                        label = { Text("All") },
                    )
                    GameCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = categoryFilter == cat.name,
                            onClick = { categoryFilter = cat.name },
                            label = { Text(cat.label) },
                        )
                    }
                }
            }
        }

        items(filtered, key = { it.id }) { game ->
            val qa = QaSupportStatus.fromRaw(game.qaStatus)
            val (bg, fg) = when (qa) {
                QaSupportStatus.FULLY_SUPPORTED -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.secondary
                QaSupportStatus.DEMO_ONLY, QaSupportStatus.PARTIALLY_SUPPORTED -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.tertiary
                QaSupportStatus.ANALYSIS_ONLY -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.primary
                QaSupportStatus.NOT_SUPPORTED -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.error
            }
            val isSelected = game.id == selectedGame?.id
            NovaPanelCard(
                borderColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(game.gameName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${GameCategory.fromRaw(game.category).label} • Engine: ${game.aiEngineName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    StatusPill(label = qa.label, containerColor = bg, contentColor = fg)
                }
                Text(
                    text = "QA Checks: ${game.qaPassedChecks}/${game.qaTotalChecks} • Compat: ${game.compatibilityScore}% • Pakistan Eligible: ${if (game.pakistanEligible) "Yes" else "Restricted/Demo"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onPlayGame(game.id) },
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Play")
                    }
                    OutlinedButton(
                        onClick = { onQueueGame(game.id) },
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                    ) {
                        Icon(Icons.Filled.AddToQueue, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Queue")
                    }
                    OutlinedButton(
                        onClick = {
                            onSelectGame(game.id)
                            onRunQa(game.id)
                        },
                        enabled = !state.isRunningQa,
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                    ) {
                        Text("QA")
                    }
                }
            }
        }
    }
}
