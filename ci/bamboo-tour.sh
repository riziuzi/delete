#!/bin/bash
# Runs on the CI emulator: installs Bamboo, walks every screen, saves screenshots and logs.
set -x
OUT=ci-out/tour
mkdir -p "$OUT"
# Nothing of this script may keep running after it, or the emulator step never ends.
trap 'kill $(jobs -p) 2>/dev/null' EXIT
PKG=com.riziuzi.bamboo
APK=bamboo/build/outputs/apk/debug/bamboo-x86_64-debug.apk
TEST=bamboo/build/outputs/apk/androidTest/debug/bamboo-debug-androidTest.apk

# One command to the emulator never waits longer than a minute: run 86 waited 50 minutes for one that had died.
phone() { timeout 60 adb "$@"; }
# Did the emulator die? Then why, seen from the runner (kernel log, biggest processes), and the last lines of the phone.
alive() {
  if [ "$(timeout 10 adb get-state 2>/dev/null)" = "device" ] && timeout 20 adb shell true; then return 0; fi
  echo "EMULATOR GONE at: $1, $(date -u +%T)" | tee -a "$OUT/emulator-gone.txt"
  { pgrep -af qemu || echo "its process has ended"; } >> "$OUT/emulator-gone.txt"
  sudo dmesg -T 2>/dev/null | tail -60 > "$OUT/host-dmesg.txt" || true
  ps aux --sort=-rss | head -15 > "$OUT/host-ps.txt" || true
  return 1
}

adb wait-for-device
until [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = "1" ]; do sleep 2; done
adb shell settings put global hide_error_dialogs 1
adb shell settings put secure anr_show_background 0 || true
sleep 20
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS || true
adb shell getprop ro.build.version.release > "$OUT/emulator.txt"
adb install -r -g "$APK"
adb install -r "$TEST"
adb shell pm clear $PKG
adb logcat -c
# While the tests run: the log as it happens, and once a minute the time, the emulator's state and memory
# (so if the emulator dies, the last lines before it are kept).
adb logcat -v time "*:I" > "$OUT/logcat-live.txt" 2>&1 &
LOGCAT_PID=$!
( while true; do
    { date -u +%T; timeout 10 adb get-state 2>&1; free -m | sed -n 2p; timeout 10 adb shell cat /proc/meminfo 2>/dev/null | head -3; echo; } >> "$OUT/heartbeat.txt"
    sleep 60
  done ) &
HEART_PID=$!
# At most 40 minutes, so a stuck test still leaves the logs below (and the job fails instead of timing out).
timeout 2400 adb shell am instrument -w -r $PKG.test/androidx.test.runner.AndroidJUnitRunner > "$OUT/instrument.txt" 2>&1
TOUR_EXIT=$?
kill $HEART_PID $LOGCAT_PID 2>/dev/null || true
echo "instrument exit $TOUR_EXIT at $(date -u +%T)" >> "$OUT/instrument.txt"
if [ "$TOUR_EXIT" = "124" ]; then
  echo "TOUR TIMED OUT after 40 minutes" >> "$OUT/instrument.txt"
fi
alive "the tests" || exit 1
if [ "$TOUR_EXIT" = "124" ]; then
  timeout 20 adb shell am force-stop $PKG.test || true
  timeout 20 adb shell am force-stop $PKG || true
fi
phone shell dumpsys activity activities > "$OUT/activities.txt" 2>&1 || true
timeout 120 adb pull /sdcard/Android/data/$PKG/files/screens "$OUT/" || true
phone logcat -d > "$OUT/logcat.txt"

# The shrunk release build: it starts, and it still runs after the World was opened and touched.
phone uninstall $PKG.test || true
phone uninstall $PKG || true
timeout 180 adb install -r -g bamboo/build/outputs/apk/release/bamboo-x86_64-release.apk
phone logcat -c
phone logcat -v time "*:I" > "$OUT/release-live.txt" 2>&1 &
phone shell am start -W -n $PKG/.ui.MainActivity
sleep 8
alive "the start of the release build" || exit 1
phone exec-out screencap -p > "$OUT/release-smoke.png"
phone shell pidof $PKG > "$OUT/release-pid.txt" || echo "NOT RUNNING" > "$OUT/release-pid.txt"
phone shell am force-stop $PKG
phone shell am start -W -n $PKG/.ui.MainActivity --es open world
# The picture itself is checked: the island has to be on the screen, not only some page of Bamboo.
WORLD=""
for i in 1 2 3 4 5 6 7 8; do
  sleep 5
  phone exec-out screencap > /tmp/world.raw || true
  if python3 ci/world-seen.py /tmp/world.raw >> "$OUT/release-world-seen.txt" 2>&1; then WORLD=yes; break; fi
done
[ -n "$WORLD" ] && echo "the World is open" > "$OUT/release-world.txt" || echo "NOT OPEN" > "$OUT/release-world.txt"
alive "the World of the release build" || exit 1
phone exec-out screencap -p > "$OUT/release-world-1.png"
phone shell "input tap 540 1300; sleep 1; input swipe 300 1500 700 900 400; sleep 1; input tap 420 1500"
sleep 3
alive "touching the World" || exit 1
phone exec-out screencap -p > "$OUT/release-world-2.png"
phone shell pidof $PKG > "$OUT/release-world-pid.txt" || echo "NOT RUNNING" > "$OUT/release-world-pid.txt"
phone logcat -d | grep -E "FATAL|AndroidRuntime" -A 25 > "$OUT/release-crash.txt" || true

if grep -qE "FAILURES!!!|INSTRUMENTATION_FAILED|Process crashed|TOUR TIMED OUT" "$OUT/instrument.txt"; then exit 1; fi
if ! grep -qE "^OK \(" "$OUT/instrument.txt"; then exit 1; fi
if [ ! -s "$OUT/release-pid.txt" ] || grep -q "NOT RUNNING" "$OUT/release-pid.txt"; then exit 1; fi
if ! grep -q "the World is open" "$OUT/release-world.txt"; then exit 1; fi
if [ ! -s "$OUT/release-world-pid.txt" ] || grep -q "NOT RUNNING" "$OUT/release-world-pid.txt"; then exit 1; fi
exit 0
