#!/usr/bin/env bash
set -euo pipefail

package=ru.ant16300.moeavto
adb shell pm grant "$package" android.permission.POST_NOTIFICATIONS
adb shell am start -W -n "$package/.MainActivity" >/dev/null
adb shell am instrument -w -e class "$package.RebootReminderTest" -e prepareReboot true \
  "$package.test/androidx.test.runner.AndroidJUnitRunner" | tee /tmp/moe-avto-reboot-preparation.log
grep -Fq 'OK (1 test)' /tmp/moe-avto-reboot-preparation.log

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
printf '%s\n' 'Reminder was not delivered after reboot' >&2
exit 1
