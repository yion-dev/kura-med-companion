#!/usr/bin/env bash
set -euo pipefail

ANDROID_DIR="$(cd "$(dirname "$0")" && pwd)"
APP_ID="com.medassist.app"
MAIN_ACTIVITY="${APP_ID}/.MainActivity"
APK_PATH="${ANDROID_DIR}/app/build/outputs/apk/debug/app-debug.apk"

resolve_sdk_dir() {
  if [[ -n "${ANDROID_SDK_ROOT:-}" && -d "${ANDROID_SDK_ROOT}" ]]; then
    echo "${ANDROID_SDK_ROOT}"
    return
  fi
  if [[ -n "${ANDROID_HOME:-}" && -d "${ANDROID_HOME}" ]]; then
    echo "${ANDROID_HOME}"
    return
  fi
  if [[ -f "${ANDROID_DIR}/local.properties" ]]; then
    local dir
    dir="$(grep -E '^sdk\.dir=' "${ANDROID_DIR}/local.properties" | head -n1 | cut -d= -f2- | tr -d '\r')"
    if [[ -n "$dir" && -d "$dir" ]]; then
      echo "$dir"
      return
    fi
  fi
  echo "${HOME}/Android/Sdk"
}

SDK_DIR="$(resolve_sdk_dir)"
ADB="${SDK_DIR}/platform-tools/adb"
EMULATOR="${SDK_DIR}/emulator/emulator"

require_adb() {
  if [[ ! -x "$ADB" ]]; then
    echo "Error: adb not found at ${ADB}. Check ANDROID_SDK_ROOT or android/local.properties." >&2
    exit 1
  fi
}

list_ready_devices() {
  "$ADB" devices | awk 'NR>1 && $2=="device" {print $1}'
}

check_unauthorized_devices() {
  local unauth
  unauth="$("$ADB" devices | awk 'NR>1 && $2=="unauthorized" {print $1}')"
  if [[ -n "$unauth" ]]; then
    echo "Warning: Unauthorized device(s) detected: ${unauth}" >&2
    echo "Unlock your phone and accept the 'Allow USB debugging' prompt." >&2
  fi
}

pick_avd() {
  if [[ -n "${AVD:-}" ]]; then
    echo "${AVD}"
    return
  fi
  if [[ ! -x "$EMULATOR" ]]; then
    echo "Error: emulator binary not found at ${EMULATOR}." >&2
    exit 1
  fi
  local first_avd
  first_avd="$("$EMULATOR" -list-avds | head -n1)"
  if [[ -z "$first_avd" ]]; then
    echo "Error: No Android Virtual Devices (AVDs) found and no physical device connected." >&2
    echo "Connect a phone with USB debugging enabled, or create an AVD in Android Studio." >&2
    exit 1
  fi
  echo "$first_avd"
}

start_emulator() {
  local avd_name="${1:-$(pick_avd)}"
  if [[ ! -x "$EMULATOR" ]]; then
    echo "Error: emulator binary not found at ${EMULATOR}." >&2
    exit 1
  fi
  echo "Starting emulator '${avd_name}' (logs: /tmp/medassist-emulator.log)..."
  nohup "$EMULATOR" -avd "$avd_name" >/tmp/medassist-emulator.log 2>&1 </dev/null &
  disown || true
}

