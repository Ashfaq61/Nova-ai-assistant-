package com.example

import com.example.domain.BuildFailureAnalyzer
import com.example.domain.ProjectTemplates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Properties

class PermanentSigningSystemTest {

    private fun repoRoot(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".")
        while (dir != null && !File(dir, "version.properties").exists()) {
            dir = dir.parentFile
        }
        return dir ?: File(".")
    }

    @Test
    fun versionLedgerAndIdentityPinsArePresentAndMonotonic() {
        val root = repoRoot()
        val versionFile = File(root, "version.properties")
        val identityFile = File(root, "signing-identity.properties")
        assertTrue("version.properties must exist", versionFile.exists())
        assertTrue("signing-identity.properties must exist", identityFile.exists())

        val vp = Properties().apply { versionFile.inputStream().use { load(it) } }
        val ip = Properties().apply { identityFile.inputStream().use { load(it) } }

        val appId = vp.getProperty("PERMANENT_APPLICATION_ID")
        val versionCode = vp.getProperty("VERSION_CODE").toInt()
        val minLocked = vp.getProperty("MIN_LOCKED_VERSION_CODE").toInt()
        assertEquals("com.aistudio.novaearning.k7x9m2", appId)
        assertTrue("versionCode ($versionCode) must be >= minLocked ($minLocked)", versionCode >= minLocked)
        assertTrue("versionCode ($versionCode) must have advanced past 2", versionCode >= 3)

        assertEquals("com.aistudio.novaearning.k7x9m2", ip.getProperty("PERMANENT_APPLICATION_ID"))
        assertEquals("upload", ip.getProperty("RELEASE_KEY_ALIAS"))
        assertEquals("4002F6C860D01E401E048F71250A5E96C4D75D04", ip.getProperty("EXPECTED_DEBUG_CERT_SHA1"))
        assertEquals(
            "0F8B7842E743C77EA57EAD53C3F0906CC1F1FB3106C3EE624098ACB664E3C809",
            ip.getProperty("EXPECTED_DEBUG_CERT_SHA256"),
        )
    }

    @Test
    fun workflowsNeverGenerateEphemeralKeysAndSignApkAndAab() {
        val root = repoRoot()
        val buildApkYml = File(root, ".github/workflows/build-apk.yml").readText()
        val androidYml = File(root, ".github/workflows/android.yml").readText()

        listOf(buildApkYml, androidYml).forEach { yml ->
            assertFalse("Workflow must never generate ephemeral keys", yml.contains("keytool -genkeypair"))
            assertTrue("Workflow must reference KEYSTORE_BASE64", yml.contains("KEYSTORE_BASE64"))
            assertTrue("Workflow must reference KEYSTORE_PASSWORD", yml.contains("KEYSTORE_PASSWORD"))
            assertTrue("Workflow must reference KEY_ALIAS", yml.contains("KEY_ALIAS"))
            assertTrue("Workflow must reference KEY_PASSWORD", yml.contains("KEY_PASSWORD"))
            assertTrue("Workflow must run assembleRelease", yml.contains("assembleRelease"))
            assertTrue("Workflow must run bundleRelease", yml.contains("bundleRelease"))
            assertTrue("Workflow must verify APK signature", yml.contains("verify-apk-signature.sh"))
            assertTrue("Workflow must verify AAB signature", yml.contains("verify-aab-signature.sh"))
        }

        assertFalse(ProjectTemplates.buildApkWorkflowYaml.contains("keytool -genkeypair"))
        assertTrue(ProjectTemplates.buildApkWorkflowYaml.contains("KEYSTORE_BASE64"))
        assertTrue(ProjectTemplates.buildApkWorkflowYaml.contains("bundleRelease"))
    }

    @Test
    fun buildFailureAnalyzerDiagnosesCertificateMismatchAndMissingSecrets() {
        val log = """
            ERROR: Release SHA-256 mismatch! Expected=AA:BB, Actual=CC:DD
            apksigner verify failed
        """.trimIndent()
        val diag = BuildFailureAnalyzer.analyze(log)
        assertEquals("APK Signing Configuration Error", diag.category)
        assertTrue(diag.lineHint.orEmpty().contains("KEYSTORE_BASE64"))
        assertTrue(diag.suggestedFix.contains("EXPECTED_RELEASE_SHA1/SHA256"))
    }
}
