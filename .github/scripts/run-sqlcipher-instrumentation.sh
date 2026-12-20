#!/usr/bin/env bash
set -uo pipefail

DIAG_DIR="artifacts/sqlcipher-diagnostics"
mkdir -p "$DIAG_DIR"

adb wait-for-device
adb shell getprop > "$DIAG_DIR/device-properties.txt" 2>&1 || true
adb shell pm list packages -3 > "$DIAG_DIR/third-party-packages.txt" 2>&1 || true
adb logcat -c || true

adb logcat -v threadtime > "$DIAG_DIR/logcat-live.txt" 2>&1 &
LOGCAT_PID=$!

stop_logcat() {
  kill "$LOGCAT_PID" >/dev/null 2>&1 || true
  wait "$LOGCAT_PID" >/dev/null 2>&1 || true
  adb logcat -d -v threadtime > "$DIAG_DIR/logcat-final.txt" 2>&1 || true
  grep -Ei "AndroidRuntime|FATAL EXCEPTION|Fatal signal|DEBUG|libsqlcipher|SQLCipher|SQLite|Instrumentation|Process .*died|crash|tombstone" "$DIAG_DIR/logcat-final.txt" > "$DIAG_DIR/logcat-filtered.txt" || true
  adb shell dumpsys activity processes > "$DIAG_DIR/activity-processes.txt" 2>&1 || true
  adb shell dumpsys package com.example.bookapp > "$DIAG_DIR/admin-package.txt" 2>&1 || true
  adb shell dumpsys package com.example.bookapp.viewer > "$DIAG_DIR/viewer-package.txt" 2>&1 || true
}
trap stop_logcat EXIT

ADMIN_STATUS=0
VIEWER_STATUS=0

echo "===== ADMIN instrumentation: $(date -u +%FT%TZ) =====" | tee "$DIAG_DIR/test-sequence.txt"
gradle :app:connectedAdminDebugAndroidTest --stacktrace --warning-mode all
ADMIN_STATUS=$?
echo "ADMIN_EXIT_CODE=$ADMIN_STATUS" | tee -a "$DIAG_DIR/test-sequence.txt"
adb logcat -d -v threadtime > "$DIAG_DIR/logcat-after-admin.txt" 2>&1 || true

echo "===== VIEWER instrumentation: $(date -u +%FT%TZ) =====" | tee -a "$DIAG_DIR/test-sequence.txt"
gradle :app:connectedViewerDebugAndroidTest --stacktrace --warning-mode all
VIEWER_STATUS=$?
echo "VIEWER_EXIT_CODE=$VIEWER_STATUS" | tee -a "$DIAG_DIR/test-sequence.txt"

echo "ADMIN_EXIT_CODE=$ADMIN_STATUS VIEWER_EXIT_CODE=$VIEWER_STATUS"
if [[ "$ADMIN_STATUS" -ne 0 || "$VIEWER_STATUS" -ne 0 ]]; then
  exit 1
fi
