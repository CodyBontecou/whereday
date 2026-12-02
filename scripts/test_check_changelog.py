import contextlib
import io
import tempfile
import unittest
from pathlib import Path

import check_changelog

ROOT = Path(__file__).resolve().parent.parent

CHANGELOG = """# Changelog

Header text. An example heading in a code block is not a release:

    ## [Unreleased]

## [2.0.4]

### Fixed
- Something shipped in 2.0.4.

## [2.0] - 2026-11-13

### Added
- Something shipped in 2.0.
"""


class CheckChangelogTests(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory()
        self.addCleanup(self.directory.cleanup)
        self.path = Path(self.directory.name) / 'CHANGELOG.md'
        self.path.write_text(CHANGELOG, encoding='utf-8')

    def run_main(self, *args):
        stderr = io.StringIO()
        with contextlib.redirect_stderr(stderr), contextlib.redirect_stdout(io.StringIO()):
            code = check_changelog.main([str(self.path), *args])
        return code, stderr.getvalue()

    def test_passes_for_undated_and_dated_entries(self):
        self.assertEqual(self.run_main('--version', '2.0.4'), (0, ''))
        self.assertEqual(self.run_main('--version', '2.0'), (0, ''))
        self.assertEqual(self.run_main(), (0, ''))

    def test_versions_compare_like_the_apps(self):
        self.assertEqual(self.run_main('--version', '2.0.0')[0], 0)
        self.assertEqual(self.run_main('--version', '2.0.4-beta.1')[0], 0)
        self.assertEqual(self.run_main('--version', '2.0.40')[0], 1)

    def test_missing_version_says_what_to_add(self):
        code, message = self.run_main('--version', '2.0.5')
        self.assertEqual(code, 1)
        self.assertIn('has no `## [2.0.5]` entry; add release notes for 2.0.5 (date optional)', message)

    def test_empty_entry_fails(self):
        self.path.write_text(CHANGELOG.replace('- Something shipped in 2.0.4.\n', ''), encoding='utf-8')
        code, message = self.run_main('--version', '2.0.4')
        self.assertEqual(code, 1)
        self.assertIn('`## [2.0.4]` has no change lines', message)

    def test_unreleased_heading_fails(self):
        self.path.write_text(CHANGELOG.replace('## [2.0.4]', '## [Unreleased]\n\n## [2.0.4]'), encoding='utf-8')
        code, message = self.run_main()
        self.assertEqual(code, 1)
        self.assertIn('remove `## [Unreleased]`', message)

    def test_unreleased_in_a_translation_fails(self):
        (Path(self.directory.name) / 'CHANGELOG.de.md').write_text('## [Unreleased]\n', encoding='utf-8')
        code, message = self.run_main('--version', '2.0.4')
        self.assertEqual(code, 1)
        self.assertIn('CHANGELOG.de.md:1', message)

    def test_ios_project_version(self):
        project = Path(self.directory.name) / 'project.pbxproj'
        project.write_text('"MARKETING_VERSION" = "2.0";\nMARKETING_VERSION = 2.0;\n', encoding='utf-8')
        self.assertEqual(check_changelog.ios_marketing_version(project), '2.0')
        self.assertEqual(self.run_main('--ios-project', str(project))[0], 0)
        project.write_text('MARKETING_VERSION = 2.0;\nMARKETING_VERSION = 2.1;\n', encoding='utf-8')
        with self.assertRaises(SystemExit):
            check_changelog.ios_marketing_version(project)

    def test_repository_changelogs(self):
        problems = check_changelog.check([ROOT / 'CHANGELOG.md', ROOT / 'android' / 'CHANGELOG.android.md'])
        self.assertEqual(problems, [])


if __name__ == '__main__':
    unittest.main()
