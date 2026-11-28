package com.example.ui.screens.gaming

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.gaming.model.GameCatalogItem
import com.example.gaming.model.GameMemoryProfile
import com.example.gaming.model.GameOutcome
import com.example.gaming.model.GameSessionRecord
import com.example.gaming.model.GamingUiState
import com.example.ui.components.MetricTile
import com.example.ui.components.NovaPanelCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill

@Composable
fun GameLearningLabPage(
    state: GamingUiState,
    games: List<GameCatalogItem>,
    memories: List<GameMemoryProfile>,
    selectedGame: GameCatalogItem?,
    onSelectGame: (String) -> Unit,
    onTrainOffline: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            NovaPanelCard {
                SectionHeader(title = "Self-Learning Lab (Offline Simulation)", icon = Icons.Filled.Psychology)
                Text(
                    text = "Compares candidate heuristics in controlled offline simulations, promotes the higher-scoring configuration, and stores strategy wins/failures persistently in Firestore memory. Never trains on live multiplayer matches.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    games.forEach { g ->
                        FilterChip(
                            selected = g.id == selectedGame?.id,
                            onClick = { onSelectGame(g.id) },
                            label = { Text(g.gameName) },
                        )
                    }
                }
                Button(
                    onClick = { selectedGame?.let { onTrainOffline(it.id) } },
                    enabled = selectedGame != null && !state.isLearning,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("learning_lab_train_btn"),
                ) {
                    if (state.isLearning) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Running Controlled Simulation...")
                    } else {
                        Icon(Icons.Filled.Psychology, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Train & Optimize Selected Game")
                    }
                }
            }
        }

        if (memories.isEmpty()) {
            item {
                NovaPanelCard {
                    Text(
                        text = "No persistent game memory profiles saved yet. Run an episode or click 'Train & Optimize Selected Game' above.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            items(memories, key = { it.gameId }) { mem ->
                NovaPanelCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(mem.gameName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Model ${mem.modelVersion} • Active: ${mem.activeStrategyName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        StatusPill(
                            label = mem.learningStatus.ifBlank { "Active" },
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.secondary,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MetricTile("Runs", mem.gamesPlayed.toString(), modifier = Modifier.weight(1f))
                        MetricTile("Best", "%.1f".format(mem.bestScore), modifier = Modifier.weight(1f))
                        MetricTile("Avg", "%.1f".format(mem.averageScore), modifier = Modifier.weight(1f))
                        MetricTile("Mistakes", mem.mistakeCount.toString(), modifier = Modifier.weight(1f))
                    }
                    if (mem.successfulStrategies.isNotBlank()) {
                        Text(
                            text = "Winning Strategies: ${mem.successfulStrategies}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                    if (mem.failedStrategies.isNotBlank()) {
                        Text(
                            text = "Dropped / Outperformed: ${mem.failedStrategies}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StrategyResearchPage(
    state: GamingUiState,
    games: List<GameCatalogItem>,
    selectedGame: GameCatalogItem?,
    onSelectGame: (String) -> Unit,
    onResearchStrategy: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            NovaPanelCard {
                SectionHeader(title = "Autonomous Strategy Research", icon = Icons.Filled.AutoStories)
                Text(
                    text = "Uses Gemini (`gemini-3.8-flash`) to study rules, tactical mechanics, risk control, and mistake patterns — strictly without anti-cheat bypass or fake predictions.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    games.forEach { g ->
                        FilterChip(
                            selected = g.id == selectedGame?.id,
                            onClick = { onSelectGame(g.id) },
                            label = { Text(g.gameName) },
                        )
                    }
                }
                Button(
                    onClick = { selectedGame?.let { onResearchStrategy(it.id) } },
                    enabled = selectedGame != null && !state.isLearning,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("strategy_research_run_btn"),
                ) {
                    if (state.isLearning) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Researching Strategy...")
                    } else {
                        Icon(Icons.Filled.AutoStories, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Research Tactics for ${selectedGame?.gameName ?: "Game"}")
                    }
                }
            }
        }

        if (state.strategyResearchOutput.isNotBlank()) {
            item {
                NovaPanelCard(borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)) {
                    Text("Lawful Strategy Briefing", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(state.strategyResearchOutput, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
fun PerformanceAnalyticsPage(
    state: GamingUiState,
    games: List<GameCatalogItem>,
    sessions: List<GameSessionRecord>,
    selectedGame: GameCatalogItem?,
    onSelectGame: (String) -> Unit,
    onRunQa: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val totalSessions = sessions.size
    val winsOrCompleted = sessions.count {
        it.outcome == GameOutcome.WIN.name || it.outcome == GameOutcome.COMPLETED.name
    }
    val winRatePct = if (totalSessions > 0) (winsOrCompleted * 100.0) / totalSessions else 0.0
    val meanScore = if (totalSessions > 0) sessions.map { it.score }.average() else 0.0
    val totalMistakes = sessions.sumOf { it.mistakesCount }
    val qaReport = selectedGame?.let { state.latestQaReports[it.id] }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            NovaPanelCard {
                SectionHeader(title = "Real Performance & QA Analytics", icon = Icons.Filled.Analytics)
                Text(
                    text = "Strictly computed from executed sessions and live 9-check adapter QA — zero simulated or hardcoded metrics.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MetricTile("Sessions", totalSessions.toString(), modifier = Modifier.weight(1f))
                    MetricTile(
                        "Win / Done",
                        if (totalSessions == 0) "-" else "${"%.0f".format(winRatePct)}%",
                        modifier = Modifier.weight(1f),
                        accentColor = MaterialTheme.colorScheme.secondary,
                    )
                    MetricTile(
                        "Mean Score",
                        if (totalSessions == 0) "-" else "%.1f".format(meanScore),
                        modifier = Modifier.weight(1f),
                        accentColor = MaterialTheme.colorScheme.primary,
                    )
                    MetricTile("Mistakes", totalMistakes.toString(), modifier = Modifier.weight(1f))
                }
            }
        }

        item {
            NovaPanelCard {
                SectionHeader(
                    title = "9-Check Automatic QA Engine",
                    icon = Icons.Filled.VerifiedUser,
                    trailing = {
                        OutlinedButton(
                            onClick = { selectedGame?.let { onRunQa(it.id) } },
                            enabled = selectedGame != null && !state.isRunningQa,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("analytics_run_qa_btn"),
                        ) {
                            Text(if (state.isRunningQa) "Testing..." else "Run QA")
                        }
                    },
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    games.forEach { g ->
                        FilterChip(
                            selected = g.id == selectedGame?.id,
                            onClick = { onSelectGame(g.id) },
                            label = { Text(g.gameName) },
                        )
                    }
                }
                if (qaReport != null) {
                    Text(
                        text = "${qaReport.gameName}: ${qaReport.passedCount}/${qaReport.totalCount} Checks • Status=${qaReport.assignedStatus.label} (${qaReport.compatibilityScore}%)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    qaReport.checks.forEach { chk ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = if (chk.passed) Icons.Filled.CheckCircle else Icons.Filled.Error,
                                contentDescription = null,
                                tint = if (chk.passed) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(chk.checkName, style = MaterialTheme.typography.labelMedium)
                                Text(chk.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                } else if (selectedGame != null) {
                    Text(
                        text = "Stored QA: ${selectedGame.qaPassedChecks}/${selectedGame.qaTotalChecks} (${selectedGame.qaStatus}). Tap 'Run QA' to re-execute all 9 checks live.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        val byGame = sessions.groupBy { it.gameName }
        if (byGame.isNotEmpty()) {
            item {
                Text(
                    text = "Recorded Score Breakdown by Game",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(byGame.entries.toList(), key = { it.key }) { (gameName, list) ->
                val avg = list.map { it.score }.average()
                val best = list.maxOf { it.score }
                NovaPanelCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(gameName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text("${list.size} runs • Best ${"%.1f".format(best)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                    }
                    LinearProgressIndicator(
                        progress = { (avg / 100.0).toFloat().coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("Average Score: ${"%.1f".format(avg)} / 100", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
