package com.example.domain

import android.content.Context
import android.graphics.Bitmap
import com.example.data.local.AppPreferencesStore
import com.example.data.local.PreferredAiLanguage
import com.example.data.local.db.AgentHandoffLogEntity
import com.example.data.local.db.AgentTaskEntity
import com.example.data.local.db.AiMemoryEntity
import com.example.data.local.db.ChatMessageEntity
import com.example.data.local.db.NovaDatabase
import com.example.data.model.ApprovalStatus
import com.example.data.model.AutonomousTaskItem
import com.example.data.model.TaskPriority
import com.example.data.model.WorkTaskStatus
import com.example.data.repository.ResearchFirestoreRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

enum class NovaAgentRole(val displayName: String, val responsibility: String) {
    SUPERVISOR_COORDINATOR("Supervisor Coordinator", "Plans goals, delegates subtasks, and enforces verified completion."),
    WEB_RESEARCH_AGENT("Web & Earning Researcher", "Searches open remote/earning endpoints & checks terms."),
    TELEGRAM_INGESTION_AGENT("Telegram Ingestion Agent", "Collects configured Telegram channels and extracts links."),
    SCAM_VERIFIER_AGENT("Security & Scam Verifier", "Audits fees, payment proof, and Pakistan eligibility before saving."),
    TASK_EXECUTION_AGENT("Work Prep & Approval Agent", "Prepares compliant task checklists and gates sensitive mutations."),
}

