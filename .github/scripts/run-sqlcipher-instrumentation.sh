#!/usr/bin/env bash
set -uo pipefail

DIAG_DIR="artifacts/sqlcipher-diagnostics"
mkdir -p "$DIAG_DIR"

adb wait-for-device
# Wait for Android's package manager and Keystore services to finish booting.
for attempt in $(seq 1 120); do
  if [[ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == "1" ]]; then
    break
  fi
  sleep 5
done
if [[ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" != "1" ]]; then
  echo "::error::Android emulator did not finish booting within 10 minutes."
  exit 1
fi

adb shell settings put global window_animation_scale 0 || true
adb shell settings put global transition_animation_scale 0 || true
adb shell settings put global animator_duration_scale 0 || true
adb shell getprop > "$DIAG_DIR/device-properties.txt" 2>&1 || true
adb shell pm list packages -3 > "$DIAG_DIR/third-party-packages.txt" 2>&1 || true
adb shell getprop ro.product.cpu.abi > "$DIAG_DIR/device-abi.txt" 2>&1 || true
adb shell cat /proc/meminfo > "$DIAG_DIR/device-meminfo.txt" 2>&1 || true

adb logcat -c || true
adb logcat -v threadtime > "$DIAG_DIR/logcat-live.txt" 2>&1 &
LOGCAT_PID=$!

stop_logcat() {
  kill "$LOGCAT_PID" >/dev/null 2>&1 || true
  wait "$LOGCAT_PID" >/dev/null 2>&1 || true
  adb logcat -d -v threadtime > "$DIAG_DIR/logcat-final.txt" 2>&1 || true
  grep -Ei "AndroidRuntime|FATAL EXCEPTION|Fatal signal|DEBUG|libsqlcipher|SQLCipher|SQLite|Instrumentation|Process .*died|crash|tombstone|different ABI" "$DIAG_DIR/logcat-final.txt" > "$DIAG_DIR/logcat-filtered.txt" || true
  adb shell dumpsys activity processes > "$DIAG_DIR/activity-processes.txt" 2>&1 || true
  adb shell dumpsys package com.example.bookapp > "$DIAG_DIR/admin-package.txt" 2>&1 || true
  adb shell dumpsys package com.example.bookapp.viewer > "$DIAG_DIR/viewer-package.txt" 2>&1 || true
  adb shell dumpsys dropbox --print data_app_crash > "$DIAG_DIR/dropbox-app-crashes.txt" 2>&1 || true
  adb shell dumpsys dropbox --print system_app_crash > "$DIAG_DIR/dropbox-system-crashes.txt" 2>&1 || true
}
trap stop_logcat EXIT

run_variant() {
  local label="$1"
  local task="$2"
  # macOS GitHub runners ship Bash 3.2; avoid Bash 4 lowercase parameter expansion.
  local label_lower
  label_lower="$(printf '%s' "$label" | tr '[:upper:]' '[:lower:]')"
  local output="$DIAG_DIR/${label_lower}-gradle.log"
  local status=0

  echo "===== ${label} instrumentation: $(date -u +%FT%TZ) =====" | tee -a "$DIAG_DIR/test-sequence.txt"
  adb logcat -c || true
  gradle --no-daemon --max-workers=2 "$task" --stacktrace --warning-mode all > "$output" 2>&1
  status=$?
  cat "$output"
  echo "${label}_EXIT_CODE=$status" | tee -a "$DIAG_DIR/test-sequence.txt"
  adb logcat -d -v threadtime > "$DIAG_DIR/logcat-after-${label_lower}.txt" 2>&1 || true
  grep -Ei "AndroidRuntime|FATAL EXCEPTION|Fatal signal|DEBUG|libsqlcipher|SQLCipher|SQLite|Instrumentation|Process .*died|crash|tombstone|different ABI" "$DIAG_DIR/logcat-after-${label_lower}.txt" > "$DIAG_DIR/logcat-after-${label_lower}-filtered.txt" || true
  return "$status"
}

ADMIN_STATUS=0
VIEWER_STATUS=0

run_variant "ADMIN" ":app:connectedAdminDebugAndroidTest" || ADMIN_STATUS=$?
run_variant "VIEWER" ":app:connectedViewerDebugAndroidTest" || VIEWER_STATUS=$?

echo "ADMIN_EXIT_CODE=$ADMIN_STATUS VIEWER_EXIT_CODE=$VIEWER_STATUS"
if [[ "$ADMIN_STATUS" -ne 0 || "$VIEWER_STATUS" -ne 0 ]]; then
  exit 1
fi
