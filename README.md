# Whereday

Custom in-app analytics, installation-linked event uploads, and advertising attribution are removed, and upgrades erase retired local analytics state. The apps send only anonymous, identifier-free setup counts (fixed onboarding step names, never locations; consent by region, a Settings switch turns them off), described in [docs/analytics/app-milestones.md](docs/analytics/app-milestones.md). Essential purchase, scheduling, provider and user-requested services remain; myself.md purchase claims stay disabled. Earlier released versions and retained server data require a separate approved retirement. Website measurement is a separate surface and is not removed by this app change.

> **Open source location journaling for iPhone and Apple Watch, with your working history stored on your device.**

[![License: AGPL v3](https://img.shields.io/badge/License-AGPL_v3-blue.svg)](LICENSE)
[![Platform](https://img.shields.io/badge/platform-iOS%2017%2B%20%7C%20watchOS%2010%2B-lightgrey)](#tech-stack)
[![Swift](https://img.shields.io/badge/swift-5-orange)](#tech-stack)

Whereday is a location tracking app for iOS and watchOS. It automatically records the places you visit throughout the day, tracks routes with continuous GPS logging, and **stores your working location journal on-device**. No Whereday account or server-side location archive. Apple geocoding and Maps services, first-party onboarding telemetry in earlier releases (disabled in the intended 1.8 release), and optional exports/webhooks have specific network behavior explained in the [privacy policy](https://whereday.com/privacy).

**[🌐 whereday.com](https://whereday.com)** · **[📲 Download on the App Store](https://apps.apple.com/app/id6761960794)** · **[🛠 Contribute](CONTRIBUTING.md)** · **[💬 Discussions](https://github.com/CodyBontecou/whereday/discussions)** · **[👥 Discord](https://discord.gg/jNRWSSSz4N)** · **[⭐ Star this repo](https://github.com/CodyBontecou/whereday)**

## User guides and checked examples

For the public app, start with the [product documentation](https://whereday.com/docs/) or choose a task below. The guides identify what was checked and where a workflow still needs verification.

| Your task | Guide and available evidence |
|---|---|
| Find an earlier day | [Find iPhone location history](https://whereday.com/blog/view-location-history-iphone/): Apple/Google paths, date selection, and preserving existing records. |
| Start a local journal | [Private location journal setup](https://whereday.com/blog/private-location-journal-iphone/): controls and a checked empty-path example that distinguishes a timer from saved GPS points. |
| Use a route file | [Record and export GPX](https://whereday.com/blog/record-iphone-route-gpx/): synthetic points exported through the released app’s UI and Files, then checked in gpx.studio. |
| Keep supported records | [Backup checklist](https://whereday.com/blog/back-up-iphone-location-history/): separate visit/point files, supported formats, and destination checks. |
| Reuse a place name | [Saved locations and CSV](https://whereday.com/docs/places/): released editor controls and a sample checked through native parsing, storage, and duplicate handling. |
| Read visits as notes | [Markdown journal in Obsidian](https://whereday.com/blog/iphone-location-journal-obsidian/): an actual export checked in a desktop vault. |
| Send points to a receiver | [Dawarich Overland setup](https://whereday.com/integrations/dawarich/): native delivery of three synthetic points, checked after a receiver/database restart. |
| Review travel dates | [Country Days guide](https://whereday.com/blog/track-days-in-country-iphone/): local dates, manual stays, travel days, and gaps. |

See [all integration workflows](https://whereday.com/integrations/) and the [released Siri and Shortcuts action reference](https://whereday.com/docs/siri-shortcuts/). Synthetic examples are invented data; they do not establish physical recording, complete device restoration, or unattended background delivery.

## Screenshots

| Capture every visit | Keep it on-device | Export your history |
|---|---|---|
| ![Map view with visit pins](screenshots/final/02-capture-visits.jpg) | ![Settings showing on-device tracking](screenshots/final/01-keep-on-device.jpg) | ![Export format picker — JSON, CSV, Markdown](screenshots/final/04-export-history.jpg) |

## Features

### Visit Detection
Automatic background detection of places you arrive at and depart from, powered by `CLLocationManager` visit monitoring. Each visit is reverse-geocoded to show a human-readable address and location name.

### Continuous Tracking
High-accuracy GPS tracking that records your exact path. Configurable distance filter (5m-200m) and auto-off timer (30 min to never). Tracked points include altitude, speed, and accuracy metadata.

### Smart Start (opt-in, in development)
Smart Start is off by default. Its policy and session-source types are in `IsoMe/Services/AutoStartPolicy.swift`; Settings, CoreMotion wiring and the background-launch coordinator are still to come. The copy shown to users:

> iso.me can try to start tracking when iOS reports meaningful movement, but iOS may delay or suppress background triggers. Force-quitting the app prevents automatic relaunch until you open it again. Shortcuts automations are the most reliable way to start from CarPlay, workouts, Focus modes, Bluetooth, or NFC.

Native CarPlay and HealthKit workout background execution are future research, not part of the MVP. Use the Start Tracking Shortcuts action from a CarPlay, Workout, Driving Focus, Bluetooth or NFC automation instead. See [docs/smart-start.md](docs/smart-start.md).

### Save Battery When Still
Optional (off by default) under Listening → Fine-tune. After 5 minutes within 50 m the continuous GPS rests: with Always access it stops and a 100 m geofence plus visit and significant-change monitoring wake it; with While Using access it drops to coarse updates every 100 m. Leaving the area resumes the normal sampling settings. The stay is still recorded as a visit. It needs no new permissions. See [docs/battery-and-adaptive-tracking.md](docs/battery-and-adaptive-tracking.md).

### Dark Mode
Follow the device appearance or choose Light or Dark in **Settings → Appearance → Theme**. The shared palette adapts across the map, timeline, settings, export, and onboarding screens.

### Manual Visits
Manual visits can be logged from the map, including past visits at a selected location. Confirm or correct detected places and edit arrival/departure times from Visit Details. Development source additionally supports **Check Out** on an open manual visit and an overlap warning with **Save Anyway**. These newer controls are not part of the verified public 1.7.16 release. See the [development automation QA](docs/testing/manual-visit-shortcuts.md) for that source workflow. Apple Maps place searches may send your query and search area to Apple. Development source also enforces the **Location Names** opt-out for nearby suggestions, typed place search, and pin address lookup; you can still choose coordinates and enter a name yourself. Its map markers use both symbols and colors for unconfirmed, confirmed, corrected, and manual visits.


### Country Days
The free **Timeline → Country Days** screen counts unique local dates present in each country from recorded visits and route points. Filter by this year, the last 365 days, or all time; open a country to review individual dates. Travel days can count in both countries. Add, edit, or delete manual stays to cover missing records; overlapping dates are deduplicated.

New recordings identify countries using the existing network-geocoding preference. **Analyze saved locations** resolves earlier history in resumable batches and respects network opt-out. Dates use the resolved location's time zone. Unknown locations, outliers, and gaps are not assigned invented days; open visits and unverified departure times contribute only the arrival day. Existing history with unverified departures may need manual stays for multi-day totals. Country-day CSV export follows the same export access: included for users who joined from 1.8, and unlocked by a purchase for earlier free users. It includes the country code, local date, and recorded/manual source.

### Live Activities
Real-time tracking status on the lock screen and Dynamic Island. Shows current location, distance traveled, points recorded, and remaining auto-off time.

### Export & Import
Export visits and location points in eight formats, including JSON, CSV, Markdown, and GPX. Choose a date range, time-of-day window, and per-format field toggles, and either condense everything into a single file or split the export into **one file per day** for easier downstream slicing. Customize filenames and dated subfolders with tokens (for example, Markdown can use `{year}/{year}-{month}/Daily Track - {date}.md`). Optionally set a default export folder for one-tap saves and schedule an automatic export — once per day, or **repeated every 1–23 hours** from a start time. Automatic exports always keep one consistent dated file per local day; interval runs can either fully rewrite that day's file or append only new records. Scheduled exports use a routing-only APNs worker to wake the app near each occurrence; your location records, files, folder paths, and filename templates stay on-device. Import previously exported data back into the app. New users need a trial, subscription or Lifetime purchase to track, and every plan includes export; people who joined before 1.8 keep free tracking and need a purchase only to export. See [Pricing](#pricing).

#### Google Timeline import in development source

The verified public **1.7.16 (46)** release predates this importer. The following describes repository source; use the [public export/import reference](https://whereday.com/docs/export-import/) for that released build.

Google Timeline imports use **Settings > Data Import > Import File**. Select one JSON file, review its format, date range, new records, and duplicates, then choose visits and/or points and confirm. Canceling the preview writes nothing. Imports run locally without a Google login, upload, or place lookup.

Supported Google exports are classic Location History (`locations` with E7 coordinates and millisecond/ISO timestamps), legacy Semantic Timeline (`timelineObjects` with place visits and timed activity paths), and device Timeline (`semanticSegments` or an iOS root array, including `geo:`/degree coordinates and timed paths). On iPhone, [export Timeline data from Google Maps](https://support.google.com/maps/answer/6258979?co=GENIE.Platform%3DiOS&hl=en) and save the JSON to Files. Unzip Takeout archives first and select individual JSON files. Folders and ZIP archives are outside this MVP.

Duplicate detection always skips matches within the file and against stored records. Points match at the same rounded second within 10 meters; visits match within 60 seconds of arrival, 5 minutes of departure, and 100 meters (open visits only match other open visits). Confirmation checks again before saving, preserving existing names, notes, and confirmations. These thresholds are approximate, so review the counts. Raw location history imports points, and infers visits where points stayed within about 120 meters for 15 minutes or more (you can turn visits off in the preview to import points only); it does not invent timestamps for untimed waypoints. Invalid records and unsupported entries are counted in the preview. Each file is limited to 50 MiB and 250,000 visits plus points; larger exports must be split. The complete backup from **Settings › Back up journal** (also offered as **Export everything first** before clearing all data) automatically splits larger journals into numbered JSON files, including all six stored model types. Keep every part together and select all parts in one import to restore the backup. Missing, mixed, duplicate or invalid parts are rejected before anything is saved. Single-file backups remain compatible; multipart backups require an app version that supports backup format 2. Existing Whereday JSON, CSV, and Markdown imports use the same preview, and combined JSON backups preserve both visits and points.


#### Markdown handoff to Obsidian

For a checked desktop file workflow, use the [Markdown handoff guide](https://whereday.com/blog/iphone-location-journal-obsidian/). Its optional [Whereday Maps example](https://whereday.com/blog/iphone-location-journal-obsidian/#map-plugin) checks plugin 0.7.15 with two invented native-export visits in Obsidian 1.14.5, including marker popups, tile-provider limits, and Markdown timezone behavior. Mobile transfer and scheduled vault delivery remain unverified.

### Watch App
The companion watchOS app records GPS points without the iPhone nearby and queues them for later transfer through WatchConnectivity. Check the phone copy after reconnecting; follow the [Watch recording and sync reference](https://whereday.com/docs/apple-watch/). App Groups support local shared data, not transport between the two devices.

### Widgets
iOS Home Screen widgets (today's places, day dial, recording with Start or Stop, Atlas), a Lock Screen Live Activity, and watchOS complications for quick tracking status.

## Pricing

Version 1.8 introduced paid tracking for **new users only**. Current U.S. prices (Lifetime lowered in the stores on November 30, 2026):

| Plan | Individual | Apple Family Sharing |
|---|---:|---:|
| Weekly | $2.99 | $4.99 |
| Yearly | $29.99 | $49.99 |
| Lifetime | $49.99 | $99.99 |

Owners of Individual Lifetime can upgrade to Family Lifetime for $49.99 on the App Store. Google Play offers Weekly $2.99, Yearly $29.99 and Lifetime $49.99. For release history, see [the 1.8 release record](docs/subscription-staging-1.8.md).

Weekly and yearly subscriptions offer a 7-day free trial to eligible subscribers, then renew automatically. Lifetime is a one-time purchase without a trial. For users joining under the subscription model, viewing and exporting existing records remain available after subscription expiration; new tracking and manual check-ins require access. Deleting the app or buying Lifetime does not cancel an existing subscription. Family Sharing shares access, not a location journal.

Existing users retain free tracking and their previous export purchase requirement. Every existing lifetime purchase remains valid, including the original `com.bontecou.isome.lifetime` Family Sharing unlock. See the [paid-tracking rollout checklist](docs/paid-tracking-rollout.md) before releasing or updating public pricing.

## Tech Stack

- **Language:** Swift 5
- **UI:** SwiftUI
- **Data:** SwiftData
- **Minimum iOS:** 17.0
- **Minimum watchOS:** 10.0
- **Dependencies:** ExportKit, ExportAutomationKit, and Notelet, alongside native Apple frameworks.

### Frameworks Used

| Framework | Purpose |
|-----------|---------|
| CoreLocation | Visit monitoring, GPS tracking, geocoding |
| CoreMotion | Activity detection (driving, walking, cycling) |
| SwiftData | On-device persistence for visits and location points |
| ActivityKit | Live Activities on lock screen and Dynamic Island |
| WidgetKit | Home screen and watch widgets |
| StoreKit 2 | Subscriptions, trials, lifetime purchases, and Family Sharing |
| MapKit | Map visualization and route display |
| Combine | Reactive state management |

## Project Structure

```
IsoMe/
  Models/
    Visit.swift                    # Visit data model (coordinates, times, address)
    LocationPoint.swift            # Continuous tracking point model
    LocationActivityAttributes.swift  # Live Activity state
  Services/
    LocationManager.swift          # Core location tracking logic
    ActivityDetectionManager.swift # CoreMotion activity detection
    LiveActivityManager.swift      # Live Activity lifecycle
    GeocodingService.swift         # Reverse geocoding with caching
    StoreManager.swift             # In-app purchase management
    LogManager.swift               # Crash and debug logging
  ViewModels/
    LocationViewModel.swift        # Data coordination between UI and services
  Views/
    ContentView.swift              # Root view with onboarding and tab navigation
    TrackingView.swift             # Tracking controls
    MapView.swift                  # Map with visit pins
    SessionPathMapView.swift       # Route path visualization
    SettingsView.swift             # Preferences, export, import, data management
    VisitDetailView.swift          # Individual visit details
    PaywallView.swift              # Pro upgrade screen
    LogViewerView.swift            # Debug log viewer
  Utilities/
    ExportService.swift            # JSON/CSV/Markdown export
    ImportService.swift            # Data import parsing
    ExportFolderManager.swift      # Default export folder management
    DistanceFormatter.swift        # Metric/imperial formatting
    TEDesign.swift                 # Design tokens and typography
  IsoMeApp.swift                   # App entry point
  AppDelegate.swift                # Background launch handling

IsoMeWidget/                       # iOS widget and Live Activity extension
IsoMeWatch/                        # watchOS companion app
IsoMeWatchWidget/                  # watchOS widget extension
Shared/                            # Shared code (App Group data sync)
```

## Build Targets

| Target | Bundle ID | Platform |
|--------|-----------|----------|
| IsoMe | `com.bontecou.isome` | iOS |
| IsoMeWidgetExtension | `com.bontecou.isome.Widget` | iOS |
| IsoMeWatch | `com.bontecou.isome.watchkitapp` | watchOS |
| IsoMeWatchWidgetExtension | `com.bontecou.isome.watchkitapp.Widget` | watchOS |

## Setup

1. Open `IsoMe.xcodeproj` in Xcode 15+
2. Select the **IsoMe** scheme
3. Set your development team for all four targets
4. Configure the App Group entitlement (`group.com.bontecou.isome`) for your team
5. Build and run on a physical device (location features require real hardware)

## Testing

Run the app unit tests with:

```bash
scripts/test-ios.sh
```

See [Contributing: Run tests](CONTRIBUTING.md#run-tests) for simulator selection, test filters, and signing requirements.

Export round-trip coverage lives in `IsoMeTests/ExportRoundTripTests.swift`. It uses inline representative visit and route-point fixtures, renders JSON, CSV, Markdown, GeoJSON, GPX, OwnTracks, and Overland through `ExportService.render`, then parses each payload back into normalized records while asserting the emitted schema keys. OwnTracks and Overland are points-only protocols, so their cases verify route points and explicitly assert that visits are not emitted.

### Required Permissions

The app requests the following permissions at runtime:

- **Location (Always)** - Background visit detection and tracking
- **Location (When in Use)** - Foreground location display
- **Motion & Fitness** - Activity detection for auto-start feature

### Entitlements

- App Groups (`group.com.bontecou.isome`) - Shared data between app, widgets, and watch
- Background Modes: Location updates
- Live Activities support

## URL Scheme

The app registers the `isome://` URL scheme. Currently supports:

- `isome://stop` - Stops continuous tracking (used by Live Activity)

## Contributing

Contributions are welcome — bug reports, feature ideas, and pull requests. See [CONTRIBUTING.md](CONTRIBUTING.md) for the full setup guide (Xcode, signing, TestFlight) and a list of [good first issues](https://github.com/CodyBontecou/whereday/issues?q=is%3Aissue+is%3Aopen+label%3A%22good+first+issue%22).

If you want to chat about the project, design decisions, or what to build next, jump into [GitHub Discussions](https://github.com/CodyBontecou/whereday/discussions).

## Support Whereday

Whereday is open source. If it's useful to you, you can support its development through [GitHub Sponsors](https://github.com/sponsors/CodyBontecou) or [Ko-fi](https://ko-fi.com/codybontecou).

## License

Whereday is licensed under the [GNU Affero General Public License v3.0](LICENSE). The AGPL ensures that any modified version of Whereday — including ones run as a hosted service — must also be open source. This protects the privacy-first promise: nobody can take Whereday, bolt on tracking, and ship it as a closed product.

Manual visit automation in development source: [Check In / Check Out Shortcuts and visit links](docs/testing/manual-visit-shortcuts.md).
