#!/usr/bin/env bash
set -euo pipefail

if [[ $# -lt 1 ]]; then
  echo "Usage: $0 <aab_path> [expected_sha1] [expected_sha256]" >&2
  exit 1
fi

AAB_PATH="$1"
EXPECTED_SHA1="${2:-}"
EXPECTED_SHA256="${3:-}"

if [[ ! -f "$AAB_PATH" || ! -s "$AAB_PATH" ]]; then
  echo "ERROR: AAB missing or empty at $AAB_PATH" >&2
  exit 1
fi

VERIFY_OUT="$(jarsigner -verify "$AAB_PATH" 2>&1)" || {
  echo "ERROR: jarsigner -verify failed for $AAB_PATH" >&2
  echo "$VERIFY_OUT" >&2
  exit 1
}

if ! printf '%s\n' "$VERIFY_OUT" | grep -q "jar verified"; then
  echo "ERROR: AAB jar verification failed (unsigned or invalid signature)." >&2
  exit 1
fi

CERT_INFO="$(keytool -printcert -jarfile "$AAB_PATH" 2>&1)"
ACTUAL_SHA1="$(printf '%s\n' "$CERT_INFO" | grep -E "^\s*SHA1:" | head -n1 | sed -E 's/.*SHA1:\s*//' | tr -d ':' | tr '[:lower:]' '[:upper:]' | tr -d '[:space:]')"
ACTUAL_SHA256="$(printf '%s\n' "$CERT_INFO" | grep -E "^\s*SHA256:" | head -n1 | sed -E 's/.*SHA256:\s*//' | tr -d ':' | tr '[:lower:]' '[:upper:]' | tr -d '[:space:]')"

if [[ -z "$ACTUAL_SHA1" || -z "$ACTUAL_SHA256" ]]; then
  echo "ERROR: Could not extract certificate SHA-1/SHA-256 from AAB." >&2
  exit 1
fi

if [[ -n "$EXPECTED_SHA1" ]]; then
  NORM_EXP1="$(echo "$EXPECTED_SHA1" | tr -d ':' | tr '[:lower:]' '[:upper:]' | tr -d '[:space:]')"
  if [[ "$ACTUAL_SHA1" != "$NORM_EXP1" ]]; then
    echo "ERROR: AAB SHA-1 ($ACTUAL_SHA1) does not match APK SHA-1 ($NORM_EXP1)!" >&2
    exit 1
  fi
fi

if [[ -n "$EXPECTED_SHA256" ]]; then
  NORM_EXP256="$(echo "$EXPECTED_SHA256" | tr -d ':' | tr '[:lower:]' '[:upper:]' | tr -d '[:space:]')"
  if [[ "$ACTUAL_SHA256" != "$NORM_EXP256" ]]; then
    echo "ERROR: AAB SHA-256 ($ACTUAL_SHA256) does not match APK SHA-256 ($NORM_EXP256)!" >&2
    exit 1
  fi
fi

echo "AAB SIGNATURE VERIFIED: SHA-1=$ACTUAL_SHA1, SHA-256=$ACTUAL_SHA256"
