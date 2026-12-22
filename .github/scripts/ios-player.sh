#!/usr/bin/env bash
# Runs the player test (ios/app/UITests/PlayerTests.swift) on an iPhone simulator against
# tools/fake-silo/server.py, then asks the fake server what the app reported: two episodes started,
# both streams closed again, progress sent. Screenshots and logs land in ios-player/.
set -uo pipefail

DD="$1"   # derived data path of the build-for-testing build
APP_ID="$2"
OUT="$PWD/ios-player"
mkdir -p "$OUT"
PORT=8099

python3 tools/fake-silo/server.py --port $PORT > "$OUT/fake-silo.log" 2>&1 &
SERVER=$!
trap 'kill $SERVER 2>/dev/null || true' EXIT
for _ in $(seq 1 20); do curl -fs "http://127.0.0.1:$PORT/api/v2/system/identity" >/dev/null && break; sleep 0.5; done

UDID="$(xcrun simctl list devices available -j | python3 -c '
import json, sys
best = None
for runtime, devices in json.load(sys.stdin)["devices"].items():
    if "iOS" not in runtime:
        continue
    for d in devices:
        if d["name"].startswith("iPhone 1") and (best is None or runtime > best[0]):
            best = (runtime, d["udid"])
print(best[1] if best else "")
')"
[ -n "$UDID" ] || { echo "No iPhone simulator on this machine."; exit 1; }
xcrun simctl boot "$UDID" || true
xcrun simctl bootstatus "$UDID" -b
# A fresh install: the demo walk leaves the demo library switched on.
xcrun simctl uninstall "$UDID" "$APP_ID" || true

status=0
TEST_RUNNER_WALK_OUT="$OUT/iphone" TEST_RUNNER_FAKE_SILO="localhost:$PORT" xcodebuild test-without-building \
  -project ios/app/Aurora.xcodeproj -scheme Aurora -derivedDataPath "$DD" \
  -destination "platform=iOS Simulator,id=$UDID" -only-testing:AuroraWalk/PlayerTests \
  -resultBundlePath "$OUT/iphone.xcresult" > "$OUT/iphone.log" 2>&1 || status=$?
grep -E "Test Case|error:|failed|passed|LOST TAP" "$OUT/iphone.log" | tail -n 40 || true

# The player gives every stream back: Silo counts them, and one left open blocks the next device.
sleep 6
curl -fs "http://127.0.0.1:$PORT/api/v2/fake/state" > "$OUT/state.json" || echo '{}' > "$OUT/state.json"
python3 - "$OUT/state.json" <<'EOF' || status=1
import json, sys
s = json.load(open(sys.argv[1]))
starts, stops = s.get("starts", []), [x["session"] for x in s.get("stops", [])]
print("started:", starts, "stopped:", stops, "progress reports:", s.get("progress"))
files = [x["file"] for x in starts]
problems = []
if files[:2] != ["f1", "f2"]:
    problems.append("expected the first then the second episode to start, got %s" % files)
open_ = [x["session"] for x in starts if x["session"] not in stops]
if open_:
    problems.append("streams left open: %s" % open_)
if not s.get("progress"):
    problems.append("no progress reported while playing")
for p in problems:
    print("FAIL:", p)
sys.exit(1 if problems else 0)
EOF
xcrun simctl shutdown "$UDID" || true
exit $status
