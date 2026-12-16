#!/usr/bin/env bash
set -euo pipefail

# Build helper for Termux or Ubuntu proot.
SCRIPT_PATH="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/$(basename "${BASH_SOURCE[0]}")"

if [ ! -d "/root/android-sdk" ]; then
  if ! command -v proot-distro >/dev/null 2>&1; then
    echo "Error: proot-distro not found and /root/android-sdk is missing." >&2
    exit 1
  fi
  PROOT_SCRIPT="${SCRIPT_PATH/\/data\/user\/0\//\/data\/data\/}"
  exec proot-distro login ubuntu -- bash "$PROOT_SCRIPT" "$@"
fi

TASKS=()
EXTRA_FLAGS=()

for arg in "$@"; do
  case "$arg" in
    release|assembleRelease)
      TASKS+=("assembleRelease")
      ;;
    debug|assembleDebug)
      TASKS+=("assembleDebug")
      ;;
    test|testDebugUnitTest)
      TASKS+=("testDebugUnitTest")
      ;;
    *)
      EXTRA_FLAGS+=("$arg")
      ;;
  esac
done

if [ ${#TASKS[@]} -eq 0 ]; then
  TASKS=("assembleDebug")
fi

PROJECT_DIR="$(dirname "$SCRIPT_PATH")"
GRADLE_BIN="/root/.gradle/wrapper/dists/gradle-9.4.1-bin/arn2x92ynaizyzdaamcbpbhtj/gradle-9.4.1/bin/gradle"
APKSIGNER_BIN="/root/android-sdk/build-tools/36.0.0/apksigner"

export ANDROID_HOME="/root/android-sdk"
cd "$PROJECT_DIR"

echo "Running ${TASKS[*]} in $PROJECT_DIR ..."
"$GRADLE_BIN" "${TASKS[@]}" --no-daemon ${EXTRA_FLAGS[@]+"${EXTRA_FLAGS[@]}"}

for t in "${TASKS[@]}"; do
  if [ "$t" = "assembleDebug" ]; then
    APK_PATH="$PROJECT_DIR/app/build/outputs/apk/debug/app-debug.apk"
    if [ -f "$APK_PATH" ]; then
      "$APKSIGNER_BIN" verify "$APK_PATH"
      echo "APK ready & verified: $APK_PATH"
    fi
  fi
done
