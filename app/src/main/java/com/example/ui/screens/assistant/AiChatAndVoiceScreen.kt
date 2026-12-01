package com.example.ui.screens.assistant

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.local.PreferredAiLanguage
import com.example.data.local.db.AiMemoryEntity
import com.example.data.local.db.ChatMessageEntity
import com.example.domain.AiProviderMode
import com.example.ui.AssistantHubUiState
import com.example.ui.components.NovaPanelCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AiChatAndVoiceScreen(
    state: AssistantHubUiState,
    onSendMessage: (String, Bitmap?) -> Unit,
    onResolveApproval: (String, Boolean) -> Unit,
    onClearThread: () -> Unit,
    onSelectLanguage: (PreferredAiLanguage) -> Unit,
    onSpeakText: (String) -> Unit,
    onStopSpeaking: () -> Unit,
    onStartVoiceInput: ((String) -> Unit) -> Unit,
    onStopVoiceInput: () -> Unit,
    onSaveMemory: (String?, String, String, String, Boolean) -> Unit,
    onToggleMemoryActive: (AiMemoryEntity) -> Unit,
    onToggleMemoryPinned: (AiMemoryEntity) -> Unit,
    onDeleteMemory: (String) -> Unit,
    onSetAutoSaveMemories: (Boolean) -> Unit,
    onSetTtsAutoSpeak: (Boolean) -> Unit,
    onOpenCredentialsTab: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var draftText by rememberSaveable { mutableStateOf("") }
    var attachedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var showMemoryDialog by rememberSaveable { mutableStateOf(false) }
    var micNotice by rememberSaveable { mutableStateOf<String?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            attachedBitmap = decodeBitmapSafely(context, uri)
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            micNotice = null
            onStartVoiceInput { transcript ->
                draftText = if (draftText.isBlank()) transcript else "$draftText $transcript"
            }
        } else {
            micNotice = "Microphone permission denied. Enable RECORD_AUDIO in App Settings or type your message."
        }
    }

    val (aiBg, aiFg) = when (state.aiBackendStatus.mode) {
        AiProviderMode.FIREBASE_AI_LOGIC,
        AiProviderMode.USER_GEMINI_KEY,
        -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.secondary

        AiProviderMode.BLOCKED_MISSING_CREDENTIALS,
        -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.error
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 780.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            NovaPanelCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    SectionHeader(
                        title = "NOVA AI Assistant",
                        icon = Icons.Filled.SmartToy,
                        modifier = Modifier.weight(1f),
                    )
                    StatusPill(
                        label = state.aiBackendStatus.mode.label,
                        containerColor = aiBg,
                        contentColor = aiFg,
                        modifier = Modifier.testTag("ai_backend_status_pill"),
                    )
                }

                if (state.aiBackendStatus.mode == AiProviderMode.BLOCKED_MISSING_CREDENTIALS) {
                    Text(
                        text = state.aiBackendStatus.details,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    OutlinedButton(
                        onClick = onOpenCredentialsTab,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("open_credentials_from_chat_button"),
                    ) {
                        Text("Configure Gemini API Key / Check Firebase")
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PreferredAiLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = state.preferences.aiLanguage == lang,
                            onClick = { onSelectLanguage(lang) },
                            label = { Text(lang.label) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("chat_lang_${lang.name.lowercase(Locale.US)}"),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = { showMemoryDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("manage_memories_button"),
                    ) {
                        Icon(Icons.Filled.Psychology, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Memories (${state.memories.count { it.isActive }})")
                    }
                    OutlinedButton(
                        onClick = onClearThread,
                        enabled = state.messages.isNotEmpty(),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("clear_chat_button"),
                    ) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Clear")
                    }
                }

                Text(
                    text = "Voice: ${state.voiceStatus.statusNote}" +
                        if (state.voiceStatus.partialTranscript.isNotBlank() && state.voiceStatus.isListening) {
                            " — \"${state.voiceStatus.partialTranscript}\""
                        } else {
                            ""
                        },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                micNotice?.let { notice ->
                    Text(
                        text = notice,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                if (state.messages.isEmpty()) {
                    item {
                        NovaPanelCard {
                            Text(
                                text = "Ask NOVA in English, Roman Urdu, or اردو (Urdu). Say \"Remember that my Payoneer email...\" to store persistent memory, attach a screenshot via Photo Picker for analysis, or use the mic when SpeechRecognizer is available.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    items(state.messages, key = { it.id }) { msg ->
                        ChatBubbleCard(
                            msg = msg,
                            isSpeaking = state.voiceStatus.isSpeaking,
                            ttsReady = state.voiceStatus.ttsReady,
                            onSpeak = { onSpeakText(msg.content) },
                            onStopSpeak = onStopSpeaking,
                            onApprove = { onResolveApproval(msg.id, true) },
                            onReject = { onResolveApproval(msg.id, false) },
                        )
                    }
                }
            }

            attachedBitmap?.let { bmp ->
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Attached image preview",
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(8.dp)),
                        )
                        Text(
                            text = "Image attached (${bmp.width}x${bmp.height}) for Multimodal Vision",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = { attachedBitmap = null },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Remove attached image")
                        }
                    }
                }
            }

            NovaPanelCard {
                OutlinedTextField(
                    value = draftText,
                    onValueChange = { draftText = it },
                    label = { Text("Message NOVA (${state.preferences.aiLanguage.label})") },
                    minLines = 1,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("chat_message_input"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("chat_attach_image_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Image,
                            contentDescription = "Attach image or screenshot for analysis",
                        )
                    }

                    IconButton(
                        onClick = {
                            if (state.voiceStatus.isListening) {
                                onStopVoiceInput()
                            } else if (!state.voiceStatus.sttSupported) {
                                micNotice = "Voice input is unsupported on this device (SpeechRecognizer unavailable)."
                            } else {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO,
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    micNotice = null
                                    onStartVoiceInput { transcript ->
                                        draftText = if (draftText.isBlank()) transcript else "$draftText $transcript"
                                    }
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("chat_voice_mic_button"),
                    ) {
                        Icon(
                            imageVector = if (state.voiceStatus.isListening) {
                                Icons.Filled.MicOff
                            } else {
                                Icons.Filled.Mic
                            },
                            contentDescription = if (state.voiceStatus.isListening) {
                                "Stop voice input"
                            } else {
                                "Start voice input"
                            },
                            tint = if (!state.voiceStatus.sttSupported) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else if (state.voiceStatus.isListening) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                        )
                    }

                    Spacer(Modifier.weight(1f))

                    Button(
                        onClick = {
                            val txt = draftText
                            val bmp = attachedBitmap
                            draftText = ""
                            attachedBitmap = null
                            onSendMessage(txt, bmp)
                        },
                        enabled = !state.isSendingChat && (draftText.isNotBlank() || attachedBitmap != null),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("chat_send_button"),
                    ) {
                        if (state.isSendingChat) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(if (state.isSendingChat) "Thinking..." else "Send")
                    }
                }
            }
        }
    }

    if (showMemoryDialog) {
        MemoryManagerDialog(
            memories = state.memories,
            autoSaveMemories = state.preferences.autoSaveMemories,
            ttsAutoSpeak = state.preferences.ttsAutoSpeakReplies,
            onDismiss = { showMemoryDialog = false },
            onSaveMemory = onSaveMemory,
            onToggleActive = onToggleMemoryActive,
            onTogglePinned = onToggleMemoryPinned,
            onDeleteMemory = onDeleteMemory,
            onSetAutoSave = onSetAutoSaveMemories,
            onSetTtsAutoSpeak = onSetTtsAutoSpeak,
        )
    }
}

@Composable
private fun ChatBubbleCard(
    msg: ChatMessageEntity,
    isSpeaking: Boolean,
    ttsReady: Boolean,
    onSpeak: () -> Unit,
    onStopSpeak: () -> Unit,
    onApprove: () -> Unit,
    onReject: () -> Unit,
) {
    val isUser = msg.role == "USER"
    val isSystem = msg.role == "SYSTEM"
    val border = when {
        isUser -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
        isSystem -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
    }

    NovaPanelCard(
        borderColor = border,
        containerColor = if (isUser) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("chat_msg_${msg.id}"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "${msg.role} • ${formatChatTimestamp(msg.createdAtMs)}",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
            )
            if (msg.toolUsed.isNotBlank()) {
                StatusPill(
                    label = msg.toolUsed,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Text(
            text = msg.content,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )

        if (!isUser && msg.content.isNotBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (ttsReady) {
                    OutlinedButton(
                        onClick = if (isSpeaking) onStopSpeak else onSpeak,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("tts_btn_${msg.id}"),
                    ) {
                        Icon(
                            imageVector = if (isSpeaking) Icons.Filled.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (isSpeaking) "Stop Voice" else "Speak")
                    }
                }
            }
        }

        if (msg.requiresApproval && msg.approvalStatus == "PENDING_APPROVAL") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onApprove,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("chat_approve_${msg.id}"),
                ) {
                    Text("Approve & Run")
                }
                OutlinedButton(
                    onClick = onReject,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("chat_reject_${msg.id}"),
                ) {
                    Text("Reject")
                }
            }
        } else if (msg.requiresApproval && msg.approvalStatus != "NONE") {
            Text(
                text = "Approval Gate: ${msg.approvalStatus}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun MemoryManagerDialog(
    memories: List<AiMemoryEntity>,
    autoSaveMemories: Boolean,
    ttsAutoSpeak: Boolean,
    onDismiss: () -> Unit,
    onSaveMemory: (String?, String, String, String, Boolean) -> Unit,
    onToggleActive: (AiMemoryEntity) -> Unit,
    onTogglePinned: (AiMemoryEntity) -> Unit,
    onDeleteMemory: (String) -> Unit,
    onSetAutoSave: (Boolean) -> Unit,
    onSetTtsAutoSpeak: (Boolean) -> Unit,
) {
    var editingId by remember { mutableStateOf<String?>(null) }
    var category by rememberSaveable { mutableStateOf("USER_PREFERENCE") }
    var key by rememberSaveable { mutableStateOf("") }
    var value by rememberSaveable { mutableStateOf("") }
    var pinned by rememberSaveable { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Persistent Assistant Memories (${memories.size})") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        "Auto-save \"remember ...\" chats",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(checked = autoSaveMemories, onCheckedChange = onSetAutoSave)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        "Auto-speak replies (TTS)",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(checked = ttsAutoSpeak, onCheckedChange = onSetTtsAutoSpeak)
                }

                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it },
                    label = { Text("Memory Key (e.g. payout_method)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("memory_key_input"),
                )
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    label = { Text("Memory Fact / Value") },
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("memory_value_input"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = {
                            onSaveMemory(editingId, category, key, value, pinned)
                            editingId = null
                            key = ""
                            value = ""
                        },
                        enabled = key.isNotBlank() && value.isNotBlank(),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("save_memory_button"),
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (editingId == null) "Save Memory" else "Update")
                    }
                    if (editingId != null) {
                        TextButton(
                            onClick = {
                                editingId = null
                                key = ""
                                value = ""
                            },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Text("Cancel Edit")
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))

                memories.forEach { mem ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = mem.memoryKey,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(
                                    onClick = { onTogglePinned(mem) },
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                ) {
                                    Icon(
                                        imageVector = if (mem.isPinned) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                                        contentDescription = "Pin memory",
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        editingId = mem.id
                                        category = mem.category
                                        key = mem.memoryKey
                                        value = mem.memoryValue
                                        pinned = mem.isPinned
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Edit,
                                        contentDescription = "Edit memory",
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteMemory(mem.id) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("delete_memory_${mem.id}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Delete,
                                        contentDescription = "Delete memory",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            Text(mem.memoryValue, style = MaterialTheme.typography.bodySmall)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = if (mem.isActive) "Active in Context" else "Paused",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (mem.isActive) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                TextButton(
                                    onClick = { onToggleActive(mem) },
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                ) {
                                    Text(if (mem.isActive) "Pause" else "Enable")
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Text("Done")
            }
        },
    )
}

private fun formatChatTimestamp(ms: Long): String {
    if (ms <= 0L) return "Now"
    return SimpleDateFormat("HH:mm", Locale.US).format(Date(ms))
}

private fun decodeBitmapSafely(context: Context, uri: Uri): Bitmap? {
    return runCatching {
        val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val maxDim = maxOf(info.size.width, info.size.height)
                if (maxDim > 1280) {
                    val scale = 1280.0 / maxDim.toDouble()
                    decoder.setTargetSize(
                        (info.size.width * scale).toInt().coerceAtLeast(1),
                        (info.size.height * scale).toInt().coerceAtLeast(1),
                    )
                }
            }
        } else {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            }
        } ?: return null

        if (maxOf(raw.width, raw.height) <= 1280) raw
        else {
            val scale = 1280f / maxOf(raw.width, raw.height).toFloat()
            Bitmap.createScaledBitmap(
                raw,
                (raw.width * scale).toInt().coerceAtLeast(1),
                (raw.height * scale).toInt().coerceAtLeast(1),
                true,
            )
        }
    }.getOrNull()
}
