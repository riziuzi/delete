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
if [ "$(timeout 10 adb get-state 2>/dev/null)" != "device" ]; then
  echo "EMULATOR OFFLINE after the tests" >> "$OUT/instrument.txt"
  # Why the emulator died, seen from the runner: the kernel log (OOM kills) and the biggest processes.
  sudo dmesg -T 2>/dev/null | tail -60 > "$OUT/host-dmesg.txt" || true
  ps aux --sort=-rss | head -15 > "$OUT/host-ps.txt" || true
  exit 1
fi
if [ "$TOUR_EXIT" = "124" ]; then
  timeout 20 adb shell am force-stop $PKG.test || true
  timeout 20 adb shell am force-stop $PKG || true
fi
adb shell dumpsys activity activities > "$OUT/activities.txt" 2>&1 || true
adb pull /sdcard/Android/data/$PKG/files/screens "$OUT/" || true
adb logcat -d > "$OUT/logcat.txt"

# Smoke test of the shrunk release build: does it start without crashing?
adb uninstall $PKG.test || true
adb uninstall $PKG || true
adb install -r -g bamboo/build/outputs/apk/release/bamboo-x86_64-release.apk
adb logcat -c
adb shell am start -W -n $PKG/.ui.MainActivity
sleep 8
adb exec-out screencap -p > "$OUT/release-smoke.png"
adb shell pidof $PKG > "$OUT/release-pid.txt" || echo "NOT RUNNING" > "$OUT/release-pid.txt"
adb logcat -d | grep -E "FATAL|AndroidRuntime" -A 25 > "$OUT/release-crash.txt" || true

# The Mountain in the shrunk release build with animations on, as on a phone: it opens with the pull-back and is
# tapped during it and after, double-tapped and dragged. Does it stay open?
adb shell settings put global animator_duration_scale 1
adb shell settings put global transition_animation_scale 1
adb shell settings put global window_animation_scale 1
adb shell am force-stop $PKG
adb logcat -c
adb shell am start -W -n $PKG/.ui.MainActivity --es open MOUNTAIN
sleep 0.5
adb shell "input tap 540 1300; sleep 0.3; input tap 620 1100"
sleep 2
adb exec-out screencap -p > "$OUT/release-mountain-1.png"
for i in 1 2 3; do adb shell "input tap 540 1300; input tap 540 1300"; sleep 1.5; done
adb shell input swipe 300 1500 700 900 400
sleep 1
adb shell input tap 420 1500
sleep 3
adb exec-out screencap -p > "$OUT/release-mountain-2.png"
adb shell pidof $PKG > "$OUT/release-mountain-pid.txt" || echo "NOT RUNNING" > "$OUT/release-mountain-pid.txt"
adb logcat -d | grep -E "FATAL|AndroidRuntime|W Bamboo" -A 40 > "$OUT/release-mountain-log.txt" || true

if grep -qE "FAILURES!!!|INSTRUMENTATION_FAILED|Process crashed|TOUR TIMED OUT" "$OUT/instrument.txt"; then exit 1; fi
if [ ! -s "$OUT/release-pid.txt" ] || grep -q "NOT RUNNING" "$OUT/release-pid.txt"; then exit 1; fi
if [ ! -s "$OUT/release-mountain-pid.txt" ] || grep -q "NOT RUNNING" "$OUT/release-mountain-pid.txt"; then exit 1; fi
exit 0
