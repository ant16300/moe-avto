#!/usr/bin/env bash
set -euo pipefail

baseline=882d9cecac865f2e11213a27af5986ade855db1c
package=ru.ant16300.moeavto
temp="$(mktemp -d)"
trap 'git worktree remove --force "$temp/baseline" 2>/dev/null || true; rm -rf "$temp"' EXIT
git worktree add --detach "$temp/baseline" "$baseline"
gradle -p "$temp/baseline" :app:assembleDebug --stacktrace
gradle -PciUpgradeVersionCode=2 :app:assembleDebug :app:assembleDebugAndroidTest --stacktrace

# This key exists only inside this CI job.
keytool -genkeypair -storetype PKCS12 -keystore "$temp/ci-only.p12" -storepass ci-only-instrumentation \
  -alias ci-only -keyalg RSA -keysize 2048 -validity 2 -dname 'CN=MoeAvto CI'

tool_dir="$(find "$ANDROID_HOME/build-tools" -type f -name apksigner | sort -V | tail -n 1)"
for version in previous next test; do
  case "$version" in
    previous) apk="$temp/baseline/app/build/outputs/apk/debug/app-debug.apk" ;;
    next) apk="app/build/outputs/apk/debug/app-debug.apk" ;;
    test) apk="app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk" ;;
  esac
  "$tool_dir" sign --ks "$temp/ci-only.p12" --ks-key-alias ci-only \
    --ks-pass pass:ci-only-instrumentation --out "$temp/$version.apk" "$apk"
  "$tool_dir" verify "$temp/$version.apk"
done

adb uninstall "$package.test" >/dev/null 2>&1 || true
adb uninstall "$package" >/dev/null 2>&1 || true
adb install --no-incremental "$temp/previous.apk"
adb shell run-as "$package" mkdir -p shared_prefs
adb shell -T "run-as $package sh -c 'cat > shared_prefs/garage.xml'" <<'PREFS'
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <string name="cars">[{"id":"upgrade-1","name":"Лада","km":81200},{"id":"upgrade-2","name":"ГАЗ","km":12220}]</string>
    <string name="events">[{"car":"upgrade-2","type":"ТО","description":"Замена масла","km":12220,"cost":1300,"time":1765200000000}]</string>
    <int name="selected" value="1" />
</map>
PREFS
adb install --no-incremental -r "$temp/next.apk"
adb install --no-incremental "$temp/test.apk"
adb shell am instrument -w -e class "$package.UpgradeSmokeTest" -e verifyUpgrade true \
  "$package.test/androidx.test.runner.AndroidJUnitRunner" | tee "$temp/result.log"
grep -Fq 'OK (1 test)' "$temp/result.log"
