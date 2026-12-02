package com.example.data.remote

import android.content.Context
import com.example.data.local.GitHubPreferencesStore
import com.example.data.local.ResearchCredentialsStore
import com.example.data.local.db.GitHubRepoDiscoveryEntity
import com.example.data.local.db.HuggingFaceModelEntity
import com.example.data.local.db.NovaDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class CuratedRepoSpec(
    val fullName: String,
    val displayName: String,
    val roleInNova: String,
    val compatibilityNotes: String,
    val defaultStatus: String,
)

data class CuratedHfModelSpec(
    val modelId: String,
    val taskCategory: String,
    val hardwareTier: String,
    val recommendedUse: String,
)

class GitHubAndHuggingFaceExplorerService(
    context: Context,
    private val database: NovaDatabase = NovaDatabase.getInstance(context),
    private val githubPrefs: GitHubPreferencesStore = GitHubPreferencesStore(context),
    private val credentialsStore: ResearchCredentialsStore = ResearchCredentialsStore(context),
    private val httpClient: OkHttpClient = defaultHttpClient,
    private val githubApiBaseUrl: String = "https://api.github.com",
    private val hfApiBaseUrl: String = "https://huggingface.co",
) {
    private val dao = database.businessV3Dao()

    suspend fun ensureCuratedCatalogSeeded() = withContext(Dispatchers.IO) {
        val existingRepos = dao.getGitHubReposOnce().associateBy { it.fullName }
        val repoSeeds = CURATED_REPOS.mapNotNull { spec ->
            if (existingRepos.containsKey(spec.fullName)) {
                null
            } else {
                GitHubRepoDiscoveryEntity(
                    fullName = spec.fullName,
                    displayName = spec.displayName,
                    roleInNova = spec.roleInNova,
                    description = "Catalog entry ready — tap Sync Live to inspect GitHub metadata, stars, license & latest release.",
                    stars = 0,
                    forks = 0,
                    licenseName = "Pending Live Inspect",
                    defaultBranch = "main",
                    latestReleaseTag = "",
                    htmlUrl = "https://github.com/${spec.fullName}",
                    language = "",
                    securityNotes = "Always review repository license, maintainers, and dependency CVEs before backend deployment.",
                    compatibilityNotes = spec.compatibilityNotes,
                    integrationStatus = spec.defaultStatus,
                    lastSyncedMs = 0L,
                )
            }
        }
        if (repoSeeds.isNotEmpty()) dao.upsertGitHubRepos(repoSeeds)

        val existingModels = dao.getHuggingFaceModelsOnce().associateBy { it.modelId }
        val modelSeeds = CURATED_HF_MODELS.mapNotNull { spec ->
            if (existingModels.containsKey(spec.modelId)) {
                null
            } else {
                HuggingFaceModelEntity(
                    modelId = spec.modelId,
                    taskCategory = spec.taskCategory,
                    downloads = 0L,
                    likes = 0,
                    licenseName = "Pending Live Inspect",
                    inferenceReady = false,
                    hardwareTier = spec.hardwareTier,
                    recommendedUse = spec.recommendedUse,
                    evaluationNotes = "Tap Sync Hugging Face to retrieve real downloads, likes, license & inference readiness.",
                    lastSyncedMs = 0L,
                )
            }
        }
        if (modelSeeds.isNotEmpty()) dao.upsertHuggingFaceModels(modelSeeds)
    }

    suspend fun syncCuratedAndTrendingGitHubRepos(searchQuery: String = "ai agent framework"): Result<List<GitHubRepoDiscoveryEntity>> =
        withContext(Dispatchers.IO) {
            ensureCuratedCatalogSeeded()
            val token = runCatching { githubPrefs.getDecryptedToken() }.getOrNull()
            val synced = mutableListOf<GitHubRepoDiscoveryEntity>()
            val errors = mutableListOf<String>()

            for (spec in CURATED_REPOS) {
                val res = fetchSingleGitHubRepo(spec.fullName, spec, token)
                res.fold(
                    onSuccess = { synced += it },
                    onFailure = { err -> errors += "${spec.fullName}: ${err.message}" },
                )
            }

            if (searchQuery.isNotBlank()) {
                val searchRes = searchGitHubRepositories(searchQuery, token, limit = 6)
                searchRes.onSuccess { found ->
                    found.forEach { repo ->
                        if (synced.none { it.fullName.equals(repo.fullName, ignoreCase = true) }) {
                            synced += repo
                        }
                    }
                }.onFailure { err ->
                    errors += "Search: ${err.message}"
                }
            }

            if (synced.isNotEmpty()) {
                dao.upsertGitHubRepos(synced)
                Result.success(synced)
            } else {
                Result.failure(
                    IllegalStateException("GitHub API sync failed: ${errors.take(3).joinToString("; ")}"),
                )
            }
        }

    suspend fun inspectSingleGitHubRepo(fullName: String): Result<GitHubRepoDiscoveryEntity> =
        withContext(Dispatchers.IO) {
            val clean = fullName.trim().removePrefix("https://github.com/").trim('/')
            require(clean.contains('/')) { "Repository must be in owner/repo format." }
            val token = runCatching { githubPrefs.getDecryptedToken() }.getOrNull()
            val spec = CURATED_REPOS.firstOrNull { it.fullName.equals(clean, ignoreCase = true) }
            val res = fetchSingleGitHubRepo(clean, spec, token)
            res.onSuccess { dao.upsertGitHubRepo(it) }
        }

    suspend fun syncCuratedAndTrendingHfModels(searchQuery: String = "qwen3 coder"): Result<List<HuggingFaceModelEntity>> =
        withContext(Dispatchers.IO) {
            ensureCuratedCatalogSeeded()
            val token = runCatching { credentialsStore.getHuggingFaceToken() }.getOrNull()
            val synced = mutableListOf<HuggingFaceModelEntity>()
            val errors = mutableListOf<String>()

            for (spec in CURATED_HF_MODELS) {
                fetchSingleHfModel(spec.modelId, spec, token).fold(
                    onSuccess = { synced += it },
                    onFailure = { err -> errors += "${spec.modelId}: ${err.message}" },
                )
            }

            if (searchQuery.isNotBlank()) {
                searchHfModels(searchQuery, token, limit = 8).onSuccess { found ->
                    found.forEach { item ->
                        if (synced.none { it.modelId.equals(item.modelId, ignoreCase = true) }) {
                            synced += item
                        }
                    }
                }.onFailure { err ->
                    errors += "Search: ${err.message}"
                }
            }

            if (synced.isNotEmpty()) {
                dao.upsertHuggingFaceModels(synced)
                Result.success(synced)
            } else {
                Result.failure(
                    IllegalStateException("Hugging Face Hub sync failed: ${errors.take(3).joinToString("; ")}"),
                )
            }
        }

    private fun fetchSingleGitHubRepo(
        fullName: String,
        curatedSpec: CuratedRepoSpec?,
        token: String?,
    ): Result<GitHubRepoDiscoveryEntity> = runCatching {
        val repoUrl = "${githubApiBaseUrl.trimEnd('/')}/repos/$fullName"
        val req = Request.Builder().url(repoUrl).apply {
            header("Accept", "application/vnd.github+json")
            header("User-Agent", "NOVA-EARNING-ULTIMATE-V3")
            if (!token.isNullOrBlank()) header("Authorization", "Bearer $token")
        }.build()

        val root = httpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("HTTP ${resp.code}: ${body.take(120)}")
            JSONObject(body)
        }

        val releaseTag = runCatching {
            val relUrl = "${githubApiBaseUrl.trimEnd('/')}/repos/$fullName/releases/latest"
            val relReq = Request.Builder().url(relUrl).apply {
                header("Accept", "application/vnd.github+json")
                header("User-Agent", "NOVA-EARNING-ULTIMATE-V3")
                if (!token.isNullOrBlank()) header("Authorization", "Bearer $token")
            }.build()
            httpClient.newCall(relReq).execute().use { r ->
                if (r.isSuccessful) JSONObject(r.body?.string().orEmpty()).optString("tag_name") else ""
            }
        }.getOrDefault("")

        val license = root.optJSONObject("license")?.optString("spdx_id")
            ?.takeIf { it.isNotBlank() && it != "NOASSERTION" } ?: "Check repo LICENSE"
        val stars = root.optInt("stargazers_count", 0)
        val forks = root.optInt("forks_count", 0)
        val lang = root.optString("language", "Mixed").ifBlank { "Mixed" }
        val desc = root.optString("description", "").ifBlank { "No description provided on GitHub." }

        val securityNote = buildString {
            append("License: $license. ")
            if (root.optBoolean("archived", false)) append("WARNING: Repository is archived. ")
            append("Open issues: ${root.optInt("open_issues_count", 0)}. Verify code before server deployment.")
        }

        GitHubRepoDiscoveryEntity(
            fullName = root.optString("full_name", fullName),
            displayName = curatedSpec?.displayName ?: root.optString("name", fullName),
            roleInNova = curatedSpec?.roleInNova ?: "Trending Discovery ($lang)",
            description = desc,
            stars = stars,
            forks = forks,
            licenseName = license,
            defaultBranch = root.optString("default_branch", "main"),
            latestReleaseTag = releaseTag.ifBlank { "No release tag" },
            htmlUrl = root.optString("html_url", "https://github.com/$fullName"),
            language = lang,
            securityNotes = securityNote,
            compatibilityNotes = curatedSpec?.compatibilityNotes
                ?: "Evaluated via GitHub REST API. Native Android uses Kotlin/REST adapters; Python/Node servers run via external Docker/backend.",
            integrationStatus = if (curatedSpec != null) "EVALUATED_LIVE" else "TRENDING_DISCOVERED",
            lastSyncedMs = System.currentTimeMillis(),
        )
    }

    private fun searchGitHubRepositories(query: String, token: String?, limit: Int): Result<List<GitHubRepoDiscoveryEntity>> =
        runCatching {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = "${githubApiBaseUrl.trimEnd('/')}/search/repositories?q=$encoded&sort=stars&order=desc&per_page=$limit"
            val req = Request.Builder().url(url).apply {
                header("Accept", "application/vnd.github+json")
                header("User-Agent", "NOVA-EARNING-ULTIMATE-V3")
                if (!token.isNullOrBlank()) header("Authorization", "Bearer $token")
            }.build()
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val items = JSONObject(raw).optJSONArray("items") ?: JSONArray()
                buildList {
                    for (i in 0 until items.length()) {
                        val obj = items.optJSONObject(i) ?: continue
                        val full = obj.optString("full_name")
                        if (full.isBlank()) continue
                        add(
                            GitHubRepoDiscoveryEntity(
                                fullName = full,
                                displayName = obj.optString("name", full),
                                roleInNova = "GitHub Search ($query)",
                                description = obj.optString("description", "").ifBlank { "GitHub AI/tool repository" },
                                stars = obj.optInt("stargazers_count", 0),
                                forks = obj.optInt("forks_count", 0),
                                licenseName = obj.optJSONObject("license")?.optString("spdx_id") ?: "See repo",
                                defaultBranch = obj.optString("default_branch", "main"),
                                latestReleaseTag = "",
                                htmlUrl = obj.optString("html_url", "https://github.com/$full"),
                                language = obj.optString("language", "Mixed"),
                                securityNotes = "Discovered via live GitHub Search API. Audit before use.",
                                compatibilityNotes = "Inspect README & dependencies for Android or backend worker compatibility.",
                                integrationStatus = "TRENDING_DISCOVERED",
                                lastSyncedMs = System.currentTimeMillis(),
                            ),
                        )
                    }
                }
            }
        }

    private fun fetchSingleHfModel(
        modelId: String,
        spec: CuratedHfModelSpec?,
        token: String?,
    ): Result<HuggingFaceModelEntity> = runCatching {
        val url = "${hfApiBaseUrl.trimEnd('/')}/api/models/$modelId?$HF_EXPAND_QUERY"
        val req = Request.Builder().url(url).apply {
            header("User-Agent", "NOVA-EARNING-ULTIMATE-V3")
            if (!token.isNullOrBlank()) header("Authorization", "Bearer $token")
        }.build()

        val root = httpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("HTTP ${resp.code}: ${raw.take(120)}")
            JSONObject(raw)
        }
        parseHfModelJson(root, spec)
    }

    private fun searchHfModels(query: String, token: String?, limit: Int): Result<List<HuggingFaceModelEntity>> =
        runCatching {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = "${hfApiBaseUrl.trimEnd('/')}/api/models?search=$encoded&sort=downloads&direction=-1&limit=$limit&$HF_EXPAND_QUERY"
            val req = Request.Builder().url(url).apply {
                header("User-Agent", "NOVA-EARNING-ULTIMATE-V3")
                if (!token.isNullOrBlank()) header("Authorization", "Bearer $token")
            }.build()
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        if (obj.optString("id").isNotBlank()) add(parseHfModelJson(obj, null))
                    }
                }
            }
        }

    private fun parseHfModelJson(root: JSONObject, spec: CuratedHfModelSpec?): HuggingFaceModelEntity {
        val id = root.optString("id", root.optString("modelId"))
        val tagsArr = root.optJSONArray("tags") ?: JSONArray()
        val tags = buildList { for (i in 0 until tagsArr.length()) add(tagsArr.optString(i)) }
        val license = tags.firstOrNull { it.startsWith("license:") }?.removePrefix("license:") ?: "Check model card"
        val pipelineTag = root.optString("pipeline_tag", spec?.taskCategory ?: "text-generation").ifBlank { "text-generation" }
        val downloads = root.optLong("downloads", 0L)
        val likes = root.optInt("likes", 0)
        val gatedRaw = root.opt("gated")
        val isGated = (gatedRaw as? Boolean == true) ||
            (gatedRaw is String && gatedRaw.isNotBlank() && !gatedRaw.equals("false", ignoreCase = true))
        val disabled = root.optBoolean("disabled", false)
        val inferenceVal = root.optString("inference", "")
        val mappingObj = root.optJSONObject("inferenceProviderMapping")
        val liveProviders = buildList {
            if (mappingObj != null) {
                val keys = mappingObj.keys()
                while (keys.hasNext()) {
                    val providerName = keys.next()
                    val status = mappingObj.optJSONObject(providerName)?.optString("status").orEmpty()
                    if (status.equals("live", ignoreCase = true)) add(providerName)
                }
            }
        }
        val hasWarmInference = inferenceVal.equals("warm", ignoreCase = true) ||
            inferenceVal.equals("yes", ignoreCase = true) ||
            liveProviders.isNotEmpty()
        val inferenceReady = !disabled && !isGated && hasWarmInference

        val hardwareTier = spec?.hardwareTier ?: when {
            id.contains("0.6B", true) || id.contains("1B", true) || id.contains("4b", true) || id.contains("small", true) ->
                "On-Device / Edge / Low-Cost API"
            id.contains("70B", true) || id.contains("R1", true) || id.contains("32B", true) ->
                "Cloud API / Server GPU"
            else -> "Cloud Inference API / Quantized Server"
        }

        val providerNote = if (liveProviders.isEmpty()) "none" else liveProviders.joinToString(",")
        return HuggingFaceModelEntity(
            modelId = id,
            taskCategory = spec?.taskCategory ?: pipelineTag,
            downloads = downloads,
            likes = likes,
            licenseName = license,
            inferenceReady = inferenceReady,
            hardwareTier = hardwareTier,
            recommendedUse = spec?.recommendedUse ?: "Task: $pipelineTag. Select in AI Settings or run via OpenRouter/HF Router.",
            evaluationNotes = "Live HF Hub: $downloads downloads, $likes likes, license=$license, gated=${gatedRaw ?: false}, inference=${inferenceVal.ifBlank { "unhosted" }}, liveProviders=$providerNote.",
            lastSyncedMs = System.currentTimeMillis(),
        )
    }

    companion object {
        val CURATED_REPOS = listOf(
            CuratedRepoSpec(
                fullName = "crewaiinc/crewai",
                displayName = "CrewAI",
                roleInNova = "Multi-agent role & hierarchical crew patterns",
                compatibilityNotes = "Adapted into NOVA's native Kotlin 26-Agent Coordinator (full Python runtime requires backend server).",
                defaultStatus = "ADAPTED_PATTERN",
            ),
            CuratedRepoSpec(
                fullName = "paperclipai/paperclip",
                displayName = "Paperclip AI",
                roleInNova = "Autonomous AI Company Org Chart & Agent Operations",
                compatibilityNotes = "Company org-chart governance & budget-cap patterns integrated into NOVA Company Command Center.",
                defaultStatus = "ADAPTED_PATTERN",
            ),
            CuratedRepoSpec(
                fullName = "browser-use/browser-use",
                displayName = "Browser-Use",
                roleInNova = "Safe Browser Automation & DOM Extraction Concepts",
                compatibilityNotes = "Mobile domain-allowlisted WebView + auth/CAPTCHA pause guard implemented natively on Android.",
                defaultStatus = "ANDROID_ALLOWLIST_ADAPTED",
            ),
            CuratedRepoSpec(
                fullName = "langgenius/dify",
                displayName = "Dify",
                roleInNova = "LLM Workflow Studio & RAG Pipeline Architecture",
                compatibilityNotes = "Workflow orchestration & memory context architecture mirrored; full Docker deployment optional external host.",
                defaultStatus = "WORKFLOW_REFERENCE",
            ),
            CuratedRepoSpec(
                fullName = "All-Hands-AI/OpenHands",
                displayName = "OpenHands",
                roleInNova = "Autonomous Coding, QA & Product Build Pipelines",
                compatibilityNotes = "Inspired NOVA Product Factory's spec -> code artifact -> validation QA stages on-device.",
                defaultStatus = "FACTORY_PATTERN",
            ),
            CuratedRepoSpec(
                fullName = "pydantic/pydantic-ai",
                displayName = "Pydantic AI",
                roleInNova = "Type-safe Structured Agent Outputs & Validation",
                compatibilityNotes = "Strict typed schemas & completion validation guards enforced in NOVA DAOs & MultiProviderAiRouter.",
                defaultStatus = "SCHEMA_GUARD_ADAPTED",
            ),
            CuratedRepoSpec(
                fullName = "langfuse/langfuse",
                displayName = "Langfuse",
                roleInNova = "Agent Observability, Token Cost & Latency Telemetry",
                compatibilityNotes = "Token usage, latency & USD spend limits logged per AI provider inside Room v3 telemetry tables.",
                defaultStatus = "TELEMETRY_ADAPTED",
            ),
            CuratedRepoSpec(
                fullName = "shubhamsaboo/awesome-llm-apps",
                displayName = "Awesome LLM Apps",
                roleInNova = "Production Multi-Agent App Blueprints & Templates",
                compatibilityNotes = "Reference templates for SEO, CRM, support & product blueprints curated inside Opportunity Discovery.",
                defaultStatus = "BLUEPRINT_SOURCE",
            ),
            CuratedRepoSpec(
                fullName = "microsoft/skills",
                displayName = "Microsoft Skills",
                roleInNova = "Reusable Agent Skill Definitions & Tool Contracts",
                compatibilityNotes = "Structured modular tool contracts implemented in NOVA Tool Marketplace & Agent Orchestrator.",
                defaultStatus = "SKILL_CONTRACT_ADAPTED",
            ),
        )

        val CURATED_HF_MODELS = listOf(
            CuratedHfModelSpec("Qwen/Qwen2.5-Coder-32B-Instruct", "Coding / Product Factory", "Cloud API / OpenRouter", "Primary coding & HTML/Kotlin/Python product generator."),
            CuratedHfModelSpec("deepseek-ai/DeepSeek-R1", "Deep Reasoning & Strategy", "Cloud API / DeepSeek", "CEO/CFO opportunity scoring, margin math & architecture critique."),
            CuratedHfModelSpec("google/gemma-3-4b-it", "Lightweight / Edge Chat", "Mobile / Compact GPU", "Fast summaries, Urdu/English drafts & QA classification."),
            CuratedHfModelSpec("Qwen/Qwen3-Embedding-0.6B", "Embeddings & Semantic Search", "Edge / Small Server", "Opportunity deduplication & support FAQ matching."),
            CuratedHfModelSpec("mistralai/Mistral-Small-24B-Instruct-2501", "General & Sales Copy", "Cloud Inference API", "Proposals, client CRM replies, and landing page copy."),
            CuratedHfModelSpec("openai/gpt-oss-20b", "Open-Weight Reasoning", "Cloud API / Local vLLM", "Apache-licensed general reasoning fallback candidate."),
            CuratedHfModelSpec("Systran/faster-whisper-small", "Speech-to-Text (STT)", "Edge / Backend Worker", "Audio transcription benchmark alongside Android SpeechRecognizer."),
        )

        private const val HF_EXPAND_QUERY =
            "expand[]=inference&expand[]=inferenceProviderMapping&expand[]=downloads&expand[]=likes&expand[]=tags&expand[]=pipeline_tag&expand[]=gated&expand[]=disabled"

        private val defaultHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(25, TimeUnit.SECONDS)
                .build()
        }
    }
}