ensure_device() {
  require_adb
  "$ADB" start-server >/dev/null 2>&1 || true

  if [[ -n "${ANDROID_SERIAL:-}" ]]; then
    echo "Using device: ${ANDROID_SERIAL}"
    return
  fi

  local ready
  ready="$(list_ready_devices)"
  if [[ -z "$ready" ]]; then
    check_unauthorized_devices
    local avd_name
    avd_name="$(pick_avd)"
    start_emulator "$avd_name"
    echo -n "Waiting for emulator to boot"
    "$ADB" wait-for-device
    local elapsed=0
    local timeout=120
    while true; do
      local booted
      booted="$("$ADB" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')"
      if [[ "$booted" == "1" ]] && "$ADB" shell pm path android >/dev/null 2>&1; then
        echo " ready!"
        break
      fi
      if (( elapsed >= timeout )); then
        echo "" >&2
        echo "Error: Timed out waiting for emulator to finish booting. Check /tmp/medassist-emulator.log." >&2
        exit 1
      fi
      echo -n "."
      sleep 2
      elapsed=$((elapsed + 2))
    done
    ready="$(list_ready_devices)"
  fi

  local target
  target="$(echo "$ready" | head -n1)"
  if [[ -z "$target" ]]; then
    echo "Error: No ready Android device found." >&2
    exit 1
  fi
  export ANDROID_SERIAL="$target"
  echo "Target device: ${ANDROID_SERIAL}"
}

cmd_build() {
  echo "Building MedAssist debug APK..."
  "${ANDROID_DIR}/gradlew" -p "${ANDROID_DIR}" assembleDebug
  echo "Built: ${APK_PATH}"
}

cmd_install_and_launch() {
  if [[ ! -f "$APK_PATH" ]]; then
    cmd_build
  fi
  ensure_device
  echo "Installing ${APK_PATH}..."
  "$ADB" -s "$ANDROID_SERIAL" install -r "$APK_PATH"
  echo "Launching ${MAIN_ACTIVITY}..."
  "$ADB" -s "$ANDROID_SERIAL" shell am start -S -n "$MAIN_ACTIVITY"
}

cmd_run() {
  cmd_build
  cmd_install_and_launch
}

cmd_devices() {
  require_adb
  echo "=== Connected ADB devices ==="
  "$ADB" devices -l
  echo ""
  echo "=== Available Emulators (AVDs) ==="
  if [[ -x "$EMULATOR" ]]; then
    "$EMULATOR" -list-avds || true
  else
    echo "(emulator binary not found at ${EMULATOR})"
  fi
}

cmd_logs() {
  ensure_device
  local pid
  pid="$("$ADB" -s "$ANDROID_SERIAL" shell pidof -s "$APP_ID" 2>/dev/null | tr -d '\r' || true)"
  if [[ -n "$pid" ]]; then
    echo "Streaming logs for ${APP_ID} (PID ${pid})... Press Ctrl+C to stop."
    exec "$ADB" -s "$ANDROID_SERIAL" logcat --pid="$pid"
  else
    echo "App not running yet; streaming crash/MedAssist logs... Press Ctrl+C to stop."
    exec "$ADB" -s "$ANDROID_SERIAL" logcat AndroidRuntime:E System.err:W '*:S'
  fi
}

cmd_clean() {
  "${ANDROID_DIR}/gradlew" -p "${ANDROID_DIR}" clean
}

usage() {
  cat <<EOF
Usage: $(basename "$0") <command>

Commands:
  build      Build debug APK via Gradle (assembleDebug)
  run        Build, start emulator if no phone is plugged in, install, and launch app
  launch     Install existing APK and launch app (skips Gradle rebuild)
  emu [AVD]  Start Android emulator (default: first available AVD, or AVD=name)
  logs       Stream logcat output for ${APP_ID}
  devices    Show connected ADB devices and available AVDs
  clean      Clean Gradle build outputs

Environment variables:
  ANDROID_SERIAL   Target a specific ADB device serial
  AVD              Override emulator AVD name (e.g. AVD=Medium_Phone)
EOF
}

case "${1:-run}" in
  build)   cmd_build ;;
  run)     cmd_run ;;
  launch)  cmd_install_and_launch ;;
  emu)     start_emulator "${2:-}" ;;
  logs)    cmd_logs ;;
  devices) cmd_devices ;;
  clean)   cmd_clean ;;
  -h|--help|help) usage ;;
  *)
    echo "Unknown command: $1" >&2
    usage >&2
    exit 1
    ;;
esac
