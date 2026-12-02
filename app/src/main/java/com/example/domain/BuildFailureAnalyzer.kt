package com.example.domain

import com.example.data.model.FailureDiagnosis

object BuildFailureAnalyzer {

    private val kotlinErrorRegex = Regex("""e:\s+file://([^\s:]+):(\d+):(\d+)\s+(.+)""")
    private val aaptErrorRegex = Regex("""AAPT:\s+error:\s+(.+)""")
    private val taskFailedRegex = Regex("""Execution failed for task '([^']+)'""")
    private val testFailedRegex = Regex("""([A-Za-z0-9_.]+)\s*>\s*([^\n]+)\s+FAILED""")

    fun analyze(logs: String): FailureDiagnosis {
        if (logs.isBlank()) {
            return FailureDiagnosis(
                category = "Empty Build Log",
                summary = "No log output was returned by GitHub Actions for this job.",
                suspectedFile = null,
                lineHint = null,
                suggestedFix = "Open the workflow run on GitHub or re-run failed jobs to capture full Gradle logs.",
                errorExcerpt = "No error lines captured.",
                canRetryJob = true,
            )
        }

        val lines = logs.lines()
        val errorLines = lines.filter { line ->
            line.contains("error:", ignoreCase = true) ||
                line.contains("FAILURE:", ignoreCase = true) ||
                line.contains("FAILED", ignoreCase = false) ||
                line.contains("Exception", ignoreCase = false) ||
                line.startsWith("e: ")
        }.takeLast(12)
        val excerpt = if (errorLines.isNotEmpty()) {
            errorLines.joinToString("\n")
        } else {
            lines.takeLast(12).joinToString("\n")
        }

        // 1. Kotlin compilation error
        kotlinErrorRegex.find(logs)?.let { match ->
            val file = match.groupValues[1].substringAfterLast("NOVA-EARNING-AI/").substringAfterLast("workspace/")
            val line = match.groupValues[2]
            val msg = match.groupValues[4].trim()
            return FailureDiagnosis(
                category = "Kotlin Compilation Error",
                summary = msg,
                suspectedFile = file,
                lineHint = "Line $line",
                suggestedFix = "Fix the Kotlin type, import, or symbol issue in $file at line $line, then commit and push to main.",
                errorExcerpt = excerpt,
                canRetryJob = false,
            )
        }

        // 2. JDK version mismatch (AGP / Robolectric SDK 36) — check before generic test failure regex
        if (logs.contains("Unsupported class file major version", ignoreCase = true) ||
            logs.contains("requires Java", ignoreCase = true) ||
            logs.contains("DefaultSdkProvider", ignoreCase = true)
        ) {
            return FailureDiagnosis(
                category = "JDK Version Mismatch",
                summary = "Gradle, AGP, or Robolectric Android SDK 36 requires JDK 21 in the CI runner.",
                suspectedFile = ".github/workflows/build-apk.yml",
                lineHint = "actions/setup-java@v4 -> java-version: '21'",
                suggestedFix = "Ensure actions/setup-java@v4 uses java-version: '21' in .github/workflows/build-apk.yml.",
                errorExcerpt = excerpt,
                canRetryJob = false,
            )
        }

        // 2b. Unit test failure
        testFailedRegex.find(logs)?.let { match ->
            val suite = match.groupValues[1]
            val testName = match.groupValues[2]
            return FailureDiagnosis(
                category = "Unit Test Failure",
                summary = "$suite -> $testName failed during testDebugUnitTest.",
                suspectedFile = "app/src/test/",
                lineHint = testName,
                suggestedFix = "Run `gradle testDebugUnitTest` locally, update the assertion or fix the regression in $suite, and push to main.",
                errorExcerpt = excerpt,
                canRetryJob = false,
            )
        }

        // 3. AAPT2 / Android resource error
        aaptErrorRegex.find(logs)?.let { match ->
            return FailureDiagnosis(
                category = "Android Resource Error (AAPT2)",
                summary = match.groupValues[1].trim(),
                suspectedFile = "app/src/main/res/",
                lineHint = null,
                suggestedFix = "Verify XML drawables, strings, or mipmap resources have no duplicate names or malformed PNG headers.",
                errorExcerpt = excerpt,
                canRetryJob = false,
            )
        }

        // 4. Keystore / Release signing error
        if (logs.contains("keystore", ignoreCase = true) ||
            logs.contains("apksigner", ignoreCase = true) ||
            logs.contains("SigningConfig", ignoreCase = true) ||
            logs.contains("SHA-256 mismatch", ignoreCase = true)
        ) {
            return FailureDiagnosis(
                category = "APK Signing Configuration Error",
                summary = "Permanent release keystore, password, or SHA-1/SHA-256 certificate verification failed.",
                suspectedFile = ".github/workflows/build-apk.yml",
                lineHint = "KEYSTORE_BASE64 / KEYSTORE_PASSWORD / KEY_ALIAS / KEY_PASSWORD",
                suggestedFix = "Verify GitHub Actions secrets KEYSTORE_BASE64, KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD match your permanent certificate and EXPECTED_RELEASE_SHA1/SHA256 pins.",
                errorExcerpt = excerpt,
                canRetryJob = true,
            )
        }

        // 4b. Obsolete Android SDK 'tools' package failure
        if (logs.contains("Failed to find package 'tools'", ignoreCase = true) ||
            logs.contains("sdkmanager failed with exit code", ignoreCase = true)
        ) {
            return FailureDiagnosis(
                category = "Android SDK Package Error (Obsolete 'tools')",
                summary = "The workflow attempted to install the deprecated 'tools' SDK package via sdkmanager.",
                suspectedFile = ".github/workflows/build-apk.yml",
                lineHint = "android-actions/setup-android@v4 -> packages",
                suggestedFix = "Use android-actions/setup-android@v4 with explicit packages ('platform-tools platforms;android-36 platforms;android-36.1 build-tools;36.0.0') and remove 'tools'.",
                errorExcerpt = excerpt,
                canRetryJob = false,
            )
        }

        // 4c. KSP / IntelliJ ApplicationManager null crash
        if (logs.contains("ApplicationManager.getApplication() is null", ignoreCase = true)) {
            return FailureDiagnosis(
                category = "KSP Compiler Compatibility Error",
                summary = "KSP failed initializing IntelliJ ApplicationManager in headless Gradle CI.",
                suspectedFile = "gradle/libs.versions.toml",
                lineHint = "googleDevtoolsKsp = \"2.3.14\"",
                suggestedFix = "Align KSP with Kotlin 2.4.21 (use KSP 2.3.14+) and ensure Gradle runs on JDK 21.",
                errorExcerpt = excerpt,
                canRetryJob = false,
            )
        }

        // 5. JDK version mismatch (AGP / Robolectric SDK 36)
        if (logs.contains("Unsupported class file major version", ignoreCase = true) ||
            logs.contains("requires Java", ignoreCase = true) ||
            logs.contains("DefaultSdkProvider", ignoreCase = true)
        ) {
            return FailureDiagnosis(
                category = "JDK Version Mismatch",
                summary = "Gradle, AGP, or Robolectric Android SDK 36 requires JDK 21 in the CI runner.",
                suspectedFile = ".github/workflows/build-apk.yml",
                lineHint = "actions/setup-java@v4 -> java-version: '21'",
                suggestedFix = "Ensure actions/setup-java@v4 uses java-version: '21' in .github/workflows/build-apk.yml.",
                errorExcerpt = excerpt,
                canRetryJob = false,
            )
        }

        // 6. gradlew permission denied
        if (logs.contains("./gradlew: Permission denied", ignoreCase = true)) {
            return FailureDiagnosis(
                category = "Gradle Wrapper Permission",
                summary = "./gradlew is missing executable permissions on Linux runner.",
                suspectedFile = ".github/workflows/build-apk.yml",
                lineHint = "chmod +x ./gradlew",
                suggestedFix = "Add `chmod +x ./gradlew` before running Gradle tasks or use `gradle/actions/setup-gradle@v4`.",
                errorExcerpt = excerpt,
                canRetryJob = false,
            )
        }

        // 7. Network / Transient dependency resolution error
        if (logs.contains("Could not resolve", ignoreCase = true) ||
            logs.contains("Read timed out", ignoreCase = true) ||
            logs.contains("502 Bad Gateway", ignoreCase = true) ||
            logs.contains("503 Service Unavailable", ignoreCase = true)
        ) {
            return FailureDiagnosis(
                category = "Dependency / Network Transient Error",
                summary = "Gradle failed to download a dependency or timed out contacting Maven/Google repositories.",
                suspectedFile = "gradle/libs.versions.toml",
                lineHint = null,
                suggestedFix = "Retry failed jobs first. If persistent, verify library version coordinates in gradle/libs.versions.toml.",
                errorExcerpt = excerpt,
                canRetryJob = true,
            )
        }

        val failedTask = taskFailedRegex.find(logs)?.groupValues?.getOrNull(1)
        return FailureDiagnosis(
            category = if (failedTask != null) "Gradle Task Failure ($failedTask)" else "CI Build Error",
            summary = "Build failed${if (failedTask != null) " in task $failedTask" else ""}. Review the captured error excerpt below.",
            suspectedFile = null,
            lineHint = failedTask,
            suggestedFix = "Inspect the error lines in Logs & Recovery, fix the underlying file, commit, and re-trigger the build.",
            errorExcerpt = excerpt,
            canRetryJob = true,
        )
    }
}
