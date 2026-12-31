#!/usr/bin/env bash
# Runs on the CI emulator: the screen tour, then random taps, and collects pictures and logs.
set -u
PKG=com.healthstats.app
OUT=device-results
mkdir -p "$OUT"
fail=0

adb logcat -c
# The emulator's own launcher can freeze on a slow runner: its dialog must not cover the app
adb shell settings put global hide_error_dialogs 1
adb install -r app/build/outputs/apk/debug/app-x86_64-debug.apk || exit 1
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk || exit 1

adb shell am instrument -w $PKG.test/androidx.test.runner.AndroidJUnitRunner | tee "$OUT/instrument.txt"
grep -qE '^OK \(' "$OUT/instrument.txt" || fail=1

adb pull /sdcard/Android/data/$PKG/files/shots "$OUT/shots" || true
adb pull /sdcard/Pictures/HealthStats "$OUT/shared-pictures" || true

# 3000 random touches, rotations included: nothing may crash or freeze
adb shell monkey -p $PKG --throttle 120 --pct-syskeys 0 --pct-appswitch 5 --pct-rotation 5 -s 42 -v 3000 > "$OUT/monkey.txt" 2>&1
grep -qE 'CRASH|ANR in|NOT RESPONDING' "$OUT/monkey.txt" && fail=1
adb shell dumpsys meminfo $PKG > "$OUT/meminfo.txt" || true

adb logcat -d > "$OUT/logcat.txt"
grep -A40 'FATAL EXCEPTION' "$OUT/logcat.txt" > "$OUT/crashes.txt" && fail=1

# What went wrong, readable from the run page and the API
if [ "$fail" != 0 ]; then
  { grep -E -A25 'Error in |FAILURES|Failure|Exception:|shortMsg|longMsg|INSTRUMENTATION_RESULT' "$OUT/instrument.txt" | head -80
           head -60 "$OUT/crashes.txt"
           grep -E -A20 'CRASH|ANR in|NOT RESPONDING' "$OUT/monkey.txt" | head -50
           grep -E 'AppTour|HEAP ANALYSIS|Leaking: YES|LEAK' "$OUT/logcat.txt" | head -40; } | .github/scripts/annotate.sh 'Device test'
fi
echo "::notice title=Memory::$(grep -E 'TOTAL PSS|Activities:|Views:' "$OUT/meminfo.txt" | tr -s ' ' | tr '\n' ';')"
exit $fail
