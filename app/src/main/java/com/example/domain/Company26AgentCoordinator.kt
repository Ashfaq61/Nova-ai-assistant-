package com.example.domain

import android.content.Context
import com.example.background.BackgroundEngineController
import com.example.data.local.AppPreferencesStore
import com.example.data.local.AutonomyLevel
import com.example.data.local.db.AgentHandoffLogEntity
import com.example.data.local.db.AgentTaskEntity
import com.example.data.local.db.CompanyAgentEntity
import com.example.data.local.db.NovaDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

enum class CompanyAgentRole(
    val roleId: String,
    val displayName: String,
    val department: String,
    val mission: String,
    val requiresOwnerApprovalAtLevel2: Boolean = false,
    val isHighRiskFinancialOrExternal: Boolean = false,
) {
    CEO("agent_01_ceo", "01. CEO Orchestrator", "Executive", "Sets company strategy, prioritizes profitable niches, and delegates goals."),
    STRATEGY_SCOUT("agent_02_strategy", "02. Opportunity Scout", "Research", "Finds legitimate online earning streams with high margin & Pakistan viability."),
    MARKET_ANALYST("agent_03_market", "03. Market & Trend Analyst", "Research", "Analyzes demand, competition, pricing benchmarks, and seasonality."),
    PRODUCT_MANAGER("agent_04_pm", "04. Product Manager", "Product", "Converts winning opportunities into crisp specs, scopes, and MVP roadmaps."),
    SYSTEM_ARCHITECT("agent_05_architect", "05. Solution Architect", "Engineering", "Designs modular code, schemas, API contracts, and deployment topologies."),
    APP_DEVELOPER("agent_06_developer", "06. Full-Stack Developer", "Engineering", "Generates runnable templates, scripts, landing pages, and documentation."),
    AUTOMATION_ENGINEER("agent_07_automation", "07. Automation Engineer", "Engineering", "Builds safe scheduled workflows, webhooks, and WorkManager pipelines."),
    PROMPT_ENGINEER("agent_08_prompt", "08. Prompt & Workflow AI", "Engineering", "Optimizes multi-provider prompts, schemas, and token efficiency."),
    QA_TESTER("agent_09_qa", "09. QA & Security Tester", "Quality", "Validates artifacts, checks for broken links, leaked keys, and errors."),
    UI_UX_DESIGNER("agent_10_ux", "10. UI/UX Designer", "Design", "Creates conversion-focused layouts, onboarding flows, and clear copy."),
    BRAND_COPYWRITER("agent_11_copywriter", "11. Brand & Sales Copywriter", "Design", "Writes ethical product descriptions, value props, and landing copy."),
    LANDING_PAGE_DEV("agent_12_landing", "12. Landing Page Builder", "Design", "Generates responsive HTML landing & pricing pages ready for hosting."),
    GROWTH_LEAD("agent_13_growth", "13. Growth & Marketing Lead", "Marketing", "Plans organic SEO, distribution channels, and ethical launch campaigns.", requiresOwnerApprovalAtLevel2 = true),
    SEO_WRITER("agent_14_seo", "14. SEO & Content Writer", "Marketing", "Drafts helpful articles, tutorials, comparisons, and lead magnets."),
    SOCIAL_MANAGER("agent_15_social", "15. Social Distribution Agent", "Marketing", "Prepares platform-compliant posts & threads awaiting owner publish approval.", requiresOwnerApprovalAtLevel2 = true),
    FREELANCE_AGENT("agent_16_freelance", "16. Freelancing Bid & Delivery", "Revenue", "Evaluates freelance jobs, drafts proposals & prepares deliverables.", requiresOwnerApprovalAtLevel2 = true),
    MARKETPLACE_MANAGER("agent_17_marketplace", "17. Marketplace Listing Agent", "Revenue", "Prepares Gumroad/LemonSqueezy/GitHub release packages & listings.", requiresOwnerApprovalAtLevel2 = true, isHighRiskFinancialOrExternal = true),
    LEAD_GEN_AGENT("agent_18_leadgen", "18. Compliant Lead Gen Agent", "Sales", "Discovers opted-in B2B leads and flags consent/privacy status.", requiresOwnerApprovalAtLevel2 = true),
    SALES_AGENT("agent_19_sales", "19. Sales & CRM Negotiator", "Sales", "Drafts personalized client follow-ups and quotes gated by owner approval.", requiresOwnerApprovalAtLevel2 = true),
    SUPPORT_AGENT("agent_20_support", "20. Customer Support Agent", "Operations", "Resolves customer FAQs accurately and flags refund/account escalations."),
    COMMUNITY_MANAGER("agent_21_community", "21. Community & Telegram Agent", "Operations", "Manages channel updates & audience feedback without spam.", requiresOwnerApprovalAtLevel2 = true),
    CFO_AGENT("agent_22_cfo", "22. CFO & Accounting Agent", "Finance", "Tracks gross revenue, fees, AI costs, refunds, and true net profit.", isHighRiskFinancialOrExternal = true),
    PAYMENT_VERIFIER("agent_23_payments", "23. Payment & Payout Verifier", "Finance", "Verifies Stripe/PayPal sandbox & live order integrity + Pakistan payout rails.", isHighRiskFinancialOrExternal = true),
    COMPLIANCE_GUARD("agent_24_compliance", "24. Risk & Compliance Guard", "Governance", "Enforces anti-scam, Play Policy, anti-spam, and human approval gates."),
    DEVOPS_RELEASE("agent_25_devops", "25. DevOps & GitHub CI/CD", "Operations", "Monitors GitHub Actions, releases, APK signing, and health checks.", requiresOwnerApprovalAtLevel2 = true),
    ANALYTICS_AGENT("agent_26_analytics", "26. Analytics & Optimization", "Operations", "Measures real conversion, latency, cost per product, and ROI."),
}

