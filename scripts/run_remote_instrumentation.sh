#!/usr/bin/env bash
set -euo pipefail
log="$(mktemp)"
trap 'rm -f "$log"' EXIT
for attempt in 1 2 3; do
  set +e
  gradle --no-daemon --stacktrace connectedDebugAndroidTest 2>&1 | tee "$log"
  status=${PIPESTATUS[0]}
  set -e
  if [[ $status -eq 0 ]]; then exit 0; fi
  if [[ $attempt -lt 3 ]] && ! grep -Eq 'Starting [0-9]+ tests|Finished [0-9]+ tests|AssertionError|Tests on .* failed' "$log" && grep -Eq 'Received status code (429|500|502|503|504) from server' "$log"; then
    sleep "$((attempt * 20))"
  else
    # Gradle's console reports only the top AssertionError; emit the bounded
    # failed-test messages/stacks from its local emulator XML so a repeatable
    # failure can be diagnosed rather than retried blindly.
    python3 - <<'PYTEST' || true
from pathlib import Path
import xml.etree.ElementTree as ET
for path in sorted(Path("app/build/outputs/androidTest-results").rglob("TEST-*.xml")):
    try:
        root = ET.parse(path).getroot()
    except (OSError, ET.ParseError):
        continue
    for case in root.iter("testcase"):
        for failure in list(case.findall("failure")) + list(case.findall("error")):
            print("FAILED TEST:", case.get("classname", ""), case.get("name", ""))
            print(failure.get("message", "")[:2000])
            print((failure.text or "")[:8000])
PYTEST
    # A process crash can leave an empty instrumentation XML failure. Capture
    # the bounded Android crash buffer before the emulator is torn down.
    adb -e logcat -b crash -d -t 160 || true
    exit "$status"
  fi
done
exit 1
