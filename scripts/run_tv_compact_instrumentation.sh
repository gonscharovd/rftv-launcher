#!/usr/bin/env bash
set -euo pipefail

[[ "${GITHUB_EVENT_NAME:-}" == pull_request ]] || exit 0
[[ "$(adb -e shell getprop ro.kernel.qemu | tr -d '\r')" == 1 ]]

restore_display() {
  adb -e logcat -d -s RFTV_TV_BOUNDS:I || true
  adb -e shell wm size reset
  adb -e shell wm density reset
  adb -e shell settings put system font_scale 1.0
}
trap restore_display EXIT
adb -e shell wm size 1280x720
adb -e shell wm density 180
adb -e shell settings put system font_scale 1.20
adb -e shell wm size
adb -e shell wm density
adb -e shell settings get system font_scale
gradle --no-daemon connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.rftv.launcher.MainActivityRemoteInputSmokeTest#appearanceScaleChoicesChangeActualSizeAndKeepRoundedWallpaperFrames,com.rftv.launcher.MainActivityRemoteInputSmokeTest#screensaverWeatherSectionIsReachableAtCompactAndLargeLauncherScales,com.rftv.launcher.MainActivityRemoteInputSmokeTest#settingsSidebarMovesFocusWithDpadAfterOpeningFromControlCenter,com.rftv.launcher.MainActivityRemoteInputSmokeTest#preinstalledSurveyPreviewReachesRealSwitchOnlyWithIndependentChecks \
  -Pandroid.testInstrumentationRunnerArguments.tvTheme=1
