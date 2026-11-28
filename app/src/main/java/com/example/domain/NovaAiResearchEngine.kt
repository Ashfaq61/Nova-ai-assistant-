package com.example.domain

import android.util.Log
import com.example.data.model.ApprovalStatus
import com.example.data.model.AutonomousTaskItem
import com.example.data.model.EarningPlatform
import com.example.data.model.FreeStatus
import com.example.data.model.PlatformCategory
import com.example.data.model.ResearchCycleLog
import com.example.data.model.TaskExecutionMode
import com.example.data.model.WorkTaskStatus
import com.example.data.model.YouTubeResearchItem
import com.example.data.model.YouTubeVerificationStatus
import com.example.data.remote.RawWebDiscovery
import com.example.data.remote.RawYouTubeDiscovery
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class NovaAiResearchEngine {

    private companion object {
        const val TAG = "NovaAiResearchEngine"
        const val MODEL_NAME = "gemini-3.8-flash"
        const val AI_TIMEOUT_MS = 60_000L
    }

    private val platformAnalysisSchema = Schema.obj(
        properties = mapOf(
            "platforms" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "platformName" to Schema.string(),
                        "officialWebsite" to Schema.string(),
                        "androidAppLink" to Schema.string(nullable = true),
                        "category" to Schema.enumeration(PlatformCategory.entries.map { it.name }),
                        "countryAvailability" to Schema.string(),
                        "availableInPakistan" to Schema.boolean(),
                        "registrationRequirements" to Schema.string(),
                        "availableTasks" to Schema.string(),
                        "freeStatus" to Schema.enumeration(FreeStatus.entries.map { it.name }),
                        "zeroJoiningFee" to Schema.boolean(),
                        "noDepositRequired" to Schema.boolean(),
                        "estimatedTaskTime" to Schema.string(),
                        "advertisedReward" to Schema.string(),
                        "actualPaymentEvidence" to Schema.string(),
                        "minimumWithdrawal" to Schema.string(),
                        "supportedPaymentMethods" to Schema.string(),
                        "accountRestrictions" to Schema.string(),
                        "automationPolicy" to Schema.string(),
                        "riskScore" to Schema.integer(description = "0 to 100 risk score"),
                        "opportunityScore" to Schema.integer(description = "0 to 100 realistic opportunity score"),
                        "approvalStatus" to Schema.enumeration(ApprovalStatus.entries.map { it.name }),
                        "rejectionReason" to Schema.string(nullable = true),
                        "researchSourceLinks" to Schema.string(),
                        "urduSummary" to Schema.string(description = "Clear explanation in Urdu script"),
                    ),
                    optionalProperties = listOf("androidAppLink", "rejectionReason"),
                ),
            ),
        ),
    )

    private val youtubeAnalysisSchema = Schema.obj(
        properties = mapOf(
            "platformName" to Schema.string(),
            "officialWebsite" to Schema.string(),
            "registrationRequirements" to Schema.string(),
            "tasksAndPaymentConditions" to Schema.string(),
            "claimsNeedingVerification" to Schema.string(),
            "urduExplanation" to Schema.string(description = "Concise Urdu explanation of the video and warnings"),
            "verificationStatus" to Schema.enumeration(YouTubeVerificationStatus.entries.map { it.name }),
        ),
    )

    private val dailyReportSchema = Schema.obj(
        properties = mapOf(
            "urduDailySummary" to Schema.string(description = "Daily earning and research report written in natural Urdu"),
            "selfImprovementNotes" to Schema.string(description = "Specific query refinements, source quality analysis, and safe automation recommendations"),
            "recommendedNextQueries" to Schema.array(items = Schema.string()),
        ),
    )

    private val platformAnalyzerModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = platformAnalysisSchema
            },
        )
    }

    private val youtubeAnalyzerModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = youtubeAnalysisSchema
            },
        )
    }

    private val dailyReportModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = dailyReportSchema
            },
        )
    }

    private val workPrepModel by lazy {
        Firebase.ai.generativeModel(modelName = MODEL_NAME)
    }

    suspend fun evaluateDiscoveredSources(
        rawDiscoveries: List<RawWebDiscovery>,
        targetRegion: String,
        existingNames: Set<String>,
    ): Result<List<EarningPlatform>> {
        if (rawDiscoveries.isEmpty()) return Result.success(emptyList())
        return try {
            val evidenceText = rawDiscoveries.take(10).mapIndexed { idx, item ->
                """
                [Source ${idx + 1}]
                Origin: ${item.source}
                Title: ${item.title}
                URL: ${item.url}
                Snippet: ${item.snippet}
                Fetched Page Excerpt: ${item.fetchedPageTermsExcerpt.ifBlank { "Not fetched or empty" }}
                """.trimIndent()
            }.joinToString("\n\n")

            val prompt = """
                You are NOVA EARNING AI's strict legitimacy & opportunity evaluator for users in $targetRegion.
                Analyze the real internet search findings below.

                CRITICAL RULES:
                1. Never invent earning rates, fake payment proofs, or unverified claims. If evidence is missing, explicitly state "Unverified / Not stated".
                2. Never classify a platform as FREE unless the terms/evidence show zero joining fee and no compulsory deposit. Otherwise mark UNVERIFIED or PAID_OR_DEPOSIT.
                3. Reject or flag (`REJECTED_SCAM`, high riskScore 75-100) any Ponzi, pyramid, deposit-to-withdraw, guaranteed-profit, malware APK, or suspicious referral scheme.
                4. Prioritize zero joining fee, Pakistan availability, trustworthy evidence, clear payout methods (Payoneer/Wise/Bank), and reasonable task times.
                5. Skip platforms already in this existing list unless major new details appear: ${existingNames.joinToString(", ").take(600)}.
                6. Write `urduSummary` in clear Urdu script summarizing whether it is free, works in Pakistan, and any risks.

                Findings:
                $evidenceText
            """.trimIndent()

            val response = withTimeout(AI_TIMEOUT_MS) {
                platformAnalyzerModel.generateContent(prompt)
            }
            val jsonString = response.text ?: error("Gemini returned an empty platform analysis response.")
            val root = JSONObject(jsonString)
            val arr = root.optJSONArray("platforms") ?: return Result.success(emptyList())
            val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

            val parsed = buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val name = obj.optString("platformName").trim()
                    val site = obj.optString("officialWebsite").trim()
                    if (name.isBlank() || site.isBlank()) continue
                    add(
                        EarningPlatform(
                            platformName = name,
                            officialWebsite = site,
                            androidAppLink = obj.optString("androidAppLink").takeIf { it.isNotBlank() && it != "null" },
                            category = PlatformCategory.fromRaw(obj.optString("category")).name,
                            countryAvailability = obj.optString("countryAvailability"),
                            availableInPakistan = obj.optBoolean("availableInPakistan", false),
                            registrationRequirements = obj.optString("registrationRequirements"),
                            availableTasks = obj.optString("availableTasks"),
                            freeStatus = FreeStatus.fromRaw(obj.optString("freeStatus")).name,
                            zeroJoiningFee = obj.optBoolean("zeroJoiningFee", false),
                            noDepositRequired = obj.optBoolean("noDepositRequired", false),
                            estimatedTaskTime = obj.optString("estimatedTaskTime"),
                            advertisedReward = obj.optString("advertisedReward"),
                            actualPaymentEvidence = obj.optString("actualPaymentEvidence"),
                            minimumWithdrawal = obj.optString("minimumWithdrawal"),
                            supportedPaymentMethods = obj.optString("supportedPaymentMethods"),
                            accountRestrictions = obj.optString("accountRestrictions"),
                            automationPolicy = obj.optString("automationPolicy"),
                            riskScore = obj.optLong("riskScore", 50L).coerceIn(0L, 100L),
                            opportunityScore = obj.optLong("opportunityScore", 0L).coerceIn(0L, 100L),
                            approvalStatus = ApprovalStatus.fromRaw(obj.optString("approvalStatus")).name,
                            rejectionReason = obj.optString("rejectionReason").takeIf { it.isNotBlank() && it != "null" },
                            researchSourceLinks = obj.optString("researchSourceLinks"),
                            lastVerificationDate = today,
                            urduSummary = obj.optString("urduSummary"),
                        )
                    )
                }
            }
            Result.success(parsed)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Platform analysis timed out", e)
            Result.failure(Exception("AI platform evaluation timed out after 60 seconds."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Platform analysis failed", e)
            Result.failure(e)
        }
    }

    suspend fun analyzeYouTubeVideo(raw: RawYouTubeDiscovery): Result<YouTubeResearchItem> {
        return try {
            val prompt = """
                Analyze this YouTube online earning video critically.
                Do NOT treat video claims or payment proof screenshots as verified facts.
                Identify claims that require independent verification against official platform terms.
                Provide a clear Urdu explanation in `urduExplanation`.

                Title: ${raw.title}
                Channel: ${raw.channelName}
                URL: ${raw.videoUrl}
                Description: ${raw.description.ifBlank { "No description available" }}
                Transcript/Captions: ${raw.transcriptExcerpt.ifBlank { "Captions not available" }}
            """.trimIndent()

            val response = withTimeout(AI_TIMEOUT_MS) {
                youtubeAnalyzerModel.generateContent(prompt)
            }
            val jsonString = response.text ?: error("Gemini returned an empty YouTube analysis.")
            val obj = JSONObject(jsonString)

            Result.success(
                YouTubeResearchItem(
                    videoTitle = raw.title,
                    channelName = raw.channelName,
                    videoUrl = raw.videoUrl,
                    platformName = obj.optString("platformName").ifBlank { "Unspecified Platform" },
                    officialWebsite = obj.optString("officialWebsite"),
                    registrationRequirements = obj.optString("registrationRequirements"),
                    tasksAndPaymentConditions = obj.optString("tasksAndPaymentConditions"),
                    claimsNeedingVerification = obj.optString("claimsNeedingVerification"),
                    urduExplanation = obj.optString("urduExplanation"),
                    verificationStatus = YouTubeVerificationStatus.fromRaw(obj.optString("verificationStatus")).name,
                    transcriptAnalyzed = raw.transcriptExcerpt.isNotBlank(),
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "YouTube analysis timed out", e)
            Result.failure(Exception("YouTube AI analysis timed out after 60 seconds."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "YouTube analysis failed", e)
            Result.failure(e)
        }
    }

    suspend fun preparePermittedWorkTask(
        platform: EarningPlatform?,
        task: AutonomousTaskItem,
    ): Result<String> {
        if (TaskExecutionMode.fromRaw(task.executionMode) == TaskExecutionMode.USER_HUMAN_REQUIRED) {
            return Result.failure(
                IllegalStateException("This task requires human input, personal opinions, assessment, or KYC verification and cannot be auto-completed.")
            )
        }
        return try {
            val prompt = """
                Prepare legitimate, policy-compliant work assistance for this approved task.
                STRICT POLICY:
                - Do NOT fabricate survey answers, human opinions, academic test answers, or identity verification details.
                - Do NOT suggest bypassing platform restrictions or automation rules.
                - Produce clear eligibility verification steps, required profile checklist, and a clean preparation template the user can review and submit.

                Platform: ${task.platformName} (${platform?.officialWebsite ?: "Official site"})
                Automation Policy: ${platform?.automationPolicy ?: "Respect human-in-the-loop terms"}
                Task Title: ${task.taskTitle}
                Instructions: ${task.taskInstructions}
            """.trimIndent()

            val response = withTimeout(AI_TIMEOUT_MS) {
                workPrepModel.generateContent(prompt)
            }
            val text = response.text
            if (text.isNullOrBlank()) {
                Result.failure(Exception("AI returned an empty work preparation output."))
            } else {
                Result.success(text.trim())
            }
        } catch (e: TimeoutCancellationException) {
            Result.failure(Exception("Task preparation timed out after 60 seconds."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Task preparation failed", e)
            Result.failure(e)
        }
    }

    suspend fun generateDailyReportAndSelfImprovement(
        platforms: List<EarningPlatform>,
        youtubeItems: List<YouTubeResearchItem>,
        tasks: List<AutonomousTaskItem>,
        pastRuns: List<ResearchCycleLog>,
        errors: List<String>,
    ): Result<Triple<String, String, List<String>>> {
        return try {
            val approvedCount = platforms.count { it.approvalStatus == ApprovalStatus.APPROVED.name }
            val rejectedCount = platforms.count { it.approvalStatus == ApprovalStatus.REJECTED_SCAM.name }
            val pakistanCount = platforms.count { it.availableInPakistan && it.zeroJoiningFee }
            val completedTasks = tasks.count { it.status == WorkTaskStatus.COMPLETED.name }
            val pendingApprovals = tasks.count { it.status == WorkTaskStatus.WAITING_FOR_APPROVAL.name }
            val verifiedEarnings = tasks.sumOf { it.verifiedRewardUsd }

            val topCategories = platforms
                .filter { it.approvalStatus == ApprovalStatus.APPROVED.name }
                .groupBy { it.category }
                .mapValues { it.value.size }
                .entries
                .joinToString(", ") { "${it.key}:${it.value}" }

            val prompt = """
                Generate the daily report and self-improvement reflection for NOVA EARNING AI.
                Base numbers strictly on these factual metrics (never invent earnings or claims):
                - Total tracked platforms: ${platforms.size}
                - Approved free platforms: $approvedCount (Pakistan zero-fee: $pakistanCount)
                - Rejected/flagged risky platforms: $rejectedCount
                - YouTube videos analyzed: ${youtubeItems.size}
                - Tasks completed: $completedTasks, Awaiting user approval/human input: $pendingApprovals
                - Verified recorded earnings (USD): $verifiedEarnings
                - Top approved categories: ${topCategories.ifBlank { "None yet" }}
                - Previous research runs logged: ${pastRuns.size}
                - Current run errors: ${errors.joinToString("; ").ifBlank { "None" }}

                Tasks:
                1. `urduDailySummary`: Concise, helpful daily Urdu report covering discoveries, rejected scams, task queue, verified earnings, and errors.
                2. `selfImprovementNotes`: Concrete reflection identifying better research sources, outdated methods to drop, worthwhile work types, and safe automation/tooling improvements (strictly never executing untrusted downloaded code).
                3. `recommendedNextQueries`: 3 refined search queries for tomorrow's 06:00 & 07:00 cycles.
            """.trimIndent()

            val response = withTimeout(AI_TIMEOUT_MS) {
                dailyReportModel.generateContent(prompt)
            }
            val jsonString = response.text ?: error("Empty daily report response.")
            val obj = JSONObject(jsonString)
            val urdu = obj.optString("urduDailySummary")
            val selfNotes = obj.optString("selfImprovementNotes")
            val queriesArr = obj.optJSONArray("recommendedNextQueries")
            val nextQueries = buildList {
                if (queriesArr != null) {
                    for (i in 0 until queriesArr.length()) {
                        val q = queriesArr.optString(i).trim()
                        if (q.isNotBlank()) add(q)
                    }
                }
            }
            Result.success(Triple(urdu, selfNotes, nextQueries))
        } catch (e: TimeoutCancellationException) {
            Result.failure(Exception("Daily report generation timed out."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Daily report generation failed", e)
            Result.failure(e)
        }
    }
}
