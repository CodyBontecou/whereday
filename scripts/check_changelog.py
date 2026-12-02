#!/usr/bin/env python3
"""Check a bundled changelog before it ships in What's new.

    python3 scripts/check_changelog.py CHANGELOG.md --version 2.0.4
    python3 scripts/check_changelog.py CHANGELOG.md --ios-project IsoMe.xcodeproj/project.pbxproj
    python3 scripts/check_changelog.py CHANGELOG.md android/CHANGELOG.android.md

Every file given (and its translations, `CHANGELOG.<language>.md` or `CHANGELOG.android.<language>.md`
next to it) must not contain a `## [Unreleased]` heading: notes for the next release go straight under
`## [X.Y.Z]`, and the app hides that entry until a build reporting X.Y.Z runs.

With `--version` (or `--ios-project`, which reads MARKETING_VERSION), the first file must also have an
entry for that version with at least one change line. Versions compare the way the apps compare them
(`Changelog.swift`, `Changelog.kt`): numeric per component, so 2.0 == 2.0.0. A pre-release suffix
such as `-beta.1` is dropped first, so 2.0.4-beta.1 needs a `## [2.0.4]` entry. Pure python3, no dependencies; exits 1 with a message saying what to add.

With `--write-missing-entry NOTES_FILE` (needs `--version`), a missing entry is first written into the first file
from the notes (one change per line under `### Changed`; empty notes = `DEFAULT_NOTE`). The Android Play release
workflow uses this in the runner's checkout only, because isobot picks the version at release time; nothing is
committed. An existing entry is never changed.
"""

import argparse
import os
import re
import sys
from pathlib import Path

HEADING = re.compile(r'^## +(.*)$')
DEFAULT_NOTE = 'Bug fixes and improvements.'


def heading_version(text):
    """`[1.2.3] - 2026-11-30`, `[1.2.3](url)`, `1.2.3 - 2026-11-30`, `[1.2.3]` or `[Unreleased]`."""
    text = text.strip()
    if text.startswith('['):
        end = text.find(']')
        return text[1:end].strip() if end > 0 else None
    parts = text.split(' ', 1)
    return parts[0] if parts and parts[0] else None


def components(version):
    parts = []
    for part in version.split('-', 1)[0].split('.'):
        digits = re.match(r'\d*', part).group()
        parts.append(int(digits) if digits else 0)
    while parts and parts[-1] == 0:
        parts.pop()
    return parts


def same_version(lhs, rhs):
    return components(lhs) == components(rhs)


def releases(markdown):
    """[(version, line number, change lines)] in file order. Indented headings are examples, not releases."""
    found = []
    for number, line in enumerate(markdown.replace('\r\n', '\n').split('\n'), start=1):
        match = HEADING.match(line)
        if match:
            found.append([heading_version(match.group(1)), number, 0])
        elif line.startswith('# '):
            found.append([None, number, 0])
        elif found and line.startswith('- ') and line[2:].strip():
            found[-1][2] += 1
    return [tuple(release) for release in found if release[0]]


def translations(path):
    stem = path.name[:-len('.md')]
    return sorted(p for p in path.parent.glob(stem + '.*.md') if p != path)


def ios_marketing_version(project):
    versions = set(re.findall(r'MARKETING_VERSION"? = "?([^";]+)"?;', project.read_text(encoding='utf-8')))
    if len(versions) != 1:
        raise SystemExit(f'{project}: expected one MARKETING_VERSION shared by every target, found {sorted(versions) or "none"}')
    return versions.pop()


def check(paths, version=None):
    """Returns a list of problems; empty when everything passes."""
    problems = []
    for path in paths:
        for file in [path] + translations(path):
            for name, number, _ in releases(file.read_text(encoding='utf-8')):
                if name.lower() == 'unreleased':
                    problems.append(
                        f'{file}:{number}: remove `## [Unreleased]`; put the notes under the version they ship in, '
                        f'for example `## [{version or "X.Y.Z"}]` (date optional). The app hides an entry until a '
                        'build of that version runs.')
    if version:
        path = paths[0]
        entries = [release for release in releases(path.read_text(encoding='utf-8')) if same_version(release[0], version)]
        if not entries:
            problems.append(
                f'{path} has no `## [{version}]` entry; add release notes for {version} (date optional), '
                'with at least one line under ### Added, ### Changed or ### Fixed.')
        elif not any(count for _, _, count in entries):
            problems.append(
                f'{path}:{entries[0][1]}: `## [{version}]` has no change lines; add at least one `- ` line under '
                '### Added, ### Changed or ### Fixed (What\'s new would show an empty version).')
    return problems


def write_missing_entry(path, version, notes):
    """Adds `## [version]` above the newest release when the file has none for it. Returns True if it wrote."""
    markdown = path.read_text(encoding='utf-8')
    if any(same_version(name, version) for name, _, _ in releases(markdown)):
        return False
    changes = []
    for line in notes.replace('\r\n', '\n').split('\n'):
        line = re.sub(r'^\s*(?:[-*\u2022]\s+)?', '', line).strip()
        if line:
            changes.append(f'- {line}')
    entry = f'## [{version}]\n\n### Changed\n' + '\n'.join(changes or [f'- {DEFAULT_NOTE}']) + '\n\n'
    lines = markdown.splitlines(keepends=True)
    at = next((index for index, line in enumerate(lines) if HEADING.match(line)), None)
    if at is None:
        markdown = markdown.rstrip('\n') + '\n\n' + entry
    else:
        markdown = ''.join(lines[:at]) + entry + ''.join(lines[at:])
    path.write_text(markdown, encoding='utf-8')
    return True


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__.split('\n\n')[0])
    parser.add_argument('changelogs', nargs='+', type=Path, help='changelog files; --version applies to the first')
    group = parser.add_mutually_exclusive_group()
    group.add_argument('--version', help='the version being built (CFBundleShortVersionString or versionName)')
    group.add_argument('--ios-project', type=Path, help='read the version from this project.pbxproj MARKETING_VERSION')
    parser.add_argument('--write-missing-entry', type=Path, metavar='NOTES_FILE',
                        help='with --version: first write a missing entry into the first file from these notes')
    args = parser.parse_args(argv)
    if args.write_missing_entry and not args.version:
        parser.error('--write-missing-entry needs --version')

    version = args.version.strip() if args.version else None
    if args.ios_project:
        version = ios_marketing_version(args.ios_project)
    if version is not None and not re.fullmatch(r'\d+(\.\d+)*(-[A-Za-z0-9.]+)?', version):
        raise SystemExit(f'Version {version!r} is not like 2.0.4 or 2.0.4-beta.1')

    if args.write_missing_entry and version is not None:
        notes = args.write_missing_entry.read_text(encoding='utf-8')
        if write_missing_entry(args.changelogs[0], version, notes):
            print(f'Wrote a `## [{version}]` entry into {args.changelogs[0]} (not committed)')

    problems = check(args.changelogs, version)
    for problem in problems:
        print(f'::error::{problem}' if 'GITHUB_ACTIONS' in os.environ else problem, file=sys.stderr)
    if problems:
        return 1
    checked = ', '.join(str(path) for path in args.changelogs)
    print(f'Changelog OK: {checked}' + (f' (has an entry for {version})' if version else ''))
    return 0


if __name__ == '__main__':
    sys.exit(main())
