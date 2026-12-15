- [Whereday](https://whereday.com/)
- [Guides](https://whereday.com/blog/)
- Export location history

Practical iPhone guides

# How to export your iPhone location history to GPX or CSV

Which iPhone sources can be exported and which can’t, how to turn Google’s JSON into GPX or CSV without uploading it, and how to record history you can export.

By [Cody Bontecou](https://isolated.tech), Whereday’s developer · Reviewed December 15, 2026

## Short answer: can you export iPhone location history to GPX or CSV?

The iPhone itself can’t export its location history: Apple documents no export for Significant Locations or for Apple Maps Visited Places. You can export Google Maps Timeline as JSON (`location-history.json`) if it was on, then convert that file to GPX or CSV in your browser without uploading it. For history from now on, use an app that records and exports GPX or CSV directly, such as Whereday, which records visits and routes on your iPhone and exports GPX, CSV, GeoJSON, KML, JSON and Markdown.

Access. From version 1.8, new Whereday users need an eligible trial, subscription or Lifetime purchase to track. Existing users keep free tracking and prior purchase rights.

In this guide
- [What you can and can’t export](https://whereday.com/blog/export-iphone-location-history/#sources)
- [Why Apple has no export file](https://whereday.com/blog/export-iphone-location-history/#apple)
- [Export Google Maps Timeline from iPhone](https://whereday.com/blog/export-iphone-location-history/#google-export)
- [Convert the JSON to GPX without uploading it](https://whereday.com/blog/export-iphone-location-history/#to-gpx)
- [Turn the GPX into a CSV](https://whereday.com/blog/export-iphone-location-history/#to-csv)
- [Worked example with invented data](https://whereday.com/blog/export-iphone-location-history/#example)
- [Record history you can export](https://whereday.com/blog/export-iphone-location-history/#going-forward)
- [GPX, CSV, KML or GeoJSON?](https://whereday.com/blog/export-iphone-location-history/#which-format)
- [Common questions](https://whereday.com/blog/export-iphone-location-history/#faq)

## What iPhone location history can you export, and as what file?

Source by source: can you get a file?
| Source | Can you export it? | File | Steps | Convert to GPX or CSV
| Significant Locations (Settings) | No. [Apple says](https://support.apple.com/en-us/102515) they are kept on the device and are private. It documents no export. | None | See [Can you export Significant Locations?](https://whereday.com/blog/significant-locations-iphone/#export) | Nothing to convert
| Apple Maps Visited Places | No. Apple’s [iPhone User Guide](https://support.apple.com/guide/iphone/view-and-manage-visited-places-iph0c2597c4f/26/ios/26) describes viewing and managing visits, with no export. | None | See [Apple Maps history](https://whereday.com/blog/apple-maps-history/) | Nothing to convert
| Google Maps Timeline (on the device) | Yes, per [Google Maps Help](https://support.google.com/maps/answer/6258979?co=GENIE.Platform%3DiOS&hl=en) | `location-history.json` | [Export steps below](https://whereday.com/blog/export-iphone-location-history/#google-export) | GPX with the [Timeline inspector](https://whereday.com/tools/google-timeline-inspector/), then CSV from the GPX ([below](https://whereday.com/blog/export-iphone-location-history/#to-gpx))
| A recording app such as Whereday | Yes, for history recorded after you install it | GPX, CSV, GeoJSON, KML, JSON, Markdown ([export reference](https://whereday.com/docs/export-import/)) | [Record and export](https://whereday.com/blog/export-iphone-location-history/#going-forward) | Exports GPX or CSV directly
| Find My | No history to export: it shows a current or last known location | None | See [Find My location history](https://whereday.com/blog/find-my-location-history/) | Nothing to convert

Nothing recovers days that were never recorded, and converting a file doesn’t fill gaps in it.

## Why can’t you export Significant Locations or Visited Places?

Apple’s [Location Services & Privacy](https://support.apple.com/en-us/102515) page describes Significant Locations as private and kept on your device, and the iOS 26 guide for [Visited Places in Maps](https://support.apple.com/guide/iphone/view-and-manage-visited-places-iph0c2597c4f/26/ios/26) covers viewing, filtering and clearing. Neither documents a download. We make no claim of an export Apple doesn’t describe. For where each setting lives and what to do instead, read [Can you export Significant Locations or Visited Places?](https://whereday.com/blog/significant-locations-iphone/#export)

Apple pages as used in our [Significant Locations guide](https://whereday.com/blog/significant-locations-iphone/), checked November 25, 2026.

## How do you export Google Maps Timeline from iPhone?

- In Google Maps, tap your profile picture or initial.
- Go to Settings → Location & Privacy → Export Timeline data.
- Choose Save to Files. The file is named `location-history.json`.

Timeline now lives on the device rather than in your Google account, so the export has to happen on the phone that recorded it. If Timeline was off, or older days were removed by auto-delete, they aren’t in the file. See [Google Maps Timeline on iPhone](https://whereday.com/blog/google-maps-timeline-iphone/#export) for backup and auto-delete details. Keep an unchanged original and work on copies.

Steps follow [Google Maps Help: Manage your Timeline (iOS)](https://support.google.com/maps/answer/6258979?co=GENIE.Platform%3DiOS&hl=en), last checked November 21, 2026. Google can change labels during rollouts.

## How do you convert Timeline JSON to GPX without uploading it?

A whole location history is sensitive, so avoid converters that upload it. Whereday’s [Timeline inspector](https://whereday.com/tools/google-timeline-inspector/) runs in your browser and uploads nothing. If you use any other converter, read its privacy policy first.

- Open the [Timeline inspector](https://whereday.com/tools/google-timeline-inspector/#inspect-json) and choose your extracted JSON file.
- Read the detected shape, counts and findings. See [which Timeline JSON file you have](https://whereday.com/blog/google-timeline-json-formats/) if it isn’t recognized.
- Choose Download supported records as GPX.
- Tracks: raw location records and explicitly timed path points become track points.
- Waypoints: visits and activity endpoints become waypoints. Two endpoints are not evidence of the route between them.
- Skipped: unsupported records and unusable coordinates or times. Place names, addresses and activity labels aren’t copied (a visit waypoint is simply named “Visit, source entry N”).

The inspector outputs GPX only, not CSV. Check the file in the [GPX viewer](https://whereday.com/tools/gpx-viewer/) (see [how to check a GPX file](https://whereday.com/blog/check-gpx-file/)). Input is limited to 10 MiB.

## How do you turn the GPX into a CSV for a spreadsheet?

Open the GPX in the [GPX viewer](https://whereday.com/tools/gpx-viewer/) and choose Download points as CSV, or add it to the [CSV and GPX converter](https://whereday.com/tools/csv-to-gpx/), which goes GPX to CSV as well as CSV to GPX. Both run in the browser. The columns are:

`kind, group, point, latitude, longitude, time_utc, elevation_m, name, original_time`

The CSV is a flat point table, not a lossless conversion: metadata and extensions aren’t included, and text that a spreadsheet could read as a formula gets a leading apostrophe. Got KML instead? Use [KML to CSV](https://whereday.com/tools/kml-to-csv/).

## What does the conversion keep? A worked example with invented data

This is synthetic, invented data, not anyone’s trip: [synthetic-google-semantic.json](https://whereday.com/samples/synthetic-google-semantic.json) has a visit, an activity segment with one timed path point and one untimed point, and an unknown record. Dates are January 1, 2000.

JSON to GPX to CSV, with counts
| Step | What you have | What survives | What doesn’t
| 1. Timeline JSON | 1 visit (“Invented stop”), 1 activity segment, 1 timed path point, 1 untimed point, 1 unknown record | Everything, in Google’s structure | —
| 2. GPX from the inspector ([file](https://whereday.com/samples/synthetic-google-semantic-converted.gpx)) | 3 waypoints (1 visit, 2 activity endpoints) and 1 track point in 1 segment | Coordinates, times, visit end time in a description | The place name, the untimed point and the unknown record
| 3. CSV from the GPX viewer | 4 rows: 1 `track`, 3 `waypoint` | Kind, group, latitude, longitude, UTC time, waypoint name | The visit-end description and activity type; the CSV has no column for them

The CSV rows (invented data):

```
kind,group,point,latitude,longitude,time_utc,elevation_m,name,original_time
"track",1,1,0.001,10.001,"2000-01-01T12:15:00.000Z",,"","2000-01-01T12:15:00.000Z"
"waypoint",2,1,0,10,"2000-01-01T12:00:00.000Z",,"Visit, source entry 1","2000-01-01T12:00:00.000Z"
"waypoint",3,1,0,10,"2000-01-01T12:10:00.000Z",,"Activity endpoint, source entry 2","2000-01-01T12:10:00.000Z"
"waypoint",4,1,0.002,10.002,"2000-01-01T12:20:00.000Z",,"Activity endpoint, source entry 2","2000-01-01T12:20:00.000Z"
```

We ran the sample GPX through the same CSV code the GPX viewer uses to get these rows. Compare with the tools yourself: the inspector offers a Semantic Timeline example, and the viewer opens any GPX. Place names and activity types don’t become CSV columns unless the tool writes them.

## How do you record history you can export any time?

Whereday records visits and GPS routes on your iPhone (and Apple Watch), keeps them on the device, and needs no Whereday account. In Export you choose the data type, one or more formats (GPX, CSV, GeoJSON, KML, JSON, Markdown and more), a date range, and a single file or one file per day. [Automatic exports](https://whereday.com/docs/automatic-exports/) can write scheduled copies to a folder you pick, subject to iOS background limits. See the [export reference](https://whereday.com/docs/export-import/), [tracking](https://whereday.com/docs/tracking/) and [privacy and data](https://whereday.com/docs/privacy-data/).

Limits. Whereday records from install onward. It doesn’t read Significant Locations or Apple Maps Visited Places, and it can’t reconstruct days that were never recorded. From version 1.8, new users need an eligible trial, subscription or Lifetime purchase to track. Existing users keep free tracking and prior purchase rights.

![Whereday map home with an invented day’s route](https://whereday.com/screenshots/map-home.png)

[Download free for iPhone](https://apps.apple.com/app/id6761960794)

Whereday records the iPhone it is installed on, for its owner. Compare options in [location history apps for iPhone](https://whereday.com/compare/location-history-apps-iphone/) and [GPS logger apps for iPhone](https://whereday.com/compare/gps-logger-apps-iphone/); to keep copies, see [back up your iPhone location history](https://whereday.com/blog/back-up-iphone-location-history/).

## Should you use GPX, CSV, KML or GeoJSON?

Use GPX for maps and route viewers, CSV for a spreadsheet, KML for Google Earth-style tools and GeoJSON for GIS and web maps. CSV is a flat table of points; GPX keeps tracks and waypoints separate. [Compare all four with the same invented trip.](https://whereday.com/blog/gpx-kml-geojson-location-history/)

## Common questions about exporting iPhone location history

### Can I export Significant Locations?

No. Apple documents no export. See [the Significant Locations guide](https://whereday.com/blog/significant-locations-iphone/#export).

### Can I get history from before I installed an app?

Only from a source that was already recording, such as Google Maps Timeline if it was on. A new app records from install onward.

### Does converting upload my data?

Not with the [Timeline inspector](https://whereday.com/tools/google-timeline-inspector/), [GPX viewer](https://whereday.com/tools/gpx-viewer/) or [CSV and GPX converter](https://whereday.com/tools/csv-to-gpx/): files are read in your browser. Check the privacy policy of any other converter before uploading.

### Can I open the CSV in Excel or Numbers?

It is a plain CSV file with the columns listed above. We haven’t tested it in specific spreadsheet apps, so check the first rows after opening.

### Is an iTunes or Finder backup a way to get my location history?

Apple documents backups as a way to restore a device, not to export location history, and we don’t describe third-party backup extractors. See [what a location history backup can and can’t keep](https://whereday.com/blog/back-up-iphone-location-history/).

## Start a history you can export

Convert what Google kept with local tools, and record the rest with an app that gives you the file. Whereday records the iPhone it is installed on, for its owner.

[Download free for iPhone](https://apps.apple.com/app/id6761960794)

Source: https://whereday.com/blog/export-iphone-location-history/
