#!/usr/bin/env bash
set -euo pipefail

apk="$1"
tools_dir="$(find "$ANDROID_HOME/build-tools" -type f -name zipalign | sort -V | tail -n 1)"
tools_dir="$(dirname "$tools_dir")"
"$tools_dir/zipalign" -c -P 16 4 "$apk"
python3 "$(dirname "$0")/check-native-alignment.py" "$apk"

permissions="$("$tools_dir/aapt" dump permissions "$apk")"
printf '%s\n' "$permissions"
# Fail closed on new permissions added directly or transitively by libraries.
# The current app uses the system photo picker/camera and has no network or GPS.
python3 - "$permissions" <<'PY'
import re
import sys
allowed = {
    "android.permission.RECEIVE_BOOT_COMPLETED",
    "android.permission.POST_NOTIFICATIONS",
    "android.permission.SCHEDULE_EXACT_ALARM",  # Только выбранные пользователем дата и время.
    "ru.ant16300.moeavto.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
}
actual = set()
for line in sys.argv[1].splitlines():
    if not line.startswith("uses-permission"):
        continue
    match = re.match(r"uses-permission(?:-sdk-\d+)?:\s*name='([^']+)'", line)
    if not match:
        raise SystemExit("Unrecognized permission declaration: " + line)
    actual.add(match.group(1))
if not actual:
    raise SystemExit("No APK permissions parsed; cannot verify policy")
unexpected = actual - allowed
if unexpected:
    raise SystemExit("Unexpected APK permissions: " + ", ".join(sorted(unexpected)))
print("APK permission allowlist verified")
PY
