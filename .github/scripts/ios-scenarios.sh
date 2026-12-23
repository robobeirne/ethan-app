#!/usr/bin/env bash
# The iPhone app against every scenario of tools/fake-silo/server.py (ios/app/UITests/ScenarioTests),
# its downloads (DownloadTests),
# Apple's accessibility audit of the demo library (AccessibilityTests), all on an iPhone simulator,
# then the two-episode player test on an iPad simulator. Screenshots, logs and results land in
# ios-scenarios/. Each part is reported, then the step fails if any part failed.
set -uo pipefail

DD="$1"   # derived data path of the build-for-testing build
OUT="$PWD/ios-scenarios"
mkdir -p "$OUT"
PORT=8099

python3 tools/fake-silo/server.py --port $PORT > "$OUT/fake-silo.log" 2>&1 &
SERVER=$!
trap 'kill $SERVER 2>/dev/null || true' EXIT
for _ in $(seq 1 20); do curl -fs "http://127.0.0.1:$PORT/api/v2/system/identity" >/dev/null && break; sleep 0.5; done

pick() { # newest available simulator whose name starts with $1
  xcrun simctl list devices available -j | python3 -c '
import json, sys
want = sys.argv[1]
best = None
for runtime, devices in json.load(sys.stdin)["devices"].items():
    if "iOS" not in runtime:
        continue
    for d in devices:
        if d["name"].startswith(want) and (best is None or runtime > best[0]):
            best = (runtime, d["udid"], d["name"])
print(best[1] if best else "")
' "$1"
}

run() { # label udid test-class...
  local label="$1" udid="$2"; shift 2
  local only=()
  for t in "$@"; do only+=("-only-testing:AuroraWalk/$t"); done
  xcrun simctl boot "$udid" || true
  xcrun simctl bootstatus "$udid" -b
  local ok=0
  TEST_RUNNER_WALK_OUT="$OUT/$label" TEST_RUNNER_FAKE_SILO="localhost:$PORT" xcodebuild test-without-building \
    -project ios/app/Aurora.xcodeproj -scheme Aurora -derivedDataPath "$DD" \
    -destination "platform=iOS Simulator,id=$udid" "${only[@]}" \
    -resultBundlePath "$OUT/$label.xcresult" > "$OUT/$label.log" 2>&1 || ok=$?
  grep -E "Test Case|error:|failed|passed|LOST TAP|findings|candidate|\]$" "$OUT/$label.log" | tail -n 400 || true
  # One screen dump of a failure is longer than the lines above: the results once more, all of them.
  echo "Results on $label:"
  grep -E "Test Case.* (passed|failed) \(|error: " "$OUT/$label.log" | cut -c1-240 || true
  # Why iOS gave up on a transfer stands only in the device's own log.
  xcrun simctl spawn "$udid" log show --last 60m --style compact \
    --predicate 'process == "Aurora" AND (eventMessage BEGINSWITH "Download " OR eventMessage CONTAINS "BackgroundSession")' > "$OUT/$label-transfers.log" 2>&1 || true
  xcrun simctl shutdown "$udid" || true
  return $ok
}

PHONE="$(pick 'iPhone 1')"; [ -n "$PHONE" ] || PHONE="$(pick iPhone)"
PAD="$(pick 'iPad Pro')"; [ -n "$PAD" ] || PAD="$(pick iPad)"
[ -n "$PHONE" ] && [ -n "$PAD" ] || { echo "No iPhone or iPad simulator on this machine."; exit 1; }

failed=()
echo "::group::Scenarios, downloads and the accessibility audit on an iPhone"
run iphone "$PHONE" ScenarioTests DownloadTests AccessibilityTests || failed+=("iPhone scenarios or audit")
echo "::endgroup::"
echo "::group::The player test on an iPad"
run ipad "$PAD" PlayerTests || failed+=("iPad player test")
echo "::endgroup::"

if [ ${#failed[@]} -gt 0 ]; then
  echo "Failed: ${failed[*]}"
  exit 1
fi
echo "Every iOS scenario check passed."
