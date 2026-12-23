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
measure_launch() {
    echo "RFTV_SAMPLE $1"
    adb -e install -r -t "$2"
    adb -e shell pm clear "$app" | grep -q Success
    adb -e shell am start -W -S -n "$app/com.rftv.launcher.MainActivity"
    sleep 4
    for key in 22 22 21 21; do adb -e shell input keyevent "$key"; done
    sleep 1
    adb -e shell dumpsys meminfo "$app" | grep -E 'Java Heap:|Native Heap:|Graphics:|TOTAL:|TOTAL PSS:' || true
    adb -e shell dumpsys gfxinfo "$app" | grep -E 'Total frames rendered|Janky frames|percentile:' || true
    adb -e uninstall "$app"
}

if [[ "$GITHUB_EVENT_NAME" == pull_request ]]; then
    # Use the identical photo files when catalog inputs match. The packaging
    # task checks source URLs before accepting cached files.
    mkdir -p .baseline/app/build/generated
    cp -R app/build/generated/rftv-wallpaper-* .baseline/app/build/generated/
    gradle -p .baseline --no-daemon assembleDebug
    for variant in base candidate candidate base; do
        if [[ "$variant" == base ]]; then
            measure_launch base ".baseline/$apk"
        else
            measure_launch candidate "$apk"
        fi
    done
else
    measure_launch candidate "$apk"
fi
