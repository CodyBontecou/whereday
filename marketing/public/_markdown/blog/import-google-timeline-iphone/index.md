- [Whereday](https://whereday.com/)
- [Guides](https://whereday.com/blog/)
- Import Google Timeline

Practical iPhone guides

# How to import Google Timeline into Whereday on iPhone

Save a Google Timeline JSON to Files, preview it in Whereday, and choose which visits and timed points to add.

By [Cody Bontecou](https://isolated.tech), Whereday’s developer · Reviewed December 11, 2026

## Two ways to import Google Timeline on iPhone

Keep using Google Maps? Restore the backup. Want the history in an app you control? Export the JSON and import it. To restore into Google Maps on a new iPhone, import your old phone’s encrypted Timeline backup (Your Timeline → cloud icon → your backup → More → Import). To move the history into another app such as Whereday, save Google’s exported `location-history.json` in Files, then open Settings → Data Import → Import File in Whereday and review the detected format, new records, duplicates, and skipped entries before confirming.

Google Timeline import is included in Whereday 1.8 (build 52). Supported import is free. Tracking new routes and writing exports depend on your plan and existing purchase rights; see [current access and pricing](https://whereday.com/#pricing). Import reads the file locally without signing into Google or uploading the archive.

Still choosing an app? See [Google Timeline alternatives for iPhone](https://whereday.com/compare/google-timeline-alternatives-iphone/).

Keep the original Google archive separately. Imported visits and timed points are a working copy, not a guarantee that every Google field, activity, or label will be reproduced.

## How do you restore Timeline in Google Maps on a new iPhone?

- On the old phone, open Your Timeline in Google Maps and tap the cloud icon. If auto-delete is on, tap Don’t auto delete activity; Google says backup requires auto-delete to be off. Turn on Backup, then tap Yes.
- On the new iPhone, sign in to Google Maps with the same Google Account.
- Open Your Timeline and tap the cloud icon. Under “Your backups”, select the old device.
- Tap More, then Import, then Import again.

Google says changes can take a few days to appear in a backup, and that turning off backups doesn’t delete data already on your devices. This keeps your history inside Google Maps and gives you no file. To get a file, use the JSON export in step 1 below. These steps follow [Google Maps Help: Manage your Timeline (iPhone)](https://support.google.com/maps/answer/6258979?co=GENIE.Platform%3DiOS&hl=en) and [Update Google Maps to use Timeline on your device](https://support.google.com/maps/answer/14169818), checked December 2026; Google can change labels during rollouts. For the full iPhone walkthrough, see the [Google Maps Timeline on iPhone guide](https://whereday.com/blog/google-maps-timeline-iphone/#backup).

## Why doesn’t the backup show up?

- Different account. Sign in to Google Maps on the new phone with the Google Account that recorded the Timeline.
- Backup was never turned on for the old device. Backup is optional and set per device. If it was off, there is no backup to import. If the old phone still works, turn it on there first, or export the JSON below.
- Encrypted data is locked. If you see “your encrypted data is locked”, re-enter your password when prompted.

Not sure Timeline is still available to you? Read [Google Maps Timeline: is it still available, and where is it now?](https://whereday.com/blog/google-maps-timeline/)

## 1. To move it to an app: export and keep your Google archive

- In Google Maps on iPhone, open your profile picture or initial, then Settings → Location & Privacy → Export Timeline data.
- In the share sheet, choose Save to Files, select a location, and save `location-history.json`.
- Retain an unchanged copy before selecting the file in another app.

Timeline empty or missing days? See the [Google Maps Timeline on iPhone guide](https://whereday.com/blog/google-maps-timeline-iphone/) for backup and checks.

These steps follow [Google’s iPhone export instructions](https://support.google.com/maps/answer/6258979?co=GENIE.Platform%3DiOS&hl=en), checked October 30, 2026. Google notes that settings can vary during rollouts. Its encrypted device-transfer backup is separate from the downloadable JSON.

History on an Android phone? On that phone, open the system Settings app, then Location → Location services → Timeline → Export Timeline data. Continue, choose a storage location, and save. Transfer the JSON to Files on your iPhone and keep the original. This follows [Google’s Android export instructions](https://support.google.com/maps/answer/6258979?co=GENIE.Platform%3DAndroid&hl=en), checked December 1, 2026; labels may vary by device. For where Timeline lives on Android and why it can be empty, see the [Android location history guide](https://whereday.com/blog/android-location-history/).

If you already have a legacy Takeout ZIP, extract it first and select individual supported JSON files. Whereday does not accept a ZIP or an entire folder. Importing does not move or delete Google history and cannot recover records absent from your archive.

## 2. Check which JSON you have

Google structures supported by the 1.8 importer
| Export | What Whereday can read
| Classic Location History | A `locations` array with coordinates and timestamps. Imports points, and infers visits where points stayed within about 120 m for 15 minutes or more (Whereday 2.0.5 or later).
| Legacy Semantic Timeline | `timelineObjects` with supported place visits and timed activity paths.
| Device Timeline | `semanticSegments` or an iOS root array containing supported visits, activities, and timed paths.

Each file is limited to 50 MiB and 250,000 visits plus points. A large archive needs to be split into smaller valid files before selection; changing its extension or removing arbitrary lines is not a reliable way to do that. Untimed waypoints are not given invented timestamps. Review invalid and unsupported-entry counts.

## 3. Preview before saving

- Open Settings → Data Import → Import File and select one JSON file.
- Review its detected format and date range, new visits and points, duplicates, and skipped entries.
- Choose visits, points, or both. Raw location files have no visits of their own; the ones shown are inferred. Turn visits off to import points only.
- Cancel if the result is not what you expected. Preparation and cancellation do not save records.
- Choose Import Selected Records only when the selected counts match what you want to add.

Duplicate matching is approximate. Points match at the same rounded second within 10 metres. Visits use time and distance tolerances. Existing records are not overwritten to force them to match Google’s labels.

## A checked example with invented records

[Inspect the synthetic Google Timeline JSON](https://whereday.com/samples/synthetic-google-timeline.json). It contains two copies of a visit and its two timed points, plus one invalid entry. The coordinates and January 1, 2020 UTC dates are invented; this is not an exported personal journey.

Observed in a clean 1.8 release-source simulator rebuild, October 30, 2026
| Check | Observed result
| New visits / points | 1 visit / 2 points
| In-file duplicates | 1 visit / 2 points
| Invalid records | 1 skipped entry
| Confirmed import | 1 visit and 2 points added; Settings totals matched

![Whereday import preview showing one new visit, two new points, one duplicate visit, two duplicate points, and one invalid record](https://whereday.com/screenshots/google-import-preview-1-8.webp)

The exact synthetic file selected through Files. Nothing is saved until confirmation.

![Whereday completion message reporting one imported visit and two points, with one duplicate visit and two duplicate points skipped](https://whereday.com/screenshots/google-import-complete-1-8.webp)

Completion after confirming both record types. The example uses invented data.

How this example was checked

The importer, preview, and Settings files match the frozen source manifest for distributed version 1.8/build 52. All 12 targeted importer tests passed on October 30, including cancellation, selection, and repeat-import duplicate handling. UI checks used a Debug rebuild on iOS 26.5, not the App Store binary on a physical phone. A first import also retained its Settings counts after relaunch. Reopening the picker was unreliable through automation, so a new end-to-end repeat-import UI pass is not claimed. The simulator already had a test purchase entitlement; this does not verify purchases.

## 4. Check the destination day

Open Timeline or Map at a date represented in your archive. Check a known visit, its times, and the available route points. The preview formats dates in the phone’s timezone: this sample’s January 1 UTC timestamps appeared as December 31 in the UTC−4 test environment.

Keep the original while you inspect the result. Before confirming the same file again, inspect the duplicate counts. If records you already imported are offered as new, cancel and investigate rather than assuming another import is harmless. Native tests check repeat-import matching, but approximate matching is not an identity guarantee.

## Which iPhone apps import Google Timeline JSON?

What each app’s own listing or docs say, checked December 2026
| App | What its own source says about importing Google | Where the data lives
| Whereday (formerly iso.me) | Imports the raw, legacy semantic and on-device Google formats, and previews before saving. Supported import is free ([export and import docs](https://whereday.com/docs/export-import/)). | On your iPhone, with no Whereday account.
| [Where was I? My Travel Map](https://apps.apple.com/app/id6758056060) | Its listing names “Google Timeline (Google Maps export or Google Takeout)” as an import source. Which files is not stated. | “Your location data stays on your device” (listing).
| [Mapling: Location History Map](https://apps.apple.com/app/id6794524903) | Its listing says “Import your exported file and keep years of history.” Which Google file is not stated. | Synced to an account, according to its listing.
| [Dawarich](https://dawarich.app/) | Imports Google Timeline exports ([Dawarich docs](https://dawarich.app/docs/tutorials/import-existing-data)). | Self-hosted or cloud, so not kept on the phone.
| [Arc Timeline](https://apps.apple.com/us/app/arc-timeline-trips-places/id1063151918) | Google import: not documented in the sources checked. | Not applicable.

“Not documented” means we found no statement in the linked sources, not that a feature is absent. See the [full alternatives comparison](https://whereday.com/compare/google-timeline-alternatives-iphone/) for more detail. Whereday is our app. If an app only takes GPX, use the [local Timeline JSON inspector](https://whereday.com/tools/google-timeline-inspector/) to convert supported records.

Want the history in an app that keeps it on your phone? Import it into Whereday free and preview before anything is saved.

## If the file is rejected or looks incomplete

- Select extracted JSON, not its ZIP container or folder.
- Check the size and record-count limits.
- A valid JSON extension does not establish a supported Google structure.
- Retain the source file if coordinates or timestamps are missing. Do not invent records merely to make it import.
- Raw-point archives produce only inferred visits, and none where points are too sparse. Unsupported activity details may not transfer.

For choosing a recorder, read [the Google Timeline comparison](https://whereday.com/compare/google-maps-timeline/). For retaining Whereday records afterwards, use the [backup guide](https://whereday.com/blog/back-up-iphone-location-history/). A GPX route file and a restorable journal copy serve different tasks.

## Keep the original.
Inspect the imported copy.

Download Whereday, check that you have version 1.8 or later, and preview a supported file before saving.

[Download Whereday for iPhone](https://apps.apple.com/app/id6761960794)

## Not sure which JSON file you have?

Use the [local Timeline JSON inspector](https://whereday.com/tools/google-timeline-inspector/) to identify known structures and review coordinates and times before opening the native preview. The [format tutorial](https://whereday.com/blog/google-timeline-json-formats/) explains raw, semantic and device examples, untimed points and pre-duplicate counts.

## Read next

- [Keep a restorable Whereday copy](https://whereday.com/blog/back-up-iphone-location-history/)

Choose supported visit and point exports after checking the import.

- [Compare recording workflows](https://whereday.com/compare/google-maps-timeline/)

Review access, backups, privacy, and portability before switching.

- [Compare Timeline alternatives](https://whereday.com/compare/google-timeline-alternatives-iphone/)

See which apps read which Google export.

Source: https://whereday.com/blog/import-google-timeline-iphone/
