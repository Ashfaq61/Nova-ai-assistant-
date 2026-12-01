package com.example.domain

import android.content.Context
import com.example.background.BackgroundEngineStateStore
import com.example.data.local.ResearchCredentialsStore
import com.example.data.model.ApprovalStatus
import com.example.data.model.AutonomousTaskItem
import com.example.data.model.EarningPlatform
import com.example.data.model.PlatformCategory
import com.example.data.model.ResearchCycleLog
import com.example.data.model.SearchHistoryRecord
import com.example.data.model.TaskExecutionMode
import com.example.data.model.WorkTaskStatus
import com.example.data.remote.InternetResearchService
import com.example.data.remote.RawWebDiscovery
import com.example.data.remote.TelegramIngestionService
import com.example.data.repository.ResearchFirestoreRepository
import com.example.worker.DailyResearchNotifier
import com.google.firebase.FirebaseApp

class AutonomousCycleOrchestrator(
    private val context: Context,
    private val repository: ResearchFirestoreRepository,
    private val internetService: InternetResearchService = InternetResearchService(),
    private val telegramService: TelegramIngestionService = TelegramIngestionService(),
    private val aiEngine: NovaAiResearchEngine = NovaAiResearchEngine(context),
    private val extractionEngine: PlatformExtractionEngine = PlatformExtractionEngine(),
    private val verificationEngine: PlatformVerificationEngine = PlatformVerificationEngine(),
    private val credentialsStore: ResearchCredentialsStore = ResearchCredentialsStore(context),
    private val bgStateStore: BackgroundEngineStateStore = BackgroundEngineStateStore(context),
) {
    suspend fun executeCycle(
        cyclePhase: String,
        customFocus: String = "",
        targetRegion: String = "Pakistan",
        onPhaseProgress: suspend (String) -> Unit = {},
    ): Result<ResearchCycleLog> {
        val cycleId = "cycle_${System.currentTimeMillis()}"
        val errors = mutableListOf<String>()
        val queriesUsed = buildList {
            if (customFocus.isNotBlank()) add(customFocus)
            add("free AI model evaluation data labeling remote Pakistan")
            add("legitimate free microtask freelance writing remote jobs")
        }

        val existingPlatforms = repository.getExistingPlatformsOnce().getOrElse {
            errors += "Database platforms read: ${it.message}"
            emptyList()
        }
        val existingByNormUrl = existingPlatforms
            .associateBy { UrlNormalizer.normalizeUrl(it.officialWebsite) }
            .filterKeys { it.isNotBlank() }
        val existingNames = existingPlatforms.map { it.platformName.lowercase() }.toSet()
        val existingYoutubeUrls = repository.getExistingYouTubeUrlsOnce().getOrElse {
            errors += "YouTube read: ${it.message}"
            emptySet()
        }

        val googleCreds = runCatching { credentialsStore.getGoogleSearchCredentials() }.getOrNull()
        val youtubeApiKey = runCatching { credentialsStore.getYouTubeApiKey() }.getOrNull()
        val telegramBotToken = runCatching { credentialsStore.getTelegramBotToken() }.getOrNull()
        val firebaseInitialized = runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)

        var newPlatformsAdded = 0L
        var freePlatformsCount = 0L
        var rejectedScamsCount = 0L
        var tasksCreatedCount = 0L
        var searchJobsCompleted = 0L
        var searchFailuresCount = 0L
        var telegramPostsProcessed = 0L

        val collectedRawDiscoveries = mutableListOf<RawWebDiscovery>()

        // Step 1: Real Internet Search across RemoteOK, Remotive, Arbeitnow, Jobicy, HN, GitHub, HuggingFace, Reddit, DDG, Google Custom Search
        if (cyclePhase in setOf("MANUAL_RUN_NOW", "BACKGROUND_AUTO_CYCLE", "06:00_INTERNET_SEARCH", "08:00_PLATFORM_ANALYSIS")) {
            onPhaseProgress("Searching RemoteOK, Remotive, Arbeitnow, Jobicy, HN, GitHub, Reddit & Web...")
            val batch = internetService.searchInternetOpportunitiesDetailed(
                queries = queriesUsed,
                googleApiKey = googleCreds?.first,
                googleSearchCx = googleCreds?.second,
            )
            errors += batch.errors
            collectedRawDiscoveries += batch.discoveries

            val historyRecords = batch.attempts.map { attempt ->
                if (attempt.error.isBlank()) searchJobsCompleted++ else searchFailuresCount++
                SearchHistoryRecord(
                    cycleId = cycleId,
                    query = attempt.query,
                    source = attempt.source,
                    searchDateMs = attempt.executedAtMs,
                    resultUrl = attempt.resultUrl,
                    extractedInfo = attempt.extractedInfo,
                    verificationStatus = if (attempt.error.isBlank()) "COMPLETED" else "ERROR",
                    error = attempt.error,
                )
            }
            runCatching { repository.recordSearchHistory(historyRecords) }
                .onFailure { errors += "Save search history: ${it.message}" }
        }

        // Step 2: Telegram Channel Ingestion (Public preview t.me/s/ + Authorized Bot API)
        if (cyclePhase in setOf("MANUAL_RUN_NOW", "BACKGROUND_AUTO_CYCLE", "08:00_PLATFORM_ANALYSIS", "TELEGRAM_SYNC")) {
            val tgSources = repository.getTelegramSourcesOnce()
            if (tgSources.isNotEmpty()) {
                onPhaseProgress("Ingesting ${tgSources.size} configured Telegram channel(s)...")
                val tgOutcome = telegramService.syncConfiguredSources(tgSources, telegramBotToken)
                errors += tgOutcome.errors
                tgOutcome.updatedSources.forEach { src ->
                    runCatching { repository.saveTelegramSource(src) }
                }
                if (tgOutcome.posts.isNotEmpty()) {
                    telegramPostsProcessed += tgOutcome.posts.size
                    runCatching { repository.saveTelegramPosts(tgOutcome.posts) }
                        .onFailure { errors += "Save Telegram posts: ${it.message}" }
                    val enrichedTgDiscoveries = internetService.enrichOfficialPages(tgOutcome.rawDiscoveries)
                    collectedRawDiscoveries += enrichedTgDiscoveries
                    runCatching {
                        repository.recordSearchHistory(
                            tgOutcome.posts.map { post ->
                                SearchHistoryRecord(
                                    cycleId = cycleId,
                                    query = "telegram:@${post.sourceHandle}",
                                    source = "Telegram @${post.sourceHandle}",
                                    searchDateMs = post.fetchedAtMs,
                                    resultUrl = post.originalPostUrl,
                                    extractedInfo = post.textContent.take(180),
                                    verificationStatus = "PROCESSED",
                                    error = "",
                                )
                            },
                        )
                    }
                }
            }
        }

        // Step 3: Platform Extraction + Verification + Optional Gemini AI Enrichment + Persistence
        if (collectedRawDiscoveries.isNotEmpty()) {
            onPhaseProgress("Extracting & verifying ${collectedRawDiscoveries.size} discovered sources...")
            val deterministicCandidates = extractionEngine.extractCandidates(
                rawDiscoveries = collectedRawDiscoveries,
                targetRegion = targetRegion,
            )

            // Optional Gemini AI enrichment only when Firebase is initialized (never fails cycle offline/Guest)
            val aiEnrichedByUrl: Map<String, EarningPlatform> = if (firebaseInitialized) {
                aiEngine.evaluateDiscoveredSources(collectedRawDiscoveries, targetRegion, existingNames)
                    .getOrNull()
                    ?.associateBy { UrlNormalizer.normalizeUrl(it.officialWebsite) }
                    .orEmpty()
            } else {
                emptyMap()
            }

            val rawByNormUrl = collectedRawDiscoveries
                .sortedBy { it.pageHttpVerified }
                .associateBy { UrlNormalizer.normalizeUrl(it.url) }

            deterministicCandidates.forEach { candidate ->
                val normUrl = UrlNormalizer.normalizeUrl(candidate.officialWebsite)
                val aiOverlay = aiEnrichedByUrl[normUrl]
                val mergedCandidate = if (aiOverlay != null) {
                    candidate.copy(
                        urduSummary = aiOverlay.urduSummary.ifBlank { candidate.urduSummary },
                        registrationRequirements = aiOverlay.registrationRequirements.ifBlank { candidate.registrationRequirements },
                        actualPaymentEvidence = aiOverlay.actualPaymentEvidence.ifBlank { candidate.actualPaymentEvidence },
                        minimumWithdrawal = aiOverlay.minimumWithdrawal.ifBlank { candidate.minimumWithdrawal },
                        supportedPaymentMethods = aiOverlay.supportedPaymentMethods.ifBlank { candidate.supportedPaymentMethods },
                        estimatedTaskTime = aiOverlay.estimatedTaskTime.ifBlank { candidate.estimatedTaskTime },
                    )
                } else {
                    candidate
                }

                val isExisting = existingByNormUrl.containsKey(normUrl) ||
                    existingNames.contains(mergedCandidate.platformName.lowercase())
                val verified = verificationEngine.verifyPlatform(
                    candidate = mergedCandidate,
                    rawSource = rawByNormUrl[normUrl],
                    isExistingPlatform = isExisting,
                )

                repository.saveOrUpdatePlatformWithResult(verified).onSuccess { (savedId, isNew) ->
                    if (isNew) newPlatformsAdded++
                    if (verified.zeroJoiningFee && verified.noDepositRequired &&
                        verified.approvalStatus == ApprovalStatus.APPROVED.name
                    ) {
                        freePlatformsCount++
                        if (createDefaultTaskForPlatform(savedId, verified)) {
                            tasksCreatedCount++
                        }
                    } else if (verified.approvalStatus == ApprovalStatus.REJECTED_SCAM.name) {
                        rejectedScamsCount++
                    }
                }.onFailure { err ->
                    errors += "Save ${verified.platformName}: ${err.message}"
                }
            }
        }

        // Step 4: Autonomous YouTube Research (Data API v3 + public fallback + deterministic extraction)
        if (cyclePhase in setOf("MANUAL_RUN_NOW", "BACKGROUND_AUTO_CYCLE", "07:00_YOUTUBE_RESEARCH")) {
            onPhaseProgress("Searching YouTube tutorials, descriptions, links & claims...")
            val ytQueries = listOf(
                if (customFocus.isNotBlank()) "$customFocus free earning Pakistan" else "free online earning website Pakistan no investment 2026",
                "AI data annotation evaluation remote jobs tutorial",
            )
            val (rawVideos, ytErrors) = internetService.searchYouTubeOpportunities(
                queries = ytQueries,
                youtubeApiKey = youtubeApiKey,
            )
            errors += ytErrors

            val freshVideos = rawVideos.filterNot { existingYoutubeUrls.contains(it.videoUrl) }.take(6)
            freshVideos.forEach { rawVideo ->
                onPhaseProgress("Extracting YouTube: ${rawVideo.title.take(36)}...")
                val baseFinding = extractionEngine.extractYouTubeFinding(rawVideo)
                val finalFinding = if (firebaseInitialized) {
                    aiEngine.analyzeYouTubeVideo(rawVideo).getOrNull()?.let { aiItem ->
                        baseFinding.copy(
                            platformName = aiItem.platformName.ifBlank { baseFinding.platformName },
                            officialWebsite = aiItem.officialWebsite.ifBlank { baseFinding.officialWebsite },
                            registrationRequirements = aiItem.registrationRequirements.ifBlank { baseFinding.registrationRequirements },
                            tasksAndPaymentConditions = aiItem.tasksAndPaymentConditions.ifBlank { baseFinding.tasksAndPaymentConditions },
                            claimsNeedingVerification = aiItem.claimsNeedingVerification.ifBlank { baseFinding.claimsNeedingVerification },
                            urduExplanation = aiItem.urduExplanation.ifBlank { baseFinding.urduExplanation },
                        )
                    } ?: baseFinding
                } else {
                    baseFinding
                }
                repository.saveYouTubeFinding(finalFinding).onFailure { err ->
                    errors += "Save YT ${rawVideo.videoId}: ${err.message}"
                }
            }
        }

        // Step 5: Task Queue Check & Eligible Prep
        val currentPlatformsForTasks = repository.getExistingPlatformsOnce().getOrDefault(existingPlatforms)
        if (cyclePhase in setOf("09:00_TASK_CHECK", "ACTIVE_TASK_QUEUE")) {
            onPhaseProgress("Scanning verified free platforms for safe tasks...")
            currentPlatformsForTasks.filter {
                it.zeroJoiningFee && it.noDepositRequired && it.approvalStatus == ApprovalStatus.APPROVED.name
            }.take(6).forEach { platform ->
                if (createDefaultTaskForPlatform(platform.id.ifBlank { platform.platformName }, platform)) {
                    tasksCreatedCount++
                }
            }
        }

        // Step 6: Refresh DB metrics & generate Urdu Report + Self-Improvement
        onPhaseProgress("Generating Urdu summary & updating registry metrics...")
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

        val (urduSummary, selfImproveNotes, nextQueries) = if (firebaseInitialized) {
            aiEngine.generateDailyReportAndSelfImprovement(
                platforms = allPlatforms,
                youtubeItems = emptyList(),
                tasks = allTasks,
                pastRuns = emptyList(),
                errors = errors,
            ).getOrElse {
                buildDeterministicReport(
                    newPlatformsAdded = newPlatformsAdded,
                    totalFree = totalFree,
                    totalRejected = totalRejected,
                    tgPosts = telegramPostsProcessed,
                    searchOk = searchJobsCompleted,
                    searchFail = searchFailuresCount,
                )
            }
        } else {
            buildDeterministicReport(
                newPlatformsAdded = newPlatformsAdded,
                totalFree = totalFree,
                totalRejected = totalRejected,
                tgPosts = telegramPostsProcessed,
                searchOk = searchJobsCompleted,
                searchFail = searchFailuresCount,
            )
        }

        val combinedNotes = buildString {
            append(selfImproveNotes)
            if (nextQueries.isNotEmpty()) {
                append("\n\nNext Suggested Queries:\n• ")
                append(nextQueries.joinToString("\n• "))
            }
        }

        val now = System.currentTimeMillis()
        val intervalHours = runCatching { bgStateStore.getConfig().researchIntervalHours }.getOrDefault(24)
        runCatching {
            bgStateStore.recordSuccessfulResearch(now, now + intervalHours * 3_600_000L)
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
            searchJobsCompleted = searchJobsCompleted,
            searchFailuresCount = searchFailuresCount,
            telegramPostsProcessed = telegramPostsProcessed,
            executedAtMs = now,
            errorNotes = errors.joinToString(" | "),
            urduDailySummary = urduSummary,
            selfImprovementNotes = combinedNotes,
        )

        repository.recordResearchRun(log)
        DailyResearchNotifier.showDailySummary(context, log)
        return Result.success(log)
    }

    private fun buildDeterministicReport(
        newPlatformsAdded: Long,
        totalFree: Long,
        totalRejected: Long,
        tgPosts: Long,
        searchOk: Long,
        searchFail: Long,
    ): Triple<String, String, List<String>> {
        val urdu = "آج کی خودکار ریسرچ مکمل ہوئی۔ نئے محفوظ پلیٹ فارمز: $newPlatformsAdded، مفت تصدیق شدہ: $totalFree، مشکوک/مسترد: $totalRejected، ٹیلیگرام پوسٹس: $tgPosts، سرچ رپورٹس: $searchOk کامیاب ($searchFail ناکام)۔"
        val notes = "Completed deterministic web + API + Telegram ingestion pipeline ($searchOk providers succeeded, $searchFail failed, $tgPosts Telegram posts processed). Prioritizing zero-fee Pakistan-accessible remote & AI evaluation opportunities."
        val next = listOf(
            "AI evaluation RLHF Pakistan Payoneer free",
            "remote technical writing freelance zero fee worldwide",
            "open source developer bug bounty programs 2026",
        )
        return Triple(urdu, notes, next)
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
