# Changelog

What changed in Whereday for iPhone and Apple Watch (the iOS App Store versions). The app
bundles this file and shows it in What's new: after an update it lists every version newer than
the one the person last saw, up to the installed version, and Settings › What's new shows every
version up to the installed one. Android has its own changelog, `android/CHANGELOG.android.md`.

There is no `## [Unreleased]` section. Write the next release's notes straight under its version,
`## [X.Y.Z]`, with no date: the app hides an entry until a build reporting that version runs, so
nothing needs renaming at release. Adding the App Store release date (`## [X.Y.Z] - YYYY-MM-DD`)
is optional. CI requires an entry for the version being built and rejects an `[Unreleased]`
heading (`scripts/check_changelog.py`).

Format: [Keep a Changelog](https://keepachangelog.com/en/1.1.0/). One line of plain text per
change, under `### Added`, `### Changed` or `### Fixed`. An entry can carry one media item on
an indented line right under it:

    - The change.
      ![What the clip shows](ReleaseNoteVideos/clip.mp4 "video collapsed aspect=16:9 duration=0:06")

Flags: `image`, `gif` or `video` (otherwise taken from the extension), `collapsed` (closed by
default), `aspect=W:H`, `duration=M:SS`. Media paths are app bundle resources. Translations go
in `CHANGELOG.<language>.md` (for example `CHANGELOG.de.md`) next to this file and must be added
to the IsoMe target's resources; English is the fallback.

## [2.0.8] - 2027-01-02

### Added
- On Android, a quiet notification lets you know when a recording reaches its time limit, and you can tap it to record again.
- On Android, Whereday may now ask for a rating after you confirm a visit or finish reading a month recap.

### Changed
- On Android, choosing "Record runs and hikes" during setup now keeps Places + routes selected, so recording doesn't stop after 2 hours.
- On Android, if you pick Every step during setup, your first recording switches to Places + routes after 2 hours instead of stopping.

### Fixed
- On iPhone, the map's recording bar now tells you when location is off and nothing is being recorded, instead of looking like it's still tracking.
- On Android, jumping to an earlier month while a month recap is still loading no longer leaves you with an endless spinner.

## [2.0.7] - 2026-12-30

### Added
- Turn on "Full routes" in Layers to see the detailed path you took, and Whereday will remember your choice.
- Back up your full journal anytime with the new Back up journal option in Settings, then share the file or save it to Files.
- See how many visits, points and other items your backup holds, along with how to restore it using Import.
- If your access doesn't include export, the backup screen still shows what's in your journal and lets you see the plans that unlock it.

### Changed
- The day map now shows each movement as a clean arc from where you started to where you ended up.
- Creating a backup now shows its progress, can be cancelled, and tells you if storage is low or something goes wrong.
- If you save a backup to Files while clearing all your data, you now return to the confirmation so you can decide what to do next.

## [2.0.6] - 2026-12-24

### Added
- On Android, you can now open a saved visit in your maps app right from its details.
- On iPhone, a new Atlas widget shows your last 30 days in country colors, plus your countries and days recorded this year.
- On Android, turn on "Save battery when still" to let GPS rest while you stay in one place and pick back up when you move.
- On Android, save your favorite export setups as named recipes, then load or delete them whenever you like.
- On Android, give your places a type such as home, work, café or gym, and add notes to them.
- On Android, merge places, sort them by most visited, recent or A–Z, and see frequent spots you haven't saved yet.
- On Android, outing details now show your moving time, climb and a speed chart.
- On Android, change how you traveled on an outing, set a default in Settings, and include it in your exports.
- On Android, hide short stops on the map with the new "Shortest stop" filter.

### Changed
- Site out of date: Getting started describes the old five-step introduction, which the app replaced
- Site out of date: Shortcuts guide lists twelve actions and none that add visits; the app also has Check In and Check Out
- Site out of date: Google Timeline guide says raw location files never create visits; the importer now infers them
- Site out of date: Battery and tracking guides say no setting rests the GPS; the app now has 'Save battery when still' an
- Bump the github-actions-minor-patch group across 1 directory with 3 updates
- Bump the gradle-minor-patch group across 1 directory with 19 updates
- Bump actions/setup-python from 5.6.0 to 7.1.0
- Bump vitest from 4.1.12 to 5.1.2 in /worker/scheduled-notifications
- Bump vitest from 4.1.12 to 5.1.2 in /worker/play-purchase-verifier
- Bump @cloudflare/workers-types from 4.20260527.1 to 5.20261223.1 in /worker/onboarding-analytics
- Bump the npm-minor-patch group across 3 directories with 3 updates

### Fixed
- Google Timeline files containing impossible placeholder dates should no longer freeze or crash the app; those entries are now skipped.
- On Android, tapping the Atlas widget now takes you straight to the Atlas tab.

## [2.0.5] - 2026-12-17

### Added
- Subscribers can now switch to a Lifetime plan directly from the subscription screen on iPhone and Android.
- A new optional battery saver lets Whereday ease off location tracking while you're staying in one place; it's off unless you turn it on.
- On Android, trips on your day map now show as clean arcs from where you started to where you arrived.
- On Android, turn on Full routes in Layers to see the exact path you travelled instead.
- Whereday can now look at your geotagged photos and suggest past visits, so you can fill in gaps in your history.

### Changed
- The photos step in onboarding now explains more clearly that your geotagged photos show up as pins on your map and in outings, and never leave your library.
- Your plan details now clearly show whether your subscription renews or ends, and on what date.
- Suggested visits now use the names of places you've already saved when they match.

## [2.0.4] - 2026-12-10

### Added
- Change the transport mode of any outing, including a new Other option, from its details or by long-pressing it in your day timeline.
- Set a default transport mode in Settings so new outings start with the mode you use most.
- Manage your subscription right in the app, with a renewal status you can trust even when you're offline.
- Settings now has a Photos section where you can choose whether photos show on the map.

### Changed
- What's New is now a simple changelog listing what was added, changed and fixed in each version, with optional videos, and you can open it anytime from Settings.
- Lifetime prices are updated to $49.99 for Lifetime and $99.99 for Family Lifetime.

### Fixed
- Drives are no longer mislabeled as walks or bike rides when you stay parked after arriving or walk before driving.
- New users now get their geotagged photos from the past 12 weeks, matching the activity heatmap shown during setup.
- On Android, Google Play purchases are now confirmed properly, so they are no longer refunded automatically.

## [2.0.3] - 2026-11-21

### Added
- Check in and out of places from Apple Watch, even offline. Each check-in keeps the time you tapped and reaches your iPhone when the Watch reconnects.

### Changed
- Apple Watch recording is more reliable: it retries after a cold launch, starts once you allow location later, and delivers long routes in full.
- The map's day sheet now follows your finger when you drag it.

### Fixed
- Timeline updates as soon as you edit a visit, and a recording that runs past midnight now stays within each day's route and totals.

## [2.0.2] - 2026-11-15

### Fixed
- A new recording no longer starts from an old location your iPhone had saved, so your route, day list and day count begin when you actually start recording.

## [2.0.1] - 2026-11-14

### Changed
- Continuous recordings now show routes, statistics, visits, photos and exports for the selected day. Open the complete outing to see or edit the full recording.
- Start or stop recording on iPhone or Apple Watch to update both devices. Offline changes wait for a connection.
- Clearer recording presets and privacy explanations, with more accurate matching of custom recording settings.

### Fixed
- After you search or drop a pin, Use appears again so you can confirm the place.
- The lock-screen recording card is easier to read in dark mode.

## [2.0] - 2026-11-13

### Added
- Map: open straight onto your day on a full-screen map. Switch between today, yesterday, the last 7 or 30 days, everything, or any range from the calendar.
- Day sheet: pull it up for the day's story, with a 24-hour dial of your stops and moves.
- Replay: rewind any day on the map at 1×, 10× or 60×.
- Atlas: a whole year in days, colored by country.
- Places: see how often you return to the places you've named.
- Archive: build an export as a sentence, choose its format and destination, and save it as a recipe.
- New widgets, a Live Activity for the Lock Screen and Dynamic Island, and a refreshed Apple Watch app.

### Changed
- Whereday 2.0 is a complete redesign, and the map is now home.
- A shorter setup that asks how much Whereday should remember.
- A clearer plans screen, with an optional reminder two days before a free trial ends.
- Times now follow your 24-hour clock setting.

## [1.8.4] - 2026-11-09

### Fixed
- If Whereday doesn't open properly a few times in a row, it stops recording to get you back in. Your history is safe; start recording again whenever you're ready.
- If your saved history can't be opened, Whereday shows a recovery screen instead of failing, and your history isn't deleted.

## [1.8.3] - 2026-11-02

### Fixed
- Whereday no longer hangs at launch while it checks your purchases.

## [1.8.1] - 2026-10-30

### Added
- Interactive JSON, CSV, and Markdown previews.

### Changed
- A refreshed welcome experience.
- Clearer photo setup.

### Removed
- Custom onboarding and purchase analytics.

## [1.8] - 2026-10-30

### Added
- Individual and Family tracking plans for new users, with weekly, yearly, and one-time Lifetime options. Eligible weekly and yearly subscriptions include a 7-day free trial, then renew automatically unless canceled.
- Family plans support Apple Family Sharing.

### Changed
- Already using Whereday? Your free tracking access is preserved. Existing free users keep the previous export purchase requirement, and all prior lifetime purchases remain valid.
- If you joined under the subscription model, you can still view and export existing records after your trial or subscription expires. New tracking and manual visits require active access.

## [1.7.18] - 2026-10-29

### Added
- Your visit and outing notes come along when you add a timeline event to Calendar. Review, edit, or remove them in the calendar editor before saving.

### Changed
- Notes are copied once when you create an event. Later edits in Whereday don't change events already in your calendar.

## [1.7.17] - 2026-10-28

### Added
- Check in and out with Shortcuts: start a manual visit at a saved place or coordinates, then finish it with Check Out. Choose the visit when more than one is open.
  ![Starting and finishing a manual visit with Shortcuts](ReleaseNoteVideos/manual-visit-shortcuts.mp4 "video collapsed aspect=1:1 duration=0:35")
- Log a visit from Shortcuts with a saved place, coordinates, or your current location when permission allows.
- Links can open Check In, Add Past Visit, or a visit's details.
- Add individual visits and outings to your calendar. Review the name, times, and location before saving, and choose from the calendars connected to your iPhone.

### Changed
- iso.me is now Whereday: a new name for the same private location journal. Your saved history, settings, and purchases stay with you.
- Shortcuts warns about overlapping visits. Turn on Allow Overlap only when you want both records.

## [1.7.16] - 2026-10-26

### Added
- Watch recordings now include visited places. Open Whereday on your iPhone and tap Sync Now in the Watch app to retry a transfer.

### Changed
- The iPhone app refreshes when your Watch sends an outing's completion update.
- GPS dots adjust to the visible map area and zoom level to keep large location histories responsive.

## [1.7.15] - 2026-10-18

### Added
- Photo dots: turn them on in the map filters for a clearer view of where you took your photos. Your choice is saved.
- Explore all matching photos in each group, or use Browse Photo Places to find locations beyond the markers currently shown on the map.

### Fixed
- Open the photo you intended, even when nearby dots or route markers overlap.

## [1.7.14] - 2026-10-14

### Added
- Choose your appearance: System, Light, or Dark in Settings.
- Country Days: open it from Timeline to review recorded local dates and add or edit manual stays without counting overlapping days twice.
- Export your country days as CSV. The tracker is free; export uses your existing lifetime export purchase.

### Changed
- Include earlier history: analyze saved locations with saved progress, stopping and resuming, and clearer messages when country lookup is unavailable.

## [1.7.13] - 2026-10-07

### Added
- Saved Locations in Settings: add, edit, search, and delete reusable locations. Your past visits stay unchanged.
- Review CSV imports: check locations, invalid rows, and duplicates before importing. Keep existing locations or update matches.
- Save places missing from Maps by dropping a precise map pin or entering exact coordinates.

### Changed
- Open in Maps uses your default navigation app where supported, with Apple Maps as a fallback.

### Fixed
- Deleting a visit now closes its details screen correctly.

## [1.7.12] - 2026-09-06

### Added
- Shortcuts: rename visits and movements, ask for their names or lists over any date range, and export exactly the days and data you choose.

### Changed
- Shortcuts phrases are localized in every app language, with clearer movement wording in several translations.

## [1.7.11] - 2026-09-02

### Added
- Individual and Family Lifetime plans for data export. Family Lifetime shares export access with up to five family members through Family Sharing.
- See your plan, upgrade, and restore purchases from Settings.

### Changed
- If you'd already unlocked export, you've been upgraded to Family Lifetime at no extra cost.

## [1.7.10] - 2026-08-21

### Changed
- Automatic exports keep one dated file per local calendar day, including once-daily schedules.

### Fixed
- Export validation and stability fixes.

## [1.7.9] - 2026-08-20

### Added
- Confirmed places are remembered for future visit suggestions, and correcting a visit updates what the app knows about that place.

### Changed
- Date navigation makes it clearer when you've moved away from today.

### Fixed
- Stability and validation fixes.

## [1.7.8] - 2026-08-20

### Added
- Auto Export can repeat every 1 to 23 hours from a start time you choose.
- Rewrite mode keeps one file per day with everything recorded so far; Append mode adds only new records, without duplicates.

### Changed
- GPX and KML exports always rewrite the full day so the file stays valid.

## [1.7.5] - 2026-08-02

### Added
- Show Location Indicator in Settings › Location Tracking: choose whether the blue location indicator appears while your history records in the background. Hiding it requires Always location permission.

## [1.7.4] - 2026-07-18

### Added
- Add past visits from anywhere: search Apple Maps for a place or address, confirm it on the map, and save the visit without using your current GPS location.
  ![Adding a past visit by searching Apple Maps](ReleaseNoteVideos/remote-past-visits.mp4 "video collapsed aspect=720:1566 duration=0:15")
- Find a business, landmark, or street address, or place a pin at the exact coordinate.
- Choose a saved location for a past visit, or save a newly selected place so it is ready next time.

### Changed
- Past visits work without Location permission and never fall back to your current GPS position.
- Set arrival and departure times. After you save, the map jumps to the visit and its date range.

## [1.7.3] - 2026-07-16

### Added
- Delete outings: open any recorded or inferred outing and delete it from the details screen. Its GPS route points are removed, visits from the same time stay in your history, and deleting a live outing stops tracking first.

## [1.7.2] - 2026-07-09

### Added
- Save places like Home, Work, or a favorite café once, then reuse them when adding visits on future days. Nearby automatic visits can use the saved name before network geocoding.
- Rename the current outing from Shortcuts or Siri while a route is recording, without opening Whereday.

### Changed
- The Export tab now remembers your selected formats, data type, filters, dates, and one-file-per-day choice the next time you return.
- File paths using {title} or {name} now show a sensible data-type fallback for Visits, Points, and All exports when no outing title exists.

## [1.7.1] - 2026-06-30

### Fixed
- When today has no timeline events, Whereday now opens the most recent day with saved visits or movement so your history is easier to review.
- Empty days now keep the overview and date picker on screen, with a quick jump back to your latest data.

## [1.7] - 2026-06-29

### Added
- Daily timeline: review visits and movement sessions together by day, with quick controls for today, yesterday, and any date you choose.
- Add current or past visits from the map, confirm detected places, or correct them with nearby place suggestions.
- Edit visit times: adjust arrival and departure, mark a visit as still in progress, and keep the visit history accurate.

### Changed
- Outing exports now plan filenames more accurately, preserve visit correction details, and present sharing more reliably.
- Place prompts stay dismissed around the same area, and add-place controls step out of the way while filters are open.

## [1.6.3] - 2026-06-21

### Added
- Apple Watch recordings sync back to your iPhone. Record from the Watch while your phone is away; the route and outing import when the devices reconnect.

### Fixed
- More reliable Watch tracking state and offline delivery.

## [1.6.2] - 2026-06-17

### Added
- Track from Apple Watch: start or stop tracking from your wrist and see today's visits, distance, location points, current location, and remaining session time.
  ![Starting tracking on Apple Watch](ReleaseNoteVideos/apple-watch-tracking.mp4 "video collapsed aspect=1:1 duration=0:10")
- Add Whereday to supported watch faces for quick tracking status and today's totals.
- Export several formats at once (JSON, CSV, Markdown, GPX, KML, GeoJSON, OwnTracks and Overland), with a separate file for each.
  ![Choosing several export formats at once](ReleaseNoteVideos/multi-format-export.mp4 "video collapsed aspect=1:1 duration=0:04")
- The Export tab can write one file per outing, with previews that show the exact format, count, and filenames before you share or save.
  ![Exporting one file per outing](ReleaseNoteVideos/outings-export.mp4 "video collapsed aspect=1:1 duration=0:09")
- Open any outing and export it directly in JSON, CSV, Markdown, OwnTracks, Overland, GPX, KML, or GeoJSON.
  ![Exporting a single outing from its details](ReleaseNoteVideos/outing-detail-export.mp4 "video collapsed aspect=1:1 duration=0:08")
- Markdown outing exports include YAML front matter, notes, visits, and route points so they drop cleanly into a journal or PKM system.
- Use {title} or {name} in export paths; Whereday keeps one-file-per-outing exports distinct automatically.

### Changed
- JSON and CSV summarize each outing, while GPX, KML, GeoJSON, OwnTracks, and Overland export the route fixes.

## [1.6.1] - 2026-06-12

### Added
- Outings: recorded sessions live in a dedicated Outings tab, with totals, live status, inferred badges, and quick access to every route.
  ![The Outings tab](ReleaseNoteVideos/outings-dashboard.mp4 "video collapsed aspect=16:9 duration=0:06")
- Replay your route: watch the path play back with a moving marker, scrubber, elapsed time, duration, and distance stats.
  ![Replaying an outing's route](ReleaseNoteVideos/route-replay.mp4 "video collapsed aspect=16:9 duration=0:06")
- Show an outing on the main map to focus the exact route, start and finish markers, and cleaned-up current visit state.
  ![Jumping from an outing to the map](ReleaseNoteVideos/map-focus.mp4 "video collapsed aspect=16:9 duration=0:06")
- Rename stops from nearby business suggestions, filter the list, and reset to the detected location whenever you need.
  ![Renaming a visit from nearby suggestions](ReleaseNoteVideos/visit-renaming.mp4 "video collapsed aspect=16:9 duration=0:06")
- Sort your outing history and show or hide inferred historical outings.
  ![Sorting and filtering outings](ReleaseNoteVideos/inferred-rules.mp4 "video collapsed aspect=16:9 duration=0:06")

## [1.6.0] - 2026-06-12

### Added
- Outings: recorded sessions live in their own tab with totals, sorting and live status, plus optional outings inferred from older GPS points.
- Replay an outing's route with a moving playhead and scrubber, or show it on the map with start and finish markers.
- Name visits faster by picking from nearby business suggestions.

### Changed
- Cleaner current-visit markers and help for the map layer controls.

## [1.5.1] - 2026-06-08

### Changed
- Review prompts appear after you've used the app on separate days and completed an export, rather than after a fixed amount of time.

## [1.5.0] - 2026-06-05

### Added
- Preview before exporting: check the destination, file names, counts, warnings, and contents before writing or sharing your location history.
- File path templates support folders, more date tokens, and a dated-folder preset for tidy daily archives.
- Yesterday filters make it easier to review or export the previous day's visits and tracks.

### Changed
- Scheduled exports use iOS background wakes, server nudges, and a tap-to-retry fallback notification to run closer to your chosen time.
- A refreshed app icon and release polish across the app.
