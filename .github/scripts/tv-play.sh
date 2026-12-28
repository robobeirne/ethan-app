#!/usr/bin/env bash
# Runs on CI's Android TV emulator, with tools/fake-silo/server.py listening on the runner (10.0.2.2 from the
# emulator). The Fire TV app plays one episode to its end and goes on with the next by itself. The server then says
# what it was asked: the second stream opened while the first still ran, both were closed, and none is left open.
#   $1 the installed build
set -uo pipefail
apk="$1" out=tv-play port=8099; mkdir -p "$out"
aapt2="$(ls -d "$ANDROID_HOME"/build-tools/*/ | sort -V | tail -1)aapt2"
pkg="$("$aapt2" dump packagename "$apk")"
state() { curl -s "http://127.0.0.1:$port/api/v2/fake/state"; }
stop() { echo "FAILED: $1"; adb exec-out screencap -p > "$out/failed.png"; state | tee "$out/state.json"; adb logcat -d > "$out/logcat.txt"; exit 1; }

python3 tools/fake-silo/server.py --port $port > "$out/fake-silo.log" 2>&1 &
trap 'kill %1' EXIT
for _ in $(seq 1 20); do state > /dev/null && break; sleep 0.5; done
adb install -r "$apk" || stop "the install"
adb logcat -c || true
adb shell am start -W -n "$pkg/app.aurora.tv.PlayProbe" --es server "http://10.0.2.2:$port" --es title e1 || stop "the start"

# One episode lasts a minute, the card comes at 45 s and counts ten. Then the second one runs for a while.
ok=""
for _ in $(seq 1 90); do
  sleep 2
  state > "$out/state.json"
  python3 -I .github/scripts/tv-play.py "$out/state.json" > "$out/said.txt" && { ok=yes; break; }
done
[ -n "$ok" ] || { cat "$out/said.txt"; stop "the next episode did not open ahead and play"; }
adb exec-out screencap -p > "$out/second.png"
cat "$out/said.txt"
# Leaving closes the second one too.
adb shell input keyevent KEYCODE_HOME
for _ in $(seq 1 15); do sleep 1; state > "$out/state.json"; python3 -I .github/scripts/tv-play.py "$out/state.json" closed > "$out/said.txt" && break; done
python3 -I .github/scripts/tv-play.py "$out/state.json" closed || stop "a stream was left open"
adb logcat -d > "$out/logcat.txt"
grep -oE "(ahead|opening|index): .*" "$out/logcat.txt" | tail -20
