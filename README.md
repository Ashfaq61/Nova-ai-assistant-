# NOVA EARNING AI

Android Jetpack Compose CI/CD & GitHub Build Dashboard for **NOVA EARNING AI**, complete with an automated GitHub Actions APK builder, certificate-verified release publishing, and in-app GitHub integration.

---

## 1. Local Build & Test Instructions

### Prerequisites
- **JDK 17** (Temurin / OpenJDK 17)
- **Android SDK** (Compile SDK 36, Min SDK 24, Target SDK 36)
- **Gradle 9.3.1** (or Android Studio / Gradle Wrapper)

### Run Unit Tests
```bash
./gradlew testDebugUnitTest
# Or when using system Gradle:
gradle testDebugUnitTest
```

### Build Debug APK
```bash
./gradlew assembleDebug
# Or when using system Gradle:
gradle assembleDebug
```
Expected output:
```text
app/build/outputs/apk/debug/app-debug.apk
```

### Build Signed Release APK
Set environment variables (never commit keystores or passwords):
```bash
export KEYSTORE_PATH=/path/to/my-upload-key.jks
export STORE_PASSWORD="your-store-password"
export KEY_PASSWORD="your-key-password"
./gradlew assembleRelease
```

---

## 2. GitHub Repository Setup (`NOVA-EARNING-AI`)

1. Create a **Private** repository named `NOVA-EARNING-AI` on GitHub (or use the **Repo & Push** tab directly inside the Nova Earning AI app).
2. Verify `.gitignore` excludes `*.jks`, `*.keystore`, `.env`, `local.properties`, and `build/`.
3. Initialize and push from your local machine:
```bash
git init -b main
git add .
git commit -m "chore: initial NOVA EARNING AI Android project and CI workflow"
git remote add origin https://github.com/<YOUR_GITHUB_USERNAME>/NOVA-EARNING-AI.git
git push -u origin main
```

---

## 3. GitHub Actions Automatic APK Builder

The workflow at `.github/workflows/build-apk.yml` runs automatically on every `push` to `main` and via manual `workflow_dispatch`:
1. Sets up **JDK 17**, **Android SDK**, and **Gradle 9.3.1** with dependency caching.
2. Validates the Gradle project (`tasks --no-daemon`).
3. Runs unit & Robolectric tests (`testDebugUnitTest`).
4. Builds `app/build/outputs/apk/debug/app-debug.apk`.
5. Verifies the APK exists, computes its SHA-256 checksum and size, and uploads the `nova-earning-ai-debug-apk` artifact.
6. Writes a Markdown build summary with version metadata and artifact details.

---

## 4. Release Signing & Automated GitHub Releases

To enable signed Release APKs and automatic versioned GitHub Releases using a consistent signing certificate across updates:

1. Generate a permanent upload keystore once (never regenerate per release):
```bash
keytool -genkeypair -v -keystore my-upload-key.jks \
  -alias upload -keyalg RSA -keysize 2048 -validity 10000
```
2. Base64-encode the keystore:
```bash
base64 -w 0 my-upload-key.jks
```
3. Add the following **Repository Secrets** in GitHub (`Settings -> Secrets and variables -> Actions`):
   - `SIGNING_KEYSTORE_BASE64`: Base64 string of `my-upload-key.jks`
   - `STORE_PASSWORD`: Keystore password
   - `KEY_PASSWORD`: Key password for the `upload` alias
4. Increment `versionCode` and `versionName` in `app/build.gradle.kts` before each release push.
5. Verify any downloaded release APK signature locally:
```bash
apksigner verify --verbose --print-certs app-release.apk
```

---

## 5. Security Safeguards

- API keys, GitHub tokens, and keystore passwords are **never** hardcoded or committed to source control.
- The in-app GitHub token is encrypted at rest using **Android Keystore (AES-256-GCM)** and stored via Jetpack DataStore.
- Failed or unverified builds never publish a GitHub Release.
