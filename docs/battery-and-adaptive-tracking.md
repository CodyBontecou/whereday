# Battery use and "Save battery when still"

## What Whereday did before this setting (audit)
`LocationManager` configures Core Location as follows:

| Setting | Value |
| --- | --- |
| `allowsBackgroundLocationUpdates` | `true` |
| `pausesLocationUpdatesAutomatically` | `false` |
| `desiredAccuracy` | `kCLLocationAccuracyBest`; `HundredMeters` between samples in time-based "Record points" modes with intervals of 60 s or more |
| `distanceFilter` | user setting, 5–200 m (5 m default) |
| Visit monitoring | on while recording |
| Significant-location-change monitoring | on while recording |
| `startUpdatingLocation()` | on continuously while recording |

So before this setting the GPS stayed on while recording, even if the phone sat still. The distance filter only limits how many points are delivered, not how long the radio runs.

## Save battery when still
Off by default (Listening → Fine-tune). When on:

- After 5 minutes of fixes within 50 m the phone counts as still.
- **Always access:** continuous updates stop. A 100 m geofence around the spot, visit monitoring and significant-change monitoring remain. Leaving the geofence, or a significant-change fix farther than 50 m away, resumes normal tracking.
- **While Using access:** the app must keep running, so it stays on coarse (±100 m) updates with a 100 m filter. Saving is smaller.
- The stay is recorded by visit monitoring, so the timeline stays continuous. No new permissions are used (no Motion & Fitness).
- Expected resume: iOS typically reports a geofence exit after roughly 100–200 m of movement, often within 1–2 minutes. This is not guaranteed.

## Owner decisions
- Ships without battery or resume-delay measurements (decided 2026-12-18); the table below stays empty until someone measures.
- Stays opt-in (off by default, `StationaryPolicy.defaultEnabled = false`) until it has been tested properly in the field.

## Known limits (accepted by the owner)
- With Always access the GPS is off at rest and the app may be suspended, so the "Stop after" auto-stop timer can fire late, when the app next wakes.
- After a relaunch the detector starts fresh, so it takes about 5 minutes of fixes to detect resting again.

## Measuring (needs a real iPhone)
Numbers have **not** been measured yet. To fill in the table: leave the phone idle for 4+ hours with the setting off, then on, comparing Settings → Battery usage (Whereday, background) or an Instruments Energy Log/Location trace; then walk away and note the time until points resume.

| Setting | Idle 4 h battery used by Whereday | Resume delay after leaving |
| --- | --- | --- |
| Off | _not measured_ | n/a |
| On, Always | _not measured_ | _not measured_ |
| On, While Using | _not measured_ | _not measured_ |
