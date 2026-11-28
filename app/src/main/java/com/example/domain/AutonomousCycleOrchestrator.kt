package com.example.domain

import android.content.Context
import com.example.data.model.ApprovalStatus
import com.example.data.model.AutonomousTaskItem
import com.example.data.model.EarningPlatform
import com.example.data.model.PlatformCategory
import com.example.data.model.ResearchCycleLog
import com.example.data.model.TaskExecutionMode
import com.example.data.model.WorkTaskStatus
import com.example.data.remote.InternetResearchService
import com.example.data.repository.ResearchFirestoreRepository
import com.example.worker.DailyResearchNotifier

class AutonomousCycleOrchestrator(
    private val context: Context,
    private val repository: ResearchFirestoreRepository,
    private val internetService: InternetResearchService = InternetResearchService(),
    private val aiEngine: NovaAiResearchEngine = NovaAiResearchEngine(),
) {
    suspend fun executeCycle(
        cyclePhase: String,
        customFocus: String = "",
        targetRegion: String = "Pakistan",
        onPhaseProgress: suspend (String) -> Unit = {},
    ): Result<ResearchCycleLog> {
        val errors = mutableListOf<String>()
        val queriesUsed = buildList {
            if (customFocus.isNotBlank()) add(customFocus)
            add("free AI model evaluation data labeling remote Pakistan 2026")
            add("free legitimate microtask freelance translation transcription websites")
        }

        val existingPlatforms = repository.getExistingPlatformsOnce().getOrElse {
            errors += "Firestore platforms read: ${it.message}"
            emptyList()
        }
        val existingNames = existingPlatforms.map { it.platformName.lowercase() }.toSet()
        val existingYoutubeUrls = repository.getExistingYouTubeUrlsOnce().getOrElse {
            errors += "Firestore YouTube read: ${it.message}"
            emptySet()
        }

        var newPlatformsAdded = 0L
        var freePlatformsCount = 0L
        var rejectedScamsCount = 0L
        var tasksCreatedCount = 0L

        // Step 1: Internet Search + Platform Analysis
        if (cyclePhase in setOf("MANUAL_RUN_NOW", "06:00_INTERNET_SEARCH", "08:00_PLATFORM_ANALYSIS")) {
            onPhaseProgress("Searching Reddit, Remotive, GitHub, Hugging Face & Web...")
            val (rawWeb, webErrors) = internetService.searchInternetOpportunities(queriesUsed)
            errors += webErrors

            if (rawWeb.isNotEmpty()) {
                onPhaseProgress("Evaluating ${rawWeb.size} live findings with Gemini AI...")
                val evalResult = aiEngine.evaluateDiscoveredSources(rawWeb, targetRegion, existingNames)
                evalResult.fold(
                    onSuccess = { evaluated ->
                        evaluated.forEach { platform ->
                            val isNew = !existingNames.contains(platform.platformName.lowercase())
                            repository.saveOrUpdatePlatform(platform).onSuccess { savedId ->
                                if (isNew) newPlatformsAdded++
                                if (platform.zeroJoiningFee && platform.noDepositRequired &&
                                    platform.approvalStatus == ApprovalStatus.APPROVED.name
                                ) {
                                    freePlatformsCount++
                                    if (createDefaultTaskForPlatform(savedId, platform)) {
                                        tasksCreatedCount++
                                    }
                                } else if (platform.approvalStatus == ApprovalStatus.REJECTED_SCAM.name) {
                                    rejectedScamsCount++
                                }
                            }.onFailure { err ->
                                errors += "Save ${platform.platformName}: ${err.message}"
                            }
                        }
                    },
                    onFailure = { err ->
                        errors += "Platform AI evaluation: ${err.message}"
                    },
                )
            }
        }

        // Step 2: Autonomous YouTube Research
        if (cyclePhase in setOf("MANUAL_RUN_NOW", "07:00_YOUTUBE_RESEARCH")) {
            onPhaseProgress("Searching YouTube tutorials, captions & claims...")
            val ytQueries = listOf(
                if (customFocus.isNotBlank()) "$customFocus free earning Pakistan" else "free online earning website Pakistan no investment 2026",
                "AI data annotation evaluation remote jobs tutorial",
            )
            val (rawVideos, ytErrors) = internetService.searchYouTubeOpportunities(ytQueries)
            errors += ytErrors

            val freshVideos = rawVideos.filterNot { existingYoutubeUrls.contains(it.videoUrl) }.take(4)
            freshVideos.forEach { rawVideo ->
                onPhaseProgress("Analyzing YouTube: ${rawVideo.title.take(36)}...")
                aiEngine.analyzeYouTubeVideo(rawVideo).fold(
                    onSuccess = { item ->
                        repository.saveYouTubeFinding(item).onFailure { err ->
                            errors += "Save YT ${rawVideo.videoId}: ${err.message}"
                        }
                    },
                    onFailure = { err ->
                        errors += "YouTube AI (${rawVideo.videoId}): ${err.message}"
                    },
                )
            }
        }

        // Step 3: Task Queue Check & Eligible Prep
        val currentPlatformsForTasks = repository.getExistingPlatformsOnce().getOrDefault(existingPlatforms)
        if (cyclePhase in setOf("09:00_TASK_CHECK", "ACTIVE_TASK_QUEUE")) {
            onPhaseProgress("Scanning approved platforms for safe tasks...")
            currentPlatformsForTasks.filter {
                it.zeroJoiningFee && it.noDepositRequired && it.approvalStatus == ApprovalStatus.APPROVED.name
            }.take(6).forEach { platform ->
                if (createDefaultTaskForPlatform(platform.id.ifBlank { platform.platformName }, platform)) {
                    tasksCreatedCount++
                }
            }
        }

        // Step 4: Refresh metrics & generate Daily Urdu Report + Self-Improvement
        onPhaseProgress("Generating Urdu summary & self-improvement insights...")
        val allPlatforms = repository.getExistingPlatformsOnce().getOrDefault(currentPlatformsForTasks)
        val allTasks = repository.getExistingTasksOnce().getOrDefault(emptyList())
        val totalFree = allPlatforms.count {
            it.zeroJoiningFee && it.noDepositRequired && it.approvalStatus == ApprovalStatus.APPROVED.name
        }.toLong()
        val totalRejected = allPlatforms.count {
            it.approvalStatus == ApprovalStatus.REJECTED_SCAM.name
        }.toLong()
        val availableTasksTotal = allTasks.count {
            it.status != WorkTaskStatus.COMPLETED.name && it.status != WorkTaskStatus.FAILED.name
        }.toLong()
        val completedTasksTotal = allTasks.count { it.status == WorkTaskStatus.COMPLETED.name }.toLong()
        val pendingApprovalsTotal = allTasks.count { it.status == WorkTaskStatus.WAITING_FOR_APPROVAL.name }.toLong()
        val verifiedEarningsTotal = allTasks.sumOf { it.verifiedRewardUsd }

        val reportResult = aiEngine.generateDailyReportAndSelfImprovement(
            platforms = allPlatforms,
            youtubeItems = emptyList(),
            tasks = allTasks,
            pastRuns = emptyList(),
            errors = errors,
        )

        val (urduSummary, selfImproveNotes, nextQueries) = reportResult.getOrElse { err ->
            errors += "Report AI: ${err.message}"
            Triple(
                "آج کی ریسرچ مکمل ہوئی۔ نئے پلیٹ فارمز: $newPlatformsAdded، مفت منظور شدہ: $totalFree، مسترد شدہ مشکوک: $totalRejected۔",
                "Check Firebase AI Logic connectivity and continue prioritizing zero-fee Pakistan-accessible AI evaluation & remote freelance platforms.",
                emptyList(),
            )
        }

        val combinedNotes = buildString {
            append(selfImproveNotes)
            if (nextQueries.isNotEmpty()) {
                append("\n\nNext Suggested Queries:\n• ")
                append(nextQueries.joinToString("\n• "))
            }
        }

        val log = ResearchCycleLog(
            cyclePhase = cyclePhase,
            queriesUsed = queriesUsed.joinToString(" | "),
            newPlatformsCount = newPlatformsAdded,
            freePlatformsCount = if (freePlatformsCount > 0) freePlatformsCount else totalFree,
            rejectedScamsCount = if (rejectedScamsCount > 0) rejectedScamsCount else totalRejected,
            availableTasksCount = maxOf(tasksCreatedCount, availableTasksTotal),
            completedTasksCount = completedTasksTotal,
            verifiedEarningsUsd = verifiedEarningsTotal,
            pendingApprovalsCount = maxOf(tasksCreatedCount, pendingApprovalsTotal),
            errorNotes = errors.joinToString(" | "),
            urduDailySummary = urduSummary,
            selfImprovementNotes = combinedNotes,
        )

        repository.recordResearchRun(log)
        DailyResearchNotifier.showDailySummary(context, log)
        return Result.success(log)
    }

    private suspend fun createDefaultTaskForPlatform(
        platformId: String,
        platform: EarningPlatform,
    ): Boolean {
        val cat = PlatformCategory.fromRaw(platform.category)
        val requiresHuman = cat == PlatformCategory.SURVEY ||
            platform.registrationRequirements.contains("ID", ignoreCase = true) ||
            platform.registrationRequirements.contains("KYC", ignoreCase = true) ||
            platform.registrationRequirements.contains("assessment", ignoreCase = true)

        val mode = if (requiresHuman) {
            TaskExecutionMode.USER_HUMAN_REQUIRED
        } else {
            TaskExecutionMode.AI_AUTOMATED_PREP
        }

        val status = if (requiresHuman) {
            WorkTaskStatus.WAITING_FOR_APPROVAL
        } else {
            WorkTaskStatus.READY
        }

        val task = AutonomousTaskItem(
            platformId = platformId,
            platformName = platform.platformName,
            taskTitle = if (requiresHuman) {
                "Review eligibility & complete human sign-up on ${platform.platformName}"
            } else {
                "Prepare profile checklist & evaluate tasks on ${platform.platformName}"
            },
            taskType = if (requiresHuman) "HUMAN_APPROVAL" else "TASK_QUEUE_PREP",
            priority = if (platform.opportunityScore >= 75L && platform.availableInPakistan) "HIGH" else "MEDIUM",
            taskInstructions = "Official site: ${platform.officialWebsite}\nTasks: ${platform.availableTasks}\nRequirements: ${platform.registrationRequirements}",
            executionMode = mode.name,
            status = status.name,
            verifiedRewardUsd = 0.0,
            verificationResult = "Discovered and queued from ${platform.freeStatus} terms check",
        )
        return repository.createWorkTask(task).isSuccess
    }
}
