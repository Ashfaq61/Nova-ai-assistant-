package com.example.ui.screens.gaming

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.StreamState
import com.example.gaming.model.GameSessionMode
import com.example.gaming.model.GamingPage
import com.example.gaming.model.GamingSettingsConfig
import com.example.gaming.model.GamingUiState
import com.example.gaming.ui.GamingViewModel
import com.example.ui.components.StatusPill

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GamingCommandCenterScreen(
    state: GamingUiState,
    viewModel: GamingViewModel,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val games = (state.gamesState as? StreamState.Success)?.data.orEmpty()
    val memories = (state.memoriesState as? StreamState.Success)?.data.orEmpty()
    val sessions = (state.sessionsState as? StreamState.Success)?.data.orEmpty()
    val selectedGame = games.firstOrNull { it.id == state.selectedGameId } ?: games.firstOrNull()
    val activeGame = games.firstOrNull { it.id == state.activePlayingGameId }

    Column(modifier = modifier.fillMaxSize()) {
        // Persistent Global Gaming & Emergency Control Strip (Module 9)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                activeGame != null && state.isAgentPaused -> "PAUSED: ${activeGame.gameName}"
                                activeGame != null -> "ACTIVE: ${activeGame.gameName}"
                                selectedGame != null -> "TARGET: ${selectedGame.gameName}"
                                else -> "NOVA GAMING V5.0"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "Queue: ${state.queuedGameIds.size} • Fair-Play: ${if (state.settings.fairPlayModeEnforced) "ENFORCED" else "SAFE"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    val (pillLabel, pillBg, pillFg) = when {
                        state.isAgentPaused -> Triple("PAUSED", MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.tertiary)
                        state.isAgentRunning -> Triple("RUNNING", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.secondary)
                        else -> Triple("READY", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primary)
                    }
                    StatusPill(label = pillLabel, containerColor = pillBg, contentColor = pillFg)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (!state.isAgentRunning) {
                        Button(
                            onClick = {
                                viewModel.startAutonomousPlay(selectedGame?.id, GameSessionMode.AUTONOMOUS)
                            },
                            enabled = selectedGame != null,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("gaming_bar_start_btn"),
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Play", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    } else if (!state.isAgentPaused) {
                        FilledTonalButton(
                            onClick = { viewModel.pauseAgent() },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("gaming_bar_pause_btn"),
                        ) {
                            Icon(Icons.Filled.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Pause", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    } else {
                        Button(
                            onClick = { viewModel.resumeAgent() },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("gaming_bar_resume_btn"),
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Resume", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    OutlinedButton(
                        onClick = { viewModel.stopCurrentAgent() },
                        enabled = state.isAgentRunning,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("gaming_bar_stop_btn"),
                    ) {
                        Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Stop", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    Button(
                        onClick = {
                            viewModel.emergencyStopAll()
                            onShowMessage("Emergency Stop triggered across Gaming & 24/7 Engine.")
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                        modifier = Modifier
                            .weight(1.1f)
                            .minimumInteractiveComponentSize()
                            .testTag("gaming_emergency_stop_all"),
                    ) {
                        Icon(
                            Icons.Filled.PowerSettingsNew,
                            contentDescription = stringResource(R.string.cd_emergency_stop),
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("STOP ALL", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        // 12-Page Scrollable Command Center Navigation
        PrimaryScrollableTabRow(
            selectedTabIndex = state.selectedPage.index,
            containerColor = MaterialTheme.colorScheme.surface,
            edgePadding = 8.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            GamingPage.entries.forEach { page ->
                Tab(
                    selected = state.selectedPage == page,
                    onClick = { viewModel.selectPage(page) },
                    text = {
                        Text(
                            text = page.title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    modifier = Modifier.testTag("gaming_page_tab_${page.index}"),
                )
            }
        }

        // Active Page Content
        when (state.selectedPage) {
            GamingPage.GAMING_HOME -> GamingHomePage(
                state = state,
                games = games,
                memories = memories,
                sessions = sessions,
                selectedGame = selectedGame,
                onSelectGame = { viewModel.selectGame(it) },
                onDiscover = { viewModel.discoverGames() },
                onPlaySelected = {
                    viewModel.selectPage(GamingPage.AUTONOMOUS_PLAYER)
                    viewModel.startAutonomousPlay(selectedGame?.id, GameSessionMode.AUTONOMOUS)
                },
                onOpenQa = {
                    selectedGame?.let { viewModel.runAutomaticQa(it.id) }
                    viewModel.selectPage(GamingPage.PERFORMANCE_ANALYTICS)
                },
                onNavigatePage = { viewModel.selectPage(it) },
                modifier = Modifier.weight(1f),
            )
            GamingPage.DISCOVER_GAMES -> DiscoverGamesPage(
                state = state,
                games = games,
                onDiscover = { viewModel.discoverGames() },
                onSelectAndOpen = { id ->
                    viewModel.selectGame(id)
                    viewModel.selectPage(GamingPage.AUTONOMOUS_PLAYER)
                },
                onRunQa = { id -> viewModel.runAutomaticQa(id) },
                modifier = Modifier.weight(1f),
            )
            GamingPage.ALL_GAMES -> AllGamesPage(
                state = state,
                games = games,
                selectedGame = selectedGame,
                onSelectGame = { viewModel.selectGame(it) },
                onPlayGame = { id ->
                    viewModel.selectGame(id)
                    viewModel.selectPage(GamingPage.AUTONOMOUS_PLAYER)
                    viewModel.startAutonomousPlay(id, GameSessionMode.AUTONOMOUS)
                },
                onQueueGame = { id -> viewModel.enqueueGame(id) },
                onRunQa = { id -> viewModel.runAutomaticQa(id) },
                modifier = Modifier.weight(1f),
            )
            GamingPage.AI_GAME_VISION -> AiGameVisionPage(
                state = state,
                onInspectAccessibility = { viewModel.inspectAccessibilityVision() },
                onAnalyzeScreenshot = { bmp -> viewModel.analyzePickedScreenshot(bmp) },
                onShowMessage = onShowMessage,
                modifier = Modifier.weight(1f),
            )
            GamingPage.AUTONOMOUS_PLAYER -> AutonomousPlayerPage(
                state = state,
                games = games,
                selectedGame = selectedGame,
                onSelectGame = { viewModel.selectGame(it) },
                onStartMode = { mode -> viewModel.startAutonomousPlay(selectedGame?.id, mode) },
                onEnqueue = { selectedGame?.let { viewModel.enqueueGame(it.id) } },
                onPause = { viewModel.pauseAgent() },
                onResume = { viewModel.resumeAgent() },
                onStop = { viewModel.stopCurrentAgent() },
                modifier = Modifier.weight(1f),
            )
            GamingPage.GAME_LEARNING_LAB -> GameLearningLabPage(
                state = state,
                games = games,
                memories = memories,
                selectedGame = selectedGame,
                onSelectGame = { viewModel.selectGame(it) },
                onTrainOffline = { id -> viewModel.runOfflineLearning(id) },
                modifier = Modifier.weight(1f),
            )
            GamingPage.STRATEGY_RESEARCH -> StrategyResearchPage(
                state = state,
                games = games,
                selectedGame = selectedGame,
                onSelectGame = { viewModel.selectGame(it) },
                onResearchStrategy = { id -> viewModel.researchExternalStrategy(id) },
                modifier = Modifier.weight(1f),
            )
            GamingPage.PERFORMANCE_ANALYTICS -> PerformanceAnalyticsPage(
                state = state,
                games = games,
                sessions = sessions,
                selectedGame = selectedGame,
                onSelectGame = { viewModel.selectGame(it) },
                onRunQa = { id -> viewModel.runAutomaticQa(id) },
                modifier = Modifier.weight(1f),
            )
            GamingPage.REWARD_GAME_CENTER -> RewardGameCenterPage(
                games = games,
                onOpenGame = { id ->
                    viewModel.selectGame(id)
                    viewModel.selectPage(GamingPage.AUTONOMOUS_PLAYER)
                },
                onShowMessage = onShowMessage,
                modifier = Modifier.weight(1f),
            )
            GamingPage.GAME_MARKETPLACE -> GameMarketplacePage(
                state = state,
                games = games,
                onInstallModule = { moduleId -> viewModel.installMarketplaceModule(moduleId) },
                onUninstallModule = { moduleId -> viewModel.uninstallMarketplaceModule(moduleId) },
                modifier = Modifier.weight(1f),
            )
            GamingPage.SESSION_HISTORY -> SessionHistoryPage(
                sessions = sessions,
                modifier = Modifier.weight(1f),
            )
            GamingPage.GAMING_SETTINGS -> GamingSettingsPage(
                settings = state.settings,
                onSaveSettings = { cfg: GamingSettingsConfig -> viewModel.updateSettings(cfg) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}
