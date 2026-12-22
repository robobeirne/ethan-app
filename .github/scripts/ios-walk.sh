#!/usr/bin/env bash
# Runs the scripted walk (ios/app/UITests) on an iPhone and an iPad simulator from a
# build-for-testing build. Each step's screenshot lands in ios-walk/<device>/. A failed step
# fails the job and leaves the test result beside the screenshots.
set -euo pipefail

DD="$1"       # derived data path of the build-for-testing build
OUT="$PWD/ios-walk"
mkdir -p "$OUT"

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

walk() { # device-label udid
  local label="$1" udid="$2"
  xcrun simctl boot "$udid" || true
  xcrun simctl bootstatus "$udid" -b
  xcrun simctl status_bar "$udid" override --time 9:41 --batteryState charged --batteryLevel 100 || true
  mkdir -p "$OUT/$label"
  local ok=0
  TEST_RUNNER_WALK_OUT="$OUT/$label" xcodebuild test-without-building \
    -project ios/app/Aurora.xcodeproj -scheme Aurora -derivedDataPath "$DD" \
    -destination "platform=iOS Simulator,id=$udid" -only-testing:AuroraWalk/WalkTests -resultBundlePath "$OUT/$label.xcresult" \
    > "$OUT/$label.log" 2>&1 || ok=$?
  grep -E "Test Case|error:|failed|passed|LOST TAP" "$OUT/$label.log" | tail -n 40 || true
  xcrun simctl shutdown "$udid" || true
  return $ok
}

PHONE="$(pick 'iPhone 1')"; [ -n "$PHONE" ] || PHONE="$(pick iPhone)"
PAD="$(pick 'iPad Pro')"; [ -n "$PAD" ] || PAD="$(pick iPad)"
[ -n "$PHONE" ] && [ -n "$PAD" ] || { echo "No iPhone or iPad simulator on this machine."; exit 1; }
status=0
walk iphone "$PHONE" || status=1
walk ipad "$PAD" || status=1
ls -R "$OUT" | grep png || true
exit $status