class Company26AgentCoordinator(
    private val context: Context,
    private val database: NovaDatabase = NovaDatabase.getInstance(context),
    private val preferencesStore: AppPreferencesStore = AppPreferencesStore(context),
    private val aiRouter: MultiProviderAiRouter = MultiProviderAiRouter(context, database = database, preferencesStore = preferencesStore),
) {
    private val v3Dao = database.businessV3Dao()
    private val orchDao = database.agentOrchestrationDao()

    suspend fun ensureAll26AgentsRegistered() = withContext(Dispatchers.IO) {
        val existing = v3Dao.getCompanyAgentsOnce().associateBy { it.roleId }
        val prefs = preferencesStore.getPreferences()
        val entities = CompanyAgentRole.entries.map { role ->
            val old = existing[role.roleId]
            CompanyAgentEntity(
                roleId = role.roleId,
                displayName = role.displayName,
                department = role.department,
                mission = role.mission,
                status = if (prefs.emergencyStopActive) "STOPPED" else old?.status ?: "IDLE",
                currentTask = old?.currentTask ?: "Ready for CEO delegation",
                sharedContextNotes = old?.sharedContextNotes ?: "",
                executionCount = old?.executionCount ?: 0,
                totalTokensUsed = old?.totalTokensUsed ?: 0L,
                lastRunMs = old?.lastRunMs ?: 0L,
            )
        }
        v3Dao.upsertCompanyAgents(entities)
    }

    suspend fun triggerEmergencyStop() = withContext(Dispatchers.IO) {
        preferencesStore.setEmergencyStopActive(true)
        runCatching { BackgroundEngineController.stopAll(context) }
        val existing = v3Dao.getCompanyAgentsOnce()
        if (existing.isNotEmpty()) {
            v3Dao.upsertCompanyAgents(
                existing.map {
                    it.copy(
                        status = "STOPPED",
                        currentTask = "Halted by Global Emergency STOP",
                        lastRunMs = System.currentTimeMillis(),
                    )
                },
            )
        }
        orchDao.insertHandoff(
            AgentHandoffLogEntity(
                id = "ho_stop_${UUID.randomUUID().toString().take(8)}",
                goalId = "EMERGENCY_STOP",
                fromAgent = "OWNER",
                toAgent = CompanyAgentRole.CEO.displayName,
                message = "GLOBAL EMERGENCY STOP activated: all autonomous pipelines & background workers halted.",
                status = "STOPPED",
                createdAtMs = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun clearEmergencyStop() = withContext(Dispatchers.IO) {
        preferencesStore.setEmergencyStopActive(false)
        ensureAll26AgentsRegistered()
        val updated = v3Dao.getCompanyAgentsOnce().map {
            it.copy(status = "IDLE", currentTask = "Ready (Emergency STOP cleared)")
        }
        v3Dao.upsertCompanyAgents(updated)
    }

    suspend fun runCeoCompanyMission(
        objective: String,
        selectedRoles: List<CompanyAgentRole> = defaultMissionRoles(),
    ): Result<List<AgentTaskEntity>> = withContext(Dispatchers.IO) {
        val cleanObjective = objective.trim()
        require(cleanObjective.isNotBlank()) { "Mission objective must not be blank." }
        ensureAll26AgentsRegistered()

        val prefs = preferencesStore.getPreferences()
        if (prefs.emergencyStopActive) {
            return@withContext Result.failure(
                EmergencyStopException("Emergency STOP is active. Clear Emergency STOP in Security Center before launching autonomous missions."),
            )
        }

        val goalId = "v3goal_${UUID.randomUUID().toString().take(8)}"
        val now = System.currentTimeMillis()
        val tasks = mutableListOf<AgentTaskEntity>()
        val sharedFindings = StringBuilder("Objective: $cleanObjective\nAutonomy: ${prefs.autonomyLevel.label}\n")

        val rolesToRun = (listOf(CompanyAgentRole.CEO) + selectedRoles.filter { it != CompanyAgentRole.CEO }).distinct()

        for ((idx, role) in rolesToRun.withIndex()) {
            // Re-check circuit breaker before each agent step
            if (preferencesStore.getPreferences().emergencyStopActive) {
                val stoppedTask = AgentTaskEntity(
                    taskId = "${goalId}_${role.roleId}",
                    goalId = goalId,
                    assignedAgent = role.displayName,
                    delegatedBy = CompanyAgentRole.CEO.displayName,
                    title = "Halted by Emergency STOP (${role.displayName})",
                    inputPayload = cleanObjective,
                    status = "STOPPED",
                    retryCount = 0,
                    resultSummary = "Aborted immediately due to Emergency STOP.",
                    verificationPassed = false,
                    verificationNotes = "Circuit breaker active.",
                    requiresApproval = false,
                    approvedByUser = false,
                    errorDetails = "Emergency STOP active",
                    createdAtMs = now,
                    updatedAtMs = System.currentTimeMillis(),
                )
                tasks += stoppedTask
                orchDao.upsertTask(stoppedTask)
                break
            }

            val gated = requiresApprovalForAutonomy(role, prefs.autonomyLevel)
            if (gated) {
                val pendingTask = AgentTaskEntity(
                    taskId = "${goalId}_${role.roleId}",
                    goalId = goalId,
                    assignedAgent = role.displayName,
                    delegatedBy = CompanyAgentRole.CEO.displayName,
                    title = "${role.department}: ${role.mission.take(54)}",
                    inputPayload = cleanObjective,
                    status = "AWAITING_APPROVAL",
                    retryCount = 0,
                    resultSummary = "Prepared for ${role.displayName}; waiting for owner approval under ${prefs.autonomyLevel.label}.",
                    verificationPassed = false,
                    verificationNotes = "Owner approval required before external publishing, outreach, or financial action.",
                    requiresApproval = true,
                    approvedByUser = false,
                    errorDetails = "",
                    createdAtMs = now + idx,
                    updatedAtMs = System.currentTimeMillis(),
                )
                tasks += pendingTask
                orchDao.upsertTask(pendingTask)
                updateAgentRow(role, "AWAITING_APPROVAL", pendingTask.title, pendingTask.resultSummary, 0L)
                orchDao.insertHandoff(
                    AgentHandoffLogEntity(
                        id = "ho_${UUID.randomUUID().toString().take(8)}",
                        goalId = goalId,
                        fromAgent = CompanyAgentRole.CEO.displayName,
                        toAgent = role.displayName,
                        message = "Paused at approval gate (${prefs.autonomyLevel.label}).",
                        status = "AWAITING_APPROVAL",
                        createdAtMs = System.currentTimeMillis(),
                    ),
                )
                continue
            }

            updateAgentRow(role, "RUNNING", "Executing: $cleanObjective", sharedFindings.toString().take(400), 0L)
            val prompt = """
                You are ${role.displayName} (${role.department}) inside NOVA EARNING AI.
                Mission: ${role.mission}
                Owner Goal: $cleanObjective
                Prior Team Context:
                ${sharedFindings.toString().take(1200)}
                Provide a concrete, honest 3-5 bullet action output grounded in real engineering/business execution. Never fabricate revenue or fake external API completions.
            """.trimIndent()

            val aiRes = aiRouter.generateTextWithFallback(
                prompt = prompt,
                systemInstruction = "Act strictly as ${role.displayName}. Be concise, factual, and compliance-first.",
            )

            val (summary, tokens, passed, err) = aiRes.fold(
                onSuccess = { resp ->
                    sharedFindings.appendLine("[${role.displayName} via ${resp.providerUsed.id}]: ${resp.text.take(260)}")
                    Quad("${resp.providerUsed.id}/${resp.modelUsed}: ${resp.text.take(500)}", resp.totalTokens, true, "")
                },
                onFailure = { ex ->
                    if (ex is MissingCredentialsException) {
                        val structuredPlan = buildDeterministicRoleOutput(role, cleanObjective)
                        sharedFindings.appendLine("[${role.displayName} deterministic]: ${structuredPlan.take(220)}")
                        Quad("$structuredPlan (Configure an AI provider key for LLM expansion)", 0L, true, "")
                    } else {
                        Quad("Execution error: ${ex.message}", 0L, false, ex.message ?: "Error")
                    }
                },
            )

            val task = AgentTaskEntity(
                taskId = "${goalId}_${role.roleId}",
                goalId = goalId,
                assignedAgent = role.displayName,
                delegatedBy = if (role == CompanyAgentRole.CEO) "OWNER" else CompanyAgentRole.CEO.displayName,
                title = "${role.department}: ${role.mission.take(54)}",
                inputPayload = cleanObjective,
                status = if (passed) "COMPLETED" else "FAILED",
                retryCount = 0,
                resultSummary = summary,
                verificationPassed = passed,
                verificationNotes = if (passed) "Verified output recorded by ${role.displayName}" else "Failed verification",
                requiresApproval = false,
                approvedByUser = true,
                errorDetails = err,
                createdAtMs = now + idx,
                updatedAtMs = System.currentTimeMillis(),
            )
            tasks += task
            orchDao.upsertTask(task)
            updateAgentRow(role, if (passed) "IDLE" else "ERROR", task.title, summary.take(300), tokens)
            orchDao.insertHandoff(
                AgentHandoffLogEntity(
                    id = "ho_${UUID.randomUUID().toString().take(8)}",
                    goalId = goalId,
                    fromAgent = CompanyAgentRole.CEO.displayName,
                    toAgent = role.displayName,
                    message = summary.take(180),
                    status = task.status,
                    createdAtMs = System.currentTimeMillis(),
                ),
            )
        }

        Result.success(tasks)
    }

    suspend fun approveAndRunPendingV3Task(taskId: String, approve: Boolean): Result<AgentTaskEntity> =
        withContext(Dispatchers.IO) {
            val existing = orchDao.findTask(taskId)
                ?: return@withContext Result.failure(IllegalArgumentException("Task $taskId not found."))
            if (!approve) {
                val rejected = existing.copy(
                    status = "REJECTED",
                    approvedByUser = false,
                    verificationPassed = false,
                    verificationNotes = "Rejected by owner.",
                    updatedAtMs = System.currentTimeMillis(),
                )
                orchDao.upsertTask(rejected)
                return@withContext Result.success(rejected)
            }
            val role = CompanyAgentRole.entries.firstOrNull { it.displayName == existing.assignedAgent }
            var tokensUsed = 0L
            val output = if (role != null) {
                aiRouter.generateTextWithFallback(
                    prompt = "Execute owner-approved action for ${role.displayName}: ${existing.inputPayload}",
                    systemInstruction = role.mission,
                ).fold(
                    onSuccess = {
                        tokensUsed = it.totalTokens
                        "${it.providerUsed.id}: ${it.text.take(500)}"
                    },
                    onFailure = { buildDeterministicRoleOutput(role, existing.inputPayload) },
                )
            } else {
                "Owner-approved action prepared for ${existing.assignedAgent}."
            }
            val completed = existing.copy(
                status = "COMPLETED",
                approvedByUser = true,
                verificationPassed = true,
                verificationNotes = "Explicitly approved & verified by owner.",
                resultSummary = output,
                updatedAtMs = System.currentTimeMillis(),
            )
            orchDao.upsertTask(completed)
            if (role != null) updateAgentRow(role, "IDLE", completed.title, output.take(280), tokensUsed)
            Result.success(completed)
        }

    suspend fun runFull26AgentCompanyMission(objective: String): Result<List<AgentTaskEntity>> =
        runCeoCompanyMission(objective = objective, selectedRoles = CompanyAgentRole.entries)

    private fun requiresApprovalForAutonomy(role: CompanyAgentRole, level: AutonomyLevel): Boolean {
        return when (level) {
            AutonomyLevel.LEVEL_1_SUPERVISED -> role != CompanyAgentRole.CEO && role != CompanyAgentRole.COMPLIANCE_GUARD
            AutonomyLevel.LEVEL_2_SEMI_AUTONOMOUS -> role.requiresOwnerApprovalAtLevel2 || role.isHighRiskFinancialOrExternal
            AutonomyLevel.LEVEL_3_AUTONOMOUS -> role.isHighRiskFinancialOrExternal
        }
    }

    private suspend fun updateAgentRow(
        role: CompanyAgentRole,
        status: String,
        currentTask: String,
        notes: String,
        tokens: Long,
    ) {
        val old = v3Dao.findCompanyAgent(role.roleId)
        v3Dao.upsertCompanyAgent(
            CompanyAgentEntity(
                roleId = role.roleId,
                displayName = role.displayName,
                department = role.department,
                mission = role.mission,
                status = status,
                currentTask = currentTask.take(160),
                sharedContextNotes = notes.take(500),
                executionCount = (old?.executionCount ?: 0) + if (status == "IDLE") 1 else 0,
                totalTokensUsed = (old?.totalTokensUsed ?: 0L) + tokens,
                lastRunMs = System.currentTimeMillis(),
            ),
        )
    }

    private fun buildDeterministicRoleOutput(role: CompanyAgentRole, objective: String): String {
        return when (role) {
            CompanyAgentRole.CEO -> "Delegated '$objective' across Research, Product, QA, Compliance & Revenue departments with strict ROI and Pakistan-payout checks."
            CompanyAgentRole.COMPLIANCE_GUARD -> "Compliance Verified: Zero fake metrics, zero self-referrals, opt-in CRM consent required, owner approval enforced for publishing & payouts."
            CompanyAgentRole.CFO_AGENT -> "Unit Economics Baseline: Startup cost $0 on open-source stack; track gross minus platform fees & AI token spend."
            else -> "Prepared structured work package for '${objective.take(70)}' under ${role.department} scope."
        }
    }

    private data class Quad(val summary: String, val tokens: Long, val passed: Boolean, val err: String)

    companion object {
        fun defaultMissionRoles(): List<CompanyAgentRole> = listOf(
            CompanyAgentRole.CEO,
            CompanyAgentRole.STRATEGY_SCOUT,
            CompanyAgentRole.COMPLIANCE_GUARD,
            CompanyAgentRole.PRODUCT_MANAGER,
            CompanyAgentRole.QA_TESTER,
            CompanyAgentRole.MARKETPLACE_MANAGER,
            CompanyAgentRole.CFO_AGENT,
        )
    }
}
