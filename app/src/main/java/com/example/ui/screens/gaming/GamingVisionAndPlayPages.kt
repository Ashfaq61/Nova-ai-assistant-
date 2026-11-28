package com.example.ui.screens.gaming

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.AddToQueue
import androidx.compose.material.icons.filled.ImageSearch
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.gaming.model.GameCatalogItem
import com.example.gaming.model.GameCategory
import com.example.gaming.model.GameSessionMode
import com.example.gaming.model.GamingUiState
import com.example.gaming.model.VisionScreenState
import com.example.ui.components.NovaPanelCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun AiGameVisionPage(
    state: GamingUiState,
    onInspectAccessibility: () -> Unit,
    onAnalyzeScreenshot: (android.graphics.Bitmap) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            }
        }.onSuccess { bmp ->
            if (bmp != null) {
                onAnalyzeScreenshot(bmp)
            } else {
                onShowMessage("Unable to decode selected game screenshot.")
            }
        }.onFailure { err ->
            onShowMessage("Failed loading image: ${err.message}")
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            NovaPanelCard {
                SectionHeader(title = "Multimodal Game Vision Engine", icon = Icons.Filled.Visibility)
                Text(
                    text = "Combines AccessibilityService UI hierarchy inspection, screenshot pixel-change detection, OCR, and Gemini Vision API (`gemini-3.8-flash`). Strictly halts actions whenever screen state is UNCERTAIN.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !state.isAnalyzingVision,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("vision_pick_screenshot_btn"),
                    ) {
                        if (state.isAnalyzingVision) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(6.dp))
                            Text("Analyzing...")
                        } else {
                            Icon(Icons.Filled.ImageSearch, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Pick Screenshot")
                        }
                    }
                    OutlinedButton(
                        onClick = onInspectAccessibility,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("vision_inspect_a11y_btn"),
                    ) {
                        Text("Inspect Accessibility")
                    }
                }
            }
        }

        val vision = state.latestVisionResult
        if (vision == null) {
            item {
                NovaPanelCard {
                    Text(
                        text = "No vision frame analyzed yet. Pick a game screenshot via Photo Picker or inspect active Accessibility nodes above.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            item {
                val isSafe = vision.safeToAct && vision.screenState != VisionScreenState.UNCERTAIN
                NovaPanelCard(
                    borderColor = if (isSafe) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "State: ${vision.screenState.label}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        StatusPill(
                            label = if (isSafe) "SAFE TO ACT (${vision.confidencePercent}%)" else "HOLD ACTION (${vision.confidencePercent}%)",
                            containerColor = if (isSafe) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer,
                            contentColor = if (isSafe) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                        )
                    }
                    Text(
                        text = "Pixel Diff vs Prior Frame: ${"%.2f".format(vision.pixelDiffPercent)}% (Changed=${vision.frameChanged}) • A11y Nodes=${vision.accessibilityNodeCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (vision.uncertaintyReason.isNotBlank()) {
                        Text(
                            text = "Safety Note: ${vision.uncertaintyReason}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    if (vision.scoreText.isNotBlank() || vision.timerText.isNotBlank()) {
                        Text(
                            text = "Score: ${vision.scoreText.ifBlank { "-" }} | Timer: ${vision.timerText.ifBlank { "-" }}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (vision.winOrLoseCondition.isNotBlank()) {
                        Text("Condition: ${vision.winOrLoseCondition}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (vision.detectedButtons.isNotEmpty()) {
                        Text(
                            text = "Buttons: ${vision.detectedButtons.joinToString(", ")}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (vision.detectedObjects.isNotEmpty()) {
                        Text(
                            text = "Objects: ${vision.detectedObjects.joinToString(", ")}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (vision.obstacles.isNotEmpty()) {
                        Text(
                            text = "Obstacles: ${vision.obstacles.joinToString(", ")}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.tertiary,
                        )
                    }
                    if (vision.ocrSummary.isNotBlank()) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                        ) {
                            Text(
                                text = "OCR / UI Text:\n${vision.ocrSummary}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AutonomousPlayerPage(
    state: GamingUiState,
    games: List<GameCatalogItem>,
    selectedGame: GameCatalogItem?,
    onSelectGame: (String) -> Unit,
    onStartMode: (GameSessionMode) -> Unit,
    onEnqueue: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            NovaPanelCard {
                SectionHeader(title = "Autonomous Gameplay Agent", icon = Icons.Filled.SmartToy)
                Text(
                    text = "Executes bounded Observe -> Think -> Act -> Verify -> Memory Update episodes (1 active game at a time). Crash/Card games are strictly locked to DEMO mode.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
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

                if (selectedGame != null) {
                    val isDemoOnly = selectedGame.category == GameCategory.CRASH_DEMO.name ||
                        selectedGame.category == GameCategory.CARD.name
                    Text(
                        text = "Engine: ${selectedGame.aiEngineName} | QA: ${selectedGame.qaStatus}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                onStartMode(if (isDemoOnly) GameSessionMode.DEMO else GameSessionMode.AUTONOMOUS)
                            },
                            enabled = !state.isAgentRunning,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("player_run_episode_btn"),
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isDemoOnly) "Run Demo" else "Play Autonomous")
                        }
                        OutlinedButton(
                            onClick = onEnqueue,
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                        ) {
                            Icon(Icons.Filled.AddToQueue, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Queue")
                        }
                    }

                    if (state.isAgentRunning) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { if (state.isAgentPaused) onResume() else onPause() },
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                            ) {
                                Icon(
                                    if (state.isAgentPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(if (state.isAgentPaused) "Resume" else "Pause")
                            }
                            OutlinedButton(
                                onClick = onStop,
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                            ) {
                                Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Stop")
                            }
                        }
                    }
                }
            }
        }

        val snap = state.liveSnapshot
        if (snap != null) {
            item {
                NovaPanelCard(borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${snap.gameName} • ${snap.statusText}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        StatusPill(
                            label = "Score ${"%.1f".format(snap.score)}",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.secondary,
                        )
                    }
                    Text(
                        text = snap.summaryText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (snap.asciiBoardOrTelemetry.isNotBlank()) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                        ) {
                            Text(
                                text = snap.asciiBoardOrTelemetry,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(12.dp),
                            )
                        }
                    }
                }
            }
        }

        if (state.liveStepLogs.isNotEmpty()) {
            item {
                Text(
                    text = "Observe → Think → Act → Verify Trace",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(state.liveStepLogs, key = { "${it.stepNumber}_${it.phase}" }) { step ->
                NovaPanelCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "#${step.stepNumber} ${step.phase}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        StatusPill(
                            label = if (step.verified) "VERIFIED" else "HELD",
                            containerColor = if (step.verified) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer,
                            contentColor = if (step.verified) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                        )
                    }
                    Text(step.detail, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
