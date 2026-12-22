# myself.md destination: what Whereday sends

Status: v1 for the `cloud` branch (2026-12-22). Owner: the Whereday workstream of myself.md Cloud.
The connect and upload API is myself.md `docs/cloud/app-api.md` (its `cloud` branch); the rules come from
the contract `health-md/packages/contracts/proposals/cloud-sharing-v1` (health-md `cloud`). This file
defines the two Whereday artifact formats the app API leaves to this repo, and how the iOS and Android
apps use the API. Changes to the formats need a new `schema_version` and a note to the ingest workstream.

## In the app

myself.md is a destination of the Archive, beside the export folder (and Obsidian and Dawarich on iOS).
"Connect to myself.md" signs in (OAuth, client `whereday-phone`, redirect `whereday://myself-md/oauth`;
"Continue with Apple / Google" adds `kc_idp_hint=apple|google`, which falls back to the chooser when unknown),
then `POST /v1/connections` with:

| Field              | Whereday value                                                                 |
| ------------------ | ------------------------------------------------------------------------------ |
| `app`              | `whereday`                                                                     |
| `device.id`        | Random UUID made once per install, kept in the Keychain / app storage          |
| `device.name`      | The device model ("iPhone 17 Pro", "Pixel 7"), never the person's device name  |
| `device.platform`  | `apple` or `android`                                                           |
| `profile.id`       | `myselfmd-daily` (one automation per install in v1)                            |
| `profile.name`     | "Whereday daily"                                                               |
| `profile.schedule` | The schedule in words, e.g. "Every day at 07:00 · only what's new"             |
| `purchase`         | iOS: the current Whereday transaction JWS; Android: Play product id + token     |

Whereday was never a paid download, so it never sends `app_transaction`. Products that count:
iOS `com.bontecou.isome.lifetime.individual`, `com.bontecou.isome.lifetime`,
`com.bontecou.isome.lifetime.family.upgrade`, `com.bontecou.isome.individual.weekly`,
`com.bontecou.isome.individual.yearly`, `com.bontecou.isome.family.weekly`,
`com.bontecou.isome.family.yearly`; Play subscription `whereday_individual` (weekly, yearly; free-week
offer) and one-time `whereday_export_lifetime`. Free trials count.

The upload credential goes to the Keychain (`kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly`) or the
Android Keystore. OAuth tokens are dropped after connecting.

### What is sent, and when

- Each run sends, per local day, one `whereday_visits_daily` and one `whereday_points_daily` artifact.
  Days with no visits (or no points) send nothing for that kind.
- Runs follow the Archive's automatic export schedule. Past days are `complete`; today is
  `partial`, `finalized: true`, `covered_owner_dates: [today]`, and its complete version replaces it
  after midnight.
- **Only what's new**: the app keeps the SHA-256 of the last accepted artifact per (kind, day) and sends
  a day again only when its bytes changed (an edit, a late point). After a reinstall it asks
  `POST /v1/ingest/known` before sending.
- **Also send history from [date]**: the first connection offers to backfill from the oldest recorded
  day (or `backfill.earliest_date` if the plan sets one). Newest day first, one request at a time,
  header `Myselfmd-Upload: backfill`. Scheduled runs send `Myselfmd-Upload: scheduled`, Run now
  `manual`.
- **Catching up**: a run sends every day since the last successful one, so missed days (phone off, run
  skipped by the OS) arrive at the next run.
- Outings are not sent in v1. Photos are never sent.

### Run results (RECENT RUNS)

