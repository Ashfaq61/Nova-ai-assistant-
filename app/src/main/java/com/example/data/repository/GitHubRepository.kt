package com.example.data.repository

import android.util.Base64
import com.example.data.local.GitHubPreferencesStore
import com.example.data.local.StoredGitHubConfig
import com.example.data.model.ConnectionStatus
import com.example.data.model.CreateRepoRequest
import com.example.data.model.DispatchWorkflowRequest
import com.example.data.model.FailureDiagnosis
import com.example.data.model.GitHubCommitWrapper
import com.example.data.model.GitHubRelease
import com.example.data.model.GitHubRepo
import com.example.data.model.GitHubUser
import com.example.data.model.PushFileResult
import com.example.data.model.PutFileRequest
import com.example.data.model.RepoTemplateFile
import com.example.data.model.WorkflowArtifact
import com.example.data.model.WorkflowJob
import com.example.data.model.WorkflowRun
import com.example.data.remote.GitHubApiService
import com.example.domain.BuildFailureAnalyzer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class RepoSyncSnapshot(
    val user: GitHubUser,
    val repo: GitHubRepo?,
    val latestCommit: GitHubCommitWrapper?,
    val workflowRuns: List<WorkflowRun>,
    val selectedRunJobs: List<WorkflowJob>,
    val selectedRunArtifacts: List<WorkflowArtifact>,
    val releases: List<GitHubRelease>,
    val rawLogs: String,
    val failureDiagnosis: FailureDiagnosis?,
    val syncedTimestamp: String,
)