class NovaChatAndAgentService(
    private val context: Context,
    private val database: NovaDatabase = NovaDatabase.getInstance(context),
    private val repository: ResearchFirestoreRepository = ResearchFirestoreRepository(context, database = database),
    private val preferencesStore: AppPreferencesStore = AppPreferencesStore(context),
    private val aiGateway: NovaAiGateway = NovaAiGateway(context),
    private val multiRouter: MultiProviderAiRouter = MultiProviderAiRouter(
        context = context,
        database = database,
        preferencesStore = preferencesStore,
        geminiGateway = aiGateway,
    ),
    private val orchestrator: AutonomousCycleOrchestrator = AutonomousCycleOrchestrator(
        context = context,
        repository = repository,
    ),
) {
    suspend fun sendChatMessage(
        userText: String,
        threadId: String = DEFAULT_THREAD_ID,
        attachedImage: Bitmap? = null,
    ): Result<ChatMessageEntity> = withContext(Dispatchers.IO) {
        val cleanText = userText.trim()
        require(cleanText.isNotBlank() || attachedImage != null) { "Message cannot be empty." }

        val prefs = preferencesStore.getPreferences()
        val language = prefs.aiLanguage
        val now = System.currentTimeMillis()

        val userEntity = ChatMessageEntity(
            id = "msg_u_${UUID.randomUUID().toString().take(12)}",
            threadId = threadId,
            role = "USER",
            content = cleanText.ifBlank { "[Attached image for analysis]" },
            language = language.name,
            toolUsed = if (attachedImage != null) "VISION_ATTACHMENT" else "",
            requiresApproval = false,
            approvalStatus = "NONE",
            proposedActionJson = "",
            createdAtMs = now,
        )
        database.chatMessageDao().upsertMessage(userEntity)

        if (prefs.autoSaveMemories) {
            maybeExtractExplicitMemory(cleanText, now)
        }

        // Check if message requests a state-mutating action -> require explicit user approval first.
        val sensitiveProposal = detectSensitiveActionProposal(cleanText, language)
        if (sensitiveProposal != null) {
            val proposalMsg = ChatMessageEntity(
                id = "msg_a_${UUID.randomUUID().toString().take(12)}",
                threadId = threadId,
                role = "ASSISTANT",
                content = sensitiveProposal.first,
                language = language.name,
                toolUsed = "APPROVAL_GATE",
                requiresApproval = true,
                approvalStatus = "PENDING_APPROVAL",
                proposedActionJson = sensitiveProposal.second.toString(),
                createdAtMs = System.currentTimeMillis(),
            )
            database.chatMessageDao().upsertMessage(proposalMsg)
            return@withContext Result.success(proposalMsg)
        }

        val liveContextSummary = buildLiveAppContextSummary()
        val activeMemories = database.aiMemoryDao().getActiveMemoriesOnce()
            .take(15)
            .joinToString("\n") { "- [${it.category}] ${it.memoryKey}: ${it.memoryValue}" }

        val recentHistory = database.chatMessageDao().observeThreadOnceCompat(threadId)
            .takeLast(8)
            .joinToString("\n") { "${it.role}: ${it.content.take(400)}" }

        val systemInstruction = """
            You are NOVA EARNING AI Assistant inside an Android production app.
            ${language.promptInstruction}
            STRICT HONESTY POLICY:
            - Never invent fake earnings, fake API results, or false approvals.
            - Base answers strictly on the LIVE APP STATE & MEMORIES provided below.
            - Never advise bypassing platform anti-cheat, captchas, or KYC rules.

            ACTIVE USER MEMORIES:
            ${activeMemories.ifBlank { "None saved yet." }}

            LIVE APP & DATABASE SNAPSHOT:
            $liveContextSummary
        """.trimIndent()

        val prompt = buildString {
            if (recentHistory.isNotBlank()) {
                appendLine("Recent conversation:")
                appendLine(recentHistory)
                appendLine()
            }
            appendLine("Current user message: ${cleanText.ifBlank { "Analyze the attached image carefully." }}")
        }

        var usedToolLabel = if (attachedImage != null) "MULTIMODAL_VISION" else "CHAT_WITH_MEMORY"
        val aiResult: Result<String> = if (attachedImage != null) {
            aiGateway.generateWithImage(
                bitmap = attachedImage,
                prompt = "$systemInstruction\n\n$prompt",
                responseMimeType = null,
            )
        } else {
            multiRouter.generateTextWithFallback(
                prompt = prompt,
                systemInstruction = systemInstruction,
                bypassEmergencyStop = true,
            ).map { resp ->
                usedToolLabel = "AI:${resp.providerUsed.id}"
                resp.text
            }
        }

        return@withContext aiResult.fold(
            onSuccess = { reply ->
                val assistantEntity = ChatMessageEntity(
                    id = "msg_a_${UUID.randomUUID().toString().take(12)}",
                    threadId = threadId,
                    role = "ASSISTANT",
                    content = reply.trim(),
                    language = language.name,
                    toolUsed = usedToolLabel,
                    requiresApproval = false,
                    approvalStatus = "NONE",
                    proposedActionJson = "",
                    createdAtMs = System.currentTimeMillis(),
                )
                database.chatMessageDao().upsertMessage(assistantEntity)
                Result.success(assistantEntity)
            },
            onFailure = { err ->
                val isMissingCreds = err is MissingCredentialsException
                val honestMsg = ChatMessageEntity(
                    id = "msg_err_${UUID.randomUUID().toString().take(12)}",
                    threadId = threadId,
                    role = "SYSTEM",
                    content = if (isMissingCreds) {
                        "${err.message}\n\nLive Local Snapshot:\n$liveContextSummary"
                    } else {
                        "AI request failed: ${err.message}"
                    },
                    language = language.name,
                    toolUsed = if (isMissingCreds) "CREDENTIALS_REQUIRED" else "ERROR",
                    requiresApproval = false,
                    approvalStatus = "NONE",
                    proposedActionJson = "",
                    createdAtMs = System.currentTimeMillis(),
                )
                database.chatMessageDao().upsertMessage(honestMsg)
                Result.failure(err)
            },
        )
    }

    suspend fun resolveChatApproval(messageId: String, approve: Boolean): Result<String> =
        withContext(Dispatchers.IO) {
            val msg = database.chatMessageDao().findById(messageId)
                ?: return@withContext Result.failure(IllegalArgumentException("Chat approval item not found."))
            if (!approve) {
                database.chatMessageDao().upsertMessage(
                    msg.copy(approvalStatus = "REJECTED"),
                )
                return@withContext Result.success("Action cancelled by user approval gate.")
            }

            val json = runCatching { JSONObject(msg.proposedActionJson) }.getOrNull()
            val actionType = json?.optString("action").orEmpty()
            database.chatMessageDao().upsertMessage(msg.copy(approvalStatus = "APPROVED"))

            val outcomeNote = when (actionType) {
                "RUN_RESEARCH_CYCLE" -> {
                    val focus = json?.optString("focus").orEmpty()
                    orchestrator.executeCycle(
                        cyclePhase = "CHAT_APPROVED_RESEARCH",
                        customFocus = focus,
                    ).fold(
                        onSuccess = { log ->
                            "Approved & completed: saved ${log.newPlatformsCount} new platforms, processed ${log.telegramPostsProcessed} Telegram posts."
                        },
                        onFailure = { err ->
                            "Approved cycle encountered error: ${err.message}"
                        },
                    )
                }

                "RUN_MULTI_AGENT_GOAL" -> {
                    val goal = json?.optString("goal").orEmpty().ifBlank { "Discover & verify remote earning leads" }
                    runMultiAgentGoal(goal = goal, approveSensitiveActions = true).fold(
                        onSuccess = { tasks ->
                            val completed = tasks.count { it.verificationPassed }
                            "Multi-agent workflow finished: $completed/${tasks.size} tasks verified."
                        },
                        onFailure = { err ->
                            "Multi-agent workflow error: ${err.message}"
                        },
                    )
                }

                "CLEAR_CHAT_THREAD" -> {
                    database.chatMessageDao().clearThread(msg.threadId)
                    return@withContext Result.success("Cleared chat history after confirmation.")
                }

                else -> "Action marked approved."
            }

            val followUp = ChatMessageEntity(
                id = "msg_sys_${UUID.randomUUID().toString().take(12)}",
                threadId = msg.threadId,
                role = "SYSTEM",
                content = outcomeNote,
                language = msg.language,
                toolUsed = actionType,
                requiresApproval = false,
                approvalStatus = "NONE",
                proposedActionJson = "",
                createdAtMs = System.currentTimeMillis(),
            )
            database.chatMessageDao().upsertMessage(followUp)
            Result.success(outcomeNote)
        }

    suspend fun runMultiAgentGoal(
        goal: String,
        approveSensitiveActions: Boolean = false,
    ): Result<List<AgentTaskEntity>> = withContext(Dispatchers.IO) {
        val cleanGoal = goal.trim()
        require(cleanGoal.isNotBlank()) { "Goal must not be empty." }
        val goalId = "goal_${UUID.randomUUID().toString().take(8)}"
        val now = System.currentTimeMillis()
        val dao = database.agentOrchestrationDao()

        suspend fun logHandoff(from: NovaAgentRole, to: NovaAgentRole, msg: String, status: String = "HANDED_OFF") {
            dao.insertHandoff(
                AgentHandoffLogEntity(
                    id = "ho_${UUID.randomUUID().toString().take(10)}",
                    goalId = goalId,
                    fromAgent = from.displayName,
                    toAgent = to.displayName,
                    message = msg,
                    status = status,
                    createdAtMs = System.currentTimeMillis(),
                ),
            )
        }

        val t1Id = "${goalId}_research"
        val t2Id = "${goalId}_telegram"
        val t3Id = "${goalId}_verify"
        val t4Id = "${goalId}_prep"

        val initialTasks = listOf(
            AgentTaskEntity(
                taskId = t1Id,
                goalId = goalId,
                assignedAgent = NovaAgentRole.WEB_RESEARCH_AGENT.displayName,
                delegatedBy = NovaAgentRole.SUPERVISOR_COORDINATOR.displayName,
                title = "Search Live Open Endpoints ($cleanGoal)",
                inputPayload = cleanGoal,
                status = "QUEUED",
                retryCount = 0,
                resultSummary = "",
                verificationPassed = false,
                verificationNotes = "",
                requiresApproval = false,
                approvedByUser = true,
                errorDetails = "",
                createdAtMs = now,
                updatedAtMs = now,
            ),
            AgentTaskEntity(
                taskId = t2Id,
                goalId = goalId,
                assignedAgent = NovaAgentRole.TELEGRAM_INGESTION_AGENT.displayName,
                delegatedBy = NovaAgentRole.SUPERVISOR_COORDINATOR.displayName,
                title = "Inspect Configured Telegram Channels",
                inputPayload = cleanGoal,
                status = "QUEUED",
                retryCount = 0,
                resultSummary = "",
                verificationPassed = false,
                verificationNotes = "",
                requiresApproval = false,
                approvedByUser = true,
                errorDetails = "",
                createdAtMs = now,
                updatedAtMs = now,
            ),
            AgentTaskEntity(
                taskId = t3Id,
                goalId = goalId,
                assignedAgent = NovaAgentRole.SCAM_VERIFIER_AGENT.displayName,
                delegatedBy = NovaAgentRole.WEB_RESEARCH_AGENT.displayName,
                title = "Verify Legitimacy & Persist to Registry",
                inputPayload = cleanGoal,
                status = if (approveSensitiveActions) "QUEUED" else "AWAITING_APPROVAL",
                retryCount = 0,
                resultSummary = "",
                verificationPassed = false,
                verificationNotes = if (approveSensitiveActions) "" else "Waiting for user approval before modifying platform registry.",
                requiresApproval = true,
                approvedByUser = approveSensitiveActions,
                errorDetails = "",
                createdAtMs = now,
                updatedAtMs = now,
            ),
            AgentTaskEntity(
                taskId = t4Id,
                goalId = goalId,
                assignedAgent = NovaAgentRole.TASK_EXECUTION_AGENT.displayName,
                delegatedBy = NovaAgentRole.SCAM_VERIFIER_AGENT.displayName,
                title = "Queue Verified Work Checklists",
                inputPayload = cleanGoal,
                status = "QUEUED",
                retryCount = 0,
                resultSummary = "",
                verificationPassed = false,
                verificationNotes = "",
                requiresApproval = false,
                approvedByUser = true,
                errorDetails = "",
                createdAtMs = now,
                updatedAtMs = now,
            ),
        )
        dao.upsertTasks(initialTasks)
        logHandoff(
            NovaAgentRole.SUPERVISOR_COORDINATOR,
            NovaAgentRole.WEB_RESEARCH_AGENT,
            "Decomposed goal '$cleanGoal' into 4 verifiable subtasks.",
        )

        // Execute Task 1 with up to 2 automatic retries on transient errors
        val t1Final = executeWithRetries(initialTasks[0], dao) {
            val internet = com.example.data.remote.InternetResearchService()
            val gCreds = runCatching { com.example.data.local.ResearchCredentialsStore(context).getGoogleSearchCredentials() }.getOrNull()
            val sources = internet.searchInternetOpportunitiesDetailed(
                queries = listOf(cleanGoal),
                googleApiKey = gCreds?.first,
                googleSearchCx = gCreds?.second,
            )
            val jobsOk = sources.attempts.count { it.error.isBlank() }
            val ok = jobsOk > 0 || sources.discoveries.isNotEmpty()
            Triple(
                ok,
                "Searched public feeds: ${sources.discoveries.size} leads, $jobsOk APIs OK, ${sources.errors.size} errors.",
                sources.errors.joinToString("; "),
            )
        }

        logHandoff(
            NovaAgentRole.WEB_RESEARCH_AGENT,
            NovaAgentRole.TELEGRAM_INGESTION_AGENT,
            "Web sweep complete (${t1Final.resultSummary}). Handing off to Telegram Ingestion Agent.",
        )

        val t2Final = executeWithRetries(initialTasks[1], dao) {
            val sources = database.telegramDao().getSourcesOnce()
            Triple(
                true,
                "Audited ${sources.size} configured Telegram channel(s); ${database.telegramDao().getPostsOnce().size} cached post(s) indexed.",
                "",
            )
        }

        val t3Final = if (!approveSensitiveActions) {
            logHandoff(
                NovaAgentRole.SCAM_VERIFIER_AGENT,
                NovaAgentRole.SUPERVISOR_COORDINATOR,
                "Paused at approval gate before writing discoveries to platform_registry.",
                status = "AWAITING_APPROVAL",
            )
            initialTasks[2]
        } else {
            executeTask3VerificationAndPersist(initialTasks[2], dao, cleanGoal)
        }

        val t4Final = if (!t3Final.verificationPassed) {
            val blocked = initialTasks[3].copy(
                status = "WAITING_ON_UPSTREAM",
                verificationPassed = false,
                verificationNotes = "Deferred until registry verification task ($t3Id) passes.",
                updatedAtMs = System.currentTimeMillis(),
            )
            dao.upsertTask(blocked)
            blocked
        } else {
            executeTask4QueuePrep(initialTasks[3], dao)
        }

        return@withContext Result.success(listOf(t1Final, t2Final, t3Final, t4Final))
    }

    suspend fun approveAndExecuteAgentTask(taskId: String, approve: Boolean): Result<AgentTaskEntity> =
        withContext(Dispatchers.IO) {
            val dao = database.agentOrchestrationDao()
            val task = dao.findTask(taskId)
                ?: return@withContext Result.failure(IllegalArgumentException("Agent task not found."))
            if (!approve) {
                val rejected = task.copy(
                    status = "REJECTED",
                    approvedByUser = false,
                    verificationPassed = false,
                    verificationNotes = "Rejected by user.",
                    updatedAtMs = System.currentTimeMillis(),
                )
                dao.upsertTask(rejected)
                return@withContext Result.success(rejected)
            }

            val approvedTask = task.copy(approvedByUser = true, status = "QUEUED", updatedAtMs = System.currentTimeMillis())
            dao.upsertTask(approvedTask)
            val result = if (task.assignedAgent == NovaAgentRole.SCAM_VERIFIER_AGENT.displayName) {
                executeTask3VerificationAndPersist(approvedTask, dao, approvedTask.inputPayload)
            } else {
                executeTask4QueuePrep(approvedTask, dao)
            }
            Result.success(result)
        }

    suspend fun retryAgentTask(taskId: String): Result<AgentTaskEntity> = withContext(Dispatchers.IO) {
        val dao = database.agentOrchestrationDao()
        val task = dao.findTask(taskId)
            ?: return@withContext Result.failure(IllegalArgumentException("Agent task not found."))
        val updated = when (task.assignedAgent) {
            NovaAgentRole.SCAM_VERIFIER_AGENT.displayName ->
                executeTask3VerificationAndPersist(task.copy(approvedByUser = true), dao, task.inputPayload)
            NovaAgentRole.TASK_EXECUTION_AGENT.displayName ->
                executeTask4QueuePrep(task, dao)
            else -> executeWithRetries(task, dao) {
                val internet = com.example.data.remote.InternetResearchService()
                val gCreds = runCatching { com.example.data.local.ResearchCredentialsStore(context).getGoogleSearchCredentials() }.getOrNull()
                val res = internet.searchInternetOpportunitiesDetailed(
                    queries = listOf(task.inputPayload.ifBlank { "remote microtask" }),
                    googleApiKey = gCreds?.first,
                    googleSearchCx = gCreds?.second,
                )
                val jobsOk = res.attempts.count { it.error.isBlank() }
                Triple(jobsOk > 0 || res.discoveries.isNotEmpty(), "${res.discoveries.size} findings.", res.errors.joinToString("; "))
            }
        }
        Result.success(updated)
    }

    private suspend fun executeTask3VerificationAndPersist(
        task: AgentTaskEntity,
        dao: com.example.data.local.db.AgentOrchestrationDao,
        goalFocus: String,
    ): AgentTaskEntity {
        return executeWithRetries(task, dao) {
            val cycleResult = orchestrator.executeCycle(
                cyclePhase = "AGENT_VERIFIED_CYCLE",
                customFocus = goalFocus,
            )
            cycleResult.fold(
                onSuccess = { log ->
                    Triple(
                        true,
                        "Cycle verified & saved: ${log.newPlatformsCount} new platforms, ${log.rejectedScamsCount} high-risk rejected, ${log.telegramPostsProcessed} Telegram posts.",
                        log.errorNotes,
                    )
                },
                onFailure = { err ->
                    Triple(false, "Cycle failed verification.", err.message ?: "Unknown cycle error")
                },
            )
        }
    }

    private suspend fun executeTask4QueuePrep(
        task: AgentTaskEntity,
        dao: com.example.data.local.db.AgentOrchestrationDao,
    ): AgentTaskEntity {
        return executeWithRetries(task, dao) {
            val approvedPlatforms = database.platformDao().getAllPlatformsOnce()
                .filter { it.approvalStatus == ApprovalStatus.APPROVED.name }
            var created = 0
            approvedPlatforms.take(2).forEach { entity ->
                val taskId = "agent_prep_${entity.platformId}"
                if (database.workTaskDao().findById(taskId) == null) {
                    repository.createWorkTask(
                        AutonomousTaskItem(
                            id = taskId,
                            platformId = entity.platformId,
                            platformName = entity.platformName,
                            taskTitle = "Verify onboarding checklist for ${entity.platformName}",
                            taskType = "AGENT_PREP",
                            priority = TaskPriority.MEDIUM.name,
                            taskInstructions = "Verify Pakistan eligibility, payout threshold (${entity.minimumWithdrawal}), and registration requirements.",
                            status = WorkTaskStatus.READY.name,
                        ),
                    )
                    created++
                }
            }
            Triple(
                true,
                "Prepared $created new checklist task(s) across ${approvedPlatforms.size} approved platforms.",
                "",
            )
        }
    }

    private suspend fun executeWithRetries(
        task: AgentTaskEntity,
        dao: com.example.data.local.db.AgentOrchestrationDao,
        block: suspend () -> Triple<Boolean, String, String>,
    ): AgentTaskEntity {
        var current = task.copy(status = "RUNNING", updatedAtMs = System.currentTimeMillis())
        dao.upsertTask(current)

        val maxAttempts = 2
        var lastErr = ""
        for (attempt in 1..maxAttempts) {
            val (passed, summary, err) = runCatching { block() }.getOrElse { ex ->
                Triple(false, "Execution threw exception", ex.message ?: "Unknown error")
            }
            if (passed) {
                val done = current.copy(
                    status = "COMPLETED",
                    resultSummary = summary,
                    verificationPassed = true,
                    verificationNotes = "Verified output on attempt $attempt/$maxAttempts.",
                    errorDetails = err,
                    updatedAtMs = System.currentTimeMillis(),
                )
                dao.upsertTask(done)
                return done
            }
            lastErr = err.ifBlank { summary }
            current = current.copy(
                retryCount = current.retryCount + 1,
                errorDetails = lastErr,
                updatedAtMs = System.currentTimeMillis(),
            )
            dao.upsertTask(current)
        }

        val failed = current.copy(
            status = "FAILED",
            resultSummary = "Failed verification after $maxAttempts attempt(s).",
            verificationPassed = false,
            verificationNotes = "Strict completion guard blocked marking task completed without verified success.",
            errorDetails = lastErr,
            updatedAtMs = System.currentTimeMillis(),
        )
        dao.upsertTask(failed)
        return failed
    }

    private fun detectSensitiveActionProposal(text: String, language: PreferredAiLanguage): Pair<String, JSONObject>? {
        val lower = text.lowercase(Locale.US)
        return when {
            lower.contains("run research") || lower.contains("search now") || lower.contains("research chalao") -> {
                val promptMsg = when (language) {
                    PreferredAiLanguage.URDU -> "اس ایکشن کے لیے آپ کی منظوری درکار ہے: لائیو انٹرنیٹ اور ٹیلیگرام ریسرچ سائیکل چلائیں؟"
                    PreferredAiLanguage.ROMAN_URDU -> "Is action ke liye aapki approval zaroori hai: Live internet aur Telegram research cycle chalayein?"
                    PreferredAiLanguage.ENGLISH -> "Approval required before executing live action: Run full internet & Telegram research cycle now?"
                }
                promptMsg to JSONObject().put("action", "RUN_RESEARCH_CYCLE").put("focus", text)
            }

            lower.contains("run multi-agent") || lower.contains("start agents") || lower.contains("agent chalao") -> {
                val promptMsg = when (language) {
                    PreferredAiLanguage.URDU -> "ملٹی ایجنٹ ورک فلو شروع کرنے اور ویریفائیڈ پلیٹ فارمز محفوظ کرنے کی منظوری دیں۔"
                    PreferredAiLanguage.ROMAN_URDU -> "Multi-agent workflow chalane aur verified platforms save karne ki approval dein."
                    PreferredAiLanguage.ENGLISH -> "Approval required: Launch 4-agent coordinated workflow and persist verified discoveries?"
                }
                promptMsg to JSONObject().put("action", "RUN_MULTI_AGENT_GOAL").put("goal", text)
            }

            lower.contains("clear chat") || lower.contains("delete history") -> {
                "Approval required: Clear all messages in this persistent chat thread?" to
                    JSONObject().put("action", "CLEAR_CHAT_THREAD")
            }

            else -> null
        }
    }

    private suspend fun maybeExtractExplicitMemory(text: String, nowMs: Long) {
        val lower = text.lowercase(Locale.US)
        val triggers = listOf("remember that ", "remember ", "yaad rakho ", "my preference is ")
        val matched = triggers.firstOrNull { lower.contains(it) } ?: return
        val idx = lower.indexOf(matched)
        val fact = text.substring(idx + matched.length).trim()
        if (fact.length < 4) return

        val key = fact.take(40).replace(Regex("\\s+"), "_")
        database.aiMemoryDao().upsertMemory(
            AiMemoryEntity(
                id = "mem_${UUID.randomUUID().toString().take(10)}",
                category = "CHAT_MEMORY",
                memoryKey = key,
                memoryValue = fact.take(500),
                isPinned = false,
                isActive = true,
                source = "AUTO_CHAT",
                updatedAtMs = nowMs,
            ),
        )
    }

    private suspend fun buildLiveAppContextSummary(): String {
        val platforms = database.platformDao().getAllPlatformsOnce()
        val verifiedCount = platforms.count { it.approvalStatus == ApprovalStatus.APPROVED.name }
        val rejectedCount = platforms.count { it.approvalStatus == ApprovalStatus.REJECTED_SCAM.name }
        val tasks = database.workTaskDao().getTasksOnce()
        val completedTasks = tasks.count { it.status == WorkTaskStatus.COMPLETED.name }
        val totalEarned = tasks.sumOf { it.verifiedRewardUsd }
        val tgSources = database.telegramDao().getSourcesOnce()
        val installedTools = database.installedToolDao().getInstalledToolsOnce().count { it.installed }
        val aiStatus = aiGateway.getBackendStatus()

        return """
            - Platforms in DB: ${platforms.size} (Approved free: $verifiedCount, High-risk/rejected: $rejectedCount)
            - Top approved: ${platforms.filter { it.approvalStatus == ApprovalStatus.APPROVED.name }.take(5).joinToString { it.platformName }.ifBlank { "None yet" }}
            - Work Tasks: ${tasks.size} total, $completedTasks completed, Verified USD=$totalEarned
            - Telegram Channels: ${tgSources.size} configured
            - Installed Tools in Marketplace: $installedTools
            - AI Provider Mode: ${aiStatus.mode.label}
        """.trimIndent()
    }

    private suspend fun com.example.data.local.db.ChatMessageDao.observeThreadOnceCompat(threadId: String): List<ChatMessageEntity> =
        getAllMessagesOnce().filter { it.threadId == threadId }

    companion object {
        const val DEFAULT_THREAD_ID = "nova_main_thread"
    }
}
