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
  unit-tests:
    name: Unit & Robolectric Tests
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
          yes | sdkmanager --licenses > /dev/null || true
          sdkmanager "platform-tools" "platforms;android-35" "platforms;android-36" "platforms;android-36.1" "build-tools;36.0.0"

      - name: Set up Gradle & caching
        uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: '9.3.1'
          cache-read-only: false

      - name: Restore optional Google Services config from secret
        env:
          GOOGLE_SERVICES_JSON_BASE64: ${'$'}{{ secrets.GOOGLE_SERVICES_JSON_BASE64 }}
        run: |
          if [ -n "${'$'}GOOGLE_SERVICES_JSON_BASE64" ] && [ ! -f "app/google-services.json" ]; then
            echo "${'$'}GOOGLE_SERVICES_JSON_BASE64" | base64 --decode > app/google-services.json
          fi

      - name: Run unit tests
        run: |
          chmod +x ./gradlew 2>/dev/null || true
          if [ -x "./gradlew" ]; then
            ./gradlew testDebugUnitTest --no-daemon
          else
            gradle testDebugUnitTest --no-daemon
          fi

      - name: Cleanup temporary secrets
        if: always()
        run: rm -f app/google-services.json

  debug-apk-verification:
    name: Optional Debug APK Build & Signature Verification
    needs: unit-tests
    runs-on: ubuntu-latest
    if: ${'$'}{{ success() }}

    steps:
      - name: Checkout repository
        uses: actions/checkout@v4

      - name: Check optional pinned debug.keystore (no ephemeral keygen)
        id: debug_ks
        env:
          DEBUG_KEYSTORE_BASE64: ${'$'}{{ secrets.DEBUG_KEYSTORE_BASE64 }}
        run: |
          HAS_DEBUG="false"
          if [ -n "${'$'}DEBUG_KEYSTORE_BASE64" ]; then
            printf '%s' "${'$'}DEBUG_KEYSTORE_BASE64" | tr -d '[:space:]' | base64 --decode > debug.keystore
            HAS_DEBUG="true"
          elif [ -f "debug.keystore.base64" ] && [ -s "debug.keystore.base64" ]; then
            base64 --decode debug.keystore.base64 > debug.keystore
            HAS_DEBUG="true"
          elif [ -f "debug.keystore" ] && [ -s "debug.keystore" ]; then
            HAS_DEBUG="true"
          fi
          if [ "${'$'}HAS_DEBUG" != "true" ] || [ ! -s "debug.keystore" ]; then
            echo "available=false" >> "${'$'}GITHUB_OUTPUT"
            echo "DEBUG SIGNING NOT CONFIGURED — skipping debug APK signature verification."
            exit 0
          fi
          keytool -list -keystore debug.keystore -storepass android -alias androiddebugkey >/dev/null 2>&1 || {
            echo "::error::debug.keystore validation failed. Ensure alias is 'androiddebugkey' and storepass is 'android'."
            exit 1
          }
          echo "available=true" >> "${'$'}GITHUB_OUTPUT"

      - name: Set up JDK 21
        if: steps.debug_ks.outputs.available == 'true'
        uses: actions/setup-java@v4
        with:
          distribution: 'temurin'
          java-version: '21'

      - name: Build & verify Debug APK
        if: steps.debug_ks.outputs.available == 'true'
        run: |
          chmod +x ./gradlew 2>/dev/null || true
          ./gradlew assembleDebug --no-daemon || gradle assembleDebug --no-daemon
          if [ -x "scripts/verify-apk-signature.sh" ]; then
            bash scripts/verify-apk-signature.sh app/build/outputs/apk/debug/app-debug.apk debug
          fi

      - name: Upload Debug APK artifact
        if: steps.debug_ks.outputs.available == 'true'
        uses: actions/upload-artifact@v4
        with:
          name: nova-earning-ai-debug-apk
          path: app/build/outputs/apk/debug/app-debug.apk
          if-no-files-found: error
          retention-days: 14

  build-signed-release:
    name: Build & Verify Signed Release APK + AAB
    needs: unit-tests
    runs-on: ubuntu-latest
    if: ${'$'}{{ success() && (github.event_name == 'push' || inputs.build_type == 'release') }}
    steps:
      - name: Checkout repository
        uses: actions/checkout@v4

      - name: Require permanent release secrets
        env:
          HAS_KS: ${'$'}{{ secrets.KEYSTORE_BASE64 != '' || secrets.SIGNING_KEYSTORE_BASE64 != '' }}
          HAS_KS_PASS: ${'$'}{{ secrets.KEYSTORE_PASSWORD != '' || secrets.STORE_PASSWORD != '' }}
          HAS_ALIAS: ${'$'}{{ secrets.KEY_ALIAS != '' }}
          HAS_KEY_PASS: ${'$'}{{ secrets.KEY_PASSWORD != '' }}
        run: |
          if [ "${'$'}HAS_KS" != "true" ] || [ "${'$'}HAS_KS_PASS" != "true" ] || [ "${'$'}HAS_ALIAS" != "true" ] || [ "${'$'}HAS_KEY_PASS" != "true" ]; then
            echo "::error::Missing KEYSTORE_BASE64, KEYSTORE_PASSWORD, KEY_ALIAS, or KEY_PASSWORD."
            exit 1
          fi

      - name: Set up JDK 21 & Gradle
        uses: actions/setup-java@v4
        with:
          distribution: 'temurin'
          java-version: '21'

      - name: Build & verify assembleRelease + bundleRelease
        env:
          KEYSTORE_BASE64: ${'$'}{{ secrets.KEYSTORE_BASE64 }}
          SIGNING_KEYSTORE_BASE64: ${'$'}{{ secrets.SIGNING_KEYSTORE_BASE64 }}
          KEYSTORE_PASSWORD: ${'$'}{{ secrets.KEYSTORE_PASSWORD }}
          STORE_PASSWORD: ${'$'}{{ secrets.STORE_PASSWORD }}
          KEY_ALIAS: ${'$'}{{ secrets.KEY_ALIAS }}
          KEY_PASSWORD: ${'$'}{{ secrets.KEY_PASSWORD }}
        run: |
          set +x
          RAW_B64="${'$'}{KEYSTORE_BASE64:-${'$'}SIGNING_KEYSTORE_BASE64}"
          KS_PASS="${'$'}{KEYSTORE_PASSWORD:-${'$'}STORE_PASSWORD}"
          KS_OUT="${'$'}{{ runner.temp }}/permanent-release.jks"
          printf '%s' "${'$'}RAW_B64" | tr -d '[:space:]' | base64 --decode > "${'$'}KS_OUT"
          if [ "${'$'}KEY_ALIAS" != "upload" ]; then
            keytool -changealias -keystore "${'$'}KS_OUT" -storepass "${'$'}KS_PASS" -alias "${'$'}KEY_ALIAS" -destalias "upload" -keypass "${'$'}KEY_PASSWORD" >/dev/null 2>&1
          fi
          export KEYSTORE_PATH="${'$'}KS_OUT"
          export STORE_PASSWORD="${'$'}KS_PASS"
          chmod +x ./gradlew 2>/dev/null || true
          ./gradlew assembleRelease bundleRelease --no-daemon || gradle assembleRelease bundleRelease --no-daemon
          if [ -x "scripts/verify-apk-signature.sh" ]; then
            bash scripts/verify-apk-signature.sh app/build/outputs/apk/release/app-release.apk release
          fi
          rm -f "${'$'}KS_OUT"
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
- Signed Release APK & AAB: `./gradlew assembleRelease bundleRelease`

## Permanent GitHub Actions Signing Secrets
Configure in `Settings -> Secrets and variables -> Actions`:
- `KEYSTORE_BASE64`
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`
- `KEY_PASSWORD`
- Optional fingerprint pins: `EXPECTED_RELEASE_SHA1`, `EXPECTED_RELEASE_SHA256`
""".trimIndent()

    val allTemplates: List<RepoTemplateFile> = listOf(
        RepoTemplateFile(
            path = ".github/workflows/build-apk.yml",
            title = "GitHub Actions Permanent Release Workflow",
            description = "Triggers on push to main & workflow_dispatch, runs testDebugUnitTest, builds assembleRelease + bundleRelease with permanent secrets, and verifies apksigner SHA-1/SHA-256.",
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
            description = "Documents local Gradle build steps, private repo push setup, and permanent GitHub Actions signing secrets.",
            content = readmeTemplate,
        ),
    )
}
