#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ANDROID_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"
REPO_ROOT="$(cd "${ANDROID_DIR}/../.." && pwd)"

PATTERN='com\.google\.android\.gms|com\.google\.mlkit|com\.google\.firebase|com\.google\.android\.play|play-services|play\.services|barcode-scanning|barcode\.scanning'

echo "==> [1/2] Checking Android app sources, manifest, and Gradle files..."
if rg -n -i "${PATTERN}" \
  "${ANDROID_DIR}/app/src/main" \
  "${ANDROID_DIR}/app/build.gradle.kts" \
  "${ANDROID_DIR}/gradle/libs.versions.toml"; then
  echo "FAIL: Found Play Services / ML Kit / Firebase / Play Core reference in source or Gradle files."
  exit 1
fi
echo "OK: No Play Services references in source or Gradle files."

echo "==> [2/2] Checking resolved Gradle runtime classpath (thirdPartyDebugRuntimeClasspath)..."
cd "${ANDROID_DIR}"
GRADLE_ARGS=(
  ":app:dependencies"
  "--configuration" "thirdPartyDebugRuntimeClasspath"
  "-x" "generateMermaidAssets"
  "--no-daemon"
  "--max-workers=2"
  "-Dorg.gradle.jvmargs=-Xmx1536m -Dfile.encoding=UTF-8 --enable-native-access=ALL-UNNAMED"
)

if [[ -n "${OPENCLAW_ANDROID_VERSION_NAME:-}" && -n "${OPENCLAW_ANDROID_VERSION_CODE:-}" ]]; then
  GRADLE_ARGS+=(
    "-POPENCLAW_ANDROID_VERSION_NAME=${OPENCLAW_ANDROID_VERSION_NAME}"
    "-POPENCLAW_ANDROID_VERSION_CODE=${OPENCLAW_ANDROID_VERSION_CODE}"
  )
elif [[ ! -d "${REPO_ROOT}/node_modules" ]]; then
  GRADLE_ARGS+=(
    "-POPENCLAW_ANDROID_VERSION_NAME=2026.12.130"
    "-POPENCLAW_ANDROID_VERSION_CODE=202612130"
  )
fi

DEPS_OUTPUT="$(./gradlew "${GRADLE_ARGS[@]}")"
if echo "${DEPS_OUTPUT}" | rg -i "${PATTERN}"; then
  echo "FAIL: Found Play Services / ML Kit / Firebase / Play Core artifact in resolved runtime classpath."
  exit 1
fi

echo "PASS: Zero Play Services / ML Kit / Firebase / Play Core dependencies found."
