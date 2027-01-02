# Changelog

What changed in Whereday for Android (the Google Play versions; their versionName). The app bundles this
file and shows it in What's new: after an update it lists every version newer than the one the person last
saw, up to the installed version, and Settings › What's new shows every version up to the installed one.
The iPhone and Apple Watch app has its own `CHANGELOG.md` at the repository root.

There is no `## [Unreleased]` section. Write the next release's notes straight under its versionName,
`## [X.Y.Z]`, with no date: the app hides an entry until a build reporting that version runs, so nothing needs
renaming at release. Adding the Play release date (`## [X.Y.Z] - YYYY-MM-DD`) is optional. The signed-bundle
workflow requires an entry for its `version_name`, and CI rejects an `[Unreleased]` heading
(`scripts/check_changelog.py`).

Format: [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), parsed by `Changelog.kt`. One line of
plain text per change, under `### Added`, `### Changed` or `### Fixed`. Write only what shipped on Android
(the Play release notes in `metadata/whereday/play/release-notes/` are the source). An entry can carry one
media item on an indented line right under it:

    - The change.
      ![What the clip shows](ReleaseNoteVideos/clip.mp4 "video collapsed aspect=16:9 duration=0:06")

Media paths are resolved against `IsoMe/` (the iOS app's `ReleaseNoteVideos`), and only the files this
changelog references are packaged. Translations go in `CHANGELOG.android.<language>.md` (for example
`CHANGELOG.android.de.md`) next to this file; English is the fallback. The build copies them into the app's
assets as `CHANGELOG.md` and `CHANGELOG.<language>.md` (`generateChangelogAssets` in `app/build.gradle.kts`).

## [2.0.9]

### Added
- The month recap card now says how many days, places and cities or countries your month had, and lists the three places where you spent the most time.

### Changed
- Setting up Whereday with "Record runs and hikes" now keeps Places + routes selected, and a recording started from setup with Every step switches to Places + routes after 2 hours instead of stopping.
- A timed recording that reaches its limit now posts a quiet "Recording stopped" notification that opens the map so you can record again.
- Saved places now show how often and when you last visited, or that you're there now. Home counts days.
- Merging places now has search, distances and visit counts, and says when the match radius grows or the places are too far apart.

### Fixed
- A visit near two saved places now counts only for the nearest one on a place's page.
- The month recap no longer counts every unnamed visit as a new place.

## [2.0.6] - 2026-11-30

### Fixed
- Reliability improvements and fixes.

## [2.0.5] - 2026-11-21

### Fixed
- Reliability improvements and fixes.

## [2.0.4] - 2026-11-14

### Added
- Back up your whole journal to a file and restore it on Android or iPhone: Settings › Back up journal.
- Pick how much Whereday remembers with three recording presets.

### Changed
- Logging a past stop now trims the stays it overlaps.
- A recording that crosses midnight shows each day's part, with a link to the full outing.
- Recording settings now apply to a recording that's already running.

## [2.0.1] - 2026-11-07

### Added
- Whereday now speaks your language. The app is available in English, Spanish, French, Portuguese (Brazil), Polish, Russian, Arabic, Hindi, Bangla, Japanese and Simplified Chinese, with right-to-left layout for Arabic.
- It follows your phone's language, or pick one for Whereday alone in Settings › Apps › Whereday › Language.

## [2.0.0] - 2026-11-06

### Added
- Open straight onto your day on a full-screen map, from today to any range.
- Pull up the day sheet for a 24-hour dial of your stops and moves.
- Replay any day on the map at 1×, 10× or 60×.
- Atlas: a year in days, colored by country, with a monthly recap.
- Places, Archive export recipes, and refreshed widgets.

### Changed
- Whereday 2.0 is a complete redesign, and the map is now home.
