# Reviewing Whereday

Whereday keeps a person's location history on their phone and counts the days they spent in each country, so a
bad change here leaks where someone was, loses their history or miscounts days they rely on. It fails when it:

- **Sends location data off the device.** No analytics, telemetry or new network call carries user data
  (CONTRIBUTING.md "Privacy by default"; custom analytics are gone, see `RetiredAnalyticsCleanup.swift`). The
  only analytics are anonymous setup counts (`docs/analytics/app-milestones.md`): a milestone label is a fixed word
  from that contract, never a location, place name, date or count of days, and nothing is recorded before consent in
  opt-in regions. The other allowed paths are Apple geocoding and place search, which respect the `allowNetworkGeocoding` opt-out
  (`CountryDayResolver.swift`, `PlaceSelectionView.swift`, `VisitDetailView.swift`), and destinations the user
  configures (exports, `WebhookManager.swift`). The workers under `worker/` store routing, schedule timing or hashed
  purchase data only, never locations, files, folder paths or filename templates (their READMEs). Android activity
  logs, diagnostics and feedback drafts carry no coordinates, place names or credentials (`android/README.md`
  "Support and diagnostics"). The iOS in-app log may name places: it stays in a protected file on the device
  (`LogManager.swift`) and leaves only when the user copies or shares it from the log viewer, so no automatic
  upload of it. Webhook secrets stay in the Keychain (`WebhookManager.swift`).
- **Miscounts Country Days.** Days are Gregorian civil dates in the resolved location's time zone; intervals are
  half-open (leaving at midnight is not a day there); an open or unverified visit counts only its arrival day;
  unknown locations, outliers and gaps never get invented days; manual stays are civil dates that a phone time-zone
  change cannot shift; overlapping dates deduplicate (`IsoMe/Models/CountryStay.swift`, README "Country Days").
  `IsoMeTests/CountryDayTests.swift` pins these rules; a PR that changes one changes its test with it.
- **Loses or corrupts history.** SwiftData has no versioned schema: model changes must be optional or defaulted
  additions that lightweight migration can handle (`IsoMe/Models/Visit.swift`). Opening the store never traps and
  never deletes the file (`AppModelStore.swift`). On Android a Room version bump ships a `Migration` and the
  exported schema in `android/data/schemas/` (`HistoryDatabase.kt`). Entitlement changes never delete records.
- **Breaks old files.** Backups, imports and exports stay readable across versions: single-file backups (format 1)
  still restore and multipart backups are format 2 so older apps reject them (`WheredayBackupService.swift`).
  A change to the Watch sync payload's encoded shape bumps `WatchLocationSyncPayload.currentVersion`, and `Shared/`
  stays Foundation-only so the Watch builds without SwiftData.
- **Takes access away from a paying or legacy user.** Every lifetime product ID stays recognized
  (`StoreManager.swift`). The free-tracking cohort cutoff (`firstPaidTrackingBuild = 51` in
  `Shared/PaidTrackingMigration.swift`) is frozen, is never derived from the running build and is granted only from
  a verified AppTransaction; a legacy grant stays sticky. Expired subscribers keep viewing and exporting
  (docs/paid-tracking-rollout.md "Product contract"). Android never unlocks from a Play client callback alone
  (`worker/play-purchase-verifier/README.md`, `android/billing`).
- **Drains the battery.** Route recording lowers accuracy between samples (`RouteSampling.swift`,
  `LocationManager.swift` `applyRoutePowerLevel`) and honors the auto-stop timer; a change that keeps the GPS at
  best accuracy or keeps recording past auto-stop must say why.
- **Lets the platforms drift.** Android test fixtures are generated from iOS source: `android/scripts/generate_*.py
  --check-source` (run by `.github/workflows/android-tests.yml`) fails when a hashed iOS file changes. A PR that
  changes such an iOS rule regenerates the fixture and updates Android, or says why not.
- **Points Android UI tests at the real app.** Instrumentation targets the `mapQa` package only; Gradle uninstalls
  its target and once deleted a dev journal's points (`android/README.md`).
- **Leaves a price stale.** Store prices are written in `marketing/public/index.html`, its twin
  `marketing/public/_markdown/index.md`, README "Pricing" and the note atop docs/paid-tracking-rollout.md; a price
  change updates all four (#235).
- **Bumps versions out of step.** All iOS targets share one `MARKETING_VERSION` and `CURRENT_PROJECT_VERSION` in
  `IsoMe.xcodeproj/project.pbxproj`, and a build number already uploaded is never reused.

Every concern cites a file and line. Tests that touch UserDefaults or the Keychain clean up after themselves
(CONTRIBUTING.md "Run tests"); a Keychain entitlement error (-34018) is a signing setup failure, not a regression.

Skip: `marketing/brand/`, `marketing/public/assets/`, `marketing/public/screenshots/`, `metadata/`, `screenshots/`,
`docs/seo*`, `docs/qa/` evidence (images and JSON snapshots), `.asc/`, `artifacts/`, build output, lockfiles (unless
a dependency changed on purpose), and the StoreKit restore test the runner skips because it hangs on a simulator.
