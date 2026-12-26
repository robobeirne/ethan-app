#!/usr/bin/env bash
# Runs on CI's Android emulator, with tools/fake-silo/server.py listening on the runner (10.0.2.2 from
# inside the emulator). Six checks, each reported, then the job fails if any failed:
#   0. Google's accessibility checks on the main screens, on the phone's own screen;
#   1. the phone tests: the player on two episodes, then every fake-server scenario;
#   2. a real restart: phone-e2e ends the app's process mid-episode from a process of its own;
#   3. the same restart test on the shrunk release build, the APK a release ships;
#   4. the player test again on a tablet screen;
#   5. a random-tap run of the demo library, which fails on any crash or "not responding".
# Screenshots and logs land in android-walk/ for the job's artifact.
set -uo pipefail
: "${VARIANT:?}" "${BRAND:?}"
out=android-walk
mkdir -p "$out"
adb logcat -c || true
failed=()
# When the emulator itself dies, adb waits for it for ever, and the job would end at its time limit with nothing said.
# So no adb call waits longer than six minutes on its own, and each part asks first whether the emulator still answers.
adb() { timeout 360 "$ANDROID_HOME/platform-tools/adb" "$@"; }
alive() {
  [ "$(timeout 30 "$ANDROID_HOME/platform-tools/adb" shell echo here 2>/dev/null | tr -d '\r')" = here ] && return
  echo "::endgroup::"; echo "The emulator died and answers no more. The parts after this one did not run."
  echo "Failed: ${failed[*]:-} the emulator died"
  # Why it died: out of memory, or a fault of its own.
  sudo dmesg | grep -iE "emulator|qemu|oom|killed|segfault|trap" | tail -20 || true
  free -m || true
  exit 1
}
aapt2="$(ls -d "$ANDROID_HOME"/build-tools/*/ | sort -V | tail -1)aapt2"

# The emulator has no graphics chip: the runner's processor draws every pixel. On a slow runner that left
# so little for the tests that notices came and went between two looks. So the same 411 by 914 dp phone
# is drawn with 1.2 million pixels in place of 2.6. Every size in dp stays, so the layout does too.
phone_screen() { adb shell wm size 720x1600; adb shell wm density 280; sleep 3; }

# Gradle passes a run in which a test class failed to load: the test orchestrator drops the class
# when it lists the tests. So count what ran against what the sources declare.
ran_all() {
  local want="$1" label="$2" results="${3:-phone}/build/outputs/androidTest-results/connected" ran
  ran="$(cat "$results"/*/*/*/TEST-*.xml "$results"/*/*/TEST-*.xml "$results"/*/TEST-*.xml 2>/dev/null | grep -c '<testcase ' || true)"
  echo "$label: $ran of $want tests ran"
  if [ "$ran" -lt "$want" ]; then
    echo "Fewer tests ran than declared. A test class failed to load; see the logcat for initializationError."
    failed+=("$label: $ran of $want tests ran")
  fi
}

echo "::group::Wi-Fi first"
# Downloads wait for Wi-Fi, as they do on a phone. Android prefers mobile data over a Wi-Fi that does
# not reach Google, and on some runs the emulator's Wi-Fi has no name lookup. The fake server sits on
# the runner, so the internet does not matter here: take the Wi-Fi as good without asking Google.
adb shell settings put global captive_portal_mode 0
adb shell svc wifi disable
sleep 3
adb shell svc wifi enable
# The default network must be a validated Wi-Fi.
on_wifi() {
  local d id
  d="$(adb shell dumpsys connectivity | tr -d '\r')"
  id="$(sed -n 's/^Active default network: \([0-9]*\).*/\1/p' <<<"$d" | head -1)"
  [ -n "$id" ] && grep "network{$id}" <<<"$d" | grep "Transports: WIFI" | grep -q "VALIDATED"
}
for _ in $(seq 1 30); do on_wifi && break; sleep 2; done
if on_wifi; then echo "The emulator is on Wi-Fi."; else
  echo "The emulator did not get onto its Wi-Fi: download tests will wait for it in vain."
  adb shell dumpsys connectivity | grep -E "Active default network|NetworkAgentInfo" | cut -c1-400 || true
  failed+=("the emulator's Wi-Fi")
fi
echo "::endgroup::"

alive
echo "::group::Google's accessibility checks, on the phone's own screen"
# With the smaller screen below, the checks came back empty on all nine screens; on the phone's own they ran in every run.
# They draw little, so they keep the full screen, in a run of their own before it shrinks.
access=app.aurora.phone.AccessibilityOnDeviceTest
if ! ./gradlew --console=plain ":phone:connected${VARIANT}DebugAndroidTest" \
    -Pandroid.testInstrumentationRunnerArguments.class="$access"; then
  failed+=("accessibility checks")
fi
ran_all 1 "accessibility checks"
mkdir -p "$out/phone-reports"
cp -r phone/build/reports/androidTests/connected "$out/phone-reports/accessibility" 2>/dev/null || true
adb logcat -d > "$out/accessibility-logcat.txt" 2>&1 || true
echo "::endgroup::"

alive
echo "::group::Player and scenario tests against the fake Silo server, on a phone screen"
phone_screen
# Android's one-time "Viewing full screen" notice would sit over the player: mark it as seen.
adb shell settings put secure immersive_mode_confirmations confirmed || true
# Every test in phone/src/androidTest: the two-episode run, then each scenario the fake server
# plays (resume, versions, tracks, a stalled stream, the stream limit, an expired token, a wrong
# password, no server, a PIN, a flaky server, HLS, HEVC, turning the phone, leaving mid-episode).
if ! ./gradlew --console=plain ":phone:connected${VARIANT}DebugAndroidTest" \
    -Pandroid.testInstrumentationRunnerArguments.fakeSilo=http://10.0.2.2:8099 \
    -Pandroid.testInstrumentationRunnerArguments.notClass="$access"; then
  failed+=("phone tests")
