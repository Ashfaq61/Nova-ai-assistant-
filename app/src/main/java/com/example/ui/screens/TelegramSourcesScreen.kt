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
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.ResearchCredentialsConfig
import com.example.data.model.DiscoveryUiState
import com.example.data.model.TelegramPostRecord
import com.example.data.model.TelegramSourceRecord
import com.example.data.model.TelegramSourceType
import com.example.ui.components.NovaPanelCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.openExternalHttpsUrl
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TelegramSourcesScreen(
    state: DiscoveryUiState,
    credsConfig: ResearchCredentialsConfig,
    onAddSource: (handleOrId: String, displayName: String, sourceType: TelegramSourceType) -> Unit,
    onDeleteSource: (sourceId: String) -> Unit,
    onTestSource: (TelegramSourceRecord) -> Unit,
    onSaveBotToken: (String) -> Unit,
    onSyncTelegramNow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var handleInput by rememberSaveable { mutableStateOf("") }
    var displayNameInput by rememberSaveable { mutableStateOf("") }
    var selectedType by rememberSaveable { mutableStateOf(TelegramSourceType.PUBLIC) }
    var botTokenInput by rememberSaveable { mutableStateOf("") }
    var showToken by rememberSaveable { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 780.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 1. Add Channel & Sync Controls
            item {
                NovaPanelCard {
                    SectionHeader(
                        title = "Telegram Channels Manager (${state.telegramSources.size})",
                        icon = Icons.AutoMirrored.Filled.Send,
                    )
                    Text(
                        text = "Public channels are ingested via web previews (t.me/s/<channel>). For Bot API ingestion or private channels, configure an optional Bot Token below and add the bot as Channel Administrator.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    OutlinedTextField(
                        value = handleInput,
                        onValueChange = { handleInput = it },
                        label = { Text("Channel @handle, t.me link, or -100... chat ID") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tg_handle_input"),
                    )
                    OutlinedTextField(
                        value = displayNameInput,
                        onValueChange = { displayNameInput = it },
                        label = { Text("Display Label (Optional)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tg_display_name_input"),
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TelegramSourceType.entries.forEach { t ->
                            FilterChip(
                                selected = selectedType == t,
                                onClick = { selectedType = t },
                                label = { Text(t.label) },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                onAddSource(handleInput, displayNameInput, selectedType)
                                handleInput = ""
                                displayNameInput = ""
                            },
                            enabled = handleInput.isNotBlank() && !state.isTestingTelegram,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("tg_add_source_button"),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add & Test Source")
                        }
                        OutlinedButton(
                            onClick = onSyncTelegramNow,
                            enabled = !state.isRunningCycle && state.telegramSources.isNotEmpty(),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("tg_sync_now_button"),
                        ) {
                            Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (state.isRunningCycle) "Syncing..." else "Sync All Posts")
                        }
                    }

                    state.telegramTestResultMessage?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            // 2. Optional Telegram Bot Token Setup + Admin Permissions Guide
            item {
                NovaPanelCard {
                    SectionHeader(
                        title = "Bot API Authorization (Optional)",
                        icon = Icons.Filled.Key,
                        trailing = {
                            StatusPill(
                                label = if (credsConfig.hasTelegramBotToken) "TOKEN SET" else "PUBLIC MODE",
                                containerColor = if (credsConfig.hasTelegramBotToken) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                contentColor = if (credsConfig.hasTelegramBotToken) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        },
                    )
                    Text(
                        text = "How to enable private or real-time Bot API ingestion:\n1. Create a bot via @BotFather in Telegram and paste the Bot Token below.\n2. Open your Telegram channel -> Administrators -> Add Admin -> select your bot with Post/Read permissions.\n3. Tap 'Test Connection' to verify live channel access.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = botTokenInput,
                        onValueChange = { botTokenInput = it },
                        label = {
                            Text(
                                if (credsConfig.hasTelegramBotToken) {
                                    "Replace Encrypted Bot Token (leave blank to clear)"
                                } else {
                                    "Telegram Bot Token (e.g. 123456:ABC...)"
                                },
                            )
                        },
                        visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(
                                onClick = { showToken = !showToken },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Icon(
                                    imageVector = if (showToken) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = stringResource(R.string.cd_toggle_token),
                                )
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tg_bot_token_input"),
                    )
                    Button(
                        onClick = {
                            onSaveBotToken(botTokenInput)
                            botTokenInput = ""
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("tg_save_bot_token_button"),
                    ) {
                        Text(if (botTokenInput.isBlank() && credsConfig.hasTelegramBotToken) "Clear Bot Token" else "Save Encrypted Bot Token")
                    }
                }
            }

            // 3. Configured Sources List
            if (state.telegramSources.isEmpty()) {
                item {
                    NovaPanelCard {
                        Text(
                            text = "No Telegram channels configured yet. Add a public @channel handle above.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(state.telegramSources, key = { it.sourceId }) { source ->
                    TelegramSourceCard(
                        source = source,
                        isTesting = state.isTestingTelegram,
                        onTest = { onTestSource(source) },
                        onDelete = { onDeleteSource(source.sourceId) },
                    )
                }
            }

            // 4. Extracted Telegram Posts
            item {
                SectionHeader(
                    title = "Ingested Telegram Posts (${state.telegramPosts.size})",
                    icon = Icons.AutoMirrored.Filled.Send,
                )
            }

            if (state.telegramPosts.isEmpty()) {
                item {
                    NovaPanelCard {
                        Text(
                            text = "No Telegram posts processed yet. Tap 'Test Connection' on any channel or 'Sync All Posts' to fetch live posts.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(state.telegramPosts, key = { it.postId }) { post ->
                    TelegramPostCard(
                        post = post,
                        onOpenLink = { url -> openExternalHttpsUrl(context, url) },
                    )
                }
            }
        }
    }
}

@Composable
private fun TelegramSourceCard(
    source: TelegramSourceRecord,
    isTesting: Boolean,
    onTest: () -> Unit,
    onDelete: () -> Unit,
) {
    val isHealthy = source.connectionState.contains("Connected", ignoreCase = true) ||
        source.connectionState.contains("Public Preview", ignoreCase = true)
    val needsAuth = source.connectionState.contains("Admin", ignoreCase = true) ||
        source.connectionState.contains("Authorization", ignoreCase = true)

    val (pillBg, pillFg) = when {
        isHealthy && source.lastError.isBlank() -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.secondary
        needsAuth -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.error
    }

    NovaPanelCard(
        borderColor = pillFg.copy(alpha = 0.45f),
        modifier = Modifier.testTag("tg_source_${source.sourceId}"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = source.displayName.ifBlank { "@${source.channelHandleOrId}" },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "@${source.channelHandleOrId} • ${TelegramSourceType.fromRaw(source.sourceType).label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            StatusPill(
                label = source.connectionState.take(28),
                containerColor = pillBg,
                contentColor = pillFg,
            )
        }

        Text(
            text = "Connection State: ${source.connectionState}",
            style = MaterialTheme.typography.labelSmall,
            color = pillFg,
        )
        Text(
            text = "Posts fetched: ${source.postsFetchedCount} | Last sync: ${formatTimestamp(source.lastSyncMs)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (source.lastMessageExcerpt.isNotBlank()) {
            Text(
                text = "Latest (${source.lastMessageDate.ifBlank { "recent" }}): ${source.lastMessageExcerpt}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        if (source.lastError.isNotBlank()) {
            Text(
                text = "Error / Action Needed: ${source.lastError}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onTest,
                enabled = !isTesting,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("tg_test_${source.sourceId}"),
            ) {
                if (isTesting) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Filled.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.tg_test_source))
            }
            OutlinedButton(
                onClick = onDelete,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("tg_delete_${source.sourceId}"),
            ) {
                Icon(Icons.Filled.Delete, contentDescription = "Remove source", modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun TelegramPostCard(
    post: TelegramPostRecord,
    onOpenLink: (String) -> Unit,
) {
    NovaPanelCard(modifier = Modifier.testTag("tg_post_${post.postId}")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "@${post.sourceHandle} • ${post.extractedPlatformName.ifBlank { "Post" }}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            StatusPill(
                label = post.messageDate.take(16).ifBlank { "Processed" },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.primary,
            )
        }
        Text(
            text = post.textContent,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (post.extractedLinks.isNotBlank()) {
            Text(
                text = "Extracted URLs: ${post.extractedLinks}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        if (post.documentInfo.isNotBlank() || post.mediaInfo.isNotBlank()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                text = listOfNotNull(
                    post.documentInfo.takeIf { it.isNotBlank() }?.let { "Document: $it" },
                    post.mediaInfo.takeIf { it.isNotBlank() }?.let { "Media: $it" },
                ).joinToString(" | "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val firstExternal = post.extractedLinks.split(",").map { it.trim() }.firstOrNull { it.startsWith("https://") }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (post.originalPostUrl.startsWith("https://")) {
                OutlinedButton(
                    onClick = { onOpenLink(post.originalPostUrl) },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize(),
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Telegram Post")
                }
            }
            if (firstExternal != null) {
                OutlinedButton(
                    onClick = { onOpenLink(firstExternal) },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize(),
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open Link")
                }
            }
        }
    }
}

private fun formatTimestamp(ms: Long): String {
    if (ms <= 0L) return "Never"
    return SimpleDateFormat("MMM dd, HH:mm", Locale.US).format(Date(ms))
}
