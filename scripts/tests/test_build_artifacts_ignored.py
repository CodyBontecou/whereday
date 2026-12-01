"""Build output stays out of the repository.

Run: python3 -m unittest discover -s scripts/tests -p 'test_build_artifacts_ignored.py'
"""
from pathlib import Path
import re
import subprocess
import unittest

ROOT = Path(__file__).resolve().parents[2]

# Paths Xcode and Gradle write during local builds. Every one must be ignored.
BUILD_OUTPUT_PATHS = [
    'build/DerivedData/Build/Intermediates.noindex/XCBuildData/abc.xcbuilddata/task-store.msgpack',
    'build/DerivedData/Build/Intermediates.noindex/XCBuildData/abc.xcbuilddata/attachments/0123',
    'DerivedData/Build/Intermediates.noindex/XCBuildData/abc.xcbuilddata/task-store.msgpack',
    'IsoMe/DerivedData/Logs/Build/LogStoreManifest.plist',
    'scripts/out/abc.xcbuilddata/task-store.msgpack',
    'TestResults/run.xcresult/Info.plist',
    '.derived/tests/Build/Products/Debug-iphonesimulator/IsoMe.app/Info.plist',
    'android/app/build/outputs/apk/debug/app-debug.apk',
]

# Third-party API token shapes that must never be committed.
TOKEN_PATTERNS = re.compile(rb'\br8_[A-Za-z0-9]{37}\b')


def git(*args):
    return subprocess.run(['git', *args], cwd=ROOT, capture_output=True, check=False)


class BuildArtifactsIgnoredTests(unittest.TestCase):
    def test_build_output_paths_are_ignored(self):
        for path in BUILD_OUTPUT_PATHS:
            with self.subTest(path=path):
                result = git('check-ignore', '--no-index', '-q', path)
                self.assertEqual(result.returncode, 0, f'{path} is not ignored by .gitignore')

    def test_no_tracked_build_output(self):
        tracked = git('ls-files', '-z').stdout.decode().split('\0')
        offenders = [
            p for p in tracked
            if '/DerivedData/' in f'/{p}' or '.xcbuilddata/' in p or '.xcresult/' in p
        ]
        self.assertEqual(offenders, [])

    def test_no_tracked_file_contains_api_token(self):
        result = git('grep', '-I', '-l', '-P', TOKEN_PATTERNS.pattern.decode(), '--', '.')
        self.assertEqual(result.returncode, 1, result.stdout.decode())


if __name__ == '__main__':
    unittest.main()
