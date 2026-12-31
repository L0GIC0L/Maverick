#!/usr/bin/env bash
# Runs the tests that need a real Android, then starts the release build. For .github/workflows/emulator.yml.
set -uo pipefail
cd "$(dirname "$0")/.."
OUT=qa-output APP=io.github.l0gic0l.maverick
mkdir -p $OUT
# "Pixel Launcher isn't responding" on a slow machine would lie over the app. Crashes are found in the log all the same.
adb shell settings put global hide_error_dialogs 1
adb logcat -c || true
./gradlew connectedDebugAndroidTest --console=plain | tee $OUT/tests.txt
result=${PIPESTATUS[0]}
adb logcat -d >$OUT/log.txt
# Only what the app itself says, as the emulator's other apps are loud.
grep -E ' [IWEF] (App|Studio|Camera|Shoot|Films|Gimbal|Crash|PhoneTest|TestRunner|AndroidRuntime) *:' $OUT/log.txt | tail -n 200
# What failed and why, last, where it is found at once.
find app/build/outputs/androidTest-results -name '*.xml' -exec grep -hE -A 40 '<testcase|<failure' {} + | cut -c1-600 | head -n 200
cp -r app/build/reports/androidTests $OUT/ 2>/dev/null
[ "$result" = 0 ] || exit "$result"

# R8 shrinks the build that people install. What it breaks never shows in the debug one.
adb uninstall $APP >/dev/null 2>&1
adb install -r -g app/build/outputs/apk/release/app-release.apk || exit 1
adb logcat -c
adb shell am start -W -n $APP/com.l0gic0l.maverick.MainActivity
sleep 12
adb exec-out screencap -p >$OUT/start.png
alive() { adb shell pidof $APP >/dev/null && ! adb logcat -d | grep -A 30 'FATAL EXCEPTION'; }
alive || { echo "::error::The release build does not stay open"; exit 1; }

# Whatever somebody taps, the app must not fall over. The seed is printed to do it again.
SEED=${GITHUB_RUN_NUMBER:-1}
echo "Random taps with the seed $SEED"
adb shell monkey -p $APP -s $SEED --pct-syskeys 0 --pct-appswitch 2 --pct-anyevent 0 --throttle 60 --ignore-timeouts --ignore-security-exceptions 4000 >$OUT/monkey.txt 2>&1
code=$?
tail -n 3 $OUT/monkey.txt
if [ $code != 0 ] || grep -q "// CRASH: $APP" $OUT/monkey.txt || adb logcat -d | grep -A 3 'FATAL EXCEPTION' | grep -q "$APP"; then
  echo "::error::Random taps brought the app down"
  grep -A 40 '// CRASH' $OUT/monkey.txt | head -n 60; adb logcat -d | grep -A 40 'FATAL EXCEPTION' | head -n 60
  exit 1
fi
echo "Random taps did no harm"
