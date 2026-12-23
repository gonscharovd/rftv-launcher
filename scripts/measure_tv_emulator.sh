#!/usr/bin/env bash
set -euo pipefail
# Only the disposable, single-emulator GitHub runner may install the diagnostic APK.
[[ "${GITHUB_ACTIONS:-}" == "true" && "${RUNNER_ENVIRONMENT:-}" == "github-hosted" ]] || exit 1
[[ "$(adb -e shell getprop ro.kernel.qemu | tr -d '\r')" == 1 ]] || exit 1
[[ "$(adb -e shell getprop ro.build.version.sdk | tr -d '\r')" == 28 ]] || exit 1

# Keep only the launcher's numeric measurements from the preceding DPAD tests.
adb -e logcat -d -s RFTV_PERF:D | grep 'event=opened' | tail -12 || true
apk=app/build/outputs/apk/debug/app-debug.apk
app=com.rftv.launcher.debug
adb -e install -r -t "$apk"
adb -e shell am start -W -S -n "$app/com.rftv.launcher.MainActivity"
sleep 4
for key in 22 22 21 21; do adb -e shell input keyevent "$key"; done
sleep 1
adb -e shell dumpsys meminfo "$app" | grep -E 'Java Heap:|Native Heap:|Graphics:|TOTAL:|TOTAL PSS:' || true
adb -e shell dumpsys gfxinfo "$app" | grep -E 'Total frames rendered|Janky frames|percentile:' || true
