#!/usr/bin/env bash
# Runs on CI's Android emulator, with tools/fake-silo/server.py listening on the runner (10.0.2.2 from
# inside the emulator). Two checks, each reported, then the job fails if either failed:
#   1. the player test: sign in to the fake server, play two episodes, act on the skip marks and Next Up;
#   2. a random-tap run of the demo library, which fails on any crash or "not responding".
# Screenshots and logs land in android-walk/ for the job's artifact.
set -uo pipefail
: "${VARIANT:?}" "${BRAND:?}"
out=android-walk
mkdir -p "$out"
adb logcat -c || true
failed=()

echo "::group::Player test against the fake Silo server"
# Android's one-time "Viewing full screen" notice would sit over the player: mark it as seen.
adb shell settings put secure immersive_mode_confirmations confirmed || true
if ! ./gradlew --console=plain ":phone:connected${VARIANT}DebugAndroidTest" \
    -Pandroid.testInstrumentationRunnerArguments.fakeSilo=http://10.0.2.2:8099; then
  failed+=("player test")
fi
adb pull /data/local/tmp/walk "$out/player" >/dev/null 2>&1 || true
adb logcat -d > "$out/player-logcat.txt" 2>&1 || true
echo "::endgroup::"

echo "::group::Random taps through the demo library"
apk="$(ls phone/build/outputs/apk/"$BRAND"/debug/*.apk | head -1)"
aapt2="$(ls -d "$ANDROID_HOME"/build-tools/*/ | sort -V | tail -1)aapt2"
pkg="$("$aapt2" dump packagename "$apk")"
echo "Installing $apk ($pkg)"
adb install -r "$apk"
# Start in the demo library, as the "Try the demo library" button leaves it.
printf '<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n<map>\n    <boolean name="demo" value="true" />\n</map>\n' > "$out/prefs.xml"
adb push "$out/prefs.xml" /data/local/tmp/prefs.xml >/dev/null
adb shell "chmod 644 /data/local/tmp/prefs.xml; run-as $pkg sh -c 'mkdir -p shared_prefs && cat /data/local/tmp/prefs.xml > shared_prefs/$BRAND.xml'"
adb logcat -c || true
adb shell monkey -p "$pkg" -c android.intent.category.LAUNCHER 1 >/dev/null
sleep 8
adb exec-out screencap -p > "$out/monkey-00-start.png" || true
# A fixed seed, so a failure repeats. No app switches, a few Back presses.
adb shell monkey -p "$pkg" -s 4242 --throttle 100 --pct-appswitch 0 --pct-syskeys 3 --pct-anyevent 0 \
  -v 2500 > "$out/monkey.txt" 2>&1
code=$?
adb exec-out screencap -p > "$out/monkey-01-end.png" || true
adb logcat -d > "$out/monkey-logcat.txt" 2>&1 || true
adb logcat -d -b crash > "$out/monkey-crash.txt" 2>&1 || true
tail -n 5 "$out/monkey.txt"
if [ $code -ne 0 ] || grep -qE '^// (CRASH|NOT RESPONDING)' "$out/monkey.txt" || grep -q "$pkg" "$out/monkey-crash.txt"; then
  echo "The random-tap run found a crash or a hang:"
  grep -A30 -E '^// (CRASH|NOT RESPONDING)' "$out/monkey.txt" | head -60
  head -60 "$out/monkey-crash.txt"
  failed+=("random taps")
fi
echo "::endgroup::"

if [ ${#failed[@]} -gt 0 ]; then
  echo "Failed: ${failed[*]}"
  exit 1
fi
echo "Both emulator checks passed."
