#!/usr/bin/env python3
"""List tests that failed and then passed on CI's single automatic retry, for the job summary.

  flaky_tests.py junit <dir>...      JUnit XML from Gradle's test-retry plugin (a retried test appears once per run)
  flaky_tests.py xcresult <bundle>   xcodebuild -retry-tests-on-failure result bundle

Appends a Markdown section to $GITHUB_STEP_SUMMARY (or prints it) and always exits 0: it reports, never gates.
"""
import glob
import json
import os
import subprocess
import sys
import xml.etree.ElementTree as ET


def junit(dirs):
    runs = {}
    for folder in dirs:
        for path in glob.glob(os.path.join(folder, '**', 'TEST-*.xml'), recursive=True):
            try:
                root = ET.parse(path).getroot()
            except ET.ParseError:
                continue
            for case in root.iter('testcase'):
                if case.find('skipped') is not None:
                    continue
                failed = case.find('failure') is not None or case.find('error') is not None
                runs.setdefault((case.get('classname'), case.get('name')), []).append(failed)
    return sorted(f'{cls}.{name}' for (cls, name), results in runs.items() if any(results) and not results[-1])


def xcresult(bundle):
    if not os.path.exists(bundle):
        return []
    out = subprocess.run(['xcrun', 'xcresulttool', 'get', 'test-results', 'tests', '--path', bundle],
                         capture_output=True, text=True)
    if out.returncode != 0:
        print(f'xcresulttool failed: {out.stderr.strip()}', file=sys.stderr)
        return []
    flaky = []

    def walk(node, trail):
        children = node.get('children', [])
        if node.get('nodeType') == 'Test Case':
            runs = [c.get('result') for c in children if c.get('nodeType') in ('Repetition', 'Test Case Run')]
            if node.get('result') == 'Passed' and 'Failed' in runs:
                flaky.append('/'.join(trail + [node.get('name', '?')]))
            return
        name = node.get('name')
        for child in children:
            walk(child, trail + [name] if name and node.get('nodeType') in ('Unit test bundle', 'Test Suite') else trail)

    for node in json.loads(out.stdout).get('testNodes', []):
        walk(node, [])
    return sorted(set(flaky))


def main():
    if len(sys.argv) < 3 or sys.argv[1] not in ('junit', 'xcresult'):
        print(__doc__, file=sys.stderr)
        return 0
    try:
        tests = junit(sys.argv[2:]) if sys.argv[1] == 'junit' else xcresult(sys.argv[2])
    except Exception as error:  # A broken report must not fail the job; the tests already decided that.
        print(f'Could not read test results: {error}', file=sys.stderr)
        return 0
    if tests:
        text = '### Passed only on retry (flaky)\n\n' + ''.join(f'- `{t}`\n' for t in tests)
        for t in tests:
            print(f'::warning::Flaky: passed only on retry: {t}')
    else:
        text = 'No test needed a retry.\n'
    summary = os.environ.get('GITHUB_STEP_SUMMARY')
    if summary:
        with open(summary, 'a') as f:
            f.write(text + '\n')
    else:
        print(text)
    return 0


if __name__ == '__main__':
    sys.exit(main())