class GitHubRepository(
    private val api: GitHubApiService,
    private val prefsStore: GitHubPreferencesStore,
) {
    val configFlow: Flow<StoredGitHubConfig> = prefsStore.configFlow

    private fun authHeader(token: String): String = "Bearer ${token.trim()}"

    suspend fun getSavedToken(): String? = withContext(Dispatchers.IO) {
        prefsStore.getDecryptedToken()
    }

    suspend fun connectWithToken(
        token: String,
        repoName: String,
        isPrivate: Boolean,
    ): Result<ConnectionStatus.Connected> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanToken = token.trim()
            require(cleanToken.isNotEmpty()) { "Enter a valid GitHub Personal Access Token." }

            val userResp = api.getCurrentUser(authHeader(cleanToken))
            if (!userResp.isSuccessful) {
                val errMsg = when (userResp.code()) {
                    401 -> "GitHub rejected the token (401 Unauthorized). Check token validity."
                    403 -> "GitHub API rate limit or missing token scopes (403 Forbidden)."
                    else -> "GitHub authentication failed (HTTP ${userResp.code()})."
                }
                error(errMsg)
            }
            val user = userResp.body() ?: error("GitHub returned an empty user profile.")
            val targetRepo = repoName.trim().ifBlank { "NOVA-EARNING-AI" }

            prefsStore.saveTokenAndConnection(
                plainToken = cleanToken,
                ownerLogin = user.login,
                repoName = targetRepo,
                isPrivateRepo = isPrivate,
            )

            val repoResp = api.getRepository(authHeader(cleanToken), user.login, targetRepo)
            val repo = if (repoResp.isSuccessful) repoResp.body() else null
            ConnectionStatus.Connected(user = user, repo = repo)
        }
    }

    suspend fun createPrivateRepository(
        repoName: String,
        isPrivate: Boolean,
    ): Result<GitHubRepo> = withContext(Dispatchers.IO) {
        runCatching {
            val token = prefsStore.getDecryptedToken()
                ?: error("Connect your GitHub account before creating a repository.")
            val targetRepo = repoName.trim().ifBlank { "NOVA-EARNING-AI" }

            val response = api.createRepository(
                authHeader = authHeader(token),
                request = CreateRepoRequest(
                    name = targetRepo,
                    description = "NOVA EARNING AI Android Jetpack Compose app with automated GitHub Actions APK build & release pipeline.",
                    private = isPrivate,
                    autoInit = true,
                ),
            )

            if (!response.isSuccessful) {
                val msg = when (response.code()) {
                    422 -> "Repository '$targetRepo' already exists or name is invalid."
                    401, 403 -> "Token lacks 'repo' creation permission (HTTP ${response.code()})."
                    else -> "Failed to create repository (HTTP ${response.code()})."
                }
                error(msg)
            }

            val created = response.body() ?: error("Empty repository response from GitHub.")
            prefsStore.updateRepoSettings(created.name, created.private)
            created
        }
    }

    suspend fun syncRepository(
        owner: String,
        repoName: String,
        selectedRunId: Long? = null,
    ): Result<RepoSyncSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val token = prefsStore.getDecryptedToken()
                ?: error("No saved GitHub token found. Connect GitHub in Repo & Push.")
            val header = authHeader(token)

            val userResp = api.getCurrentUser(header)
            if (!userResp.isSuccessful) error("GitHub session expired or invalid (HTTP ${userResp.code()}).")
            val user = userResp.body() ?: error("Empty user response.")
            val resolvedOwner = owner.ifBlank { user.login }

            val repoResp = api.getRepository(header, resolvedOwner, repoName)
            val repo = if (repoResp.isSuccessful) repoResp.body() else null

            if (repo == null) {
                val timestamp = currentUtcLabel()
                prefsStore.updateSyncTimestamp(timestamp)
                return@runCatching RepoSyncSnapshot(
                    user = user,
                    repo = null,
                    latestCommit = null,
                    workflowRuns = emptyList(),
                    selectedRunJobs = emptyList(),
                    selectedRunArtifacts = emptyList(),
                    releases = emptyList(),
                    rawLogs = "",
                    failureDiagnosis = null,
                    syncedTimestamp = timestamp,
                )
            }

            val commitsResp = api.getCommits(header, resolvedOwner, repo.name)
            val latestCommit = if (commitsResp.isSuccessful) {
                commitsResp.body()?.firstOrNull()
            } else {
                null
            }

            val runsResp = api.getWorkflowRuns(header, resolvedOwner, repo.name)
            val runs = if (runsResp.isSuccessful) {
                runsResp.body()?.workflowRuns.orEmpty()
            } else {
                emptyList()
            }

            val targetRun = runs.firstOrNull { it.id == selectedRunId } ?: runs.firstOrNull()

            var jobs = emptyList<WorkflowJob>()
            var artifacts = emptyList<WorkflowArtifact>()
            var rawLogs = ""
            var diagnosis: FailureDiagnosis? = null

            if (targetRun != null) {
                val jobsResp = api.getWorkflowJobs(header, resolvedOwner, repo.name, targetRun.id)
                if (jobsResp.isSuccessful) {
                    jobs = jobsResp.body()?.jobs.orEmpty()
                }

                val artifactsResp = api.getRunArtifacts(header, resolvedOwner, repo.name, targetRun.id)
                if (artifactsResp.isSuccessful) {
                    artifacts = artifactsResp.body()?.artifacts.orEmpty()
                }

                if (targetRun.conclusion == "failure") {
                    val failedJob = jobs.firstOrNull { it.conclusion == "failure" } ?: jobs.firstOrNull()
                    if (failedJob != null) {
                        val logsResp = api.getJobLogs(header, resolvedOwner, repo.name, failedJob.id)
                        if (logsResp.isSuccessful) {
                            rawLogs = logsResp.body()?.string().orEmpty()
                            diagnosis = BuildFailureAnalyzer.analyze(rawLogs)
                        }
                    }
                } else if (targetRun.conclusion == "success") {
                    prefsStore.resetRetryCount()
                }
            }

            val releasesResp = api.getReleases(header, resolvedOwner, repo.name)
            val releases = if (releasesResp.isSuccessful) {
                releasesResp.body().orEmpty()
            } else {
                emptyList()
            }

            val timestamp = currentUtcLabel()
            prefsStore.updateSyncTimestamp(timestamp)

            RepoSyncSnapshot(
                user = user,
                repo = repo,
                latestCommit = latestCommit,
                workflowRuns = runs,
                selectedRunJobs = jobs,
                selectedRunArtifacts = artifacts,
                releases = releases,
                rawLogs = rawLogs,
                failureDiagnosis = diagnosis,
                syncedTimestamp = timestamp,
            )
        }
    }

    suspend fun fetchLogsForRun(
        owner: String,
        repoName: String,
        run: WorkflowRun,
    ): Result<Pair<String, FailureDiagnosis?>> = withContext(Dispatchers.IO) {
        runCatching {
            val token = prefsStore.getDecryptedToken() ?: error("GitHub token missing.")
            val header = authHeader(token)
            val jobsResp = api.getWorkflowJobs(header, owner, repoName, run.id)
            if (!jobsResp.isSuccessful) error("Unable to fetch jobs (HTTP ${jobsResp.code()}).")
            val jobs = jobsResp.body()?.jobs.orEmpty()
            val targetJob = jobs.firstOrNull { it.conclusion == "failure" } ?: jobs.firstOrNull()
                ?: error("No jobs found for workflow run #${run.runNumber}.")

            val logsResp = api.getJobLogs(header, owner, repoName, targetJob.id)
            if (!logsResp.isSuccessful) {
                error("Unable to download logs for job '${targetJob.name}' (HTTP ${logsResp.code()}).")
            }
            val logs = logsResp.body()?.string().orEmpty()
            val diagnosis = if (run.conclusion == "failure") {
                BuildFailureAnalyzer.analyze(logs)
            } else {
                null
            }
            logs to diagnosis
        }
    }

    suspend fun pushTemplates(
        owner: String,
        repoName: String,
        branch: String,
        templates: List<RepoTemplateFile>,
        commitMessage: String,
    ): Result<List<PushFileResult>> = withContext(Dispatchers.IO) {
        runCatching {
            val token = prefsStore.getDecryptedToken()
                ?: error("Connect your GitHub account first.")
            val header = authHeader(token)

            templates.map { template ->
                try {
                    val existingResp = api.getFileContent(header, owner, repoName, template.path)
                    val existingSha = if (existingResp.isSuccessful) existingResp.body()?.sha else null
                    val encoded = Base64.encodeToString(
                        template.content.toByteArray(Charsets.UTF_8),
                        Base64.NO_WRAP,
                    )
                    val putResp = api.putFileContent(
                        authHeader = header,
                        owner = owner,
                        repo = repoName,
                        path = template.path,
                        request = PutFileRequest(
                            message = commitMessage.ifBlank { "chore: update ${template.path}" },
                            content = encoded,
                            branch = branch.ifBlank { "main" },
                            sha = existingSha,
                        ),
                    )
                    if (putResp.isSuccessful) {
                        PushFileResult(
                            path = template.path,
                            success = true,
                            commitSha = putResp.body()?.commit?.sha?.take(7),
                        )
                    } else {
                        PushFileResult(
                            path = template.path,
                            success = false,
                            errorMessage = "HTTP ${putResp.code()}",
                        )
                    }
                } catch (e: Exception) {
                    PushFileResult(
                        path = template.path,
                        success = false,
                        errorMessage = e.message ?: "Push failed",
                    )
                }
            }
        }
    }

    suspend fun triggerApkWorkflow(
        owner: String,
        repoName: String,
        branch: String,
        buildType: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val token = prefsStore.getDecryptedToken() ?: error("Connect GitHub first.")
            val response = api.dispatchWorkflow(
                authHeader = authHeader(token),
                owner = owner,
                repo = repoName,
                workflowFile = "build-apk.yml",
                request = DispatchWorkflowRequest(
                    ref = branch.ifBlank { "main" },
                    inputs = mapOf(
                        "build_type" to buildType,
                        "publish_release" to (buildType == "release").toString(),
                    ),
                ),
            )
            if (!response.isSuccessful) {
                val msg = when (response.code()) {
                    404 -> "Workflow '.github/workflows/build-apk.yml' not found in '$owner/$repoName'. Push the workflow file first."
                    403 -> "Token needs 'workflow' permission to trigger GitHub Actions."
                    else -> "Dispatch failed (HTTP ${response.code()})."
                }
                error(msg)
            }
        }
    }

    suspend fun rerunFailedJobs(
        owner: String,
        repoName: String,
        runId: Long,
        maxRetries: Int = 3,
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val token = prefsStore.getDecryptedToken() ?: error("Connect GitHub first.")
            val nextRetry = prefsStore.incrementRetryCount()
            if (nextRetry > maxRetries) {
                error("Automatic retry limit ($maxRetries) reached. Apply the code fix before retrying.")
            }
            val resp = api.rerunFailedJobs(
                authHeader = authHeader(token),
                owner = owner,
                repo = repoName,
                runId = runId,
            )
            if (!resp.isSuccessful) {
                error("Unable to rerun failed jobs (HTTP ${resp.code()}).")
            }
            nextRetry
        }
    }

    suspend fun disconnect() = withContext(Dispatchers.IO) {
        prefsStore.clearConnection()
    }

    private fun currentUtcLabel(): String {
        val sdf = SimpleDateFormat("MMM dd, HH:mm:ss", Locale.US)
        return sdf.format(Date())
    }
}
