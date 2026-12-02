# NOVA EARNING AI

Android Jetpack Compose CI/CD & GitHub Build Dashboard for **NOVA EARNING AI**, complete with an automated GitHub Actions APK builder, certificate-verified release publishing, and in-app GitHub integration.

---

## 1. Local Build & Test Instructions

### Prerequisites
- **JDK 21** (Temurin / OpenJDK 21)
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

## 3. GitHub Actions Permanent Release Builder

The workflow at `.github/workflows/build-apk.yml` runs automatically on every `push` to `main` and via manual `workflow_dispatch`:
1. Sets up **JDK 21**, **Android SDK**, and **Gradle 9.3.1**.
2. Runs unit & Robolectric tests (`testDebugUnitTest`) and verifies `app-debug.apk` against the pinned debug certificate.
3. Requires permanent release secrets (never generates ephemeral production keys), atomically bumps monotonic `versionCode` in `version.properties`, and builds BOTH `assembleRelease` and `bundleRelease`.
4. Runs `scripts/verify-apk-signature.sh` and `scripts/verify-aab-signature.sh` to enforce `com.aistudio.novaearning.k7x9m2`, non-debug signing, SHA-1/SHA-256 fingerprint pins, and previous release APK compatibility.
5. Uploads signed `.apk` + `.aab` artifacts and publishes a GitHub Release only if all checks pass.

---

## 4. Permanent Release Signing & GitHub Secrets

To lock one permanent signing certificate across all future updates (installable directly without uninstalling):

1. Generate your ONE permanent production keystore once (never regenerate):
```bash
keytool -genkeypair -v -keystore my-upload-key.jks \
  -alias upload -keyalg RSA -keysize 2048 -validity 10000
```
2. Extract its permanent SHA-1 & SHA-256 fingerprints:
```bash
keytool -list -v -keystore my-upload-key.jks -alias upload
```
3. Base64-encode the keystore:
```bash
base64 -w 0 my-upload-key.jks
```
4. Add the following **Repository Secrets** in GitHub (`Settings -> Secrets and variables -> Actions`):
   - `KEYSTORE_BASE64`: Base64 string of your permanent `.jks` keystore
   - `KEYSTORE_PASSWORD`: Keystore password
   - `KEY_ALIAS`: Key alias inside the keystore (e.g. `upload`)
   - `KEY_PASSWORD`: Private key password
   - Optional pin locks: `EXPECTED_RELEASE_SHA1`, `EXPECTED_RELEASE_SHA256` (also configurable in `signing-identity.properties`)
5. **Existing Debug-App Migration Note:** If your device currently has a debug-signed APK installed (`CN=Android Debug`, SHA-1 `40:02:F6:...`), installing the first permanently-signed release APK requires a one-time clean uninstall after exporting your Backup JSON in **Settings**. All future release updates with the permanent certificate will install directly over it without uninstalling.

---

## 5. Security Safeguards

- API keys, GitHub tokens, and keystore passwords are **never** hardcoded, printed in logs, or committed to source control.
- The in-app GitHub token is encrypted at rest using **Android Keystore (AES-256-GCM)** and stored via Jetpack DataStore.
- Failed tests, unsigned APKs, version rollbacks, or mismatched SHA-1/SHA-256 certificates fail the CI workflow immediately.

