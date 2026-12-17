- [Whereday](https://whereday.com/)
- [Guides](https://whereday.com/blog/)
- Export iPhone location history

Practical iPhone guides

# Export iPhone location history to GPX or CSV

Whether your iPhone location history can be a GPX or CSV file depends on where it lives. Here is each source, and the shortest route to a file.

By [Cody Bontecou](https://isolated.tech), Whereday’s developer · Reviewed December 16, 2026

## Short answer: can you export iPhone location history to GPX or CSV?

It depends on where the history lives. Apple documents no export for Significant Locations or Visited Places, so there is nothing to convert to GPX or CSV. Google Maps Timeline does export a JSON file, which you can convert to GPX locally. To have GPX or CSV from now on, record with an app that writes those formats, such as Whereday (formerly iso.me), an iPhone location journal that exports GPX, CSV and six other formats.

Nothing can rebuild history that was never recorded, or that Apple keeps without an export. The table below shows each source and the shortest route to a file.

In this guide
- [What can you export, by source?](https://whereday.com/blog/export-iphone-location-history/#sources-table)
- [Can you export Significant Locations or Visited Places?](https://whereday.com/blog/export-iphone-location-history/#apple-built-in)
- [Export Google Maps Timeline on iPhone and turn it into GPX](https://whereday.com/blog/export-iphone-location-history/#google-timeline)
- [Export from now on: GPX or CSV from Whereday](https://whereday.com/blog/export-iphone-location-history/#record-and-export)
- [GPX or CSV: which should you pick?](https://whereday.com/blog/export-iphone-location-history/#gpx-or-csv)
- [Already have a file in another format?](https://whereday.com/blog/export-iphone-location-history/#converting)
- [Common questions](https://whereday.com/blog/export-iphone-location-history/#faq)
- [Keep tomorrow’s history](https://whereday.com/blog/export-iphone-location-history/#start)

## What can you export, by source?

| Source | Export exists? | File you get | To GPX | To CSV | Our guide
| Significant Locations / Visited Places | Not documented by Apple ([Apple’s Visited Places guide](https://support.apple.com/guide/iphone/view-and-manage-visited-places-iph0c2597c4f/26/ios/26)) | None | No route | No route | [Significant Locations](https://whereday.com/blog/significant-locations-iphone/)
| Apple Maps history (Recents, Visited Places) | Not documented by Apple | None | No route | No route | [Apple Maps history](https://whereday.com/blog/apple-maps-history/)
| Google Maps Timeline on iPhone | Yes, Export Timeline data ([Google’s iPhone help](https://support.google.com/maps/answer/6258979?co=GENIE.Platform%3DiOS&hl=en)) | `location-history.json` | Convert locally with the [Timeline JSON inspector](https://whereday.com/tools/google-timeline-inspector/) | Open the GPX in the [GPX viewer](https://whereday.com/tools/gpx-viewer/), then download points as CSV | [Timeline on iPhone](https://whereday.com/blog/google-maps-timeline-iphone/)
| Find My | No history is kept, so nothing to export | None | No route | No route | [Find My](https://whereday.com/blog/find-my-location-history/)
| Life360 | No in-app export documented in the pages we checked | None | No route | No route | [Life360](https://whereday.com/blog/life360-location-history/)
| Apple Watch workout routes | Apple documents [viewing a route](https://support.apple.com/guide/watch/apd91635a9e6/watchos), not exporting one | None documented | No route | No route | [Apple Watch](https://whereday.com/blog/apple-watch-location-history/)
| Whereday (formerly iso.me) | Yes, eight formats ([export docs](https://whereday.com/docs/export-import/)) | GPX, CSV, JSON, Markdown, KML, GeoJSON, OwnTracks, Overland | Choose GPX | Choose CSV | [Record a route as GPX](https://whereday.com/blog/record-iphone-route-gpx/)

“No route” means we found no documented way, and we won’t invent one. Be careful with paid “recovery” tools that claim to extract Apple’s history: Apple documents no export for them to use.

[Download free for iPhone](https://apps.apple.com/app/id6761960794) and keep tomorrow’s history as GPX or CSV you own.

## Can you export Significant Locations or Visited Places?

No. Apple’s [Visited Places guide](https://support.apple.com/guide/iphone/view-and-manage-visited-places-iph0c2597c4f/26/ios/26) and its [Location Services and privacy article](https://support.apple.com/en-us/102515) describe viewing, filtering, removing and clearing these records. Neither describes a download, GPX or CSV file.

What you can do instead:

- For one day you need to remember: open Visited Places, filter by the date and write down the places by hand. A screenshot is a picture, not data.
- For the future: start recording now with an app that exports files (see [below](https://whereday.com/blog/export-iphone-location-history/#record-and-export)).

Details are in [Significant Locations and Visited Places](https://whereday.com/blog/significant-locations-iphone/) and [Apple Maps history](https://whereday.com/blog/apple-maps-history/).

## Export Google Maps Timeline on iPhone and turn it into GPX

If you used Google Maps Timeline, you can export it. Google’s [iPhone and iPad help](https://support.google.com/maps/answer/6258979?co=GENIE.Platform%3DiOS&hl=en) covers the steps; menus can change by version and region.

- In Google Maps on iPhone, open your profile picture or initial, then Settings → Location & Privacy → Export Timeline data.
- In the share sheet, choose Save to Files and save `location-history.json`. Keep an unchanged copy.
- Open the [Timeline JSON inspector](https://whereday.com/tools/google-timeline-inspector/) on the device or a computer, choose the file and review what it found.
- Choose Download supported records as GPX. Visit and activity endpoints become waypoints and paths become tracks. The file is processed in your browser, with no upload.
- For CSV, open that GPX in the [GPX viewer](https://whereday.com/tools/gpx-viewer/) and choose Download points as CSV: one row per point with usable coordinates.

The converter does not reconstruct missing travel or guarantee another app’s import. See [which Timeline JSON file you have](https://whereday.com/blog/google-timeline-json-formats/).

If you would rather keep the history in an app, Whereday imports this JSON from version 1.8, free, with a preview first. Follow the [Google Timeline import walkthrough](https://whereday.com/blog/import-google-timeline-iphone/).

## Export from now on: GPX or CSV from Whereday

Whereday (formerly iso.me) records visits and routes on your iPhone and exports them as files. Per the [export and import docs](https://whereday.com/docs/export-import/):

- Choose the data: visits, route points, outings or all of it.
- Choose the date range: all time, today, yesterday, last 7 or 30 days, this month or a custom range.
- Choose one or more formats: JSON, CSV, Markdown, GPX, KML, GeoJSON, OwnTracks or Overland. Each becomes its own file.
- Use Preview to check the result, then export to a folder you control or the share sheet.

In GPX, visits become waypoints and routes become tracks ([GPX 1.1 schema](https://www.topografix.com/GPX/1/1/)). You can also save one file per day, set up [automatic exports to a folder](https://whereday.com/docs/automatic-exports/), or run an export from the [Shortcuts action](https://whereday.com/docs/siri-shortcuts/). Records stay on your iPhone; see the [privacy and data reference](https://whereday.com/docs/privacy-data/).

Access: from version 1.8, new users need an eligible trial, subscription or Lifetime purchase to track. Existing users keep free tracking and prior purchase rights. Import and Export Preview are free. New users from 1.8 keep exports after tracking access ends; existing free users keep their previous export-unlock requirement.

Whereday records from the day you start. It can’t read or import Apple’s Significant Locations or Visited Places. Compare other options in [location history apps for iPhone](https://whereday.com/compare/location-history-apps-iphone/) and [GPS logger apps for iPhone](https://whereday.com/compare/gps-logger-apps-iphone/).

## GPX or CSV: which should you pick?

Pick GPX for maps and GPS tools: visits become waypoints and routes become tracks, with segments kept apart. Pick CSV for spreadsheets: one row per point, easy to sort and filter, but without the route structure. See the [GPX, KML, GeoJSON and CSV comparison](https://whereday.com/blog/gpx-kml-geojson-location-history/), and check any GPX with the [GPX check tutorial](https://whereday.com/blog/check-gpx-file/), which uses an invented five-point example.

## Already have a file in another format?

- [KML to GPX converter](https://whereday.com/tools/kml-to-gpx/) for Google Earth style files.
- [CSV to GPX converter](https://whereday.com/tools/csv-to-gpx/) for a spreadsheet of coordinates (and GPX back to CSV).
- [GeoJSON viewer](https://whereday.com/tools/geojson-viewer/), which can save points and lines as GPX or KML.
- [Merge GPX files](https://whereday.com/tools/merge-gpx/) to join one-file-per-day exports into a trip.

All of these run in your browser; your file is not uploaded.

## Common questions

### Does iCloud back up my location history so I can download it?

Apple says Visited Places are “end-to-end encrypted, can’t be read by Apple, and appear on all your synced devices” ([Apple’s guide](https://support.apple.com/guide/iphone/view-and-manage-visited-places-iph0c2597c4f/26/ios/26)). That describes sync between your devices. It documents no download.

### Can I get past years if I never recorded them?

No. An app can only save what it was recording. Check [where existing history lives](https://whereday.com/blog/view-location-history-iphone/), including Google Timeline if you used it.

### Is there a free way?

Yes for Google Timeline: export the JSON from Google Maps and use the free local inspector and GPX viewer. Whereday import and Export Preview are free; see the access note above for tracking and exports.

### Will Google Maps or Strava open the GPX?

For Google Maps, import the GPX into My Maps on a computer, as described in [open a GPX file in Google Maps](https://whereday.com/blog/gpx-to-google-maps/). We don’t make claims about Strava’s import; check Strava’s own help.

## Keep tomorrow’s history as GPX or CSV you own.

Record visits and routes on your iPhone and export them when you need a file.

[Download free for iPhone](https://apps.apple.com/app/id6761960794)

Reviewed December 16, 2026 against the linked Apple and Google help pages and the Whereday export and tool pages. Apple and Google menus can vary by version and region. Nothing here claims that another product has or lacks an export beyond what its linked documentation says.

## Read next

- [Understand Significant Locations](https://whereday.com/blog/significant-locations-iphone/)

What Apple keeps and why it has no export.

- [Convert Google Timeline JSON to GPX](https://whereday.com/tools/google-timeline-inspector/)

Check the file and download GPX, locally.

- [Record a route as GPX](https://whereday.com/blog/record-iphone-route-gpx/)

Record in Whereday and export points as GPX.

- [Compare GPX, CSV and other formats](https://whereday.com/blog/gpx-kml-geojson-location-history/)

Pick a format using the same invented trip.

- [Put the export on Google Maps](https://whereday.com/blog/gpx-to-google-maps/)

Import the GPX into My Maps on a computer, then view it on iPhone.

Source: https://whereday.com/blog/export-iphone-location-history/
