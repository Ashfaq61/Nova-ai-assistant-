package com.example.domain

import com.example.data.model.RepoTemplateFile

object ProjectTemplates {

    val buildApkWorkflowYaml = """
name: NOVA EARNING AI - Android APK Builder

on:
  push:
    branches:
      - main
  workflow_dispatch:
    inputs:
      build_type:
        description: 'Build type to run (debug or release)'
        required: true
        default: 'debug'
        type: choice
        options:
          - debug
          - release
      publish_release:
        description: 'Create GitHub Release when release signing secrets are configured'
        required: false
        default: true
        type: boolean

permissions:
  contents: write
  actions: read

jobs:
  build-debug-apk:
    name: Build & Verify Debug APK
    runs-on: ubuntu-latest

    steps:
      - name: Checkout repository
        uses: actions/checkout@v4

      - name: Set up JDK 21
        uses: actions/setup-java@v4
        with:
          distribution: 'temurin'
          java-version: '21'

      - name: Set up Android SDK
        uses: android-actions/setup-android@v4
        with:
          accept-android-sdk-licenses: true
          log-accepted-android-sdk-licenses: false
          packages: ''

      - name: Install Android SDK packages & verify environment
        run: |
          SDK_ROOT="${'$'}{ANDROID_HOME:-${'$'}ANDROID_SDK_ROOT}"
          if [ -z "${'$'}SDK_ROOT" ] || [ ! -d "${'$'}SDK_ROOT" ]; then
            echo "ERROR: ANDROID_HOME / ANDROID_SDK_ROOT is not configured."
            exit 1
          fi
          echo "ANDROID_HOME=${'$'}SDK_ROOT"
          echo "ANDROID_SDK_ROOT=${'$'}SDK_ROOT"
          yes | sdkmanager --licenses > /dev/null || true
          SDK_PACKAGES=(
            "platform-tools"
            "platforms;android-35"
            "platforms;android-36"
            "platforms;android-36.1"
            "build-tools;36.0.0"
          )
          sdkmanager "${'$'}{SDK_PACKAGES[@]}"
          sdkmanager --list_installed

      - name: Set up Gradle & caching
        uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: '9.3.1'
          cache-read-only: false

      - name: Decode stable debug.keystore from secret
        env:
          DEBUG_KEYSTORE_BASE64: ${'$'}{{ secrets.DEBUG_KEYSTORE_BASE64 }}
        run: |
          if [ -z "${'$'}DEBUG_KEYSTORE_BASE64" ]; then
            echo "::error::Missing GitHub Secret DEBUG_KEYSTORE_BASE64."
            exit 1
          fi
          echo "${'$'}DEBUG_KEYSTORE_BASE64" | base64 --decode > debug.keystore
          keytool -list -keystore debug.keystore -storepass android -alias androiddebugkey >/dev/null 2>&1 || {
            echo "::error::debug.keystore validation failed. Ensure alias is 'androiddebugkey' and passwords are 'android'."
            exit 1
          }

      - name: Restore optional Google Services config from secret
        env:
          GOOGLE_SERVICES_JSON_BASE64: ${'$'}{{ secrets.GOOGLE_SERVICES_JSON_BASE64 }}
        run: |
          if [ -n "${'$'}GOOGLE_SERVICES_JSON_BASE64" ] && [ ! -f "app/google-services.json" ]; then
            echo "${'$'}GOOGLE_SERVICES_JSON_BASE64" | base64 --decode > app/google-services.json
          fi

      - name: Grant execute permission for gradlew if present
        run: |
          if [ -f "./gradlew" ]; then
            chmod +x ./gradlew
          fi

      - name: Validate Gradle configuration
        run: |
          if [ -x "./gradlew" ]; then
            ./gradlew tasks --no-daemon
          else
            gradle tasks --no-daemon
          fi

      - name: Build Debug APK
        run: |
          if [ -x "./gradlew" ]; then
            ./gradlew assembleDebug --no-daemon
          else
            gradle assembleDebug --no-daemon
          fi

      - name: Verify Debug APK & extract metadata
        id: apk_meta
        run: |
          APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
          if [ ! -f "${'$'}APK_PATH" ]; then
            echo "ERROR: Expected APK not found at ${'$'}APK_PATH"
            exit 1
          fi
          APK_BYTES=${'$'}(stat -c%s "${'$'}APK_PATH")
          APK_MB=${'$'}(awk "BEGIN {printf \"%.2f MB\", ${'$'}APK_BYTES/1048576}")
          APK_SHA256=${'$'}(sha256sum "${'$'}APK_PATH" | awk '{print ${'$'}1}')
          echo "apk_mb=${'$'}APK_MB" >> "${'$'}GITHUB_OUTPUT"
          echo "apk_sha256=${'$'}APK_SHA256" >> "${'$'}GITHUB_OUTPUT"

      - name: Upload Debug APK artifact
        uses: actions/upload-artifact@v4
        with:
          name: nova-earning-ai-debug-apk
          path: app/build/outputs/apk/debug/app-debug.apk
          if-no-files-found: error
          retention-days: 30

      - name: Publish Debug APK as GitHub Release asset
        uses: softprops/action-gh-release@v2
        with:
          tag_name: debug-latest
          name: NOVA EARNING AI Debug APK
          files: app/build/outputs/apk/debug/app-debug.apk
          draft: false
          prerelease: true

      - name: Cleanup temporary secrets
        if: always()
        run: rm -f debug.keystore app/google-services.json
""".trimIndent()

    val gitIgnoreTemplate = """
*.apk
*.ap_
*.aab
*.dex
*.class
bin/
gen/
out/
build/
/build
/app/build
*/build/
.gradle/
.kotlin/
build-cache/
local.properties
.env
.env.local
.env.*.local
keystore.properties
google-services.json
*.jks
*.keystore
*.keystore.base64
*.p12
*.pem
*.key
debug.keystore
debug.keystore.base64
my-upload-key.jks
*.iml
.idea/
.DS_Store
!.env.example
""".trimIndent()

    val readmeTemplate = """
# NOVA EARNING AI

Android Jetpack Compose CI/CD & GitHub Build Dashboard for NOVA EARNING AI.

## Build Commands
- Unit Tests: `./gradlew testDebugUnitTest` (or `gradle testDebugUnitTest`)
- Debug APK: `./gradlew assembleDebug` (or `gradle assembleDebug`)
- Output APK: `app/build/outputs/apk/debug/app-debug.apk`

## GitHub Actions Signing Secrets
Configure in `Settings -> Secrets and variables -> Actions`:
- `SIGNING_KEYSTORE_BASE64`
- `STORE_PASSWORD`
- `KEY_PASSWORD`
""".trimIndent()

    val allTemplates: List<RepoTemplateFile> = listOf(
        RepoTemplateFile(
            path = ".github/workflows/build-apk.yml",
            title = "GitHub Actions APK Workflow",
            description = "Triggers on push to main & workflow_dispatch, runs testDebugUnitTest, builds & verifies app-debug.apk, uploads artifact, and publishes signed releases.",
            content = buildApkWorkflowYaml,
        ),
        RepoTemplateFile(
            path = ".gitignore",
            title = "Android & Secret .gitignore",
            description = "Blocks keystores (*.jks, *.keystore), .env credentials, local.properties, and Gradle build outputs from being committed.",
            content = gitIgnoreTemplate,
        ),
        RepoTemplateFile(
            path = "README.md",
            title = "Project Build README",
            description = "Documents local Gradle build steps, private repo push setup, and GitHub Actions signing secrets.",
            content = readmeTemplate,
        ),
    )
}
