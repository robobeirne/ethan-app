#!/usr/bin/env bash
# Runs on CI's Android TV emulator. The Fire TV app updates itself, for real: the installed app takes a
# build one version newer: it downloads it, checks its size, checksum and key, opens the system's
# install window, is cancelled once, then installs.
#   $1 the installed build, $2 the newer build
set -uo pipefail
old="$1" new="$2"
out=tv-update; mkdir -p "$out"
aapt2="$(ls -d "$ANDROID_HOME"/build-tools/*/ | sort -V | tail -1)aapt2"
pkg="$("$aapt2" dump packagename "$old")"
version() { adb shell dumpsys package "$pkg" | tr -d '\r' | sed -n 's/.*versionCode=\([0-9]*\).*/\1/p' | head -1; }
# What stands on the screen, one line for each element.
screen() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml 2>/dev/null | tr -d '\r' | sed 's/<node /\n<node /g'; }
shot() { adb exec-out screencap -p > "$out/$1.png" || true; }
stop() { echo "FAILED: $1"; shot failed; screen > "$out/failed.xml"; adb logcat -d > "$out/logcat.txt"; grep -oE 'text="[^"]+"' "$out/failed.xml"; exit 1; }
# wait_for <seconds> <pattern>: until an element matches.
wait_for() { local end=$((SECONDS + $1)); while [ $SECONDS -lt $end ]; do screen | grep -qiE "$2" && return 0; sleep 1; done; return 1; }
# tap <pattern>: the centre of the first element that matches.
tap() {
  local b; b="$(screen | grep -iE "$1" | grep -oE 'bounds="\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]"' | head -1 | grep -oE '[0-9]+' | tr '\n' ' ')"
  [ -n "$b" ] || return 1
  # shellcheck disable=SC2086
  set -- $b; adb shell input tap $((($1 + $3) / 2)) $((($2 + $4) / 2))
}
# How Android has compiled the app, and on what ground: "speed-profile install" for example, or "run-from-apk unknown" while it has not.
compiled() { adb shell dumpsys package dexopt | tr -d '\r' | grep -F -A2 "[$pkg]" | tee -a "$out/dexopt.txt" | sed -n 's/.*\[status=\([a-z-]*\)\] \[reason=\([a-z-]*\)\].*/\1 \2/p' | head -1; }
window='package="[^"]*packageinstaller"'
# A button of the remote. Fire TV has no touch, and a tap hides a lost focus: OK on nothing does nothing.
press() { adb shell input keyevent "$1"; }

adb logcat -c || true
adb install -r "$old" || stop "the first install"
before="$(version)"
sdk="$(adb shell getprop ro.build.version.sdk | tr -d '\r')"
echo "Android $sdk, compiled at first: $(compiled)"
adb shell appops set "$pkg" REQUEST_INSTALL_PACKAGES allow
adb push "$new" /data/local/tmp/update.apk >/dev/null
adb shell chmod 644 /data/local/tmp/update.apk
adb shell am start -W -n "$pkg/app.aurora.tv.UpdateProbe"
wait_for 90 'text="Download and install' || stop "the update page did not show Download and install"
shot 1-page

echo "Cancel first."
sleep 2; press KEYCODE_DPAD_CENTER; from=$SECONDS
wait_for 60 "$window" || stop "OK on Download and install did not open the system's install window"
echo "The install window stood there after $((SECONDS - from)) s."
sleep 2; shot 2-window
press KEYCODE_BACK; from=$SECONDS
wait_for 30 "install window closed before" || stop "the page did not say that the install was cancelled"
echo "The page knew of the cancel after $((SECONDS - from)) s."
shot 3-cancelled
[ "$(version)" = "$before" ] || stop "a cancelled install changed the app"

echo "Then install."
sleep 2; press KEYCODE_DPAD_CENTER
wait_for 60 "$window" || stop "after a cancel, OK did not open the system's install window: Install had lost the focus"
sleep 2
tap 'text="(Install|Update)"' || stop "no Install in the system's window"
for _ in $(seq 1 60); do now="$(version)"; [ -n "$now" ] && [ "$now" != "$before" ] && break; sleep 1; done
sleep 2; shot 4-after
[ -n "$now" ] && [ "$now" -gt "$before" ] || stop "still version $before after Install"
adb logcat -d > "$out/logcat.txt"
if adb logcat -d -b crash | grep -q "$pkg"; then stop "the app crashed"; fi
# Android 9 to 11 (Fire OS 7 and 8) take the list from the update: the app then runs compiled from its first start.
# The new version number stands there first, and the compiling goes on for some twenty seconds more.
if [ "$sdk" -ge 28 ] && [ "$sdk" -le 30 ]; then
  for _ in $(seq 1 90); do how="$(compiled)"; [ -n "$how" ] && [ "${how#* }" != unknown ] && break; sleep 2; done
  adb logcat -d > "$out/logcat.txt"
  # "speed-profile" also stands there after an install without a list. The compiler's own command names the list it was
  # given: --dm-fd. Android 11 says "install-dm" too, Android 9 says "install" either way.
  [ "${how% *}" = speed-profile ] && tr -d '\r' < "$out/logcat.txt" | grep "dex2oat" | grep -F -- "$pkg-" | grep -F -- "--profile-file-fd=" | grep -qF -- "--dm-fd=" ||
    { tail -3 "$out/dexopt.txt"; stop "the update came in without its list of code to compile: $how"; }
fi
echo "Compiled after the update: $(compiled)"
echo "Updated itself from $before to $now."
