package com.example.data.model

sealed interface ConnectionStatus {
    data object Disconnected : ConnectionStatus
    data object Connecting : ConnectionStatus
    data class Connected(val user: GitHubUser, val repo: GitHubRepo?) : ConnectionStatus
    data class Error(val message: String) : ConnectionStatus
}

data class FailureDiagnosis(
    val category: String,
    val summary: String,
    val suspectedFile: String?,
    val lineHint: String?,
    val suggestedFix: String,
    val errorExcerpt: String,
    val canRetryJob: Boolean,
)

data class RepoTemplateFile(
    val path: String,
    val title: String,
    val description: String,
    val content: String,
)

data class PushFileResult(
    val path: String,
    val success: Boolean,
    val commitSha: String? = null,
    val errorMessage: String? = null,
)

data class SigningInfo(
    val applicationId: String,
    val versionName: String,
    val versionCode: Int,
    val releaseKeyAlias: String = "upload",
    val usesEnvironmentSecrets: Boolean = true,
)

data class DashboardUiState(
    val connectionStatus: ConnectionStatus = ConnectionStatus.Disconnected,
    val repoName: String = "NOVA-EARNING-AI",
    val isPrivateRepo: Boolean = true,
    val hasSavedToken: Boolean = false,
    val isSyncing: Boolean = false,
    val isTriggeringBuild: Boolean = false,
    val isPushingFiles: Boolean = false,
    val isLoadingLogs: Boolean = false,
    val latestCommit: GitHubCommitWrapper? = null,
    val workflowRuns: List<WorkflowRun> = emptyList(),
    val selectedRun: WorkflowRun? = null,
    val selectedRunJobs: List<WorkflowJob> = emptyList(),
    val selectedRunArtifacts: List<WorkflowArtifact> = emptyList(),
    val releases: List<GitHubRelease> = emptyList(),
    val rawErrorLogs: String = "",
    val failureDiagnosis: FailureDiagnosis? = null,
    val autoRecoveryRetries: Int = 0,
    val maxAutoRecoveryRetries: Int = 3,
    val pushResults: List<PushFileResult> = emptyList(),
    val lastSyncedTimestamp: String? = null,
    val statusBannerMessage: String? = null,
    val signingInfo: SigningInfo,
    val templates: List<RepoTemplateFile> = emptyList(),
)
