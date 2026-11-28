package com.example

import com.example.background.GlobalEngineMode
import com.example.background.ReliabilityDisposition
import com.example.data.model.EarningPlatform
import com.example.data.model.TaskPriority
import com.example.data.model.WorkTaskStatus
import com.example.data.remote.BackgroundChannelAndSecurityService
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackgroundEngineTest {

    @Test
    fun `work task statuses cover full 8-state autonomous lifecycle`() {
        val expected = setOf(
            "DISCOVERED",
            "ANALYZING",
            "READY",
            "RUNNING",
            "WAITING_FOR_APPROVAL",
            "COMPLETED",
            "FAILED",
            "SUSPENDED",
        )
        assertEquals(expected, WorkTaskStatus.entries.map { it.name }.toSet())
        assertTrue(WorkTaskStatus.WAITING_FOR_APPROVAL.isAwaitingApproval())
        assertEquals(TaskPriority.HIGH, TaskPriority.fromRaw("high"))
        assertEquals(GlobalEngineMode.PAUSED, GlobalEngineMode.fromRaw("paused"))
        assertEquals(GlobalEngineMode.STOPPED, GlobalEngineMode.fromRaw("invalid"))
        assertEquals(3, ReliabilityDisposition.entries.size)
    }

    @Test
    fun `apk security analyzer flags sideload apks and recognizes play store links`() = runTest {
        val service = BackgroundChannelAndSecurityService()
        val platforms = listOf(
            EarningPlatform(
                platformName = "Legit App",
                officialWebsite = "https://example.org",
                androidAppLink = "https://play.google.com/store/apps/details?id=com.example.legit",
            ),
            EarningPlatform(
                platformName = "ModApk Cash",
                officialWebsite = "https://bad.example.org/download-apk/cash.apk",
                androidAppLink = "https://bad.example.org/cash.apk",
            ),
        )

        val reports = service.analyzePlatformApkSecurity(platforms)
        assertEquals(2, reports.size)
        assertTrue(reports[0].isPlayStoreVerifiedLink)
        assertFalse(reports[0].isHighRiskSideloadApk)
        assertFalse(reports[1].isPlayStoreVerifiedLink)
        assertTrue(reports[1].isHighRiskSideloadApk)
    }
}
