- [Whereday](https://whereday.com/)
- [Tools](https://whereday.com/tools/)
- KML viewer

iPhone location journals

# View a KML or KMZ file on a world map

See a KML or KMZ on a world map, in your browser, nothing uploaded: placemarks, paths and polygons over country borders, plus a plain list of what the viewer does not draw.

By [Cody Bontecou](https://isolated.tech), Whereday’s developer · Reviewed December 18, 2026

## Choose a KML or KMZ file. It is opened on this device.

To view a KML file, choose it here and see its placemarks, paths, polygons and timed tracks over country borders on a world map, with a plain list of what this viewer does not draw. No account, upload or analytics. The file is read with your browser’s [File API](https://developer.mozilla.org/en-US/docs/Web/API/File_API) and never leaves the page.

JavaScript is needed to open files in your browser. The explanations and sample downloads below work without it.

Choose a KML or KMZ file or drop it here · one file, up to 10 MiB and 50,000 coordinates

Try a synthetic exampleTry the synthetic KMZTry the stored-method KMZClear

Choose a file, or try one of the synthetic examples first.

### File

Zoom inZoom outFit to file

### Folders and placemarks

Names and descriptions are shown as plain text. Markup inside a description is never rendered.

### Placemark table

Coordinates are longitude,latitude[,altitude], as in KML. Times are UTC and come only from gx:Track.

| Name | Type | Coordinates | First → last time | Bounding box (west,south to east,north)

### Skipped

Elements found in the file that this viewer does not draw.

### Other files inside the KMZ

### Next steps

[Convert this to GPX](https://whereday.com/tools/kml-to-gpx/) · [Convert this KMZ to GPX](https://whereday.com/tools/kmz-to-gpx/) · [Check a GPX file](https://whereday.com/tools/gpx-viewer/)

On this page
- [KML vs KMZ](https://whereday.com/tools/kml-viewer/#what-is-kml)
- [How to open one](https://whereday.com/tools/kml-viewer/#how-to-open-kml)
- [KMZ on iPhone](https://whereday.com/tools/kml-viewer/#open-kmz-iphone)
- [What it shows](https://whereday.com/tools/kml-viewer/#what-it-shows)
- [Synthetic examples](https://whereday.com/tools/kml-viewer/#example)
- [Limits](https://whereday.com/tools/kml-viewer/#limits)
- [Privacy](https://whereday.com/tools/kml-viewer/#privacy)
- [Make your own](https://whereday.com/tools/kml-viewer/#make-your-own)
- [Sources](https://whereday.com/tools/kml-viewer/#sources)

## What is a KML file, and what is a KMZ?

KML (Keyhole Markup Language) is an XML format for places and shapes: placemarks, lines, polygons and folders that organise them. It is an [OGC standard](https://www.ogc.org/standard/kml/), and Google’s [KML reference](https://developers.google.com/kml/documentation/kmlreference) documents Google Earth’s extensions, such as `gx:Track`, which pairs each position with a time. Coordinates are written `longitude,latitude[,altitude]` in WGS84, so longitude comes first.

A KMZ is a KML file inside a ZIP archive, usually together with images or other files it refers to. Per Google’s [KMZ guide](https://developers.google.com/kml/documentation/kmzarchives), the main file is `doc.kml`; if there is none, the first `.kml` at the top level is used. This viewer follows the same rule. For the differences between KML, GPX, GeoJSON and CSV, see [which format to choose](https://whereday.com/blog/gpx-kml-geojson-location-history/).

## How to open a KML or KMZ file

### How can I view a KML file?

Choose it in the tool above: it is drawn over country borders in your browser and nothing is uploaded. You can also open it in Google Earth (web or desktop); check [Google Earth Help](https://support.google.com/earth/) for the current import steps, which we have not listed here. Or import it into a map in [Google My Maps](https://support.google.com/mymaps/answer/3024836), whose import help lists KML and KMZ among the supported file types.

### Can I open a KML file with Google Maps?

Google’s [My Maps import help](https://support.google.com/mymaps/answer/3024836) covers importing KML and KMZ files into a My Maps map. It does not describe opening them in the regular Google Maps app, so we do not claim that works. For a GPX file, see [how to open a GPX file in Google Maps](https://whereday.com/blog/gpx-to-google-maps/).

### Can I open a KML file in Excel?

Not directly as a table: KML is XML for places and shapes. To get the placemarks into a spreadsheet, turn them into a CSV with the [KML to CSV converter](https://whereday.com/tools/kml-to-csv/), then open the CSV in Excel or another spreadsheet program.

### What program opens a KML file?

Google Earth is the app KML was made for (see [Google Earth Help](https://support.google.com/earth/)). GIS programs such as QGIS are another route: the [QGIS supported data formats page](https://docs.qgis.org/latest/en/docs/user_manual/managing_data_source/supported_data.html) says its vector support is provided by the GDAL vector drivers, so check that page and GDAL’s KML driver for your file. Browser viewers like this one also work, and this one needs no install.

We have not compared the results with Google Earth, and this viewer does not claim to match it.

## Opening a KMZ on iPhone

We have not tested this page in Safari on an iPhone, so we give no iPhone steps here. The page uses only your browser’s file picker and its built-in unzip support ([DecompressionStream](https://developer.mozilla.org/en-US/docs/Web/API/DecompressionStream)); if your browser lacks it, the page says so. A computer is the tested route: open the KMZ in desktop Safari or Chrome.

## What it shows, and what it skips

| KML element | In this viewer
| `Point` | Counted, listed and drawn as a dot over the country borders
| `LineString`, stand-alone `LinearRing` | Counted, listed and drawn as a line or outline
| `Polygon` (outer and inner rings) | Counted, listed and outlined; holes are dashed. Not filled
| `MultiGeometry` | Counted; each part inside is read and drawn
| `gx:Track`, `gx:MultiTrack` | Counted and drawn as lines; `<when>` times shown in UTC
| `Folder`, `Document` | Shown as a tree with names and descriptions, as text
| `NetworkLink`, `GroundOverlay`, `PhotoOverlay`, `ScreenOverlay`, `Model`, `Region` | Not drawn or followed; counted in the Skipped panel
| `Style`, `StyleMap`, `Icon`, `TimeStamp`, `TimeSpan`, `ExtendedData`, `gx:Tour` | Ignored; counted in the Skipped panel

Behind the file’s shapes it draws country borders from Natural Earth (1:50m Admin 0, version 5.1.2, [public domain](https://www.naturalearthdata.com/about/terms-of-use/)), simplified. That is a border outline, not a street map: there are no roads, terrain, place names or satellite imagery. Zoom in or out with the buttons, the mouse wheel, or drag to pan. The same border data draws the [visited countries map](https://whereday.com/tools/visited-countries-map/).

For a KMZ, other files inside the archive are listed by name and size and are not drawn.

## Synthetic examples

These files are invented, near 0° N 10° E, and are not anyone’s recording. [synthetic-kml-viewer.kml](https://whereday.com/samples/synthetic-kml-viewer.kml) has 1 folder, 2 Points, 1 LineString, 1 Polygon with 1 inner ring and 1 `gx:Track` of 5 timed positions. [synthetic-kml-viewer.kmz](https://whereday.com/samples/synthetic-kml-viewer.kmz) (deflate) and [synthetic-kml-viewer-stored.kmz](https://whereday.com/samples/synthetic-kml-viewer-stored.kmz) (stored) hold the same `doc.kml` plus a one-pixel image, which is listed but not drawn. The buttons above load them.

## Limits

- One file, up to 10 MiB (and 10 MiB once unzipped) and 50,000 coordinates, in line with the other tools here.
- KMZ: stored and deflate entries only. Encrypted, ZIP64, split and other-compression archives give an error. Only one KML is opened, `doc.kml` or else the first top-level `.kml`.
- No styles or icons are rendered, and no overlays, 3D models or tours.
- No network links are followed; this page makes no network requests.
- Simple projection. KML is WGS84 longitude, latitude, and values outside ±180 and ±90 are skipped. The plot is equirectangular, with the east–west scale corrected by the cosine of the latitude at the centre of the view, so distances and shapes are only approximate, especially far from the centre or at world scale. Shapes that cross the 180° meridian are not handled.
- Borders only, no street map. The backdrop is simplified country outlines: no roads, terrain, labels or satellite imagery, and borders are shown as Natural Earth draws them.
- Altitude is shown as written; altitude modes are not interpreted.
- Files with a DOCTYPE or entity declaration are refused.

## Privacy: your file stays in the browser

Unzipping, parsing and plotting all happen in this page. Its content security policy blocks network connections, the page loads no analytics, no map tiles and no map or font services, and descriptions are inserted as text, not HTML. The country borders are data in the page’s own scripts (loaded after you open a file), not fetched from a map server. The web server sees an ordinary request for the page and its scripts, not your file. Following a link leaves this page. Clear removes the result from the page and never changes your original file.

## Make your own KML of where you’ve been

Whereday records your visits and routes on iPhone and exports KML, GPX, GeoJSON, CSV and more. Convert a file with the [KML ⇄ GPX converter](https://whereday.com/tools/kml-to-gpx/) or the [KML to CSV converter](https://whereday.com/tools/kml-to-csv/), check a GPX in the [GPX viewer](https://whereday.com/tools/gpx-viewer/), read [what a GPX file is](https://whereday.com/blog/what-is-a-gpx-file/), or browse all the [location file tools](https://whereday.com/tools/).

## Make your own KML of where you’ve been.

Whereday keeps your location history on your iPhone and exports it in the format you need.

[Download free for iPhone](https://apps.apple.com/app/id6761960794) [Get it on Google Play](https://play.google.com/store/apps/details?id=com.bontecou.whereday)

## Sources

- [OGC KML 2.2 standard](https://www.ogc.org/standard/kml/)
- [Google KML reference](https://developers.google.com/kml/documentation/kmlreference), including [gx:Track](https://developers.google.com/kml/documentation/kmlreference#gxtrack)
- [Google: KMZ files](https://developers.google.com/kml/documentation/kmzarchives) (doc.kml and the first root .kml)
- [MDN: DecompressionStream](https://developer.mozilla.org/en-US/docs/Web/API/DecompressionStream) (deflate-raw)
- [PKWARE ZIP APPNOTE](https://pkware.cachefly.net/webdocs/casestudies/APPNOTE.TXT) (local and central directory headers)
- [Natural Earth terms of use](https://www.naturalearthdata.com/about/terms-of-use/) (public domain)
- [QGIS: supported data formats](https://docs.qgis.org/latest/en/docs/user_manual/managing_data_source/supported_data.html)
- [My Maps: import places](https://support.google.com/mymaps/answer/3024836)
- [Google Earth Help](https://support.google.com/earth/) and [My Maps Help](https://support.google.com/mymaps/)

## Read next

- [Convert this to GPX](https://whereday.com/tools/kml-to-gpx/)

Turn KML into GPX locally, keeping gx:Track times.

- [Convert this KMZ to GPX](https://whereday.com/tools/kmz-to-gpx/)

Unzip a KMZ in your browser and convert it, or turn a GPX into a KMZ.

- [Check a GPX file](https://whereday.com/tools/gpx-viewer/)

View a GPX route, points and timestamps without uploading it.

- [Choose between GPX, KML, GeoJSON and CSV](https://whereday.com/blog/gpx-kml-geojson-location-history/)

See what each format keeps, with the same invented trip.

- [Open a GeoJSON file](https://whereday.com/tools/geojson-viewer/)

View a GeoJSON file locally and save points and lines as GPX or KML.

Source: https://whereday.com/tools/kml-viewer/
