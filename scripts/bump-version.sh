#!/usr/bin/env bash
set -euo pipefail

LEDGER_FILE="${LEDGER_FILE:-version.properties}"
MODE="increment"
PREV_RELEASE_CODE=0
CUSTOM_VERSION_NAME=""

while [[ $# -gt 0 ]]; do
  case "$1" in
    --mode)
      MODE="${2:-increment}"
      shift 2
      ;;
    --prev-code)
      PREV_RELEASE_CODE="${2:-0}"
      shift 2
      ;;
    --version-name)
      CUSTOM_VERSION_NAME="${2:-}"
      shift 2
      ;;
    *)
      echo "Unknown argument: $1" >&2
      exit 1
      ;;
  esac
done

if [[ ! -f "$LEDGER_FILE" ]]; then
  echo "ERROR: $LEDGER_FILE missing." >&2
  exit 1
fi

get_prop() {
  local key="$1"
  grep -E "^${key}=" "$LEDGER_FILE" | head -n1 | cut -d'=' -f2- | tr -d '\r'
}

APP_ID="$(get_prop PERMANENT_APPLICATION_ID)"
MIN_LOCKED="$(get_prop MIN_LOCKED_VERSION_CODE)"
CUR_CODE="$(get_prop VERSION_CODE)"
CUR_NAME="$(get_prop VERSION_NAME)"

if [[ "$APP_ID" != "com.aistudio.novaearning.k7x9m2" ]]; then
  echo "ERROR: PERMANENT_APPLICATION_ID mismatch ($APP_ID)" >&2
  exit 1
fi

if ! [[ "$CUR_CODE" =~ ^[0-9]+$ ]] || ! [[ "$MIN_LOCKED" =~ ^[0-9]+$ ]] || ! [[ "$PREV_RELEASE_CODE" =~ ^[0-9]+$ ]]; then
  echo "ERROR: Non-numeric versionCode detected." >&2
  exit 1
fi

if [[ "$CUR_CODE" -lt "$MIN_LOCKED" ]]; then
  echo "ERROR: Version rollback detected! VERSION_CODE=$CUR_CODE < MIN_LOCKED_VERSION_CODE=$MIN_LOCKED" >&2
  exit 1
fi

if [[ "$MODE" == "validate" ]]; then
  if [[ "$PREV_RELEASE_CODE" -gt 0 && "$CUR_CODE" -le "$PREV_RELEASE_CODE" ]]; then
    echo "ERROR: VERSION_CODE ($CUR_CODE) must be strictly greater than previous release ($PREV_RELEASE_CODE)." >&2
    exit 1
  fi
  echo "VERSION_CODE=$CUR_CODE"
  echo "VERSION_NAME=$CUR_NAME"
  exit 0
fi

BASE_MAX="$CUR_CODE"
if [[ "$PREV_RELEASE_CODE" -gt "$BASE_MAX" ]]; then
  BASE_MAX="$PREV_RELEASE_CODE"
fi
NEXT_CODE=$((BASE_MAX + 1))

if [[ "$NEXT_CODE" -le "$CUR_CODE" || "$NEXT_CODE" -le "$PREV_RELEASE_CODE" ]]; then
  echo "ERROR: Calculated NEXT_CODE ($NEXT_CODE) violates monotonic guarantee." >&2
  exit 1
fi

if [[ -n "$CUSTOM_VERSION_NAME" ]]; then
  NEXT_NAME="$CUSTOM_VERSION_NAME"
else
  # Increment patch component of major.minor.patch while preserving major.minor
  IFS='.' read -r MAJOR MINOR PATCH <<< "$CUR_NAME"
  MAJOR="${MAJOR:-4}"
  MINOR="${MINOR:-0}"
  PATCH="${PATCH:-0}"
  if [[ "$PATCH" =~ ^[0-9]+$ ]]; then
    NEXT_NAME="${MAJOR}.${MINOR}.$((PATCH + 1))"
  else
    NEXT_NAME="${MAJOR}.${MINOR}.${NEXT_CODE}"
  fi
fi

cat > "$LEDGER_FILE" <<EOF
# Permanent Monotonic Android Version Ledger
# NEVER decrement VERSION_CODE or set it below MIN_LOCKED_VERSION_CODE.
PERMANENT_APPLICATION_ID=com.aistudio.novaearning.k7x9m2
MIN_LOCKED_VERSION_CODE=${MIN_LOCKED}
VERSION_CODE=${NEXT_CODE}
VERSION_NAME=${NEXT_NAME}
EOF

echo "Monotonic version updated: VERSION_CODE=${NEXT_CODE}, VERSION_NAME=${NEXT_NAME} (previous=${CUR_CODE}, remotePrev=${PREV_RELEASE_CODE})"
