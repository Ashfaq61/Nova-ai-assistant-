package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ConnectionStatus
import com.example.data.model.DashboardUiState
import com.example.data.model.RepoTemplateFile
import com.example.ui.components.CodeBlockBox
import com.example.ui.components.CodePreviewDialog
import com.example.ui.components.NovaPanelCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill

@Composable
fun RepoPushScreen(
    state: DashboardUiState,
    onConnectGitHub: (token: String, repoName: String, isPrivate: Boolean) -> Unit,
    onCreatePrivateRepo: (repoName: String, isPrivate: Boolean) -> Unit,
    onPushTemplates: (commitMessage: String) -> Unit,
    onDisconnect: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var tokenInput by rememberSaveable { mutableStateOf("") }
    var showToken by rememberSaveable { mutableStateOf(false) }
    var repoNameInput by rememberSaveable(state.repoName) { mutableStateOf(state.repoName) }
    var isPrivateRepo by rememberSaveable(state.isPrivateRepo) { mutableStateOf(state.isPrivateRepo) }
    var commitMessageInput by rememberSaveable {
        mutableStateOf("ci: configure automated NOVA EARNING AI APK build workflow")
    }
    var previewTemplate by remember { mutableStateOf<RepoTemplateFile?>(null) }

    val connected = state.connectionStatus as? ConnectionStatus.Connected
    val isConnecting = state.connectionStatus is ConnectionStatus.Connecting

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
            // 1. GitHub Account Authentication Card
            item {
                NovaPanelCard {
                    SectionHeader(
                        title = "GitHub Connection",
                        icon = Icons.Filled.Key,
                        trailing = {
                            if (connected != null) {
                                StatusPill(
                                    label = "@${connected.user.login}",
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.secondary,
                                )
                            }
                        },
                    )
                    Text(
                        text = "Enter a GitHub Personal Access Token (repo + workflow scopes). Your token is encrypted on-device with Android Keystore AES-GCM and never written to source files.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    OutlinedTextField(
                        value = tokenInput,
                        onValueChange = { tokenInput = it },
                        label = { Text("GitHub Personal Access Token (ghp_ / github_pat_)") },
                        singleLine = true,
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("github_token_input"),
                    )

                    OutlinedTextField(
                        value = repoNameInput,
                        onValueChange = { repoNameInput = it },
                        label = { Text("Repository Name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("github_repo_name_input"),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Private Repository (Recommended)",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Keeps NOVA-EARNING-AI source private by default",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = isPrivateRepo,
                            onCheckedChange = { isPrivateRepo = it },
                            modifier = Modifier.testTag("private_repo_switch"),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { onConnectGitHub(tokenInput, repoNameInput, isPrivateRepo) },
                            enabled = tokenInput.isNotBlank() && !isConnecting,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("verify_connect_github_button"),
                        ) {
                            if (isConnecting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(if (connected != null) "Update Connection" else "Connect Account")
                        }

                        if (connected != null) {
                            OutlinedButton(
                                onClick = onDisconnect,
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error,
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("disconnect_github_button"),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Disconnect")
                            }
                        }
                    }

                    if (connected != null && connected.repo == null) {
                        FilledTonalButton(
                            onClick = { onCreatePrivateRepo(repoNameInput, isPrivateRepo) },
                            enabled = !state.isSyncing,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("create_private_repo_button"),
                        ) {
                            Icon(Icons.Filled.AddCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Create ${if (isPrivateRepo) "Private" else "Public"} Repo '${repoNameInput.ifBlank { "NOVA-EARNING-AI" }}'")
                        }
                    }
                }
            }

            // 2. Push CI/CD & Project Files Card
            item {
                NovaPanelCard {
                    SectionHeader(
                        title = "Push CI/CD & Repo Config",
                        icon = Icons.Filled.CloudUpload,
                    )
                    Text(
                        text = "Push .github/workflows/build-apk.yml, .gitignore, and README.md directly to ${connected?.repo?.fullName ?: state.repoName} on GitHub.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = commitMessageInput,
                        onValueChange = { commitMessageInput = it },
                        label = { Text("Commit Message") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("commit_message_input"),
                    )

                    Button(
                        onClick = { onPushTemplates(commitMessageInput) },
                        enabled = connected?.repo != null && !state.isPushingFiles,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("push_workflow_files_button"),
                    ) {
                        if (state.isPushingFiles) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(Modifier.width(8.dp))
                        } else {
                            Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                        }
                        Text("Push Workflow & Config Files to main")
                    }

                    if (state.pushResults.isNotEmpty()) {
                        state.pushResults.forEach { result ->
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = if (result.success) {
                                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)
                                } else {
                                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (result.success) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                                ),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = result.path,
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = if (result.success) "Commit ${result.commitSha.orEmpty()}" else (result.errorMessage ?: "Failed"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (result.success) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. CLI Full Source Push Instructions (for complete local workspace push)
            item {
                NovaPanelCard {
                    SectionHeader(
                        title = "Complete Source Push (Git CLI)",
                        icon = Icons.Filled.Security,
                        trailing = {
                            StatusPill(
                                label = "0 SECRETS EXPOSED",
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.secondary,
                            )
                        },
                    )
                    Text(
                        text = "Export the project ZIP or push from your Git terminal to upload all Kotlin, Gradle, resource, and workflow files cleanly while excluding keystores and .env files:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val ownerSlug = connected?.user?.login ?: "<YOUR_GITHUB_USERNAME>"
                    val repoSlug = repoNameInput.ifBlank { "NOVA-EARNING-AI" }
                    CodeBlockBox(
                        text = """
                            git init -b main
                            git add .
                            git commit -m "chore: initial NOVA EARNING AI project & CI"
                            git remote add origin https://github.com/$ownerSlug/$repoSlug.git
                            git push -u origin main
                        """.trimIndent(),
                        onCopied = { onShowMessage("Git push commands copied.") },
                    )
                }
            }

            // 4. Inspect Bundled Templates
            items(state.templates) { template ->
                NovaPanelCard {
                    SectionHeader(
                        title = template.title,
                        icon = Icons.Filled.Code,
                    )
                    Text(
                        text = template.path,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = template.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.VerifiedUser,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Included in project root",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedButton(
                            onClick = { previewTemplate = template },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Inspect File")
                        }
                    }
                }
            }
        }
    }

    previewTemplate?.let { template ->
        CodePreviewDialog(
            title = template.path,
            content = template.content,
            onDismiss = { previewTemplate = null },
            onCopy = {
                onShowMessage("Copied ${template.path} to clipboard.")
                previewTemplate = null
            },
        )
    }
}
