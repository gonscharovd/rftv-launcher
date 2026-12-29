#!/usr/bin/env bash
# Test only, no release signing or physical device operations.
set -euo pipefail
[[ "${GITHUB_ACTIONS:-}" == true && "${RUNNER_ENVIRONMENT:-}" == github-hosted ]]
[[ "$(adb -e shell getprop ro.kernel.qemu | tr -d '\r')" == 1 ]]
[[ "$(adb -e shell getprop ro.build.version.sdk | tr -d '\r')" == 28 ]]
adb -e shell pm list features | tr -d '\r' | grep -Fx feature:android.software.leanback
adb -e shell wm size | tr -d '\r' | grep -Fx 'Physical size: 1280x720'

old=6986c4611d195c0ad91840439053cf5869272b84
pkg=com.rftv.launcher.debug
component="$pkg/com.rftv.launcher.MainActivity"
tmp="$(mktemp -d)"
trap 'git worktree remove --force "$tmp/old" >/dev/null 2>&1 || true; rm -rf "$tmp"' EXIT
git worktree add --detach "$tmp/old" "$old"
grep -Fx '        versionCode = 86' "$tmp/old/app/build.gradle.kts"
grep -Fx '        versionCode = 87' app/build.gradle.kts
gradle -p "$tmp/old" --no-daemon assembleDebug
cp "$tmp/old/app/build/outputs/apk/debug/app-debug.apk" "$tmp/old.apk"
gradle --no-daemon assembleDebug
cp app/build/outputs/apk/debug/app-debug.apk "$tmp/new.apk"
# Recovery uses old application source with a higher version code: production Android
# does not generally allow a version downgrade; do not uninstall or wipe app data.
python3 - "$tmp/old/app/build.gradle.kts" <<'PY'
import pathlib, sys
p=pathlib.Path(sys.argv[1])
s=p.read_text()
a='versionCode = 86\n        versionName = "0.9.74"'
assert s.count(a) == 1
p.write_text(s.replace(a, 'versionCode = 88\n        versionName = "0.9.74-recovery-test"'))
PY
gradle -p "$tmp/old" --no-daemon assembleDebug
cp "$tmp/old/app/build/outputs/apk/debug/app-debug.apk" "$tmp/recovered.apk"

buildtools="$(find "$ANDROID_HOME/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -1)"
test -x "$buildtools/apksigner"
signature() { "$buildtools/apksigner" verify --print-certs "$1" | grep -F 'Signer #1 certificate SHA-256 digest:'; }
[[ "$(signature "$tmp/old.apk")" == "$(signature "$tmp/new.apk")" ]]
[[ "$(signature "$tmp/old.apk")" == "$(signature "$tmp/recovered.apk")" ]]
# No test may reuse a device with an existing RFTV debug installation.
if adb -e shell pm path "$pkg" | grep -q '^package:'; then
  echo 'Unexpected existing test installation'; exit 1
fi
adb -e shell pm list packages -d | tr -d '\r' | sort > "$tmp/disabled-before"
adb -e install "$tmp/old.apk" | grep -Fx Success
launch() {
  adb -e shell am start -W -n "$component" | tr -d '\r' | tee "$tmp/start"
  grep -Fx 'Status: ok' "$tmp/start"
  for i in $(seq 1 25); do
    if adb -e shell dumpsys window windows | grep -E 'mCurrentFocus|mFocusedApp' | grep -Fq "$pkg"; then return 0; fi
    sleep 1
  done
  echo 'Launcher failed to acquire focus'; return 1
}
launch
# Prepare intentionally non-default preferences on the disposable old app.
adb -e shell am force-stop "$pkg"
adb -e shell run-as "$pkg" mkdir -p shared_prefs
cat > "$tmp/prefs.xml" <<'XML'
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <string name="first_run_setup_state">done</string>
    <int name="theme_mode" value="1" />
    <int name="launcher_scale_percent" value="75" />
    <boolean name="favorites_initialized" value="true" />
    <string name="favorite_packages_order"></string>
    <boolean name="dock_input_shortcut_enabled" value="false" />
</map>
XML
adb -e shell "run-as $pkg sh -c 'cat > shared_prefs/rftv_preferences.xml'" < "$tmp/prefs.xml"
check_settings() {
  local version="$1"
  adb -e shell dumpsys package "$pkg" | grep -E "versionCode=$version( |$)"
  launch
  # Read after the app has run and stopped so asynchronous preference writes settle.
  sleep 3
  adb -e shell am force-stop "$pkg"
  adb -e exec-out run-as "$pkg" cat shared_prefs/rftv_preferences.xml > "$tmp/current.xml"
  python3 - "$tmp/prefs.xml" "$tmp/current.xml" <<'PY'
import xml.etree.ElementTree as ET, sys
def values(path):
    root=ET.parse(path).getroot()
    return {e.attrib['name']:(e.tag, e.attrib.get('value', e.text or '')) for e in root}
expected, actual=map(values,sys.argv[1:])
for key,value in expected.items():
    assert actual.get(key)==value, f'Preference changed: {key}'
print('RFTV_PREFS_PRESERVED=6')
PY
  adb -e shell pm list packages -d | tr -d '\r' | sort > "$tmp/disabled-after"
  diff -u "$tmp/disabled-before" "$tmp/disabled-after"
  echo "RFTV_RECOVERY_VERSION=$version"
}
check_settings 86
adb -e install -r "$tmp/new.apk" | grep -Fx Success
check_settings 87
adb -e install -r "$tmp/recovered.apk" | grep -Fx Success
check_settings 88
echo 'RFTV_FORWARD_RECOVERY_SUCCESS=true'
