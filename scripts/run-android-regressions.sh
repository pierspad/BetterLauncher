#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
report_dir=app/build/reports/android-regressions
mkdir -p "$report_dir"
adb logcat -v threadtime -T 1 > "$report_dir/logcat.txt" 2>&1 &
logcat_pid=$!
stop_logcat() {
    kill "$logcat_pid" 2>/dev/null || true
    wait "$logcat_pid" 2>/dev/null || true
}
trap stop_logcat EXIT
adb install -r app/build/outputs/apk/debug/betterlauncher-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/betterlauncher-debug-androidTest.apk
instrument_status=0
result=$(adb shell am instrument -w com.pierspad.betterlauncher.debug.test/app.olauncher.FeedbackRegressionInstrumentation 2>&1) || instrument_status=$?
printf '%s\n' "$result" | tee "$report_dir/instrumentation.txt"
stop_logcat
trap - EXIT
# am instrument may exit 0 even when the custom runner reports a failed check.
if [[ $instrument_status -eq 0 && "$result" != *"FAIL:"* && "$result" != *"INSTRUMENTATION_FAILED"* && "$result" != *"Process crashed"* ]] &&
    [[ $(printf '%s\n' "$result" | grep -c '^PASS:') -eq 15 ]]; then
    exit 0
fi
echo "Android regressions failed. Diagnostics: $report_dir"
awk '/FATAL EXCEPTION/ { remaining = 85 } remaining > 0 { print; remaining-- }' "$report_dir/logcat.txt"
exit 1
