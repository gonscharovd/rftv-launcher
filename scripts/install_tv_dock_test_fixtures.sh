#!/usr/bin/env bash
set -euo pipefail
# Disposable official TV emulator only. Never run on a physical or personal device.
[[ "${GITHUB_ACTIONS:-}" == true && "${RUNNER_ENVIRONMENT:-}" == github-hosted ]]
[[ "$(adb -e shell getprop ro.kernel.qemu | tr -d '\r')" == 1 ]]
[[ "$(adb -e shell getprop ro.build.version.sdk | tr -d '\r')" == 28 ]]
adb -e shell pm list features | tr -d '\r' | grep -Fx feature:android.software.leanback
sdkmanager 'platforms;android-35' 'build-tools;35.0.0' >/dev/null
sdk="${ANDROID_HOME:?}"
build="$sdk/build-tools/35.0.0"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
cat > "$work/FixtureActivity.java" <<'JAVA'
package com.rftv.fixture;
public final class FixtureActivity extends android.app.Activity {}
JAVA
mkdir -p "$work/classes" "$work/dex"
javac -source 8 -target 8 -classpath "$sdk/platforms/android-35/android.jar" -d "$work/classes" "$work/FixtureActivity.java"
"$build/d8" --min-api 24 --lib "$sdk/platforms/android-35/android.jar" --output "$work/dex" "$work/classes/com/rftv/fixture/FixtureActivity.class"
keytool -genkeypair -keystore "$work/fixture.jks" -storepass fixturetest -keypass fixturetest -alias fixture -keyalg RSA -keysize 2048 -validity 3 -dname 'CN=Disposable CI fixture' >/dev/null 2>&1
for i in 1 2 3 4 5 6 7 8 9; do
  cat > "$work/AndroidManifest.xml" <<XML
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.rftv.testfixture.dock$i">
  <uses-sdk android:minSdkVersion="24" android:targetSdkVersion="28" />
  <application android:label="RFTV fixture $i" android:allowBackup="false">
    <activity android:name="com.rftv.fixture.FixtureActivity" android:exported="true">
      <intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LEANBACK_LAUNCHER"/></intent-filter>
      <intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter>
    </activity>
  </application>
</manifest>
XML
  "$build/aapt" package -f -M "$work/AndroidManifest.xml" -I "$sdk/platforms/android-35/android.jar" -F "$work/unsigned$i.apk"
  (cd "$work/dex" && "$build/aapt" add "$work/unsigned$i.apk" classes.dex >/dev/null)
  "$build/zipalign" -f 4 "$work/unsigned$i.apk" "$work/aligned$i.apk"
  "$build/apksigner" sign --ks "$work/fixture.jks" --ks-pass pass:fixturetest --key-pass pass:fixturetest --out "$work/signed$i.apk" "$work/aligned$i.apk"
  "$build/apksigner" verify "$work/signed$i.apk"
  adb -e install "$work/signed$i.apk" | grep -Fx Success
done
count="$(adb -e shell pm list packages com.rftv.testfixture.dock | tr -d '\r' | grep -c '^package:com.rftv.testfixture.dock[1-9]$')"
[[ "$count" == 9 ]]
echo "RFTV_DOCK_FIXTURE_COUNT=$count"
