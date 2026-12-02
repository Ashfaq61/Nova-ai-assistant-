#!/usr/bin/env bash
set -euo pipefail

if [[ $# -lt 2 ]]; then
  echo "Usage: $0 <apk_path> <release|debug> [previous_apk_path]" >&2
  exit 1
fi

APK_PATH="$1"
BUILD_MODE="$2"
PREV_APK_PATH="${3:-}"
IDENTITY_FILE="${IDENTITY_FILE:-signing-identity.properties}"
VERSION_FILE="${VERSION_FILE:-version.properties}"

if [[ ! -f "$APK_PATH" || ! -s "$APK_PATH" ]]; then
  echo "ERROR: APK missing or empty at $APK_PATH" >&2
  exit 1
fi

SDK_ROOT="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [[ -z "$SDK_ROOT" || ! -d "$SDK_ROOT/build-tools" ]]; then
  echo "ERROR: ANDROID_HOME / ANDROID_SDK_ROOT build-tools not found." >&2
  exit 1
fi

APKSIGNER="$(find "$SDK_ROOT/build-tools" -name apksigner | sort -V | tail -n 1)"
AAPT2="$(find "$SDK_ROOT/build-tools" -name aapt2 | sort -V | tail -n 1)"
if [[ -z "$APKSIGNER" || -z "$AAPT2" ]]; then
  echo "ERROR: apksigner or aapt2 missing inside $SDK_ROOT/build-tools" >&2
  exit 1
fi

read_prop() {
  local file="$1"
  local key="$2"
  if [[ -f "$file" ]]; then
    grep -E "^${key}=" "$file" | head -n1 | cut -d'=' -f2- | tr -d '\r'
  fi
}

normalize_hex() {
  echo "$1" | tr -d ':' | tr '[:lower:]' '[:upper:]' | tr -d '[:space:]'
}

format_colon_hex() {
  echo "$1" | sed -E 's/(..)/\1:/g; s/:$//'
}

EXPECTED_APP_ID="$(read_prop "$IDENTITY_FILE" PERMANENT_APPLICATION_ID)"
EXPECTED_APP_ID="${EXPECTED_APP_ID:-com.aistudio.novaearning.k7x9m2}"
MIN_LOCKED_CODE="$(read_prop "$VERSION_FILE" MIN_LOCKED_VERSION_CODE)"
MIN_LOCKED_CODE="${MIN_LOCKED_CODE:-2}"

# 1. Manifest & package verification via aapt2
BADGING="$("$AAPT2" dump badging "$APK_PATH" 2>&1)"
PKG_LINE="$(echo "$BADGING" | grep -E "^package:" | head -n1)"
PKG_NAME="$(echo "$PKG_LINE" | sed -nE "s/^package:[[:space:]]+name='([^']+)'.*/\1/p")"
PKG_CODE="$(echo "$PKG_LINE" | sed -nE "s/.*[[:space:]]versionCode='([^']+)'.*/\1/p")"
PKG_VER="$(echo "$PKG_LINE" | sed -nE "s/.*[[:space:]]versionName='([^']+)'.*/\1/p")"

if [[ "$PKG_NAME" != "$EXPECTED_APP_ID" ]]; then
  echo "ERROR: APK applicationId '$PKG_NAME' does NOT match locked permanent ID '$EXPECTED_APP_ID'!" >&2
  exit 1
fi
if ! [[ "$PKG_CODE" =~ ^[0-9]+$ ]] || [[ "$PKG_CODE" -lt "$MIN_LOCKED_CODE" ]]; then
  echo "ERROR: APK versionCode '$PKG_CODE' violates MIN_LOCKED_VERSION_CODE '$MIN_LOCKED_CODE'!" >&2
  exit 1
fi

# Reject accidental split APKs or bundles
if echo "$BADGING" | grep -qE "split='[^']+'"; then
  echo "ERROR: Split APK detected. Releases must be standalone universal APKs." >&2
  exit 1
