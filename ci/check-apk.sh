#!/usr/bin/env bash
set -euo pipefail

apk="$1"
tools_dir="$(find "$ANDROID_HOME/build-tools" -type f -name zipalign | sort -V | tail -n 1)"
tools_dir="$(dirname "$tools_dir")"
"$tools_dir/zipalign" -c -P 16 4 "$apk"
python3 "$(dirname "$0")/check-native-alignment.py" "$apk"

permissions="$("$tools_dir/aapt" dump permissions "$apk")"
printf '%s\n' "$permissions"
if grep -Eq 'android.permission.(INTERNET|MANAGE_EXTERNAL_STORAGE|READ_EXTERNAL_STORAGE|WRITE_EXTERNAL_STORAGE|READ_MEDIA_[A-Z]+|CAMERA)' <<< "$permissions"; then
  printf '%s\n' 'Unexpected permission in the final APK.' >&2
  exit 1
fi
