#!/usr/bin/env bash
# Re-run, once, only the instrumented UI classes that failed in the last :app:connectedMapQaAndroidTest run.
# The nightly suite (~600 Compose tests on a 2-core hosted emulator) has rare timing flakes. A class that
# fails again here is a real failure and fails the job; a class that passes is reported as flaky.
# When a run stops early (so far always adb losing the hosted emulator), the tests queued behind that point never
# ran, so the whole shard runs again.
# Needs UI_CLASSES and UI_SHARD, the selection the first attempt used.
set -euo pipefail
results=app/build/outputs/androidTest-results/connected/mapQa
mkdir -p build/reports/app-qa-snapshots
rm -rf build/reports/app-qa-snapshots/default-first-attempt
cp -R "$results" build/reports/app-qa-snapshots/default-first-attempt
# Why a run stopped (lost emulator connection, app crash, killed by the system) is only in the device logs.
adb logcat -d -b crash > build/reports/app-qa-snapshots/default-first-attempt/device-crash-log.txt || true
adb logcat -d -b events -s am_crash am_anr am_kill am_proc_died am_low_memory killinfo > build/reports/app-qa-snapshots/default-first-attempt/device-process-log.txt || true
adb logcat -d -b main,system -s adbd init > build/reports/app-qa-snapshots/default-first-attempt/device-adb-log.txt || true
selection=$(python3 - "$results" <<'PY'
import glob, sys, xml.etree.ElementTree as ET
failed = set()
complete = True
for f in glob.glob(sys.argv[1] + '/**/TEST-*.xml', recursive=True):
    for case in ET.parse(f).getroot().iter('testcase'):
        if case.find('failure') is not None or case.find('error') is not None:
            # The test runner reports an interrupted run as a made-up 'android-test' class, which cannot be rerun.
            if case.get('classname') == 'android-test':
                complete = False
            else:
                failed.add(case.get('classname'))
print('complete' if complete else 'interrupted', ','.join(sorted(failed)))
PY
)
state=${selection%% *}
classes=${selection#"$state"}
classes=${classes# }
if [ "$state" = complete ] && [ -z "$classes" ]; then
  echo "The UI run failed but no failed test case was recorded; not retrying." >&2
  exit 1
fi
count=$(echo "$classes" | tr ',' '\n' | grep -c . || true)
if [ "$count" -gt 5 ]; then
  echo "$count classes failed; that is not a flake, so not retrying: $classes" >&2
  exit 1
fi
if [ "$state" = interrupted ]; then
  echo "::warning::The run stopped before every test had run (failed so far: ${classes:-none}); running shard $UI_SHARD again."
  rerun=(-Pandroid.testInstrumentationRunnerArguments.class="$UI_CLASSES"
    -Pandroid.testInstrumentationRunnerArguments.numShards=3 -Pandroid.testInstrumentationRunnerArguments.shardIndex="$UI_SHARD")
else
  echo "::warning::Retrying failed UI classes once: $classes"
  rerun=(-Pandroid.testInstrumentationRunnerArguments.class="$classes")
fi
# A stopped run skips its cleanup and Gradle's uninstall. Reinstalling over it keeps the app's data and its language,
# so a stop inside a Spanish test would fail most of the rerun. Start from a fresh installation instead.
timeout 120 adb wait-for-device
for package in com.bontecou.whereday.mapqa com.bontecou.whereday.mapqa.test; do
  if adb shell pm list packages | tr -d '\r' | grep -qx "package:$package"; then adb uninstall "$package"; fi
done
bash scripts/quiet_test_emulator.sh
./gradlew :app:connectedMapQaAndroidTest "${rerun[@]}" \
  -Pandroid.testInstrumentationRunnerArguments.timeout_msec=600000 --no-daemon
echo "::warning::Flaky on the first attempt, passed on retry: ${classes:-interrupted run}"
