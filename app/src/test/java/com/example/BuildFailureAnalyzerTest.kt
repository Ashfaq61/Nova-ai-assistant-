package com.example

import com.example.domain.BuildFailureAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BuildFailureAnalyzerTest {

    @Test
    fun `detects kotlin compilation error with file and line`() {
        val log = """
            > Task :app:compileDebugKotlin FAILED
            e: file:///home/runner/work/NOVA-EARNING-AI/NOVA-EARNING-AI/app/src/main/java/com/example/MainActivity.kt:14:9 Unresolved reference: NovaApp
        """.trimIndent()

        val diagnosis = BuildFailureAnalyzer.analyze(log)
        assertEquals("Kotlin Compilation Error", diagnosis.category)
        assertEquals("app/src/main/java/com/example/MainActivity.kt", diagnosis.suspectedFile)
        assertEquals("Line 14", diagnosis.lineHint)
        assertFalse(diagnosis.canRetryJob)
    }

    @Test
    fun `detects unit test failure`() {
        val log = """
            > Task :app:testDebugUnitTest FAILED
            com.example.ExampleRobolectricTest > read string from context FAILED
                java.lang.AssertionError: expected:<Nova Earning AI> but was:<My Application>
        """.trimIndent()

        val diagnosis = BuildFailureAnalyzer.analyze(log)
        assertEquals("Unit Test Failure", diagnosis.category)
        assertFalse(diagnosis.canRetryJob)
    }

    @Test
    fun `detects transient dependency network error as retryable`() {
        val log = """
            Execution failed for task ':app:compileDebugKotlin'.
            > Could not resolve androidx.compose.material3:material3:1.3.0.
            > Read timed out
        """.trimIndent()

        val diagnosis = BuildFailureAnalyzer.analyze(log)
        assertEquals("Dependency / Network Transient Error", diagnosis.category)
        assertTrue(diagnosis.canRetryJob)
    }

    @Test
    fun `detects obsolete sdkmanager tools package failure`() {
        val log = """
            Warning: Failed to find package 'tools'
            Error: sdkmanager failed with exit code 1
        """.trimIndent()

        val diagnosis = BuildFailureAnalyzer.analyze(log)
        assertEquals("Android SDK Package Error (Obsolete 'tools')", diagnosis.category)
        assertEquals(".github/workflows/build-apk.yml", diagnosis.suspectedFile)
        assertFalse(diagnosis.canRetryJob)
    }

    @Test
    fun `detects ksp ApplicationManager null failure`() {
        val log = """
            > Task :app:kspDebugKotlin FAILED
            java.lang.NullPointerException: com.intellij.openapi.application.ApplicationManager.getApplication() is null
        """.trimIndent()

        val diagnosis = BuildFailureAnalyzer.analyze(log)
        assertEquals("KSP Compiler Compatibility Error", diagnosis.category)
        assertEquals("gradle/libs.versions.toml", diagnosis.suspectedFile)
        assertFalse(diagnosis.canRetryJob)
    }

    @Test
    fun `detects robolectric DefaultSdkProvider java version mismatch`() {
        val log = """
            ExampleRobolectricTest > classMethod FAILED
                java.lang.UnsupportedOperationException
                at DefaultSdkProvider.java:170
        """.trimIndent()

        val diagnosis = BuildFailureAnalyzer.analyze(log)
        assertEquals("JDK Version Mismatch", diagnosis.category)
        assertEquals(".github/workflows/build-apk.yml", diagnosis.suspectedFile)
        assertFalse(diagnosis.canRetryJob)
    }
}
