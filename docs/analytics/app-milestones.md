# App milestones (anonymous setup counts)

Owner decision, 2026-12-12: the Whereday iPhone/iPad app and the Android app send **anonymous milestone counts** so
we can see where new installs leave onboarding: Page One's ten steps, the last step's offer, purchases and the first
export or import. It is the same kind of counting Health.md sends (the shared first-party Worker
[isolated-analytics](https://github.com/CodyBontecou/isolated-analytics), "App milestones"), mounted on whereday.com.

This replaces Android's opt-in usage analytics (`UsageAnalyticsCore`, install-linked events to the old
`worker/onboarding-analytics` collector, never enabled in a release build) and adds nothing back of iOS's retired
onboarding analytics. Both platforms delete the retired local state on upgrade (iOS `RetiredAnalyticsCleanup`,
Android `RetiredUsageAnalytics`). The old collector Worker is untouched: old app versions may still send to it.

## What is sent

```http
POST https://whereday.com/_i/v1/app-events
Content-Type: application/json

{ "consent": "default", "platform": "ios", "version": "2.1.0",
  "events": [{ "name": "onboarding_step", "label": "stamp" }, { "name": "first_place", "label": "saved" }] }
```

- `consent`: `default` (opt-out region, the user hasn't turned it off) or `explicit` (the user chose Allow).
- `platform`: `ios` or `android`. `version`: the marketing version, `MAJOR.MINOR[.PATCH]` only. A version with any
  suffix (`-e2e`, `-mapqa`, `-scrawl`) is never sent.
- `events`: 1–20 milestones. A milestone is a `name` and a `label` (`""` when it has none). Body ≤ 4000 bytes.

**Never sent or stored:** locations or coordinates, place names or kinds, dates, times, counts of days, visits,
routes or photos, intent text, export contents or file/folder names, prices, product IDs, account, device, install
or advertising identifiers, timestamps, error text. Every label is a fixed word from the table below. The server
stores only a daily count per site, platform, version, country (from Cloudflare), consent basis, name and label. It
does not store the IP address or user agent. Counts are kept 400 days.

## Once per install

Each `name`/`label` pair is sent **at most once per install**. The app keeps the set of pairs it already recorded,
excluded from backups and device transfer (iOS: `Application Support/AppMilestones/state.json` marked excluded from
backup; Android: `shared_prefs/app_milestones.xml`, and the app already disables cloud backup and device transfer),
so a count means "installs that reached this milestone". Reinstalling starts a new set. Nothing links two milestones
from the same install on the server.

## Milestones

| name | labels | when |
|---|---|---|
| `onboarding_step` | `cover`, `intent`, `scrub`, `pen`, `location`, `stamp`, `backfill`, `glance`, `export`, `tonight` | the onboarding step appeared, and `cover` again when Allow is tapped on it (it appeared before the decision); `location` is the permission step, `tonight` the last step whatever it offers |
| `onboarding_intent` | `days`, `countries`, `routes`, `notes`, `none` | the intent step was left with Continue/Skip: one count per picked intent, `none` when nothing was picked |
| `recording_detail` | `places`, `routes`, `every_step`, `custom` | the pen step was left forward with this preset; `custom` (Android only) = no preset chosen, existing settings kept |
| `location_access` | `always`, `while_using`, `denied`, `skipped` | the permission step was left forward: the location permission at that moment; `skipped` = never asked ("Not now" before any request) |
| `first_place` | `saved`, `skipped`, `no_fix` | the stamp step was left forward: a named place was saved, it was skipped with a current fix, or no fix arrived (no permission, timeout) |
| `photo_matching` | `on`, `off`, `denied` | the backfill step was left forward: photo matching on, off, or off because Photos access was denied |
| `final_offer` | `trial`, `subscribe`, `has_access`, `loading` | what the last step offered when it appeared or changed: the free week, a plan without a trial, "Start my day" (access already in place: legacy cohort, purchased, or a build without billing), or purchases/prices still loading |
| `purchase_tap` | plan | a purchase button on the last onboarding step (or its All plans sheet) was tapped |
| `purchase_done` | plan, `restored` | the store granted access from that tap ("You're in"), or Restore on the last step restored access |
| `onboarding_done` | `recording`, `no_location`, `import` | onboarding finished: with location access (recording starts), without it, or by opening the import ("I already have data", "Import a Google Timeline or Whereday backup") |
| `paywall_view` | `gate`, `recording`, `export`, `settings`, `webhook` | the full paywall appeared: the required plan screen after onboarding, starting to record needed a plan, an export, Settings, webhooks |
| `paywall_tap` | plan | a plan's purchase button on the full paywall |
| `paywall_done` | plan, `restored` | the store granted access from the full paywall, or its Restore restored access |
| `first_export` | `""` | the install's first export the person chose and saw succeed (file, folder, Obsidian, share, Country Days, outing; not scheduled exports) |
| `first_import` | `""` | the install's first history import that was committed |

Plan labels: `yearly`, `weekly`, `lifetime`, `family_yearly`, `family_weekly`, `family_lifetime`, `family_upgrade`.
Android sells only `yearly`, `weekly` and `lifetime`; the `family_*` labels are iOS-only (Apple Family Sharing).

Allowed pairs, for the server allowlist (`WHEREDAY_APP_EVENTS` in isolated-analytics `src/sites.ts`):

```json
{
  "onboarding_step": ["cover", "intent", "scrub", "pen", "location", "stamp", "backfill", "glance", "export", "tonight"],
  "onboarding_intent": ["days", "countries", "routes", "notes", "none"],
  "recording_detail": ["places", "routes", "every_step", "custom"],
  "location_access": ["always", "while_using", "denied", "skipped"],
  "first_place": ["saved", "skipped", "no_fix"],
  "photo_matching": ["on", "off", "denied"],
  "final_offer": ["trial", "subscribe", "has_access", "loading"],
  "purchase_tap": ["yearly", "weekly", "lifetime", "family_yearly", "family_weekly", "family_lifetime", "family_upgrade"],
  "purchase_done": ["yearly", "weekly", "lifetime", "family_yearly", "family_weekly", "family_lifetime", "family_upgrade", "restored"],
  "onboarding_done": ["recording", "no_location", "import"],
  "paywall_view": ["gate", "recording", "export", "settings", "webhook"],
  "paywall_tap": ["yearly", "weekly", "lifetime", "family_yearly", "family_weekly", "family_lifetime", "family_upgrade"],
  "paywall_done": ["yearly", "weekly", "lifetime", "family_yearly", "family_weekly", "family_lifetime", "family_upgrade", "restored"],
  "first_export": [""],
  "first_import": [""]
}
```

The server drops names and labels it doesn't know, so add a milestone to this table, both apps (iOS
`AppMilestoneName.allowedLabels`, Android `MilestoneName.labels`) and the Worker's allowlist in the same change. Keep
the two platforms' meanings identical.

Platform notes: on Android the permission step asks for foreground location only, so `always` appears there only
when background access was already granted; Android reports `denied` when this run asked and was refused.
`final_offer` may count both `loading` and the resolved offer for one install (each label once).

## Consent

The rule is the website's (whereday.com privacy policy, "App setup counts"):

- The app asks `GET https://whereday.com/_i/region` on launch and caches `{ "rule": "opt-in" | "opt-out" }`. If it
  can't get an answer it treats the user as **opt-in** for the prompt and asks again each time the app comes back to
  the foreground (and on the next launch) until it gets one.
- **Opt-out regions** (most of the world): on by default. The first onboarding screen shows one line: "Anonymous
  setup counts help improve Whereday. Turn off in Settings."
- **Opt-in regions** (EEA, UK, Switzerland, unknown): nothing is recorded or sent until the user taps **Allow** on the
  first onboarding screen's one-row prompt ("Share anonymous setup counts to help improve Whereday?" **No thanks** /
  **Allow**) or turns the Settings switch on. "No thanks" or ignoring the prompt keeps it off.
