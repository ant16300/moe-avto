#!/usr/bin/env bash
set -euo pipefail

adb shell wm size "$SCREEN_SIZE"
adb shell wm density "$SCREEN_DENSITY"
adb shell settings put system font_scale "$FONT_SCALE"
adb shell cmd connectivity airplane-mode enable || {
  adb shell settings put global airplane_mode_on 1
  adb shell am broadcast -a android.intent.action.AIRPLANE_MODE --ez state true
}

gradle :app:connectedDebugAndroidTest --stacktrace

# AGP can uninstall the APK after connected tests; collect screenshots via a direct test run.
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
package=ru.ant16300.moeavto
# Screenshots use only synthetic data. Isolate this second instrumentation run
# from the preceding suite and any emulator-restored state. Upgrade and backup
# compatibility are exercised separately; never clear data in the application.
adb shell am force-stop "$package"
adb shell pm clear "$package" | grep -Fx Success
adb shell am instrument -w -e class "$package.ScreenTest" \
  "$package.test/androidx.test.runner.AndroidJUnitRunner" | tee /tmp/moe-avto-screen-tests.log
grep -Fq 'OK (1 test)' /tmp/moe-avto-screen-tests.log

mkdir -p screenshots
for png in 01-garage-dark 02-journal-dark 03-settings-dark 04-garage-light 05-journal-light 06-garage-reviewed-photo 07-garage-illustration-dark 08-garage-illustration-light 09-planned-work-dark 10-spending-dark 11-backup-dark 12-backup-light; do
  adb exec-out run-as "$package" cat "files/screenshots/$png.png" > "screenshots/$png.png"
  test -s "screenshots/$png.png"
done


mkdir -p diagnostics
adb shell am force-stop "$package"
adb shell am start -W -n "$package/.MainActivity" | tee diagnostics/cold-start.txt
adb shell dumpsys meminfo "$package" > diagnostics/memory.txt

if [[ "$RUN_UPGRADE" == true ]]; then
  bash ci/test-upgrade.sh
  bash ci/test-reminder-reboot.sh
fi