fi

# 2. Cryptographic APK signature verification via apksigner
VERIFY_OUT="$("$APKSIGNER" verify --verbose --print-certs "$APK_PATH" 2>&1)" || {
  echo "ERROR: apksigner verify FAILED (APK is unsigned or corrupted)!" >&2
  echo "$VERIFY_OUT" >&2
  exit 1
}

SIGNER_DN="$(echo "$VERIFY_OUT" | grep -E "Signer #1 certificate DN:" | head -n1 | sed -E 's/.*DN:\s*//')"
ACTUAL_SHA256="$(normalize_hex "$(echo "$VERIFY_OUT" | grep -E "Signer #1 certificate SHA-256 digest:" | head -n1 | awk '{print $NF}')")"
ACTUAL_SHA1="$(normalize_hex "$(echo "$VERIFY_OUT" | grep -E "Signer #1 certificate SHA-1 digest:" | head -n1 | awk '{print $NF}')")"

if [[ -z "$ACTUAL_SHA256" || -z "$ACTUAL_SHA1" ]]; then
  echo "ERROR: Failed to extract SHA-1/SHA-256 certificate fingerprints from $APK_PATH" >&2
  exit 1
fi

# 3. Mode-specific expected permanent certificate validation
DEBUG_SHA1="$(normalize_hex "$(read_prop "$IDENTITY_FILE" EXPECTED_DEBUG_CERT_SHA1)")"
DEBUG_SHA256="$(normalize_hex "$(read_prop "$IDENTITY_FILE" EXPECTED_DEBUG_CERT_SHA256)")"

if [[ "$BUILD_MODE" == "release" ]]; then
  if [[ "$SIGNER_DN" == *"CN=Android Debug"* ]] || [[ -n "$DEBUG_SHA256" && "$ACTUAL_SHA256" == "$DEBUG_SHA256" ]]; then
    echo "ERROR: Production release APK is signed with a debug certificate ($SIGNER_DN)! Aborting." >&2
    exit 1
  fi
  PIN_SHA1="$(normalize_hex "${EXPECTED_RELEASE_SHA1:-$(read_prop "$IDENTITY_FILE" EXPECTED_RELEASE_CERT_SHA1)}")"
  PIN_SHA256="$(normalize_hex "${EXPECTED_RELEASE_SHA256:-$(read_prop "$IDENTITY_FILE" EXPECTED_RELEASE_CERT_SHA256)}")"
  if [[ -n "$PIN_SHA1" && "$ACTUAL_SHA1" != "$PIN_SHA1" ]]; then
    echo "ERROR: Release SHA-1 mismatch! Expected=$(format_colon_hex "$PIN_SHA1"), Actual=$(format_colon_hex "$ACTUAL_SHA1")" >&2
    exit 1
  fi
  if [[ -n "$PIN_SHA256" && "$ACTUAL_SHA256" != "$PIN_SHA256" ]]; then
    echo "ERROR: Release SHA-256 mismatch! Expected=$(format_colon_hex "$PIN_SHA256"), Actual=$(format_colon_hex "$ACTUAL_SHA256")" >&2
    exit 1
  fi
elif [[ "$BUILD_MODE" == "debug" ]]; then
  if [[ -n "$DEBUG_SHA1" && "$ACTUAL_SHA1" != "$DEBUG_SHA1" ]]; then
    echo "ERROR: Debug SHA-1 mismatch! Expected=$(format_colon_hex "$DEBUG_SHA1"), Actual=$(format_colon_hex "$ACTUAL_SHA1")" >&2
    exit 1
  fi
  if [[ -n "$DEBUG_SHA256" && "$ACTUAL_SHA256" != "$DEBUG_SHA256" ]]; then
    echo "ERROR: Debug SHA-256 mismatch! Expected=$(format_colon_hex "$DEBUG_SHA256"), Actual=$(format_colon_hex "$ACTUAL_SHA256")" >&2
    exit 1
  fi
