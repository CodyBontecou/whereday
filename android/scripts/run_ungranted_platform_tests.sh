#!/usr/bin/env bash
# Runs platform instrumentation classes in a fresh installation that holds no runtime permissions.
# Usage: run_ungranted_platform_tests.sh ClassName [ClassName...]
# Since AGP 9, connectedDebugAndroidTest installs a library test app with every permission granted, so a class
# that checks what happens without location permission has to be installed here instead.
set -euo pipefail
[ $# -gt 0 ] || { echo "Usage: $0 ClassName [ClassName...]" >&2; exit 2; }
package=com.bontecou.whereday.platform.test
apk=platform/build/outputs/apk/androidTest/debug/platform-debug-androidTest.apk
reports=build/reports/system-suites/ungranted
./gradlew :platform:assembleDebugAndroidTest
mkdir -p "$reports"
trap 'adb uninstall "$package" >/dev/null 2>&1 || true' EXIT
failed=0
for class in "$@"; do
  adb uninstall "$package" >/dev/null 2>&1 || true
  adb install -t "$apk"
  # am instrument exits 0 even when tests fail, so the result is read from its output.
  adb shell am instrument -w -e class "com.bontecou.whereday.platform.$class" "$package/androidx.test.runner.AndroidJUnitRunner" | tr -d '\r' | tee "$reports/$class.txt"
  grep -Eq '^OK \([1-9][0-9]* tests?\)$' "$reports/$class.txt" || { echo "::error::$class failed without granted permissions"; failed=1; }
done
exit "$failed"
