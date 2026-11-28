package com.example

import com.example.data.model.ApprovalStatus
import com.example.data.model.AutonomousTaskItem
import com.example.data.model.DefaultDailySchedule
import com.example.data.model.EarningPlatform
import com.example.data.model.FreeStatus
import com.example.data.model.PlatformCategory
import com.example.data.model.ResearchCycleLog
import com.example.data.model.TaskExecutionMode
import com.example.data.model.WorkTaskStatus
import com.example.data.model.YouTubeResearchItem
import com.example.data.model.YouTubeVerificationStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscoveryModelsTest {

    @Test
    fun `enum fromRaw falls back safely for unknown values`() {
        assertEquals(PlatformCategory.MICROTASK, PlatformCategory.fromRaw("UNKNOWN_CAT"))
        assertEquals(PlatformCategory.AI_EVALUATION, PlatformCategory.fromRaw("ai_evaluation"))
        assertEquals(FreeStatus.UNVERIFIED, FreeStatus.fromRaw(null))
        assertEquals(ApprovalStatus.PENDING_REVIEW, ApprovalStatus.fromRaw("bad"))
        assertEquals(YouTubeVerificationStatus.UNVERIFIED_CLAIM, YouTubeVerificationStatus.fromRaw(""))
        assertEquals(TaskExecutionMode.USER_HUMAN_REQUIRED, TaskExecutionMode.fromRaw("unknown"))
        assertEquals(WorkTaskStatus.READY, WorkTaskStatus.fromRaw("unknown"))
        assertEquals(WorkTaskStatus.READY, WorkTaskStatus.fromRaw("QUEUED"))
        assertEquals(WorkTaskStatus.WAITING_FOR_APPROVAL, WorkTaskStatus.fromRaw("AWAITING_USER"))
    }

    @Test
    fun `toCreateMap excludes document id and clamps scores`() {
        val platform = EarningPlatform(
            id = "ignored_doc_id",
            platformName = "Test Platform",
            officialWebsite = "https://example.org",
            riskScore = 150L,
            opportunityScore = -10L,
            approvalStatus = "APPROVED",
        )
        val map = platform.toCreateMap("user_123")
        assertFalse(map.containsKey("id"))
        assertEquals("user_123", map["userId"])
        assertEquals(100L, map["riskScore"])
        assertEquals(0L, map["opportunityScore"])
        assertEquals("APPROVED", map["approvalStatus"])
    }

    @Test
    fun `task and log create maps clamp rewards and counts`() {
        val task = AutonomousTaskItem(
            id = "task_1",
            platformId = "plat_1",
            platformName = "Test",
            taskTitle = "Checklist",
            verifiedRewardUsd = -5.0,
        )
        val taskMap = task.toCreateMap("user_abc")
        assertFalse(taskMap.containsKey("id"))
        assertEquals(0.0, taskMap["verifiedRewardUsd"])

        val yt = YouTubeResearchItem(
            id = "yt_1",
            videoTitle = "Video",
            videoUrl = "https://youtube.com/watch?v=123",
            platformName = "Plat",
            urduExplanation = "تفصیل",
        )
        assertFalse(yt.toCreateMap("user_abc").containsKey("id"))

        val log = ResearchCycleLog(
            id = "log_1",
            cyclePhase = "MANUAL_RUN_NOW",
            newPlatformsCount = -3L,
            freePlatformsCount = 999L,
        )
        val logMap = log.toCreateMap("user_abc")
        assertFalse(logMap.containsKey("id"))
        assertEquals(0L, logMap["newPlatformsCount"])
        assertEquals(500L, logMap["freePlatformsCount"])
    }

    @Test
    fun `default daily schedule includes all required research phases`() {
        val phases = DefaultDailySchedule.map { it.phaseId }.toSet()
        assertTrue(phases.contains("06:00_INTERNET_SEARCH"))
        assertTrue(phases.contains("07:00_YOUTUBE_RESEARCH"))
        assertTrue(phases.contains("08:00_PLATFORM_ANALYSIS"))
        assertTrue(phases.contains("09:00_TASK_CHECK"))
        assertTrue(phases.contains("ACTIVE_TASK_QUEUE"))
        assertTrue(phases.contains("21:00_DAILY_REPORT"))
    }
}
