package com.example.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class GitHubUser(
    val login: String,
    val id: Long,
    @Json(name = "avatar_url") val avatarUrl: String? = null,
    @Json(name = "html_url") val htmlUrl: String,
    val name: String? = null,
)

@JsonClass(generateAdapter = true)
data class GitHubRepo(
    val id: Long,
    val name: String,
    @Json(name = "full_name") val fullName: String,
    val private: Boolean,
    @Json(name = "html_url") val htmlUrl: String,
    val description: String? = null,
    @Json(name = "default_branch") val defaultBranch: String = "main",
    @Json(name = "updated_at") val updatedAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class CreateRepoRequest(
    val name: String,
    val description: String,
    val private: Boolean = true,
    @Json(name = "auto_init") val autoInit: Boolean = true,
)

@JsonClass(generateAdapter = true)
data class GitHubCommitWrapper(
    val sha: String,
    @Json(name = "html_url") val htmlUrl: String,
    val commit: GitHubCommitDetail,
)

@JsonClass(generateAdapter = true)
data class GitHubCommitDetail(
    val message: String,
    val author: GitHubAuthor?,
)

@JsonClass(generateAdapter = true)
data class GitHubAuthor(
    val name: String,
    val email: String? = null,
    val date: String? = null,
)

@JsonClass(generateAdapter = true)
data class WorkflowRunsResponse(
    @Json(name = "total_count") val totalCount: Int = 0,
    @Json(name = "workflow_runs") val workflowRuns: List<WorkflowRun> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class WorkflowRun(
    val id: Long,
    val name: String? = null,
    @Json(name = "run_number") val runNumber: Int = 0,
    val event: String? = null,
    val status: String? = null,
    val conclusion: String? = null,
    @Json(name = "head_branch") val headBranch: String? = null,
    @Json(name = "head_sha") val headSha: String? = null,
    @Json(name = "html_url") val htmlUrl: String,
    @Json(name = "created_at") val createdAt: String? = null,
    @Json(name = "updated_at") val updatedAt: String? = null,
    @Json(name = "run_attempt") val runAttempt: Int = 1,
)

@JsonClass(generateAdapter = true)
data class WorkflowJobsResponse(
    @Json(name = "total_count") val totalCount: Int = 0,
    val jobs: List<WorkflowJob> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class WorkflowJob(
    val id: Long,
    val name: String,
    val status: String? = null,
    val conclusion: String? = null,
    @Json(name = "started_at") val startedAt: String? = null,
    @Json(name = "completed_at") val completedAt: String? = null,
    val steps: List<WorkflowStep> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class WorkflowStep(
    val name: String,
    val status: String? = null,
    val conclusion: String? = null,
    val number: Int = 0,
)

@JsonClass(generateAdapter = true)
data class ArtifactsResponse(
    @Json(name = "total_count") val totalCount: Int = 0,
    val artifacts: List<WorkflowArtifact> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class WorkflowArtifact(
    val id: Long,
    val name: String,
    @Json(name = "size_in_bytes") val sizeInBytes: Long = 0L,
    @Json(name = "archive_download_url") val archiveDownloadUrl: String,
    val expired: Boolean = false,
    @Json(name = "created_at") val createdAt: String? = null,
    @Json(name = "expires_at") val expiresAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class GitHubRelease(
    val id: Long,
    @Json(name = "tag_name") val tagName: String,
    val name: String? = null,
    val body: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    @Json(name = "html_url") val htmlUrl: String,
    @Json(name = "published_at") val publishedAt: String? = null,
    @Json(name = "target_commitish") val targetCommitish: String? = null,
    val assets: List<ReleaseAsset> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class ReleaseAsset(
    val id: Long,
    val name: String,
    val size: Long = 0L,
    @Json(name = "download_count") val downloadCount: Int = 0,
    @Json(name = "browser_download_url") val browserDownloadUrl: String,
)

@JsonClass(generateAdapter = true)
data class DispatchWorkflowRequest(
    val ref: String = "main",
    val inputs: Map<String, String> = emptyMap(),
)

@JsonClass(generateAdapter = true)
data class GitHubContentFile(
    val name: String,
    val path: String,
    val sha: String,
    @Json(name = "html_url") val htmlUrl: String? = null,
)

@JsonClass(generateAdapter = true)
data class PutFileRequest(
    val message: String,
    val content: String,
    val branch: String = "main",
    val sha: String? = null,
)

@JsonClass(generateAdapter = true)
data class PutFileResponse(
    val content: GitHubContentFile? = null,
    val commit: PutCommitInfo? = null,
)

@JsonClass(generateAdapter = true)
data class PutCommitInfo(
    val sha: String? = null,
    @Json(name = "html_url") val htmlUrl: String? = null,
)