| Result                                            | Shown                                                | Fix                       |
| ------------------------------------------------- | ---------------------------------------------------- | ------------------------- |
| Accepted receipts                                 | "Sent N new records" · days · "M were already there" | -                         |
| `401` `signed_out` / `disconnected`               | "Not sent: signed out of myself.md"                  | Sign in again             |
| `401` `wrong_app`                                 | "Not sent: myself.md rejected this data type"        | Update the app            |
| `403` `storage_full`                              | "Not sent: myself.md storage is full"                | Manage storage (fix_url)  |
| `403` `plan_inactive`                             | "Not sent: your myself.md plan has ended"            | Manage storage (fix_url)  |
| `403` `app_plan_inactive` (Whereday's plan ended) | "Not sent: your Whereday plan isn't active"         | First `PUT /v1/connection/purchase` once and retry; then Restore purchase (paywall) |
| `403` `consent_required` (child without verified guardian consent) | "Not sent: a parent or guardian needs to approve myself.md" | Open myself.md (fix_url, `/cloud/family`) |
| Transport failure, `429`, `transient` receipt     | Retried with backoff; after the last try "Not sent"  | Retries at the next run   |
| `truncated`, `checksum_invalid`, `manifest_incomplete` | "Not sent: myself.md couldn't read a file"      | Retries at the next run   |

Connect gets the same `consent_required` 403 for such a child, and the Connect screen says a parent or
guardian needs to approve myself.md first. Days the person deleted on myself.md are reported as known and
aren't sent again (app API #39); nothing in the app changes for that.

A failed run never loses data: the days stay unsent and go with the next successful run.

**Stop sending** calls `DELETE /v1/connection` and deletes the credential. Data already on myself.md
stays there; the dialog points to Apps and storage on myself.md for deleting it.

## Manifest

`schema: "myselfmd.app_data_ingest"`, `schema_version: 1`, with the Agent Data v1 field rules.
`artifact_kind` `whereday_visits_daily` or `whereday_points_daily`, `artifact_schema`
`whereday.visits` / `whereday.points`, `artifact_schema_version` 1, `physical_format` `json`,
`media_type` `application/json`, `platform` `apple` or `android`, `owner_date` the local day.
`record_count` (informational) is the number of visits or points and is left out rather than sent as 0;
no other fields are added, since unknown manifest fields are rejected as `manifest_incomplete`.

## Artifact bytes

UTF-8 JSON, one object, keys sorted, no whitespace between tokens, no trailing newline. The same data
gives the same bytes, so unchanged days dedupe on myself.md and in the app's own "only what's new" check.
That is why there is no `exportDate` (the regular JSON export has one).

Common rules:

- Times are ISO 8601 with fractional seconds and `Z` (`2026-12-20T08:15:00.000Z`), as in the JSON export.
- `date` is the local day (`YYYY-MM-DD`) in `timezone`, the device's IANA zone when the file was made.
  If the zone changes (travel), a re-sent day can show up as a new revision; that's expected.
- Optional fields are left out when the app has no value; they are never `null`.
- Everything the app has for a record is included. The Archive's per-export field toggles (coordinates,
  addresses, notes, accuracy, …) don't apply to myself.md: it's the fixed "myself.md records" format.

### `whereday.visits` v1 (`whereday_visits_daily`)

Visits whose arrival falls on `date` in `timezone`. A visit that runs past midnight belongs to the day it
started.

| Field            | Type   | Notes                                                   |
| ---------------- | ------ | ------------------------------------------------------- |
| `schema`         | string | `"whereday.visits"`                                     |
| `schema_version` | int    | `1`                                                     |
| `date`           | string | Local day, `YYYY-MM-DD`                                 |
| `timezone`       | string | IANA zone, e.g. `"Europe/Berlin"`                       |
| `places`         | array  | Saved places the day's visits are at (below). May be `[]` |
| `visits`         | array  | Visits, oldest arrival first (below)                    |

Place:

| Field           | Type   | Notes                                                       |
| --------------- | ------ | ----------------------------------------------------------- |
| `id`            | string | The saved place's UUID (lowercase)                          |
| `name`          | string | The place's name                                            |
| `kind`          | string | `home`, `work`, `cafe`, `gym` or `other`; omitted if unset  |
| `latitude`      | number | Degrees                                                     |
| `longitude`     | number | Degrees                                                     |
| `radius_meters` | number | Match radius                                                |

