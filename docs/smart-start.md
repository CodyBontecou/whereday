# Smart Start (activity-based auto-start)

Tracking issue: #60. Smart Start is **opt-in and off by default**.

## User-facing copy

> iso.me can try to start tracking when iOS reports meaningful movement, but iOS may delay or suppress background triggers. Force-quitting the app prevents automatic relaunch until you open it again. Shortcuts automations are the most reliable way to start from CarPlay, workouts, Focus modes, Bluetooth, or NFC.

## Limitations

- iOS background delivery is not guaranteed and can be delayed or suppressed (Low Power Mode, Background App Refresh off).
- Force-quitting the app prevents relaunch until the user opens it again.
- Motion & Fitness permission is requested only after the user turns Smart Start on (`NSMotionUsageDescription`).
- Trains, buses, passenger rides, GPS drift and short walks can cause false starts; the policy requires confidence, movement and cooldowns.
- Native CarPlay and HealthKit workout background execution are future R&D, not MVP.

## Reliable alternative

Create a Shortcuts personal automation (CarPlay connects, Workout starts, Driving Focus, Bluetooth device, NFC tag) that runs the existing **Start Tracking** action.

## State model

- `smartStartEnabled`: user opted in.
- `ambientMonitoringActive`: low-power visit/significant-change monitors armed.
- `isTrackingEnabled`: active route recording.

## Status

Done: `TrackingStartSource`, pure `AutoStartPolicy` with tests, `NSMotionUsageDescription`, docs.
Not yet: LocationManager refactor and persisted session metadata, ambient monitoring split, service boot, `ActivityDetectionManager`, `AutoStartCoordinator`, Settings UI, onboarding, intent upgrades, diagnostics, device QA.
