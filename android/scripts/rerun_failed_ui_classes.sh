#!/usr/bin/env bash
# Re-run, once, only the instrumented UI classes that failed in the last :app:connectedMapQaAndroidTest run.
# The nightly suite (~600 Compose tests on a 2-core hosted emulator) has rare timing flakes. A class that
# fails again here is a real failure and fails the job; a class that passes is reported as flaky.
set -euo pipefail
results=app/build/outputs/androidTest-results/connected/mapQa
mkdir -p build/reports/app-qa-snapshots
rm -rf build/reports/app-qa-snapshots/default-first-attempt
cp -R "$results" build/reports/app-qa-snapshots/default-first-attempt
classes=$(python3 - "$results" <<'PY'
import glob, sys, xml.etree.ElementTree as ET
failed = set()
for f in glob.glob(sys.argv[1] + '/**/TEST-*.xml', recursive=True):
    for case in ET.parse(f).getroot().iter('testcase'):
        if case.find('failure') is not None or case.find('error') is not None:
            failed.add(case.get('classname'))
print(','.join(sorted(failed)))
PY
)
if [ -z "$classes" ]; then
  echo "The UI run failed but no failed test case was recorded; not retrying." >&2
  exit 1
fi
count=$(echo "$classes" | tr ',' '\n' | wc -l)
if [ "$count" -gt 5 ]; then
  echo "$count classes failed; that is not a flake, so not retrying: $classes" >&2
  exit 1
fi
echo "::warning::Retrying failed UI classes once: $classes"
bash scripts/quiet_test_emulator.sh
./gradlew :app:connectedMapQaAndroidTest -Pandroid.testInstrumentationRunnerArguments.class="$classes" \
  -Pandroid.testInstrumentationRunnerArguments.timeout_msec=600000 --no-daemon
echo "::warning::Flaky on the first attempt, passed on retry: $classes"