else
  echo "ERROR: Invalid verification mode '$BUILD_MODE' (expected 'release' or 'debug')." >&2
  exit 1
fi

# 4. Compare against previously released APK (if supplied)
PREV_STATUS="N/A (no previous APK provided)"
if [[ -n "$PREV_APK_PATH" && -f "$PREV_APK_PATH" ]]; then
  PREV_BADGING="$("$AAPT2" dump badging "$PREV_APK_PATH" 2>&1)"
  PREV_LINE="$(echo "$PREV_BADGING" | grep -E "^package:" | head -n1)"
  PREV_PKG="$(echo "$PREV_LINE" | sed -nE "s/^package:[[:space:]]+name='([^']+)'.*/\1/p")"
  PREV_CODE="$(echo "$PREV_LINE" | sed -nE "s/.*[[:space:]]versionCode='([^']+)'.*/\1/p")"
  if [[ "$PREV_PKG" != "$PKG_NAME" ]]; then
    echo "ERROR: Previous APK applicationId ($PREV_PKG) != current ($PKG_NAME)." >&2
    exit 1
  fi
  if [[ "$PREV_CODE" =~ ^[0-9]+$ && "$PKG_CODE" -lt "$PREV_CODE" ]]; then
    echo "ERROR: Version rollback vs previous APK! current=$PKG_CODE < previous=$PREV_CODE" >&2
    exit 1
  fi
  PREV_VERIFY="$("$APKSIGNER" verify --verbose --print-certs "$PREV_APK_PATH" 2>&1)" || {
    echo "ERROR: Previous APK failed apksigner verification." >&2
    exit 1
  }
  PREV_SHA1="$(normalize_hex "$(echo "$PREV_VERIFY" | grep -E "Signer #1 certificate SHA-1 digest:" | head -n1 | awk '{print $NF}')")"
  PREV_SHA256="$(normalize_hex "$(echo "$PREV_VERIFY" | grep -E "Signer #1 certificate SHA-256 digest:" | head -n1 | awk '{print $NF}')")"
  if [[ "$ACTUAL_SHA1" != "$PREV_SHA1" || "$ACTUAL_SHA256" != "$PREV_SHA256" ]]; then
    echo "ERROR: Signing certificate changed vs previous release APK!" >&2
    echo "  Previous SHA-256: $(format_colon_hex "$PREV_SHA256")" >&2
    echo "  Current  SHA-256: $(format_colon_hex "$ACTUAL_SHA256")" >&2
    exit 1
  fi
  PREV_STATUS="MATCHED_IDENTICAL (prev versionCode=$PREV_CODE)"
fi

echo "=========================================="
echo "APK SIGNATURE VERIFICATION PASSED ($BUILD_MODE)"
echo "Application ID : $PKG_NAME"
echo "Version        : $PKG_VER ($PKG_CODE)"
echo "Signer DN      : $SIGNER_DN"
echo "SHA-1          : $(format_colon_hex "$ACTUAL_SHA1")"
echo "SHA-256        : $(format_colon_hex "$ACTUAL_SHA256")"
echo "Previous APK   : $PREV_STATUS"
echo "=========================================="

if [[ -n "${GITHUB_OUTPUT:-}" ]]; then
  echo "app_id=$PKG_NAME" >> "$GITHUB_OUTPUT"
  echo "version_name=$PKG_VER" >> "$GITHUB_OUTPUT"
  echo "version_code=$PKG_CODE" >> "$GITHUB_OUTPUT"
  echo "cert_sha1=$(format_colon_hex "$ACTUAL_SHA1")" >> "$GITHUB_OUTPUT"
  echo "cert_sha256=$(format_colon_hex "$ACTUAL_SHA256")" >> "$GITHUB_OUTPUT"
  echo "prev_apk_status=$PREV_STATUS" >> "$GITHUB_OUTPUT"
fi
