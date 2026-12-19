#!/usr/bin/env bash
# Installs the simulator build on an iPhone and an iPad simulator, starts it twice on each
# (a fresh start on sign-in, then the demo library) and saves a screenshot of every start
# to ios-screens/. A start that ends in a crash fails the job.
set -euo pipefail

APP="$1"      # path to the built .app
BUNDLE="$2"   # its bundle identifier
OUT=ios-screens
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

shoot() { # device-label udid
  local label="$1" udid="$2"
  xcrun simctl boot "$udid" || true
  xcrun simctl bootstatus "$udid" -b
  xcrun simctl status_bar "$udid" override --time 9:41 --batteryState charged --batteryLevel 100 || true
  # A clean install: the walk leaves the demo open, and the first start here shows sign-in.
  xcrun simctl uninstall "$udid" "$BUNDLE" 2>/dev/null || true
  xcrun simctl install "$udid" "$APP"
  for run in "1-sign-in:" "2-home:--demo-home"; do
    local name="${run%%:*}" arg="${run#*:}"
    xcrun simctl terminate "$udid" "$BUNDLE" 2>/dev/null || true
    if [ -n "$arg" ]; then xcrun simctl launch "$udid" "$BUNDLE" "$arg"; else xcrun simctl launch "$udid" "$BUNDLE"; fi
    sleep 15
    xcrun simctl io "$udid" screenshot "$OUT/$label-$name.png"
    # The whole list first: grep -q stops reading early, and with pipefail the broken pipe it
    # leaves would read as a crash.
    local running
    running="$(xcrun simctl spawn "$udid" launchctl list || true)"
    if ! grep -q "$BUNDLE" <<<"$running"; then
      echo "The app is not running after the $name start on $label."
      xcrun simctl spawn "$udid" log show --last 3m --style compact --predicate "process == \"Aurora\"" > "$OUT/$label-$name.log" || true
      exit 1
    fi
  done
  xcrun simctl spawn "$udid" log show --last 5m --style compact --predicate "process == \"Aurora\"" > "$OUT/$label.log" || true
  xcrun simctl shutdown "$udid" || true
}

PHONE="$(pick 'iPhone 1')"; [ -n "$PHONE" ] || PHONE="$(pick iPhone)"
PAD="$(pick 'iPad Pro')"; [ -n "$PAD" ] || PAD="$(pick iPad)"
[ -n "$PHONE" ] && [ -n "$PAD" ] || { echo "No iPhone or iPad simulator on this machine."; exit 1; }
shoot iphone "$PHONE"
shoot ipad "$PAD"
ls -la "$OUT"
