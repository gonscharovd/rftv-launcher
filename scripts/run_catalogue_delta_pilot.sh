#!/usr/bin/env bash
set -euo pipefail
target=com.rftv.launcher.debug
runner=com.rftv.launcher.debug.test/androidx.test.runner.AndroidJUnitRunner
audit() {
  revision="$1"
  timeout 9m gradle --no-daemon --stacktrace :app:assembleDebug :app:assembleDebugAndroidTest
  adb -e install -r app/build/outputs/apk/debug/app-debug.apk
  adb -e install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
  adb -e shell pm list instrumentation | grep -F "$runner"
  adb -e shell run-as "$target" rm -f files/catalogue-FIXTURE.json files/catalogue-SNAPSHOT.json
  adb -e shell am instrument -w -r -e class com.rftv.launcher.CatalogueDeltaAuditAndroidTest -e catalogueRevision "$revision" "$runner" > "$RUNNER_TEMP/rftv-instrumentation.txt"
  cat "$RUNNER_TEMP/rftv-instrumentation.txt"
  grep -F 'OK (1 test)' "$RUNNER_TEMP/rftv-instrumentation.txt"
  ! grep -Ei 'FAILURES!!!|INSTRUMENTATION_FAILED|Process crashed' "$RUNNER_TEMP/rftv-instrumentation.txt"
}
# Export fixtures using actual pre-night stable code and its old catalogue.
(cd "$RUNNER_TEMP/rftv-pre-night" && audit d91ee8b08864e39164218bc880ddebe323ac41c1)
mkdir -p app/src/androidTest/assets
adb -e exec-out run-as "$target" cat files/catalogue-FIXTURE.json > app/src/androidTest/assets/catalogue-review-fixtures.json
adb -e exec-out run-as "$target" cat files/catalogue-SNAPSHOT.json > "$RUNNER_TEMP/rftv-stable.json"
python -m json.tool app/src/androidTest/assets/catalogue-review-fixtures.json >/dev/null
python -m json.tool "$RUNNER_TEMP/rftv-stable.json" >/dev/null
# Same inputs, post-night code but original embedded data. Re-running after
# a catalogue merge must deliberately restore the baseline asset in this
# disposable CI checkout, never accidentally compare candidate against itself.
cp "$RUNNER_TEMP/rftv-pre-night/app/src/main/assets/tv_manager/tv_profiles.json" app/src/main/assets/tv_manager/tv_profiles.json
audit d91ee8b08864e39164218bc880ddebe323ac41c1
adb -e exec-out run-as "$target" cat files/catalogue-SNAPSHOT.json > "$RUNNER_TEMP/rftv-before.json"
python -m json.tool "$RUNNER_TEMP/rftv-before.json" >/dev/null
# Same inputs, post-night code and newly generated pinned data.
cp "$RUNNER_TEMP/reviewed-candidate.json" app/src/main/assets/tv_manager/tv_profiles.json
audit eb7624ec0eaea2a2d255b114655594d25deb7d63
adb -e exec-out run-as "$target" cat files/catalogue-SNAPSHOT.json > "$RUNNER_TEMP/rftv-after.json"
python -m json.tool "$RUNNER_TEMP/rftv-after.json" >/dev/null
echo '=== Full pre-night stable to candidate difference ==='
python scripts/review_catalogue_snapshot.py "$RUNNER_TEMP/rftv-stable.json" "$RUNNER_TEMP/rftv-after.json"
echo '=== Catalogue-only difference with identical post-night code ==='
python scripts/review_catalogue_snapshot.py "$RUNNER_TEMP/rftv-before.json" "$RUNNER_TEMP/rftv-after.json"
