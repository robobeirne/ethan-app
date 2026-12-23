#!/usr/bin/env bash
set -uo pipefail
OUT="$PWD/probe"; mkdir -p "$OUT"
python3 tools/fake-silo/server.py --port 8099 > "$OUT/fake-silo.log" 2>&1 &
trap 'kill %1' EXIT
udid="$(xcrun simctl list devices available -j | python3 -c '
import json,sys
b=None
for r,ds in json.load(sys.stdin)["devices"].items():
    if "iOS" in r:
        for d in ds:
            if d["name"].startswith("iPhone 1") and (b is None or r>b[0]): b=(r,d["udid"])
print(b[1])')"
xcrun simctl boot "$udid" || true; xcrun simctl bootstatus "$udid" -b
ok=0
TEST_RUNNER_WALK_OUT="$OUT/shots" TEST_RUNNER_FAKE_SILO=localhost:8099 xcodebuild test-without-building \
  -project ios/app/Aurora.xcodeproj -scheme Aurora -derivedDataPath "$1" \
  -destination "platform=iOS Simulator,id=$udid" "-only-testing:AuroraWalk/$2" > "$OUT/test.log" 2>&1 || ok=$?
xcrun simctl spawn "$udid" log show --last 40m --info --style compact \
  --predicate 'process == "nsurlsessiond" OR (process == "Aurora" AND (eventMessage CONTAINS "Download " OR subsystem == "com.apple.CFNetwork"))' > "$OUT/device.log" 2>&1 || true
grep -E "Test Case.*(passed|failed)|error: -" "$OUT/test.log" | cut -c1-400
echo "--- why iOS gave up"; grep -aE "Download .* from|entitlement|application-identifier|bundle identifier|remote session" "$OUT/device.log" | cut -c1-400 | sort | uniq | head -60
exit $ok
