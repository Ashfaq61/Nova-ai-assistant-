package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.local.GitHubPreferencesStore
import com.example.data.model.ConnectionStatus
import com.example.data.model.DashboardUiState
import com.example.data.model.SigningInfo
import com.example.data.model.WorkflowRun
import com.example.data.remote.GitHubNetworkModule
import com.example.data.repository.GitHubRepository
import com.example.domain.ProjectTemplates
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsStore = GitHubPreferencesStore(application.applicationContext)
    private val repository = GitHubRepository(
        api = GitHubNetworkModule.apiService,
        prefsStore = prefsStore,
    )

    private val _uiState = MutableStateFlow(
        DashboardUiState(
            signingInfo = SigningInfo(
                applicationId = BuildConfig.APPLICATION_ID,
                versionName = BuildConfig.VERSION_NAME,
                versionCode = BuildConfig.VERSION_CODE,
            ),
            templates = ProjectTemplates.allTemplates,
        )
    )
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    private var pollingJob: Job? = null

    init {
        observePreferences()
        restoreSessionIfAvailable()
    }

    private fun observePreferences() {
        viewModelScope.launch {
            repository.configFlow.collect { config ->
                _uiState.update { state ->
                    state.copy(
                        repoName = config.repoName,
                        isPrivateRepo = config.isPrivateRepo,
                        hasSavedToken = !config.encryptedToken.isNullOrBlank(),
                        autoRecoveryRetries = config.autoRecoveryRetries,
                        lastSyncedTimestamp = config.lastSyncedAt,
                    )
                }
            }
        }
    }

    private fun restoreSessionIfAvailable() {
        viewModelScope.launch {
            val config = repository.configFlow.first()
            val token = repository.getSavedToken()
            if (!token.isNullOrBlank() && config.ownerLogin.isNotBlank()) {
                syncNow(ownerOverride = config.ownerLogin, repoOverride = config.repoName)
            }
        }
    }

    fun connectGitHub(token: String, repoName: String, isPrivate: Boolean) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    connectionStatus = ConnectionStatus.Connecting,
                    statusBannerMessage = null,
                )
            }
            val result = repository.connectWithToken(token, repoName, isPrivate)
            result.fold(
                onSuccess = { connected ->
                    _uiState.update {
                        it.copy(
                            connectionStatus = connected,
                            repoName = repoName.ifBlank { "NOVA-EARNING-AI" },
                            isPrivateRepo = isPrivate,
                            statusBannerMessage = if (connected.repo != null) {
                                "Connected to ${connected.repo.fullName}"
                            } else {
                                "Signed in as ${connected.user.login}. Ready to create ${repoName.ifBlank { "NOVA-EARNING-AI" }}."
                            },
                        )
                    }
                    if (connected.repo != null) {
                        syncNow(connected.user.login, connected.repo.name)
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            connectionStatus = ConnectionStatus.Error(
                                error.message ?: "Unable to connect to GitHub."
                            ),
                            statusBannerMessage = error.message,
                        )
                    }
                },
            )
        }
    }

    fun createPrivateRepo(repoName: String, isPrivate: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, statusBannerMessage = null) }
            repository.createPrivateRepository(repoName, isPrivate).fold(
                onSuccess = { created ->
                    val currentUser = (_uiState.value.connectionStatus as? ConnectionStatus.Connected)?.user
                    if (currentUser != null) {
                        _uiState.update {
                            it.copy(
                                connectionStatus = ConnectionStatus.Connected(currentUser, created),
                                repoName = created.name,
                                isPrivateRepo = created.private,
                                statusBannerMessage = "Created ${if (created.private) "private" else "public"} repository ${created.fullName}",
                            )
                        }
                        syncNow(currentUser.login, created.name)
                    } else {
                        _uiState.update { it.copy(isSyncing = false) }
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            statusBannerMessage = error.message ?: "Failed to create repository.",
                        )
                    }
                },
            )
        }
    }

    fun syncNow(
        ownerOverride: String? = null,
        repoOverride: String? = null,
        selectedRunId: Long? = null,
    ) {
        val connected = _uiState.value.connectionStatus as? ConnectionStatus.Connected
        val owner = ownerOverride ?: connected?.user?.login.orEmpty()
        val repo = repoOverride ?: _uiState.value.repoName

        if (repo.isBlank()) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true) }
            repository.syncRepository(owner, repo, selectedRunId).fold(
                onSuccess = { snapshot ->
                    val latestRun = snapshot.workflowRuns.firstOrNull { it.id == selectedRunId }
                        ?: snapshot.workflowRuns.firstOrNull()
                    _uiState.update {
                        it.copy(
                            connectionStatus = ConnectionStatus.Connected(snapshot.user, snapshot.repo),
                            isSyncing = false,
                            latestCommit = snapshot.latestCommit,
                            workflowRuns = snapshot.workflowRuns,
                            selectedRun = latestRun,
                            selectedRunJobs = snapshot.selectedRunJobs,
                            selectedRunArtifacts = snapshot.selectedRunArtifacts,
                            releases = snapshot.releases,
                            rawErrorLogs = snapshot.rawLogs,
                            failureDiagnosis = snapshot.failureDiagnosis,
                            lastSyncedTimestamp = snapshot.syncedTimestamp,
                        )
                    }
                    managePollingIfActive(latestRun, snapshot.user.login, repo)
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            statusBannerMessage = error.message ?: "Sync failed.",
                        )
                    }
                },
            )
        }
    }

    private fun managePollingIfActive(run: WorkflowRun?, owner: String, repo: String) {
        val isActive = run?.status == "queued" || run?.status == "in_progress"
        if (!isActive) {
            pollingJob?.cancel()
            pollingJob = null
            return
        }
        if (pollingJob?.isActive == true) return
        pollingJob = viewModelScope.launch {
            repeat(24) {
                delay(8_000L)
                val current = _uiState.value.selectedRun
                if (current == null || (current.status != "queued" && current.status != "in_progress")) {
                    return@launch
                }
                repository.syncRepository(owner, repo, current.id).onSuccess { snapshot ->
                    val updatedRun = snapshot.workflowRuns.firstOrNull { it.id == current.id }
                        ?: snapshot.workflowRuns.firstOrNull()
                    _uiState.update {
                        it.copy(
                            latestCommit = snapshot.latestCommit,
                            workflowRuns = snapshot.workflowRuns,
                            selectedRun = updatedRun,
                            selectedRunJobs = snapshot.selectedRunJobs,
                            selectedRunArtifacts = snapshot.selectedRunArtifacts,
                            releases = snapshot.releases,
                            rawErrorLogs = snapshot.rawLogs,
                            failureDiagnosis = snapshot.failureDiagnosis,
                            lastSyncedTimestamp = snapshot.syncedTimestamp,
                        )
                    }
                    if (updatedRun?.status == "completed") return@launch
                }
            }
        }
    }

    fun selectWorkflowRun(run: WorkflowRun) {
        val connected = _uiState.value.connectionStatus as? ConnectionStatus.Connected ?: return
        val repoName = connected.repo?.name ?: _uiState.value.repoName
        syncNow(connected.user.login, repoName, run.id)
    }

    fun refreshSelectedRunLogs() {
        val connected = _uiState.value.connectionStatus as? ConnectionStatus.Connected ?: return
        val repoName = connected.repo?.name ?: _uiState.value.repoName
        val run = _uiState.value.selectedRun ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingLogs = true) }
            repository.fetchLogsForRun(connected.user.login, repoName, run).fold(
                onSuccess = { (logs, diagnosis) ->
                    _uiState.update {
                        it.copy(
                            isLoadingLogs = false,
                            rawErrorLogs = logs,
                            failureDiagnosis = diagnosis,
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isLoadingLogs = false,
                            statusBannerMessage = error.message ?: "Could not load job logs.",
                        )
                    }
                },
            )
        }
    }

    fun pushWorkflowAndConfigFiles(commitMessage: String) {
        val connected = _uiState.value.connectionStatus as? ConnectionStatus.Connected
        if (connected?.repo == null) {
            _uiState.update {
                it.copy(statusBannerMessage = "Create or connect NOVA-EARNING-AI repository first.")
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isPushingFiles = true, statusBannerMessage = null) }
            repository.pushTemplates(
                owner = connected.user.login,
                repoName = connected.repo.name,
                branch = connected.repo.defaultBranch,
                templates = _uiState.value.templates,
                commitMessage = commitMessage,
            ).fold(
                onSuccess = { results ->
                    val succeeded = results.count { it.success }
                    _uiState.update {
                        it.copy(
                            isPushingFiles = false,
                            pushResults = results,
                            statusBannerMessage = "Pushed $succeeded/${results.size} CI/CD & repo files to ${connected.repo.fullName}.",
                        )
                    }
                    syncNow(connected.user.login, connected.repo.name)
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isPushingFiles = false,
                            statusBannerMessage = error.message ?: "Push failed.",
                        )
                    }
                },
            )
        }
    }

    fun triggerApkBuild(buildType: String = "debug") {
        val connected = _uiState.value.connectionStatus as? ConnectionStatus.Connected
        if (connected?.repo == null) {
            _uiState.update {
                it.copy(statusBannerMessage = "Connect NOVA-EARNING-AI repository before triggering a build.")
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isTriggeringBuild = true, statusBannerMessage = null) }
            repository.triggerApkWorkflow(
                owner = connected.user.login,
                repoName = connected.repo.name,
                branch = connected.repo.defaultBranch,
                buildType = buildType,
            ).fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isTriggeringBuild = false,
                            statusBannerMessage = "Triggered GitHub Actions ($buildType APK). Polling status...",
                        )
                    }
                    delay(2_500L)
                    syncNow(connected.user.login, connected.repo.name)
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isTriggeringBuild = false,
                            statusBannerMessage = error.message ?: "Failed to dispatch workflow.",
                        )
                    }
                },
            )
        }
    }

    fun rerunFailedWorkflow() {
        val connected = _uiState.value.connectionStatus as? ConnectionStatus.Connected ?: return
        val repoName = connected.repo?.name ?: _uiState.value.repoName
        val run = _uiState.value.selectedRun ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(isTriggeringBuild = true, statusBannerMessage = null) }
            repository.rerunFailedJobs(
                owner = connected.user.login,
                repoName = repoName,
                runId = run.id,
                maxRetries = _uiState.value.maxAutoRecoveryRetries,
            ).fold(
                onSuccess = { attempt ->
                    _uiState.update {
                        it.copy(
                            isTriggeringBuild = false,
                            autoRecoveryRetries = attempt,
                            statusBannerMessage = "Re-running failed jobs (Attempt $attempt/${it.maxAutoRecoveryRetries})...",
                        )
                    }
                    delay(2_000L)
                    syncNow(connected.user.login, repoName, run.id)
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isTriggeringBuild = false,
                            statusBannerMessage = error.message ?: "Retry failed.",
                        )
                    }
                },
            )
        }
    }

    fun disconnectGitHub() {
        pollingJob?.cancel()
        viewModelScope.launch {
            repository.disconnect()
            _uiState.update {
                it.copy(
                    connectionStatus = ConnectionStatus.Disconnected,
                    latestCommit = null,
                    workflowRuns = emptyList(),
                    selectedRun = null,
                    selectedRunJobs = emptyList(),
                    selectedRunArtifacts = emptyList(),
                    releases = emptyList(),
                    rawErrorLogs = "",
                    failureDiagnosis = null,
                    pushResults = emptyList(),
                    statusBannerMessage = "Disconnected GitHub session and cleared encrypted token.",
                )
            }
        }
    }

    fun clearBannerMessage() {
        _uiState.update { it.copy(statusBannerMessage = null) }
    }
}
