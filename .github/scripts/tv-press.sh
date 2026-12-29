#!/usr/bin/env bash
# Runs on CI's Android TV emulator. Opens the demo library in each build given and sends it the same presses of the
# remote, on Home and in the player. After each press the system's own frame times are read; tv-press.py sums them up.
#   $@ the builds
set -uo pipefail
out=tv-press; mkdir -p "$out"
aapt2="$(ls -d "$ANDROID_HOME"/build-tools/*/ | sort -V | tail -1)aapt2"
screen() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml 2>/dev/null | tr -d '\r' | sed 's/<node /\n<node /g'; }
tap() {
  local b; b="$(screen | grep -iE "$1" | grep -oE 'bounds="\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]"' | head -1 | grep -oE '[0-9]+' | tr '\n' ' ')"
  [ -n "$b" ] || return 1
  # shellcheck disable=SC2086
  set -- $b; adb shell input tap $((($1 + $3) / 2)) $((($2 + $4) / 2))
}
# until_tap <seconds> <pattern>
until_tap() { local end=$((SECONDS + $1)); while [ $SECONDS -lt $end ]; do tap "$2" && return 0; sleep 1; done; return 1; }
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
UP=19 DOWN=20 LEFT=21 RIGHT=22 OK=23 BACK=4
along="$RIGHT $RIGHT $RIGHT $RIGHT $RIGHT $LEFT $LEFT $LEFT $LEFT $LEFT"

for round in 1 2; do
  for apk in "$@"; do
    name="$(basename "$apk" .apk)"; pkg="$("$aapt2" dump packagename "$apk")"
    echo "== $name, round $round"
    adb uninstall "$pkg" >/dev/null 2>&1
    adb install "$apk" >/dev/null || { echo "FAILED: install $name"; exit 1; }
    # Every version compiled in full: this compares the code, not how far the system got with it.
    adb shell cmd package compile -m speed -f "$pkg"
    adb shell monkey -p "$pkg" -c android.intent.category.LEANBACK_LAUNCHER 1 >/dev/null 2>&1
    until_tap 60 'text="Explore the demo library' || { shot "$name-$round-stuck"; echo "FAILED: no demo library"; screen | grep -oE 'text="[^"]+"'; exit 1; }
    sleep 4; shot "$name-$round-1-profiles"
    until_tap 30 '(text|content-desc)="Alex' || adb shell input keyevent $OK
    sleep 12; shot "$name-$round-2-home"
    # The first press after a tap brings the focus back.
    adb shell input keyevent $DOWN; sleep 2; adb shell input keyevent $UP; sleep 1; adb shell input keyevent $UP; sleep 2; shot "$name-$round-3-top"
    run() { local part="$1"; shift; adb shell sh /data/local/tmp/run.sh "$pkg" /data/local/tmp/f.txt "$@"; adb pull /data/local/tmp/f.txt "$out/$name.$round.$part.txt" >/dev/null; shot "$name-$round-$part"; }
    # shellcheck disable=SC2086
    { run buttons $RIGHT $RIGHT $LEFT $LEFT $RIGHT $RIGHT $LEFT $LEFT
      run down $DOWN $DOWN $DOWN $UP $UP $DOWN $DOWN $UP $UP
      run row $along $along; }
    # The player: OK on a card of the first row plays it or opens its page, and Play plays.
    adb shell input keyevent $BACK; sleep 1; adb shell input keyevent $BACK; sleep 2; shot "$name-$round-4-back"
    adb shell input keyevent $OK; sleep 10; shot "$name-$round-5-film"
    # shellcheck disable=SC2086
    { run bar $DOWN $LEFT $RIGHT $RIGHT $LEFT $RIGHT $LEFT $RIGHT $LEFT $RIGHT
      run pause $OK $OK $OK $OK $OK $OK; }
    adb shell am force-stop "$pkg"
  done
done
python3 -I .github/scripts/tv-press.py "$out" | tee "$out/sum.txt"
