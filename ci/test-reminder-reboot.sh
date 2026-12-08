#!/usr/bin/env bash
set -euo pipefail

package=ru.ant16300.moeavto
adb shell pm grant "$package" android.permission.POST_NOTIFICATIONS
adb shell am instrument -w -e class "$package.RebootReminderTest" -e prepareReboot true \
  "$package.test/androidx.test.runner.AndroidJUnitRunner" | tee /tmp/moe-avto-reboot-preparation.log
grep -Fq 'OK (1 test)' /tmp/moe-avto-reboot-preparation.log
# Instrumentation stops the target process. Launch it normally before testing boot delivery.
adb shell am start -W -n "$package/.MainActivity" >/dev/null
adb shell dumpsys package "$package" | sed -n '/User 0:.*stopped=/p'
# PackageManager batches writes to package-restrictions.xml after the first launch.
sleep 15
adb shell sync

if timeout 10 adb exec-out run-as "$package" cat shared_prefs/reminder_delivery.xml 2>/dev/null | grep -Fq ci-reboot; then
  printf '%s\n' 'Reminder was already delivered before reboot' >&2
  exit 1
fi

timeout 30 adb reboot
timeout 150 adb wait-for-device
for attempt in $(seq 1 60); do
  if [[ "$(timeout 10 adb shell getprop sys.boot_completed | tr -d '\r')" == 1 ]]; then
    timeout 10 adb shell input keyevent KEYCODE_WAKEUP || true
    timeout 10 adb shell wm dismiss-keyguard || true
    if timeout 10 adb exec-out run-as "$package" cat shared_prefs/reminder_delivery.xml 2>/dev/null | grep -Fq ci-reboot; then
      printf '%s\n' 'Reminder delivered after Android reboot'
      exit 0
    fi
  fi
  sleep 2
done
adb shell dumpsys package "$package" | sed -n '/User 0:.*stopped=/p; /POST_NOTIFICATIONS.*granted=/p'
adb shell logcat -d -s MoeAvto ActivityManager | grep -E 'MoeAvto|moeavto|BOOT_COMPLETED' | tail -n 40 || true
printf '%s\n' 'Reminder was not delivered after reboot' >&2
exit 1
