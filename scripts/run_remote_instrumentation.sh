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
    exit "$status"
  fi
done
exit 1
