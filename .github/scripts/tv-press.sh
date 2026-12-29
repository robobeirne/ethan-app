#!/usr/bin/env bash
# Runs on CI's Android TV emulator. Opens the demo library in each build given and sends it the same presses of the
# remote, on Home and in the player. After each press the system's own frame times are read; tv-press.py sums them up.
#   $@ the builds
set -uo pipefail
out=tv-press; mkdir -p "$out"
aapt2="$(ls -d "$ANDROID_HOME"/build-tools/*/ | sort -V | tail -1)aapt2"
shot() { adb exec-out screencap -p > "$out/$1.png" || true; }

# On the device, so nothing travels over the wire between a press and its frame.
cat > "$out/run.sh" <<'S'
pkg=$1; file=$2; shift 2
: > $file
for k in "$@"; do
  dumpsys gfxinfo $pkg reset > /dev/null
  echo "PRESS $k" >> $file
  input keyevent $k
  sleep 0.6
  dumpsys gfxinfo $pkg framestats >> $file
done
S
adb push "$out/run.sh" /data/local/tmp/run.sh >/dev/null
UP=19 DOWN=20 LEFT=21 RIGHT=22 OK=23
# The emulator has no graphics chip: a full HD frame takes it 180 ms, so nothing which happens on every frame shows. A
# third of the size in each direction, the same page in dp, draws fast enough for the app's own work to count.
adb shell wm size 640x360; adb shell wm density 107
# No network: an older build must not open its update panel over the page.
adb shell svc wifi disable; adb shell svc data disable
sleep 5

along="$RIGHT $RIGHT $RIGHT $RIGHT $RIGHT $LEFT $LEFT $LEFT $LEFT $LEFT"

for round in 1 2 3; do
  for apk in "$@"; do
    name="$(basename "$apk" .apk)"; pkg="$("$aapt2" dump packagename "$apk")"
    echo "== $name, round $round"
    adb uninstall "$pkg" >/dev/null 2>&1
    adb install "$apk" >/dev/null || { echo "FAILED: install $name"; exit 1; }
    # Every version compiled in full: this compares the code, not how far the system got with it.
    adb shell cmd package compile -m speed -f "$pkg"
    open() { adb shell am force-stop "$pkg"; adb shell am start -W -n "$pkg/app.aurora.tv.PlayProbe" "$@" | grep -E "Error|TotalTime"; sleep 12; }
    open; shot "$name-$round-1-home"
    run() { local part="$1"; shift; adb shell sh /data/local/tmp/run.sh "$pkg" /data/local/tmp/f.txt "$@"; adb pull /data/local/tmp/f.txt "$out/$name.$round.$part.txt" >/dev/null; shot "$name-$round-$part"; }
    # shellcheck disable=SC2086
    { run menu $LEFT $RIGHT $LEFT $RIGHT $LEFT $RIGHT $LEFT $RIGHT
      run buttons $RIGHT $RIGHT $LEFT $LEFT $RIGHT $RIGHT $LEFT $LEFT
      run down $DOWN $DOWN $DOWN $UP $UP $DOWN $DOWN $UP $UP
      run row $along $along; }
    open -e title m0; shot "$name-$round-2-film"
    # shellcheck disable=SC2086
    { run bar $DOWN $LEFT $RIGHT $RIGHT $LEFT $RIGHT $LEFT $RIGHT $LEFT $RIGHT
      run pause $OK $OK $OK $OK $OK $OK; }
    adb shell am force-stop "$pkg"
  done
done
python3 -I .github/scripts/tv-press.py "$out" | tee "$out/sum.txt"