Visit (the JSON export's visit fields, plus `id` and `place_id`):

| Field                  | Type   | Notes                                                                 |
| ---------------------- | ------ | --------------------------------------------------------------------- |
| `id`                   | string | The visit's UUID (lowercase); stable across edits                     |
| `place_id`             | string | Saved place whose radius holds the visit (nearest wins); else omitted |
| `latitude`             | number |                                                                       |
| `longitude`            | number |                                                                       |
| `arrivedAt`            | string | Time                                                                  |
| `departedAt`           | string | Time; omitted while the visit is ongoing                              |
| `durationMinutes`      | number | Omitted while ongoing                                                 |
| `locationName`         | string | The name shown in the app (custom name first)                         |
| `address`              | string |                                                                       |
| `notes`                | string |                                                                       |
| `source`               | string | How the visit was recorded (`VisitSource` raw value)                  |
| `confirmationStatus`   | string | `VisitConfirmationStatus` raw value                                   |
| `confirmedAt`          | string | Time                                                                  |
| `updatedAt`            | string | Time                                                                  |
| `originalLatitude`, `originalLongitude`, `originalLocationName`, `originalAddress` | | Before a correction |
| `detectedLatitude`, `detectedLongitude`, `detectedLocationName`, `detectedAddress` | | What detection found |
| `placeSource`          | string | Where the name came from (`VisitPlaceSource` raw value)               |
| `placeDistanceMeters`  | number | Distance to the named place                                           |

### `whereday.points` v1 (`whereday_points_daily`)

Route points whose time falls on `date` in `timezone`, oldest first.

| Field            | Type   | Notes                                              |
| ---------------- | ------ | -------------------------------------------------- |
| `schema`         | string | `"whereday.points"`                                |
| `schema_version` | int    | `1`                                                |
| `date`           | string | Local day                                          |
| `timezone`       | string | IANA zone                                          |
| `totalPoints`    | int    | Number of points                                   |
| `dateRange`      | object | `earliest`, `latest` (times), `durationSeconds`    |
| `points`         | array  | Points (below)                                     |

Point (the JSON export's point fields):

| Field                | Type   | Notes                                            |
| -------------------- | ------ | ------------------------------------------------ |
| `latitude`           | number |                                                  |
| `longitude`          | number |                                                  |
| `timestamp`          | string | Time                                             |
| `timestampUnix`      | number | Seconds since 1970                               |
| `altitude`           | number | Meters                                           |
| `speed`              | number | Meters per second                                |
| `horizontalAccuracy` | number | Meters                                           |
| `isOutlier`          | bool   | The app's GPS-glitch detector flagged this point |

### How myself.md indexes them

myself.md keeps each artifact whole and also indexes these records (the `source_id` is the artifact schema,
`whereday.visits` or `whereday.points`, as with Agent Data v1):

| Metric | Locator | Time |
|---|---|---|
| `whereday.visits#visit` | `/visits/i` | `arrivedAt` → `departedAt` |
| `whereday.visits#place` | `/places/i` | none |
| `whereday.points#point` | `/points/i` | `timestamp` |

Day-level fields (`totalPoints`, `dateRange`) are not records. They stay readable in the whole artifact. A new field
that should be its own record needs a word with the ingest workstream first.

### Example (synthetic)

```json
{"date":"2026-12-20","places":[{"id":"5b0c8a0e-2f4e-4c55-9a61-3d1b0f6e8a10","kind":"cafe","latitude":52.5003,"longitude":13.4211,"name":"Corner Café","radius_meters":150}],"schema":"whereday.visits","schema_version":1,"timezone":"Europe/Berlin","visits":[{"arrivedAt":"2026-12-20T08:15:00.000Z","confirmationStatus":"unconfirmed","departedAt":"2026-12-20T09:02:00.000Z","durationMinutes":47,"id":"9f2d6a40-7c1e-4f0b-8e2a-6b5c4d3e2f10","latitude":52.50031,"locationName":"Corner Café","longitude":13.42108,"place_id":"5b0c8a0e-2f4e-4c55-9a61-3d1b0f6e8a10","source":"automatic"}]}
```
