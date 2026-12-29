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
  local args=()
  if [[ -n "$revision" ]]; then args=(-e catalogueRevision "$revision"); fi
  adb -e shell am instrument -w -r -e class com.rftv.launcher.CatalogueDeltaAuditAndroidTest "${args[@]}" "$runner" > "$RUNNER_TEMP/rftv-instrumentation.txt"
  cat "$RUNNER_TEMP/rftv-instrumentation.txt"
  grep -F 'OK (1 test)' "$RUNNER_TEMP/rftv-instrumentation.txt"
  ! grep -Ei 'FAILURES!!!|INSTRUMENTATION_FAILED|Process crashed' "$RUNNER_TEMP/rftv-instrumentation.txt"
}
# Export fixtures from previous main, then evaluate the exact reviewed candidate.
(cd "$RUNNER_TEMP/rftv-pre-night" && audit "")
mkdir -p app/src/androidTest/assets
adb -e exec-out run-as "$target" cat files/catalogue-FIXTURE.json > app/src/androidTest/assets/catalogue-review-fixtures.json
adb -e exec-out run-as "$target" cat files/catalogue-SNAPSHOT.json > "$RUNNER_TEMP/rftv-before.json"
python -m json.tool app/src/androidTest/assets/catalogue-review-fixtures.json >/dev/null
python -c 'import json,sys; assert json.load(open(sys.argv[1]))["revision"] == "eb7624ec0eaea2a2d255b114655594d25deb7d63"' "$RUNNER_TEMP/rftv-before.json"
audit bd19f087e7cad689bceea9c2f1d95c7c92c11d82
adb -e exec-out run-as "$target" cat files/catalogue-SNAPSHOT.json > "$RUNNER_TEMP/rftv-after.json"
python -m json.tool "$RUNNER_TEMP/rftv-after.json" >/dev/null
python scripts/review_catalogue_snapshot.py "$RUNNER_TEMP/rftv-before.json" "$RUNNER_TEMP/rftv-after.json"