fi
ran_all "$(ls phone/src/androidTest/kotlin/app/aurora/phone/*.kt | grep -v /AccessibilityOnDeviceTest.kt | xargs cat | grep -c '@Test')" "phone tests"
cp -r phone/build/reports/androidTests/connected "$out/phone-reports/" 2>/dev/null || true
adb logcat -d > "$out/player-logcat.txt" 2>&1 || true
echo "::endgroup::"

alive
echo "::group::A real restart: the app's process ended mid-episode, then started again"
adb logcat -c || true
if ! ./gradlew --console=plain ":phone-e2e:connected${VARIANT}DebugAndroidTest" \
    -Pandroid.testInstrumentationRunnerArguments.fakeSilo=http://10.0.2.2:8099; then
  failed+=("process restart test")
fi
ran_all "$(cat phone-e2e/src/main/kotlin/app/aurora/phone/*.kt | grep -c '@Test')" "process restart test" phone-e2e
cp -r phone-e2e/build/reports/androidTests/connected "$out/phone-reports/e2e" 2>/dev/null || true
adb logcat -d > "$out/restart-logcat.txt" 2>&1 || true
echo "::endgroup::"

alive
echo "::group::The shrunk release build: the same restart test"
# R8 shrinks only the release build, and a class it drops by mistake fails only there. This is
# the release APK with the debug key in place of the release key (-PreleaseWithDebugKey).
adb logcat -c || true
rapk="$(ls phone/build/outputs/apk/"$BRAND"/release/*.apk | head -1)"
rpkg="$("$aapt2" dump packagename "$rapk")"
echo "Installing $rapk ($rpkg)"
if adb install -r "$rapk" && ./gradlew --console=plain ":phone-e2e:connected${VARIANT}DebugAndroidTest" \
    -Pandroid.testInstrumentationRunnerArguments.fakeSilo=http://10.0.2.2:8099 \
    -Pandroid.testInstrumentationRunnerArguments.releasePackage="$rpkg" \
    -Pandroid.testInstrumentationRunnerArguments.shotsPrefix=release-; then
  # The driver logs the package it drives: a pass on the debug app instead must not count.
  adb logcat -d -s Driver | grep -q "Driving $rpkg" || failed+=("release build restart test: the driver did not drive $rpkg")
else
  failed+=("release build restart test")
fi
ran_all "$(cat phone-e2e/src/main/kotlin/app/aurora/phone/*.kt | grep -c '@Test')" "release build restart test" phone-e2e
cp -r phone-e2e/build/reports/androidTests/connected "$out/phone-reports/e2e-release" 2>/dev/null || true
adb logcat -d > "$out/release-logcat.txt" 2>&1 || true
adb logcat -d -b crash > "$out/release-crash.txt" 2>&1 || true
if grep -q "$rpkg" "$out/release-crash.txt"; then
  echo "The release build crashed:"; head -60 "$out/release-crash.txt"
  failed+=("release build crash")
fi
echo "::endgroup::"

alive
echo "::group::The player test again, on a tablet screen"
adb logcat -c || true
# 800 by 1280 dp, one pixel each.
adb shell wm size 800x1280
adb shell wm density 160
sleep 3
if ! ./gradlew --console=plain ":phone:connected${VARIANT}DebugAndroidTest" \
    -Pandroid.testInstrumentationRunnerArguments.fakeSilo=http://10.0.2.2:8099 \
    -Pandroid.testInstrumentationRunnerArguments.class=app.aurora.phone.PlayerOnFakeServerTest \
    -Pandroid.testInstrumentationRunnerArguments.shotsPrefix=tablet-; then
  failed+=("tablet player test")
fi
ran_all 1 "tablet player test"
adb logcat -d > "$out/tablet-logcat.txt" 2>&1 || true
phone_screen
adb pull /data/local/tmp/walk "$out/screens" >/dev/null 2>&1 || true
echo "::endgroup::"

alive
echo "::group::Random taps through the demo library"
apk="$(ls phone/build/outputs/apk/"$BRAND"/debug/*.apk | head -1)"
pkg="$("$aapt2" dump packagename "$apk")"
echo "Installing $apk ($pkg)"
adb install -r "$apk"
# Compiled, as a shop installs an app. A raw debug build has its classes checked and compiled while the
# taps fall, and on this emulator that took one frame past Android's five seconds.
adb shell cmd package compile -m speed -f "$pkg"
# Start in the demo library, as the "Try the demo library" button leaves it.
printf '<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n<map>\n    <boolean name="demo" value="true" />\n</map>\n' > "$out/prefs.xml"
adb push "$out/prefs.xml" /data/local/tmp/prefs.xml >/dev/null
adb shell "chmod 644 /data/local/tmp/prefs.xml; run-as $pkg sh -c 'mkdir -p shared_prefs && cat /data/local/tmp/prefs.xml > shared_prefs/$BRAND.xml'"
adb logcat -c || true
adb shell monkey -p "$pkg" -c android.intent.category.LAUNCHER 1 >/dev/null
sleep 8
adb exec-out screencap -p > "$out/monkey-00-start.png" || true
# A fixed seed, so a failure repeats. No app switches, a few Back presses.
timeout 900 "$ANDROID_HOME/platform-tools/adb" shell monkey -p "$pkg" -s 4242 --throttle 100 --pct-appswitch 0 --pct-syskeys 3 --pct-anyevent 0 \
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
echo "Every emulator check passed."
