# Battery and "Save battery when still"

How Whereday's iPhone recording uses location, what "Save battery when still" (issue #182) changes,
and answers for support questions about battery. Android is not covered here.

## Audit: what recording did before #182

Recording (Settings › How Whereday listens › Record my days) runs one `CLLocationManager` in
`IsoMe/Services/LocationManager.swift`:

| Setting | Value |
|---|---|
| `allowsBackgroundLocationUpdates` | `true` (`UIBackgroundModes: location`) |
| `pausesLocationUpdatesAutomatically` | `false`: iOS never pauses updates on its own |
| `desiredAccuracy` | `kCLLocationAccuracyBest`. In the time-based modes ("By time", "Distance + time") with an interval of 1 min or more, it drops to `kCLLocationAccuracyHundredMeters` between points and comes back 15 s before the next one is due (`RouteSampler`). Distance mode always asks for Best. |
| `distanceFilter` | the "Distance filter" setting, 5 m by default (5–200 m); none in "By time" |
| `activityType` | not set (`.other`) |
| Continuous updates | `startUpdatingLocation()` for the whole recording, moving or not |
| Visit monitoring | `startMonitoringVisits()` for the whole recording; visits (stays) come from here |
| Significant-change monitoring | `startMonitoringSignificantLocationChanges()` for the whole recording; relaunches the app if iOS ends it |
| Region monitoring | not used |
| Core Motion | not used. The app does not request Motion & Fitness. |

So while recording, a phone sitting on a desk all day kept a high-accuracy location session open
the whole time. The distance filter only limits how many points are saved, not how hard the
location hardware works.

## What "Save battery when still" does

A toggle in Settings › How Whereday listens › Fine-tune, **off by default**. When on, during a recording:

1. **Detecting a stay.** Every fix (at most ±100 m) is compared with the spot where the current stay
   began. If no fix moves more than 50 m from it (or more than its own uncertainty, for indoor drift)
   for **5 minutes**, the phone counts as still. A timer checks this, because a still phone with a
   distance filter reports nothing.
2. **Resting the GPS.**
   - With **Always** access, continuous updates stop (`stopUpdatingLocation`) and iOS monitors a
     100 m geofence around the spot instead. Visit and significant-change monitoring keep running.
     iOS may suspend the app meanwhile.
   - With **While Using** access, iOS can't monitor regions or restart updates from the background, so
     updates keep running at `kCLLocationAccuracyHundredMeters` (Wi-Fi and cell, no GPS) with a 100 m
     distance filter. This saves less.
3. **Waking up.** Any of these brings `kCLLocationAccuracyBest` continuous updates back, with the
   route settings as before:
   - leaving the geofence (`didExitRegion`, or `didDetermineState` = outside right after it is set up),
   - a fix more than 100 m from the spot and clear of its own uncertainty (a significant-change fix, a
     manual visit's location request, or a Wi-Fi fix in While Using mode),
   - a visit departure later than the start of the stay,
   - the geofence failing (`monitoringDidFailFor`), as a safety net.

   If the app was terminated while resting, the event relaunches it. A relaunch keeps resting when
   the geofence is still registered (the spot is saved in `UserDefaults`, key `stationaryAnchor.v1`);
   the event that caused it then wakes the GPS if the phone moved.
4. **Timeline.** Nothing new is invented. The stay is recorded as a visit by iOS visit monitoring, as
   before, and appears in Timeline and every export the same way. In distance mode a still phone
   saved no route points before either, so routes look the same. In the time-based modes, the
   regular points while standing still are not recorded during a rest. Diagnostics logs each change:
   "Still for 5 min · GPS resting…" and "Moving again · GPS back on after 2h 14m still · left the geofence".

No new permission is requested. Region monitoring uses the existing Always location access; Core
Motion is deliberately not used, so Motion & Fitness is not needed.

### Trade-offs

- iOS reports a geofence exit only once the phone is clearly outside the region, typically a few
  hundred metres and up to a few minutes after leaving. Significant-change fixes arrive about every
  500 m. The first part of a walk or drive after a long stay can therefore start late; the route
  draws a straight line from the stay to the first new point, as it does across any gap.
- GPS can't see underground. A phone in a subway with no fixes for 5 minutes counts as still; the
  geofence or a significant change wakes the GPS when it surfaces or changes cell.
- While the app is suspended, the "Stop after" timer can't fire. The check runs when the GPS wakes, a
  fix arrives or the app next launches; the recording then ends at its deadline (start + Stop after),
  and fixes arriving after the deadline are not saved.
- The Live Activity doesn't update while the GPS rests.

## Measuring battery impact

Not yet measured on a device. The simulator can't show GPS power, so record numbers on an iPhone and
add them to this table.

Procedure (same phone, charged, same place, Wi-Fi on, Low Power Mode off, no other navigation apps):

1. Record with the defaults ("By distance", 5 m) and the toggle **off**. Leave the phone still for 4 hours.
   Read Settings › Battery › Whereday (background activity and %), or run Xcode › Instruments ›
   Energy Log / the Location instrument (location sessions and accuracy over time).
2. Repeat with the toggle **on**. The Location trace should show the high-accuracy session ending
   about 5 minutes after the phone is put down and no continuous session after that; Diagnostics
   should show "GPS resting".
3. Walk away. Diagnostics should show "Moving again" and the route should continue; note the time and
   distance from the spot to the first new point.

| Run | Battery used, 4 h still | Location session while still | First point after leaving |
|---|---|---|---|
| Toggle off | _to measure_ | continuous, Best accuracy | immediate |
| Toggle on, Always | _to measure_ | none after ~5 min (geofence + visits + significant changes) | _to measure_ |
| Toggle on, While Using | _to measure_ | continuous, Wi-Fi/cell (±100 m), 100 m filter | _to measure_ |

## Support FAQ

**Does Whereday drain my battery when I'm not moving?**
With "Save battery when still" off, recording keeps high-accuracy location running all the time,
even when you're still. Turn it on in Settings › How Whereday listens: after 5 minutes in one place
the GPS rests until you leave.

**Will I lose data with it on?**
Stays are still recorded as visits, and recording carries on when you leave. The first point after a
long stay can come a minute or two late, or a few hundred metres from where you started. In the
"By time" modes, no points are added while you stay put.

**Do I need to allow anything new?**
No. It works best with Location set to **Always**. With **While Using**, it saves less because iOS
needs the location session kept open in the background.

**How do I check it's working?**
Settings › How Whereday listens shows "GPS resting · still since …" under the toggle, and
Diagnostics logs each rest and wake-up.

**What else uses battery?**
A small distance filter, the "By time" modes with short intervals, and the Live Activity. Larger
filters and longer intervals use less.
