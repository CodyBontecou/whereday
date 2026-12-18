- [Whereday](https://whereday.com/)
- [Guides](https://whereday.com/blog/)
- Open a GPX file in Google Maps

Practical iPhone guides

# GPX to Google Maps: open it, view it on iPhone, get a GPX back

GPX and Google, both directions: the documented import route, what the iPhone app can do, Google Earth's GPX gap, and how to get a GPX back out.

By [Cody Bontecou](https://isolated.tech), Whereday’s developer · Reviewed December 17, 2026

In this guide
- [Can Google Maps open a GPX file?](https://whereday.com/blog/gpx-to-google-maps/#short-answer)
- [What you need](https://whereday.com/blog/gpx-to-google-maps/#before-you-start)
- [Import the GPX into My Maps](https://whereday.com/blog/gpx-to-google-maps/#import-steps)
- [See it in Google Maps on iPhone](https://whereday.com/blog/gpx-to-google-maps/#view-on-iphone)
- [Only have a phone?](https://whereday.com/blog/gpx-to-google-maps/#phone-only)
- [Navigate a GPX route?](https://whereday.com/blog/gpx-to-google-maps/#navigate)
- [Open a GPX in Google Earth](https://whereday.com/blog/gpx-to-google-maps/#google-earth)
- [Get a GPX out of Google](https://whereday.com/blog/gpx-to-google-maps/#gpx-from-google)
- [If the import fails or looks wrong](https://whereday.com/blog/gpx-to-google-maps/#troubleshooting)
- [View a GPX without uploading it](https://whereday.com/blog/gpx-to-google-maps/#private-alternative)
- [Put a day from your iPhone on Google Maps](https://whereday.com/blog/gpx-to-google-maps/#from-whereday)
- [Questions](https://whereday.com/blog/gpx-to-google-maps/#faq)

## Can Google Maps open a GPX file?

Yes, but only through Google My Maps on a computer. The Google Maps app has no “open GPX” button: you import the file into a My Maps map, and that map then shows in the Google Maps app on your iPhone. Google’s [import help](https://support.google.com/mymaps/answer/3024836) lists GPX among the supported file types.

A [GPX file](https://www.topografix.com/GPX/1/1/) is a text file of GPS points; see [what is a GPX file](https://whereday.com/blog/what-is-a-gpx-file/) if you are unsure what yours holds. This table answers the common questions, and each row links to Google’s own page.

GPX and Google, both directions
| Question | Answer | How | Google source
| View a GPX in Google Maps? | Yes | Import it into My Maps on a computer; it then shows in the Google Maps app. [Steps](https://whereday.com/blog/gpx-to-google-maps/#import-steps) | [Import map features](https://support.google.com/mymaps/answer/3024836), [View your My Maps](https://support.google.com/maps/answer/3045850)
| Import on the phone only? | Not documented | Google documents import on a computer, and says there is no standalone My Maps app on Android. [Options](https://whereday.com/blog/gpx-to-google-maps/#phone-only) | [My Maps on Android](https://support.google.com/mymaps/answer/10656656)
| Navigate a GPX route turn by turn? | Not documented | Google’s My Maps pages document viewing a map, not following an imported track. [Details](https://whereday.com/blog/gpx-to-google-maps/#navigate) | [View your My Maps](https://support.google.com/maps/answer/3045850)
| Open a GPX in Google Earth? | No | Earth does not import GPX; convert it to KML first. [Steps](https://whereday.com/blog/gpx-to-google-maps/#google-earth) | [Earth: Import data](https://developers.google.com/maps/documentation/earth/import-data)
| Get a GPX out of Google? | Not directly | Export a My Maps map to KML/KMZ, then convert it to GPX. [Steps](https://whereday.com/blog/gpx-to-google-maps/#gpx-from-google) | [Share, download, or print your map](https://support.google.com/mymaps/answer/3109452)

## What you need

- A Google account.
- The `.gpx` file on your computer or in Google Drive.
- A file within Google’s documented limits. [Google’s import help](https://support.google.com/mymaps/answer/3024836) lists these file types: CSV, TSV, KML, KMZ, GPX, XLSX, Google Sheets, and images from Drive or Google Photos.

Import limits from Google’s help
| Limit | Value
| Rows per import | 2,000
| KML or KMZ, unzipped | 5 MB
| Other file types | 40 MB
| Photos at a time | Up to 100

Google also notes that there is [no standalone My Maps app on Android](https://support.google.com/mymaps/answer/10656656), which is why this guide uses a computer.

## Import the GPX into My Maps (on a computer)

- On a computer, sign in to [Google My Maps](https://www.google.com/mymaps) with your Google account.
- Create a new map, or open an existing one.
- In the left panel, choose Add layer.
- Name the layer if you want to. Give each imported file its own layer so you can show, hide or delete one track without touching the others.
- In the new layer, choose Import.
- Upload the GPX file, or select it from Google Drive.

These steps follow Google’s [Import map features from a file](https://support.google.com/mymaps/answer/3024836). Button labels can change, so if one differs, use Google’s page as the reference. Once the import finishes, the track is a layer on your map.

## See it in the Google Maps app on iPhone

Open the Google Maps app on the iPhone signed in to the same Google account. Your My Maps appear under Saved → Maps, as described in Google’s [View your My Maps using Google Maps](https://support.google.com/maps/answer/3045850). The page has an iPhone and iPad tab; check it for the current wording of the labels on your version.

- Google Maps shows only your 5 most recent My Maps. An older map may not appear there, but it is still in My Maps on a computer.
- To edit a map, use My Maps on a computer. The Google Maps app is for viewing it.

## Only have a phone? What Google documents, and what to do instead

Google documents importing a file into My Maps on a computer. Its help also says [there is no standalone My Maps app on Android](https://support.google.com/mymaps/answer/10656656). Google doesn’t document importing a GPX from a phone browser, so this page doesn’t claim it works.

- Move the file to a computer. Send it to yourself by email, AirDrop or a cloud drive, then follow the [import steps](https://whereday.com/blog/gpx-to-google-maps/#import-steps).
- Just look at it. Open the [GPX viewer](https://whereday.com/tools/gpx-viewer/) in a phone browser. It runs locally, draws the route shape and reports point counts; the file is not uploaded. It does not show street maps.

## Can you navigate a GPX route in Google Maps?

Google doesn’t document it. Google’s My Maps pages, such as [View your My Maps using Google Maps](https://support.google.com/maps/answer/3045850), describe viewing a map, not following an imported track turn by turn. If you need to follow a track while moving, use a GPS app that is built to load GPX files and check its own help for how it handles them.

## Open a GPX in Google Earth: convert it to KML first

Google Earth does not import GPX directly. Google’s [Earth import docs](https://developers.google.com/maps/documentation/earth/import-data) say to convert GPX to KML, GeoJSON, CSV or Shapefile first. The [KML to GPX tool](https://whereday.com/tools/kml-to-gpx/) also converts GPX to KML, in your browser, without uploading the file.

- Convert the GPX to KML with the [converter](https://whereday.com/tools/kml-to-gpx/). (To look at the KML on a map first, without uploading it, use the [KML and KMZ viewer](https://whereday.com/tools/kml-viewer/).)
- Open Google Earth on the web and sign in.
- For a new project, click New, then Import file. In an existing project, click File → Import file.
- Choose Upload from device or Import from Drive, and select the KML.
- In the “How do you want to add this data?” dialog, choose Map features or Data layer, then click Import.

Google documents up to 10,000 features and 250,000 vertices per import as map features. It says larger files are retried automatically as a data layer.

## Get a GPX file out of Google Maps or My Maps

Google doesn’t document a GPX download in Google Maps. What Google documents is exporting a My Maps map to KML/KMZ, on the [Share, download, or print your map](https://support.google.com/mymaps/answer/3109452) page.

- On a computer, open the map in [My Maps](https://www.google.com/mymaps).
- Open the map’s menu and choose Export to KML/KMZ. Menu wording can change, so check Google’s page.
- Convert the file to GPX with the [KML to GPX tool](https://whereday.com/tools/kml-to-gpx/) or, for a KMZ, the [KMZ to GPX tool](https://whereday.com/tools/kmz-to-gpx/). Both run in your browser.

For Google Maps Timeline data, export the Timeline JSON and convert it with the [Timeline JSON inspector](https://whereday.com/tools/google-timeline-inspector/). [Google Maps Timeline: where the export lives](https://whereday.com/blog/google-maps-timeline/) explains where to find it. For a phone’s own history, see [export iPhone location history](https://whereday.com/blog/export-iphone-location-history/).

## If the import fails or the track looks wrong

- The file has more than 2,000 rows. That is Google’s documented limit per import. Split it with the [GPX editor](https://whereday.com/tools/gpx-editor/) (split by day), then import one file per layer. Google does not document how it handles points beyond this, so this page makes no claim about it.
- A KML or KMZ over 5 MB unzipped. Google documents 5 MB for unzipped KML/KMZ and 40 MB for other files. If your track is a KML or KMZ, [convert it to GPX](https://whereday.com/tools/kml-to-gpx/) in your browser and check the result against the limits.
- You have a KMZ. A KMZ is a zipped KML. Convert or unzip it first; the [KML to GPX tool](https://whereday.com/tools/kml-to-gpx/) reads KML.
- You have several files. To make one trip file, [merge the GPX files](https://whereday.com/tools/merge-gpx/). Or keep them separate, one layer each.
- You are not sure the file is valid. Open it in the [GPX viewer](https://whereday.com/tools/gpx-viewer/) and read [Check a GPX file before importing it](https://whereday.com/blog/check-gpx-file/) to see the point counts, segments and warnings.

## View a GPX without uploading it

If you only want to look at a track, you don’t need a Google account. The [Whereday GPX viewer](https://whereday.com/tools/gpx-viewer/) runs in your browser, draws the route shape, and reports point counts and dates. Your file is not uploaded. It can also save the points as CSV or GeoJSON; see [how GPX, KML, GeoJSON and CSV differ](https://whereday.com/blog/gpx-kml-geojson-location-history/). The viewer does not show street maps.

## Put a day from your iPhone on Google Maps

Record your days on your iPhone with Whereday, then export them whenever you want them on a map. The [export docs](https://whereday.com/docs/export-import/) list GPX (for GPS tools and route viewers; routes become tracks and visits become waypoints) and KML (for Google Earth and Earth-compatible viewers). You can choose a date range, and “One file per day” if you want daily files. The [route guide](https://whereday.com/blog/record-iphone-route-gpx/) has the full export steps; choose Points to get a path rather than pins.

Then follow the [import steps above](https://whereday.com/blog/gpx-to-google-maps/#import-steps) with the exported file. This is a synthetic example, not real data: a one-day export with 2 segments is one track in one file, so it imports as a single layer. If you exported one file per day for a week, you would have 7 files, and each would get its own layer, or you could [merge them](https://whereday.com/tools/merge-gpx/) first.

From version 1.8, new users need an eligible trial, subscription or Lifetime purchase to track. Existing users keep free tracking and prior purchase rights. Exported coordinates and times can reveal your movements, and a file you upload to Google follows Google’s privacy rules.

## Questions

### Can I import GPX in the Google Maps app on iPhone?

Google’s documented import steps are for My Maps on a computer. The iPhone app displays maps you have already made; see [the iPhone section](https://whereday.com/blog/gpx-to-google-maps/#view-on-iphone).

### Does My Maps accept KML?

Yes. Google lists KML and KMZ among the supported types, with a 5 MB limit for them unzipped.

### Why is only part of my track showing?

Check the file against the 2,000-row limit, and open it in the [GPX viewer](https://whereday.com/tools/gpx-viewer/) to confirm it holds the points you expect. Google does not document more than that, so the viewer is the way to tell a file problem from a display one.

### Can Google Maps generate a GPX file?

Google doesn’t document a GPX download in Google Maps. My Maps can export KML/KMZ, which you can [convert to GPX](https://whereday.com/blog/gpx-to-google-maps/#gpx-from-google).

### Does Google Earth open GPX?

No. Google’s [Earth docs](https://developers.google.com/maps/documentation/earth/import-data) say to convert GPX to KML, GeoJSON, CSV or Shapefile first; see [the Earth steps](https://whereday.com/blog/gpx-to-google-maps/#google-earth).

### Why can’t I see my map on the phone?

Google Maps shows your 5 most recent My Maps, under the same Google account you used on the computer.

## Record your days.
Put them on a map.

Record your days and routes on your iPhone, then export GPX or KML for My Maps or Google Earth.

[Download free for iPhone](https://apps.apple.com/app/id6761960794)

## Read next

- [View it without uploading](https://whereday.com/tools/gpx-viewer/)

See the route, point counts and dates locally in your browser.

- [Combine several files first](https://whereday.com/tools/merge-gpx/)

Merge daily GPX files into one trip file.

- [Record and export your own route](https://whereday.com/blog/record-iphone-route-gpx/)

Record in Whereday and export Points as GPX.

- [Need KML for Google Earth?](https://whereday.com/tools/kml-to-gpx/)

Convert GPX to KML in your browser, or KML back to GPX.

Source: https://whereday.com/blog/gpx-to-google-maps/