- **Settings switch "Share anonymous setup counts"** ("Counts which setup steps are reached. No locations, personal
  data or identifiers."): iOS Settings › Help & diagnostics, Android Settings › Data and privacy. Turning it off deletes the
  pending queue at once.
- Milestones are recorded only while sharing is on. Milestones an undecided install reaches before the region answer
  arrives (also after a failed lookup, until a retry answers) wait in memory and are dropped unless the region turns
  out to be opt-out, so nothing is sent "retroactively" in opt-in regions. Allow, No thanks or the Settings switch
  before the answer drops them too (Allow re-records the cover); both platforms behave the same.

Accessibility ids: `onboarding-analytics-notice`, `onboarding-analytics-allow`, `onboarding-analytics-decline`,
`settings-analytics-toggle` (both platforms).

## Where it is off

- The Apple Watch app, widgets, Live Activities, App Intents/Shortcuts, the Android widgets and Wear (future) send
  nothing: only the iPhone/iPad app process and the Android app process record.
- **Debug, e2e/QA and marketing-capture builds** never POST. iOS Debug and Android debug/mapQa/scrawl builds log the
  batch instead (os.Logger subsystem `com.bontecou.isome`, category `AppMilestones`; logcat tag `AppMilestones`) and
  look up no region, so an undecided debug install shows no notice or prompt. QA forces the rule:
  - iOS: launch argument `-UITEST_ANALYTICS_REGION opt-in|opt-out` (Debug only; fresh in-memory state each launch).
  - Android: launch extra `--es UITEST_MILESTONES_REGION opt-in|opt-out` on the debug/mapQa build (fresh state each
    such launch).
- Unit-test processes record nothing.

## Delivery

Milestones go into a small local queue (at most 50 pairs; new ones past that are dropped without being marked) and
are sent in batches of 20 when onboarding moves to another step, when the app goes to the background, and on the next
launch. `204` clears the batch, `400` drops it (it can never succeed), anything else or no response keeps it for the
next trigger. No retry loop, no WorkManager or BGTask job just for this.

## Reading the numbers

`pnpm report whereday 30` in `isolated-analytics` prints "App milestones" by platform once the site is enabled.
Compare each step's count with the step before it per platform. Counts include only installs with sharing on, so
compare ratios, not totals with store installs.

## Store disclosures

Shipping this changes:

- App Store privacy label: **Usage Data › Product Interaction**, *not linked to the user*, *not used for tracking*,
  purpose **Analytics**. `IsoMe/PrivacyInfo.xcprivacy` declares the same.
- Google Play Data safety: **App activity › App interactions**, *collected*, *not shared*, *optional* (users can turn
  it off), purpose **Analytics**, encrypted in transit, not linked to an identity. Data deletion: nothing to delete
  per user (no identifier); the switch deletes the local queue.
- The privacy policy (`marketing/public/privacy.html` and `marketing/public/_markdown/privacy.md`, English only) has
  an "App setup counts" section matching this page.
