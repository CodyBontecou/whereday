#!/usr/bin/env python3
"""Render articles and comparisons as static, crawlable HTML."""
from html import escape
from datetime import date
import json
from pathlib import Path

MARKETING = Path(__file__).resolve().parent.parent
PUBLIC = MARKETING / "public"
BASE = "https://whereday.com"
APP = "https://apps.apple.com/app/id6761960794"
REVIEWED = "2026-10-26"
PAGES = [
    {
        "path": "/integrations/",
        "section": "Integrations", "section_path": "/integrations/",
        "title": "Use Your Whereday Location History in Other Tools",
        "headline": "Use your location records in another tool",
        "description": "Choose a checked workflow for Whereday records: Markdown notes in Obsidian or optional Overland webhook batches to a Dawarich receiver.",
        "lede": "Choose where your records go, check the result, and keep the original journal. File handoff and live delivery have different requirements.",
        "source": "integrations.html",
    },
    {
        "path": "/integrations/dawarich/",
        "section": "Integrations", "section_path": "/integrations/", "breadcrumb": "Dawarich",
        "type": "BlogPosting",
        "title": "Send iPhone Location Points to Dawarich — Whereday",
        "headline": "Send Whereday location points to Dawarich",
        "description": "Configure Whereday’s Overland webhook for Dawarich, check authentication and saved points, and understand why Test Connection does not prove storage.",
        "lede": "Pair the Overland payload with Dawarich’s batch endpoint, then verify the points at the destination. Webhooks are optional and off by default; access follows Whereday’s export rules for new and existing users.",
        "image": "/screenshots/dawarich-synthetic-points.png",
        "image_alt": "Dawarich 1.18.0 displaying three invented points sent by Whereday’s native webhook code",
        "source": "dawarich.html",
    },
    {
        "path": "/blog/track-days-in-country-iphone/",
        "section": "Guides", "section_path": "/blog/", "breadcrumb": "Country days",
        "type": "BlogPosting",
        "title": "Track Days Spent in Each Country on iPhone — Whereday",
        "headline": "How to track days spent in each country on iPhone",
        "description": "Track country dates from visits, GPS points, and manual stays in Whereday. Inspect a checked CSV example for travel days, timezones, overlaps, and gaps.",
        "lede": "Review country totals and the dates behind them, add missing stays, and keep a personal record without a Whereday account.",
        "source": "track-days-in-country-iphone.html",
    },
    {
        "path": "/compare/",
        "eyebrow": "Location journals for iPhone and Android",
        "title": "Compare Location Journals for iPhone and Android — Whereday",
        "headline": "Choose how you keep your location history.",
        "description": "Compare Whereday with Google Timeline and other location history apps on iPhone and Android: accounts, recording, backups, exports, and the limits of moving an existing archive.",
        "lede": "Understand the account, recording, backup, and export choices before changing the way you keep your own visits and routes.",
        "content": '<section class="card"><h2><a href="/compare/location-history-apps-android/">Location history apps for Android</a></h2><p>Google Maps Timeline, Whereday, Dawarich, OwnTracks, GPSLogger and BasicAirData GPS Logger, sorted by need: a private journal, your own server or a plain GPX file.</p><a href="/compare/location-history-apps-android/">Compare Android apps</a></section><section class="card"><h2><a href="/compare/travel-tracker-apps/">Travel tracker apps for iPhone</a></h2><p>Polarsteps, FindPenguins, Visited, been, Countries Been, Skratch, Arc Timeline 4 and Whereday, sorted by job: trip routes, tick-off maps, day counts or always-on history.</p><a href="/compare/travel-tracker-apps/">Compare travel tracker apps</a></section><section class="card"><h2><a href="/compare/gps-logger-apps-iphone/">GPS logger apps for iPhone</a></h2><p>myTracks, Open GPX Tracker, Geo Tracker, GPS Logger Plus, Simple Logger, WayLog, SensorLog, Arc Timeline 4 and Whereday, compared on background recording, Apple Watch, GPX export and free tiers.</p><a href="/compare/gps-logger-apps-iphone/">Compare GPS logger apps</a></section><section class="card"><h2><a href="/compare/location-history-apps-iphone/">Location history apps for iPhone</a></h2><p>Apple’s built-in features, Whereday, Arc Timeline 4, Google Maps Timeline, self-hosted Dawarich and family sharing apps, compared on routes, storage, exports and what you can see if you stop paying.</p><a href="/compare/location-history-apps-iphone/">Compare location history apps</a></section><section class="card"><h2><a href="/compare/google-timeline-alternatives-iphone/">Google Maps Timeline alternatives for iPhone</a></h2><p>Whereday, Arc Timeline 4, Dawarich and newer iPhone diary apps, compared on which Google export each can read, visits and routes, day view and storage.</p><a href="/compare/google-timeline-alternatives-iphone/">Compare Timeline alternatives</a></section><section class="card"><h2><a href="/compare/days-in-country-tracker-apps/">Apps that track days in each country</a></h2><p>Whereday, Country Days Tracker apps, TaxBird, Domicile365, Monaeo, Flamingo and TrackingDays, compared by job: travel and visa counts, US state residency, team compliance, and exportable dates.</p><a href="/compare/days-in-country-tracker-apps/">Compare day-counting apps</a></section><section class="card"><h2><a href="/compare/travel-journal-apps-iphone/">Travel journal apps for iPhone</a></h2><p>Polarsteps, FindPenguins, Journi, Day One, Apple Journal and Whereday, compared on automatic recording, where the journal lives, export formats and price.</p><a href="/compare/travel-journal-apps-iphone/">Compare travel journal apps</a></section><section class="card"><h2><a href="/compare/countries-visited-apps/">Countries visited apps compared</a></h2><p>Visited, been, Countries Been, Skratch, visitedplaces.com, Polarsteps and Whereday, sorted by how the list is made: ticked off by hand or recorded with dates.</p><a href="/compare/countries-visited-apps/">Compare countries visited apps</a></section><section class="card"><h2><a href="/compare/arc-timeline-alternatives/">Arc Timeline alternatives for iPhone</a></h2><p>Whereday, Dawarich, Google Timeline and GPS loggers, sorted by why you are leaving Arc Timeline: exports, Google import, Apple Watch, your own server or price.</p><a href="/compare/arc-timeline-alternatives/">Compare Arc Timeline alternatives</a></section><section class="card"><h2><a href="/compare/polarsteps-alternatives/">Polarsteps alternatives for iPhone</a></h2><p>FindPenguins, Journi, Day One, Apple Journal, Visited, Wanderlog and Whereday, sorted by why you are leaving Polarsteps: privacy, file export, writing, a country map or planning.</p><a href="/compare/polarsteps-alternatives/">Compare Polarsteps alternatives</a></section><section class="card"><h2><a href="/compare/google-maps-timeline/">Whereday and Google Timeline</a></h2><p>A comparison of recording controls, device storage, backup, export formats, and payment. Learn where each fits and why your existing Google archive needs to be kept separately.</p><a href="/compare/google-maps-timeline/">Read the Google Timeline comparison</a></section><section><h2>Moving an existing Google archive?</h2><p>Choose the <a href="/blog/import-google-timeline-iphone/">Google Timeline import walkthrough</a> if you already have a supported JSON file and want its visits and timed points in Whereday. Version 1.8 previews new records, approximate duplicates, and skipped entries before saving. Keep your original archive: importing selected records does not reproduce every Google activity or replace Google’s device-transfer backup.</p><p>For records already in Whereday, use the <a href="/blog/back-up-iphone-location-history/">backup and restore guide</a>. A GPX route for a viewer and a restorable journal copy are different outputs.</p></section><section><h2>New to recording your own history?</h2><p>Start with <a href="/blog/private-location-journal-iphone/">the private location journal guide</a>, or check <a href="/docs/export-import/">which files Whereday can export and restore</a>.</p></section>',
    },
    {
        "path": "/compare/google-maps-timeline/",
        "title": "Google Timeline Alternative for iPhone: Whereday Compared",
        "headline": "Whereday and Google Timeline on iPhone",
        "description": "Compare Whereday and Google Timeline for iPhone: accounts, local history, encrypted backup, GPX and CSV exports, pricing, and import limitations.",
        "lede": "Choose a location journal by the way you record, review, and keep a copy of your own history.",
        "source": "google-maps-timeline.html",
    },
    {"path": "/blog/find-your-travel-history/", "section": "Guides", "section_path": "/blog/", "breadcrumb": "Find your travel history", "type": "BlogPosting", "title": "Travel History: How to Find Every Past Trip and Date (US, Canada, UK, Australia) — Whereday", "headline": "How to find your travel history, every past trip and date", "description": "Where to find your travel history: the CBP I-94 record in the US, the CBSA Traveller History Report in Canada, a Home Office subject access request in the UK and Australian movement records, plus how to fill the gaps.", "lede": "Official records and personal records each miss something. Find your record by country, check the dates against each other, and keep the list going.", "published": "2026-11-22", "modified": "2026-12-10", "source": "find-your-travel-history.html"},
    {"path": "/blog/i94-travel-history/", "section": "Guides", "section_path": "/blog/", "breadcrumb": "I-94 travel history", "type": "BlogPosting", "title": "I-94 Travel History: What It Shows, What It Misses, How to Fix Gaps — Whereday", "headline": "I-94 travel history: what it shows, what it misses and how to fix gaps", "description": "Where to see your I-94 travel history, why a trip can be missing, which CBP office handles which error, and how to reconcile it into an N-400 trips table.", "lede": "The CBP list is informational, not a complete record. Check it against your own evidence and keep a record from now on.", "published": "2026-12-08", "modified": "2026-12-08", "source": "i94-travel-history.html"},
    {"path": "/blog/green-card-time-outside-us/", "section": "Guides", "section_path": "/blog/", "breadcrumb": "Green card time outside the US", "type": "BlogPosting", "title": "How long can a green card holder stay outside the US? — Whereday", "headline": "How long can a green card holder stay outside the US?", "description": "The 180-day, 6-month, 1-year and 2-year points for green card holders, each tied to its primary source, and how to count your own longest absence.", "lede": "There is no safe day count: abandonment depends on intent. Here is what changes at each limit, and how to count your trips.", "published": "2026-12-02", "modified": "2026-12-02", "source": "green-card-time-outside-us.html"},
    {"path": "/blog/gpx-to-google-maps/", "section": "Guides", "section_path": "/blog/", "breadcrumb": "Open a GPX file in Google Maps", "type": "BlogPosting", "title": "GPX to Google Maps: Open, View on iPhone, Get GPX Back — Whereday", "headline": "GPX to Google Maps: open it, view it on iPhone, get a GPX back", "description": "Google Maps has no open-GPX button: import into My Maps on a computer and view it on iPhone. Plus Google Earth, navigation, and getting a GPX back out.", "lede": "GPX and Google, both directions: the documented import route, what the iPhone app can do, Google Earth's GPX gap, and how to get a GPX back out.", "published": "2026-11-22", "modified": "2026-12-17", "source": "gpx-to-google-maps.html"},
    {"path": "/blog/what-is-a-gpx-file/", "section": "Guides", "section_path": "/blog/", "breadcrumb": "What is a GPX file", "type": "BlogPosting", "title": "What Is a GPX File? How to Open One on iPhone — Whereday", "headline": "What is a GPX file, and how do you open one on iPhone?", "description": "A GPX file is a text file of GPS points. See what is inside, how tracks, routes and waypoints differ, and how to open one on iPhone, Mac or Windows.", "lede": "What GPX is, what it holds, which kind you have, and how to open it without uploading it.", "published": "2026-11-22", "modified": "2026-11-22", "source": "what-is-a-gpx-file.html"},
    {
        "path": "/blog/view-location-history-iphone/",
        "section": "Guides",
        "section_path": "/blog/",
        "breadcrumb": "View location history",
        "type": "BlogPosting",
        "title": "How to Check Location History on iPhone (iOS 26) — Whereday",
        "headline": "How to check your location history on iPhone: every place to look",
        "description": "Maps → Places → Visited Places shows your iPhone location history on iOS 26. Also Significant Locations, Google Timeline, Photos and Find My.",
        "published": "2026-10-26",
        "modified": "2026-12-20",
        "lede": "Yes, if Visited Places or Significant Locations & Routes was on, and only from then. Every place iPhone history can live, with steps for each.",
        "source": "view-location-history-iphone.html",
    },
    {
        "path": "/blog/record-iphone-route-gpx/",
        "section": "Guides",
        "section_path": "/blog/",
        "breadcrumb": "Record and export GPX",
        "type": "BlogPosting",
        "title": "How to Record an iPhone Route and Export GPX — Whereday",
        "headline": "How to record an iPhone route and export a GPX file",
        "description": "Record a route in Whereday and export GPX to Files. Includes a checked export-and-viewer example with synthetic points, previews, and free and paid limits.",
        "lede": "Start tracking in Whereday, stop after your trip, then select Points and GPX in Export. Tracking depends on your plan and existing access; Export Preview is free and saving files requires export access.",
        "image": "/screenshots/export.png",
        "image_alt": "Whereday export interface with data types and file format choices",
        "source": "record-iphone-route-gpx.html",
    },
    {
        "path": "/blog/back-up-iphone-location-history/",
        "section": "Guides",
        "section_path": "/blog/",
        "breadcrumb": "Back up and restore history",
        "type": "BlogPosting",
        "title": "Back Up and Restore iPhone Location History — Whereday",
        "headline": "How to back up and restore your Whereday location history",
        "description": "Back up Whereday visits and GPS points as JSON. Check imported records after an app restart and review restore limits before changing iPhones.",
        "lede": "Export Visits and Points separately as Whereday JSON, check the saved files, and keep the originals when importing on another iPhone.",
        "image": "/screenshots/export.png",
        "image_alt": "Whereday export interface with data and file format controls",
        "source": "back-up-iphone-location-history.html",
    },
    {
        "path": "/blog/iphone-location-tracking-battery/",
        "section": "Guides",
        "section_path": "/blog/",
        "breadcrumb": "Location tracking and battery",
        "type": "BlogPosting",
        "title": "iPhone GPS Tracking and Battery Use: Whereday Settings",
        "headline": "How to manage battery use while recording iPhone routes",
        "description": "Check iPhone battery activity, choose Whereday distance filters and auto-stop settings, and compare route detail without assuming a guaranteed battery saving.",
        "lede": "Check whether recording is still running, review iPhone’s battery report, and compare one setting at a time. A larger distance filter on its own does not rest the GPS; Save battery when still or a time interval does.",
        "source": "iphone-location-tracking-battery.html",
    },
    {
        "path": "/blog/missing-location-history-iphone/",
        "section": "Guides",
        "section_path": "/blog/",
        "breadcrumb": "Missing visits and route points",
        "type": "BlogPosting",
        "title": "Missing Visits or GPS Points in Whereday? iPhone Checks",
        "headline": "What to check when visits or route points are missing in Whereday",
        "description": "Check missing Whereday visits, GPS points, Watch sync, and export filters. Includes an empty-outing example and steps that preserve your journal.",
        "lede": "Check the date and recording state, then separate missing points, missing visits, pending Watch transfers, and export filters. Keep existing records while you investigate.",
        "source": "missing-location-history-iphone.html",
    },
    {
        "path": "/blog/iphone-location-journal-obsidian/",
        "section": "Guides",
        "section_path": "/blog/",
        "breadcrumb": "Markdown journal in Obsidian",
        "type": "BlogPosting",
        "title": "Export an iPhone Location Journal to Obsidian — Whereday",
        "headline": "Read your iPhone location journal in Obsidian",
        "description": "Export Whereday visits to Obsidian. Use a free travel journal template, a linked example vault and checked Markdown notes, with timezone and sync limits.",
        "lede": "Export visits as a Markdown file, copy it into your desktop vault, and check the rendered table. Keep your own writing separate from generated location notes.",
        "source": "iphone-location-journal-obsidian.html",
    },
]


# Access/privacy copy reviewed against public version 1.8; examples retain their test dates.
for page in PAGES:
    if page.get("source") in {
        "google-maps-timeline.html", "record-iphone-route-gpx.html",
        "back-up-iphone-location-history.html",
        "iphone-location-tracking-battery.html", "missing-location-history-iphone.html",
        "iphone-location-journal-obsidian.html", "dawarich.html",
        "track-days-in-country-iphone.html",
    }:
        page["modified"] = "2026-10-30"

for page in PAGES:
    if page["path"] == "/compare/":
        page["modified"] = "2026-10-30"

PAGES.append({
    "path": "/blog/import-google-timeline-iphone/", "section": "Guides", "section_path": "/blog/",
    "breadcrumb": "Import Google Timeline", "type": "BlogPosting",
    "title": "Import Google Timeline on iPhone: Restore or Move to an App — Whereday",
    "headline": "How to import Google Timeline into Whereday on iPhone",
    "description": "Restore Google Timeline in Google Maps on a new iPhone, or move the exported JSON into an app like Whereday. Steps, apps that import it, and a checked example.",
    "lede": "Save a Google Timeline JSON to Files, preview it in Whereday, and choose which visits and timed points to add.",
    "published": "2026-10-30", "modified": "2026-12-11",
    "source": "import-google-timeline-iphone.html",
    "image": "/screenshots/google-import-preview-1-8.png",
    "image_alt": "Whereday 1.8 preview of an invented Google Timeline file",
})
PAGES.append({
    "path": "/compare/location-history-apps-iphone/", "section": "Compare", "section_path": "/compare/",
    "breadcrumb": "Location history apps", "type": "BlogPosting",
    "title": "Location History Apps for iPhone: Which Record Places Automatically — Whereday",
    "headline": "Location history apps for iPhone, compared",
    "description": "Which iPhone apps record the places you visit automatically? Compare Whereday, Arc Timeline 4, Traveled, Fog of World, Apple and Google on export and privacy.",
    "lede": "Which iPhone apps record the places you visit automatically, and which only record trips you start? Compared on the same criteria. Whereday publishes this page and is one of the apps compared.",
    "published": "2026-11-20", "modified": "2026-12-14",
    "source": "location-history-apps-iphone.html",
    "image": "/screenshots/map-home.png",
    "image_alt": "Whereday’s map home with today’s route coloured by place, using an invented journal",
})
PAGES.append({
    "path": "/compare/location-history-apps-android/", "section": "Compare", "section_path": "/compare/",
    "eyebrow": "Practical Android guides",
    "breadcrumb": "Location history apps for Android", "type": "BlogPosting",
    "title": "Location History Apps for Android: Google Timeline Alternatives — Whereday",
    "headline": "Location history apps for Android, compared",
    "description": "The best Google Maps Timeline alternative for Android depends on the job: a private journal, your own server or a GPX file. Compare six apps on storage, import, export and price.",
    "lede": "Which Android app keeps your location history now that Google Timeline lives on the phone? Compared by need. Whereday publishes this page and is one of the apps compared.",
    "published": "2026-12-26", "modified": "2026-12-26",
    "source": "location-history-apps-android.html",
    "image": "/screenshots/android-map-home.png",
    "image_alt": "Whereday for Android’s map home with an invented day’s route; the data is invented",
})
PAGES.append({
    "path": "/compare/google-timeline-alternatives-iphone/", "section": "Compare", "section_path": "/compare/",
    "breadcrumb": "Google Timeline alternatives", "type": "BlogPosting",
    "title": "Google Maps Timeline Alternatives for iPhone, Compared — Whereday",
    "headline": "Google Maps Timeline alternatives for iPhone, compared",
    "description": "Compare Google Maps Timeline alternatives for iPhone on which Google export they read, visits and routes, day view, storage and exports.",
    "lede": "Leaving Google Timeline? Compare apps on which Google export they can read and what you keep. Whereday publishes this page and is one of the apps compared.",
    "published": "2026-12-07", "modified": "2026-12-07",
    "source": "google-timeline-alternatives-iphone.html",
    "image": "/screenshots/map-home.png",
    "image_alt": "Whereday’s map home with today’s route coloured by place, using an invented journal",
})
PAGES.append({
    "path": "/compare/days-in-country-tracker-apps/", "section": "Compare", "section_path": "/compare/",
    "breadcrumb": "Days-in-country tracker apps", "type": "BlogPosting",
    "title": "Apps That Track Days in Each Country, Compared — Whereday",
    "headline": "Apps that track days in each country, compared",
    "description": "Compare iPhone apps that count days in each country or US state for visas, the 183-day rule and residency tests, by job, exports and what you keep.",
    "lede": "Choose by the job: personal country counts, US state residency, team compliance or a record you can export. Whereday publishes this page and is one of the apps compared.",
    "published": "2026-12-06", "modified": "2026-12-06",
    "source": "days-in-country-tracker-apps.html",
    "image": "/screenshots/country-days.webp",
    "image_alt": "Country Days on iPhone, with period filters and Add stay controls",
})
PAGES.append({
    "path": "/compare/travel-journal-apps-iphone/", "section": "Compare", "section_path": "/compare/",
    "breadcrumb": "Travel journal apps", "type": "BlogPosting",
    "title": "Best Automatic Travel Journal Apps for iPhone (Compared) — Whereday",
    "headline": "Best automatic travel journal apps for iPhone, compared",
    "description": "Best automatic travel journal app for iPhone: Polarsteps and FindPenguins for shared trips, Whereday for a private automatic record you can export, Day One and Apple Journal for writing.",
    "lede": "Polarsteps and FindPenguins suit shared trips, Whereday a private automatic record you can export, and Day One and Apple Journal writing. Whereday publishes this page and is one of the apps compared.",
    "published": "2026-11-24", "modified": "2026-12-17",
    "source": "travel-journal-apps-iphone.html",
    "image": "/screenshots/map-home.png",
    "image_alt": "Whereday’s map home with today’s route coloured by place, using an invented journal",
})
PAGES.append({
    "path": "/compare/polarsteps-alternatives/", "section": "Compare", "section_path": "/compare/",
    "breadcrumb": "Polarsteps alternatives", "type": "BlogPosting",
    "title": "Polarsteps Alternatives for iPhone, by Why You Leave — Whereday",
    "headline": "Polarsteps alternatives for iPhone, sorted by why you’re leaving",
    "description": "Polarsteps alternatives compared by reason for leaving: FindPenguins, Journi, Day One, Visited, Wanderlog and Whereday, on recording, storage, exports and price.",
    "lede": "Pick a Polarsteps alternative by why you’re leaving: privacy, file export, writing, a country map or planning. Whereday publishes this page and is one of the apps listed.",
    "published": "2026-12-07", "modified": "2026-12-07",
    "source": "polarsteps-alternatives.html",
    "image": "/screenshots/map-home.png",
    "image_alt": "Whereday’s map home with today’s route coloured by place, using an invented journal",
})
PAGES.append({
    "path": "/compare/arc-timeline-alternatives/", "section": "Compare", "section_path": "/compare/",
    "breadcrumb": "Arc Timeline alternatives", "type": "BlogPosting",
    "title": "Arc Timeline Alternatives for iPhone, Compared — Whereday",
    "headline": "Arc Timeline alternatives for iPhone, sorted by why you’re leaving",
    "description": "Arc Timeline alternatives for iPhone, by reason for leaving: Whereday, Dawarich, Google Timeline and GPS loggers, compared on exports, imports, Apple Watch and price.",
    "lede": "Leaving Arc Timeline from Big Paua (not the Arc browser)? Pick by reason: exports, Google import, Apple Watch, self-hosting or price. Whereday publishes this page and is one of the apps compared.",
    "published": "2026-12-14", "modified": "2026-12-14",
    "source": "arc-timeline-alternatives.html",
    "image": "/screenshots/map-home.png",
    "image_alt": "Whereday’s map home with today’s route coloured by place, using an invented journal",
})
PAGES.append({
    "path": "/compare/gps-logger-apps-iphone/", "section": "Compare", "section_path": "/compare/",
    "breadcrumb": "GPS logger apps for iPhone", "type": "BlogPosting",
    "title": "GPS Logger Apps for iPhone, Compared — Whereday",
    "headline": "GPS logger apps for iPhone, compared",
    "description": "Compare iPhone GPS logger apps on background recording, Apple Watch, GPX export, free tiers and open source: myTracks, Open GPX Tracker, SensorLog, Whereday.",
    "lede": "Which iPhone app should record a GPS track you can export as GPX? Compare apps by job. Whereday publishes this page and is one of the apps compared.",
    "published": "2026-12-10", "modified": "2026-12-10",
    "source": "gps-logger-apps-iphone.html",
    "image": "/screenshots/map-home.png",
    "image_alt": "Whereday’s map home with today’s route coloured by place, using an invented journal",
})
PAGES.append({
    "path": "/compare/countries-visited-apps/", "section": "Compare", "section_path": "/compare/",
    "breadcrumb": "Countries visited apps", "type": "BlogPosting",
    "title": "Countries Visited Apps Compared: Tick-Off Maps vs Automatic Records — Whereday",
    "headline": "Countries visited apps compared: tick-off maps vs automatic records",
    "description": "Compare countries visited apps by how the list is made: tick-off maps (Visited, been, Countries Been, Skratch), Polarsteps, and Whereday’s dated Country Days.",
    "lede": "Most countries visited apps have you tick countries off from memory; a few build the list from where your phone went. Whereday publishes this page and is one of the apps listed.",
    "published": "2026-12-09", "modified": "2026-12-09",
    "source": "countries-visited-apps.html",
    "image": "/screenshots/country-days.webp",
    "image_alt": "Country Days on iPhone, with period filters and Add stay controls",
})
PAGES.append({
    "path": "/compare/travel-tracker-apps/", "section": "Compare", "section_path": "/compare/",
    "breadcrumb": "Travel tracker apps", "type": "BlogPosting",
    "title": "Travel Tracker Apps for iPhone, by What You Want to Track — Whereday",
    "headline": "Travel tracker apps for iPhone, by what you want to track",
    "description": "Travel tracker apps for iPhone sorted by job: route trackers, tick-off country maps, day counters and always-on location history, compared on recording, exports and data location.",
    "lede": "Route apps like Polarsteps and FindPenguins, tick-off maps like Visited and Skratch, day counters, and always-on recorders like Whereday and Arc Timeline 4 do different jobs. Whereday publishes this page and is one of the apps compared.",
    "published": "2026-12-19", "modified": "2026-12-19",
    "source": "travel-tracker-apps.html",
    "image": "/screenshots/map-home.png",
    "image_alt": "Whereday’s map home with today’s route coloured by place, using an invented journal",
})
DRAFTS = []



# Keep next steps specific to the task on each page.
PAGES.extend([
    {"path": "/tools/", "section": "Tools", "section_path": "/tools/", "title": "Free Location File Tools — Whereday", "headline": "Make sense of your location files", "description": "Free browser tools for your location files: map visited countries, convert KML and GPX, view KML, KMZ and GeoJSON, merge, edit or inspect GPX, convert CSV to GPX and back, convert KML or KMZ to CSV and back, convert KMZ to GPX and back, check Google Timeline JSON, count days in each country, or check Irish citizenship days. Nothing is uploaded.", "lede": "Practical tools for checking your own files before importing or converting them.", "modified": "2026-12-04", "content": '<section class="card"><h2><a href="/tools/visited-countries-map/">Visited countries map</a></h2><p>Turn a GPX, KML, GeoJSON, Google Timeline JSON or Country Days CSV file into a shaded world map with a count and a per-country list of first and last dates. Add or remove countries by hand, then save the map as SVG or PNG and the table as CSV.</p><p>Borders and coastlines are simplified, so points near them are listed rather than guessed. Your files stay in your browser.</p></section><section class="card"><h2><a href="/tools/merge-gpx/">Merge GPX files</a></h2><p>Combine several GPX files into one, such as a week of daily exports. Keep tracks separate, join them as segments or make one continuous line, drop exact duplicate points, and check the summary and preview before you download.</p><p>Then <a href="/tools/gpx-viewer/">open the result in the GPX viewer</a>. Your files stay in your browser.</p></section><section class="card"><h2><a href="/tools/gpx-editor/">GPX editor</a></h2><p>Trim a recorded track, split it into one file per day or at gaps, hide a home or work zone, remove GPS spikes and reverse it. See what changed before you download. Your file stays in your browser.</p><p>Need to join files first? <a href="/tools/merge-gpx/">Merge GPX files</a>.</p></section><section class="card"><h2><a href="/tools/csv-to-gpx/">CSV to GPX converter</a></h2><p>Turn a CSV of latitude and longitude, from a spreadsheet or a GPS logger, into a GPX track or waypoints, or turn a GPX file into CSV. Columns are detected for you, and times, skipped rows and segments are shown before you download. Your file stays in your browser.</p><p>Then <a href="/tools/gpx-viewer/">check the GPX in the viewer</a>.</p></section><section class="card"><h2><a href="/tools/kml-to-csv/">KML to CSV converter</a></h2><p>Turn a KML or KMZ file into a CSV for Excel or Google Sheets, with one row per placemark or per vertex, or turn a CSV of coordinates into a KML or KMZ. A report shows what was read, written and skipped before you download. Your file stays in your browser.</p><p>Then <a href="/tools/kml-viewer/">look inside a KML file</a> or <a href="/tools/kml-to-gpx/">convert it to GPX</a>.</p></section><section class="card"><h2><a href="/tools/kmz-to-gpx/">KMZ to GPX and GPX to KMZ converter</a></h2><p>Drop a KMZ to get a GPX 1.1 file, or a GPX to get a KMZ or KML. A report lists the KML file read, the images and extra files ignored and what was converted or skipped. Your file stays in your browser.</p><p>Then <a href="/tools/kml-viewer/">look inside the KMZ</a> or <a href="/tools/gpx-viewer/">check the GPX</a>.</p></section><section class="card"><h2><a href="/tools/kml-viewer/">KML &amp; KMZ viewer (on a map)</a></h2><p>Open a KML or KMZ file and see its placemarks, lines, polygons and timed gx:Track points over country borders on an offline world map, plus a list of what the viewer skips. Your file stays in your browser.</p><p>Then <a href="/tools/kml-to-gpx/">convert it to GPX</a> or <a href="/tools/gpx-viewer/">check a GPX file</a>.</p></section><section class="card"><h2><a href="/tools/geojson-viewer/">GeoJSON viewer</a></h2><p>Open a GeoJSON file and see feature counts by geometry type, per-feature times and a list of what was skipped. Save points and lines as GPX or KML, with the dropped fields named. Your file stays in your browser.</p><p>Then <a href="/tools/gpx-viewer/">check a GPX file</a> or <a href="/tools/kml-viewer/">open a KML file</a>.</p></section><section class="card"><h2><a href="/tools/kml-to-gpx/">KML ⇄ GPX converter</a></h2><p>Convert KML to GPX or GPX to KML, including Google Earth <code>gx:Track</code> timestamps, with a report of what was kept and skipped before you download. Your file stays in your browser.</p><p>Then <a href="/tools/gpx-viewer/">check the result in the GPX viewer</a>.</p></section><section class="card"><h2><a href="/tools/country-days-calculator/">Days-in-country calculator</a></h2><p>Count the days you spent in each country from a Whereday Country Days CSV or stays you type in. Check the Schengen 90/180 rule, any rolling window and calendar-year 183-day totals.</p><p>Expand each count to see its dates. <a href="/blog/track-days-in-country-iphone/">See how Whereday records country days</a>.</p></section><section class="card"><h2><a href="/tools/schengen-calculator/">Schengen 90/180 calculator</a></h2><p>Enter past and planned trips to see days used and left in the 180-day window, your last legal day, the earliest date for your next stay and the first day a planned trip would break the rule. Entry and exit days count as full days. This is a count, not a ruling. Your dates stay in your browser.</p><p>Other countries or 183-day totals? <a href="/tools/country-days-calculator/">Use the days-in-country calculator</a>.</p></section><section class="card"><h2><a href="/tools/substantial-presence-test-calculator/">Substantial presence test calculator</a></h2><p>Apply the IRS weighted three-year formula (31 days this year, 183 weighted days) to a Country Days CSV, US stays you type in or yearly counts. See the weight for each year, the total and which dates were counted. This is a count, not tax advice. Your file stays in your browser.</p><p>Then <a href="/tools/country-days-calculator/">count days in other countries</a>.</p></section><section class="card"><h2><a href="/tools/statutory-residence-test-calculator/">UK statutory residence test day counter</a></h2><p>Count UK midnight days by tax year (6 April to 5 April) from a Country Days CSV or stays you type in. Work out the end-of-day country for travel days, apply the automatic overseas and UK day tests, the 90-day and country ties, the deeming rule and the ties table, with every step shown. This is a count, not tax advice. Your file stays in your browser.</p><p>Then <a href="/tools/substantial-presence-test-calculator/">check the US test</a>.</p></section><section class="card"><h2><a href="/tools/uk-ilr-absence-calculator/">UK ILR and citizenship absence calculator</a></h2><p>List your trips outside the UK and check 180 days in any rolling 12-month window for indefinite leave to remain, with the worst window and its dates. Check the 450-day and 90-day British citizenship limits and the headroom, with every step shown. This is a count, not legal advice. Your dates stay in your browser.</p><p>Counting UK tax days instead? <a href="/tools/statutory-residence-test-calculator/">Use the residence test counter</a>.</p></section><section class="card"><h2><a href="/tools/naturalization-physical-presence-calculator/">US citizenship physical presence calculator</a></h2><p>List your trips abroad and check 913 days of physical presence on the 5-year path (or 18 months for spouses of US citizens), absences that risk continuous residence and the earliest N-400 filing date, with the working for each. This is a count, not legal advice. Your dates stay in your browser.</p><p>Not a citizenship question? <a href="/tools/substantial-presence-test-calculator/">Check the IRS tax test</a>.</p></section><section class="card"><h2><a href="/tools/pr-residency-obligation-calculator/">Canada PR residency obligation calculator</a></h2><p>Check the 730 days in 5 years for Canadian permanent residents from trips you type or a Country Days CSV. See your days in Canada, whether you meet it, the latest date to be back if you are under 5 years, and how long you can still be away if you are over. This is a count, not legal advice. Your dates stay in your browser.</p><p>Counting for citizenship instead? <a href="/blog/canadian-citizenship-physical-presence/">Read the 1,095-day guide</a>.</p></section><section class="card"><h2><a href="/tools/canadian-citizenship-calculator/">Canadian citizenship calculator</a></h2><p>Count the 1,095 days in the 5 years before you sign, the 730 PR days and the half-day credit for time before PR, from trips you type or paste. See the working and the earliest date you could sign. This is a count, not legal advice: IRCC’s calculator is authoritative. Your dates stay in your browser.</p><p>Want the rules first? <a href="/blog/canadian-citizenship-physical-presence/">Read the 1,095-day guide</a>.</p></section><section class="card"><h2><a href="/tools/nz-citizenship-presence-calculator/">NZ citizenship presence calculator</a></h2><p>Check the 1,350 days and 240 days a year for New Zealand citizenship from trips you type or a Country Days CSV. See each of the 5 years before the application date, the total, the lowest rolling 365 days, and the earliest date you could apply, with a choice of how travel days count. This is a count, not legal advice. Your dates stay in your browser.</p><p>Want the rule first? <a href="/blog/new-zealand-citizenship-presence-requirement/">Read the NZ guide</a>.</p></section><section class="card"><h2><a href="/tools/irish-citizenship-calculator/">Irish citizenship calculator</a></h2><p>Check the 70-day absence limit in your final year and 1,825 days of reckonable residence from trips you type or paste, with excluded periods removed. See both day conventions, a trip-by-trip breakdown and the earliest date you could apply. This is a count, not legal advice: the official residency calculator is the one to confirm in. Your dates stay in your browser.</p><p>Want the rule first? <a href="/blog/irish-citizenship-reckonable-residence/">Read the Irish guide</a>.</p></section><section class="card"><h2><a href="/tools/australian-citizenship-calculator/">Australian citizenship calculator</a></h2><p>Check the three residence limits for Australian citizenship by conferral: lawful presence across the 4 years, no more than 12 months away in those years, and 12 months as a permanent resident with no more than 90 days away. See each check with its margin, the earliest day you could lodge and both travel-day conventions. A guide only: the Home Affairs Residence Calculator is the authority. Your dates stay in your browser.</p><p>Want the rule first? <a href="/blog/australian-citizenship-residence-requirement/">Read the Australian guide</a>.</p></section><section class="card"><h2><a href="/tools/gpx-viewer/">GPX viewer and file inspector</a></h2><p>Plot tracks and routes, check timestamps and invalid coordinates, and save CSV or GeoJSON with documented field limits. Your chosen file stays in your browser.</p><p><a href="/blog/check-gpx-file/">Follow the worked inspection tutorial</a> with an invented five-point example.</p><p>Have a different file type? <a href="/blog/gpx-kml-geojson-location-history/">Compare GPX, KML, GeoJSON and CSV</a> before choosing a destination. The current viewer accepts GPX; renaming a file does not convert it.</p></section><section class="card"><h2><a href="/tools/google-timeline-inspector/">Google Timeline JSON inspector</a></h2><p>Identify supported raw, semantic and device Timeline structures. Check coordinates and times, inspect findings and try invented examples before opening your own archive.</p><p><a href="/blog/google-timeline-json-formats/">Learn which Timeline JSON file you have</a> and why browser counts can differ from a native import preview. Your selected file stays in the tool page.</p></section>'},
    {"path": "/tools/gpx-viewer/", "section": "Tools", "section_path": "/tools/", "breadcrumb": "GPX viewer", "title": "Free GPX Viewer and File Inspector — Whereday", "headline": "See your route. Understand your GPX.", "description": "View GPX files locally, check tracks and timestamps, and convert GPX to CSV or GeoJSON. Keep segments separate without uploading your location file.", "lede": "A free GPX viewer with clear file checks and a local route plot. Your file stays on your device.", "modified": "2026-10-30", "local_file_tool": True, "source": "gpx-viewer.html"},
    {"path": "/blog/export-iphone-location-history/", "section": "Guides", "section_path": "/blog/", "breadcrumb": "Export iPhone location history", "type": "BlogPosting", "title": "Export iPhone location history to GPX or CSV — Whereday", "headline": "Export iPhone location history to GPX or CSV", "description": "Can you export iPhone location history to GPX or CSV? Apple has no export; Google Timeline does. Steps for each source, plus GPX or CSV going forward.", "lede": "Whether your iPhone location history can be a GPX or CSV file depends on where it lives. Here is each source, and the shortest route to a file.", "published": "2026-12-16", "modified": "2026-12-16", "source": "export-iphone-location-history.html"},
    {"path": "/blog/check-gpx-file/", "section": "Guides", "section_path": "/blog/", "breadcrumb": "Check a GPX file", "type": "BlogPosting", "title": "Check a GPX File Before Importing It — Whereday", "headline": "Check your GPX before you import it", "description": "Inspect GPX points, segments and timestamps locally. Follow a five-point example, understand warnings, and check documented CSV and GeoJSON downloads.", "lede": "Start with a known example, check your file’s actual records, and keep the original before making changes.", "published": "2026-10-30", "modified": "2026-11-01", "source": "check-gpx-file.html"}
])

PAGES.append({
    "path": "/blog/gpx-kml-geojson-location-history/", "section": "Guides", "section_path": "/blog/", "breadcrumb": "Choose a file format", "type": "BlogPosting",
    "title": "GPX vs KML vs GeoJSON: Choose a Location File — Whereday",
    "headline": "GPX, KML or GeoJSON: choose a file you can use",
    "description": "Compare GPX, KML, GeoJSON and CSV for location history. Download the same invented trip in four formats and check coordinates, times and segment boundaries.",
    "lede": "Choose for your destination, check what the file preserves, and keep an original you can return to.",
    "published": "2026-10-30", "modified": "2026-11-03", "source": "gpx-kml-geojson-location-history.html"
})

PAGES.extend([
    {"path": "/tools/google-timeline-inspector/", "section": "Tools", "section_path": "/tools/", "breadcrumb": "Timeline JSON inspector", "title": "Google Timeline JSON Inspector and GPX Converter — Whereday", "headline": "Inspect Timeline JSON and convert supported records to GPX", "description": "Inspect Google Timeline JSON locally and convert supported records to GPX. Check coordinates, times, visits and path segments without uploading your file.", "lede": "Check your export, review supported records, and save GPX locally while keeping your original JSON.", "modified": "2026-10-30", "local_file_tool": True, "source": "google-timeline-inspector.html"},
    {"path": "/blog/google-timeline-json-formats/", "section": "Guides", "section_path": "/blog/", "breadcrumb": "Timeline JSON formats", "type": "BlogPosting", "title": "Which Google Timeline JSON File Do You Have? — Whereday", "headline": "Identify your Google Timeline JSON file", "description": "Identify raw, semantic and device Google Timeline JSON with worked examples. Check coordinates, times and unsupported records before importing.", "lede": "Look inside the export, compare a known example, and separate a format check from an app’s import preview.", "published": "2026-10-30", "modified": "2026-10-30", "source": "google-timeline-json-formats.html"}
])

PAGES.append({
    "path": "/tools/country-days-calculator/", "section": "Tools", "section_path": "/tools/", "breadcrumb": "Days in country",
    "title": "Days in Country Calculator: Schengen 90/180 and 183 Days — Whereday",
    "headline": "Count your days in each country",
    "description": "Count days per country from a CSV or typed stays. Check the Schengen 90/180 rule and 183-day totals in your browser, with every date shown. Nothing is uploaded.",
    "lede": "Count days per country, check Schengen 90/180, and see 183-day totals, all in your browser.",
    "published": "2026-11-18", "modified": "2026-11-18", "local_file_tool": True, "source": "country-days-calculator.html",
})

PAGES.append({
    "path": "/blog/apple-maps-history/", "section": "Guides", "section_path": "/blog/", "breadcrumb": "Apple Maps timeline & history",
    "type": "BlogPosting",
    "title": "Apple Maps Timeline and Location History, Explained — Whereday",
    "headline": "Apple Maps timeline and location history: what Maps keeps and how to see it",
    "description": "Apple Maps has no Google-style timeline. Visited Places is the closest: see where it lives, how far back it goes, how to clear it, and why it won’t export.",
    "lede": "Apple Maps has no Google-style timeline; Visited Places is the closest. Where it lives, how far back it goes, how to clear it, and a way to keep a history you can export.",
    "published": "2026-11-28", "modified": "2026-12-08",
    "source": "apple-maps-history.html",
    "image": "/screenshots/map-home.png",
    "image_alt": "Whereday’s map home, with an invented day’s route coloured by place",
})

PAGES.append({
    "path": "/blog/significant-locations-iphone/", "section": "Guides", "section_path": "/blog/", "breadcrumb": "Significant Locations",
    "type": "BlogPosting",
    "title": "Frequent Locations and Significant Locations on iPhone — Whereday",
    "headline": "Frequent Locations, Significant Locations and Visited Places on iPhone",
    "description": "Frequent Locations is the old name for Significant Locations. Find it in iOS 26, see why it shows little, and why neither it nor Visited Places exports.",
    "lede": "Where each feature lives in iOS 26, why it often shows only a few places, how to clear or turn it off, and how to keep a history you can export from now on.",
    "published": "2026-11-19", "modified": "2026-11-25",
    "source": "significant-locations-iphone.html",
    "image": "/screenshots/map-home.png",
    "image_alt": "Whereday’s map home, with an invented day’s route coloured by place",
})

PAGES.append({
    "path": "/blog/google-maps-timeline-iphone/", "section": "Guides", "section_path": "/blog/", "breadcrumb": "Google Maps Timeline",
    "type": "BlogPosting",
    "title": "Google Maps Timeline on iPhone: Find, Back Up, Export — Whereday",
    "headline": "Google Maps Timeline on iPhone: where it is and how to keep it",
    "description": "Find Google Maps Timeline on iPhone, see why it is empty, back it up, move it to a new phone and export a copy you control.",
    "lede": "Where Timeline is on iPhone now, why it looks empty, and how to back it up, move it and export it.",
    "published": "2026-11-22", "modified": "2026-11-22",
    "source": "google-maps-timeline-iphone.html",
    "image": "/screenshots/map-home.png",
    "image_alt": "Whereday map of a day’s route",
})

PAGES.append({
    "path": "/blog/google-maps-timeline/", "section": "Guides", "section_path": "/blog/", "breadcrumb": "Google Maps Timeline",
    "type": "BlogPosting",
    "title": "Google Maps Timeline: Is It Still Available? Where to Find It — Whereday",
    "headline": "Google Maps Timeline: is it still available, and where is it now?",
    "description": "Google Maps Timeline is still on phones, not on the web. See where to find it, why it is empty and how to keep a copy of your history.",
    "lede": "Is Timeline still there? Where to find it on Android, iPhone and computer, why it looks empty, and how to keep a copy.",
    "published": "2026-12-09", "modified": "2026-12-09",
    "source": "google-maps-timeline-status.html",
    "image": "/screenshots/map-home.png",
    "image_alt": "Whereday map of a day’s route; the data is invented",
})

PAGES.append({
    "path": "/blog/google-maps-visited-places/", "section": "Guides", "section_path": "/blog/", "breadcrumb": "Google Maps visited places",
    "type": "BlogPosting",
    "title": "Google Maps Visited Places: See Everywhere You’ve Been — Whereday",
    "headline": "Google Maps visited places: see everywhere you’ve been",
    "description": "Open Google Maps, tap your profile picture, Your Timeline, then Places. See one place's visits and why your list may be empty. Not on a computer.",
    "lede": "How to see the places you’ve been in Google Maps on Android and iPhone, every visit to one place, why the list is empty, and what a computer can’t do.",
    "published": "2026-12-20", "modified": "2026-12-20",
    "source": "google-maps-visited-places.html",
    "image": "/screenshots/map-home.png",
    "image_alt": "Whereday map of a day’s route; the data is invented",
})

PAGES.append({
    "path": "/blog/android-location-history/", "section": "Guides", "section_path": "/blog/", "breadcrumb": "Google Maps Timeline on Android",
    "type": "BlogPosting",
    "title": "Google Maps Timeline on Android: Open, Fix, Export — Whereday",
    "headline": "Google Maps Timeline on Android: open it, fix an empty Timeline, back it up and export it",
    "description": "Open Google Maps Timeline on Android, see a past day, fix an empty Timeline, turn on backup before you switch phones, and export a copy.",
    "lede": "How to open Google Maps Timeline on Android, see a past day, fix an empty Timeline, back it up and export it.",
    "published": "2026-12-04", "modified": "2026-12-17",
    "source": "android-location-history.html",
    "image": "/screenshots/android-map-home.webp",
    "image_alt": "Whereday for Android’s map home with an invented day’s route; the data is invented",
})

PAGES.append({
    "path": "/blog/iphone-photos-map/", "section": "Guides", "section_path": "/blog/", "breadcrumb": "Photos map on iPhone",
    "type": "BlogPosting",
    "title": "See Your Photos on a Map on iPhone — Whereday",
    "headline": "See your photos on a map on iPhone",
    "description": "See where a photo was taken, view all photos on a map, fix photos missing from it, and place photos with no GPS using Whereday.",
    "lede": "How to see one photo’s location and all your photos on a map, why some are missing, and how to place photos that have no GPS.",
    "published": "2026-11-22", "modified": "2026-11-22",
    "source": "iphone-photos-map.html",
    "image": "/screenshots/map-layers.png",
    "image_alt": "Whereday’s Layers sheet showing the Photos row, off by default",
})

PAGES.append({
    "path": "/blog/find-my-location-history/", "section": "Guides", "section_path": "/blog/", "breadcrumb": "Find My history",
    "type": "BlogPosting",
    "title": "Can You See Past Locations on Find My? (Location History) — Whereday",
    "headline": "Can you see past locations or history on Find My?",
    "description": "No. Find My shows only a current or last known location. What to check for your own past places, and Check In, the one feature that shares a route.",
    "lede": "What Find My, iCloud.com and Send Last Location actually keep, what you can see when a phone is lost, how consent works, and how to keep a history of your own from now on.",
    "published": "2026-11-19", "modified": "2026-12-06",
    "source": "find-my-location-history.html",
    "image": "/screenshots/map-home.png",
    "image_alt": "Whereday’s map home, with an invented day’s route coloured by place",
})

PAGES.append({
    "path": "/blog/183-day-rule/", "section": "Guides", "section_path": "/blog/", "breadcrumb": "183-day rule",
    "type": "BlogPosting",
    "title": "The 183-Day Rule: What Counts as a Day — Whereday",
    "headline": "The 183-day rule: what counts as a day and how to count yours",
    "description": "“183 days” is several different tests, not one rule. Compare the US, UK and treaty tests, see what counts as a day and count an invented trip three ways.",
    "lede": "The calendar-year count, the US substantial presence test, the UK Statutory Residence Test and the treaty rule each count days differently. See what counts, then keep a dated record you can check.",
    "published": "2026-11-28", "modified": "2026-11-28",
    "image": "/screenshots/country-days.webp",
    "image_alt": "Country Days on iPhone, with period filters, country analysis, and Add stay controls",
    "source": "183-day-rule.html",
})

PAGES.append({
    "path": "/blog/canadian-citizenship-physical-presence/", "section": "Guides", "section_path": "/blog/", "breadcrumb": "Canadian citizenship days",
    "type": "BlogPosting",
    "title": "Canadian Citizenship: Count 1,095 Days and List Absences — Whereday",
    "headline": "Canadian citizenship physical presence: counting 1,095 days and listing your absences",
    "description": "What counts toward the 1,095 days, how departure and return days are treated, and how to rebuild five years of trips from CBSA records, emails and your phone.",
    "lede": "The rules on one page, each tied to its IRCC source, then a practical way to rebuild your absences list and an invented example worked through.",
    "published": "2026-11-30", "modified": "2026-11-30",
    "source": "canadian-citizenship-physical-presence.html",
})

PAGES.append({
    "path": "/blog/canada-pr-residency-obligation/", "section": "Guides", "section_path": "/blog/", "breadcrumb": "Canada PR residency days",
    "type": "BlogPosting",
    "title": "Canada PR Residency Obligation: Count 730 Days in 5 Years — Whereday",
    "headline": "Canada PR residency obligation: counting 730 days in 5 years",
    "description": "How the 730-day PR residency obligation works, which 5-year window applies, what counts as a day, and how to see how many days you can still spend abroad.",
    "lede": "The rule tied to IRPA s.28 and the IRCC manual, the two different 5-year windows, and an invented example worked through. This is about keeping PR status, not citizenship.",
    "published": "2026-12-03", "modified": "2026-12-03",
    "source": "canada-pr-residency-obligation.html",
})

PAGES.append({
    "path": "/blog/canadian-snowbird-days-in-us/", "section": "Guides", "section_path": "/blog/", "breadcrumb": "Canadian snowbird US days",
    "type": "BlogPosting",
    "title": "Canadian Snowbirds: Counting Your US Days, Four Clocks — Whereday",
    "headline": "Canadian snowbirds: counting your US days (6 months, 183-day test, 30-day registration, OHIP 153 days)",
    "description": "Four clocks run when a Canadian winters in the US: admission, 30-day registration, the IRS 183-day test and provincial health coverage. See how each is counted.",
    "lede": "How each count works, tied to its official source, what is still only a pending bill, and an invented example for the IRS weighted test.",
    "published": "2026-12-04", "modified": "2026-12-04",
    "source": "canadian-snowbird-days-in-us.html",
})

PAGES.append({
    "path": "/blog/how-long-can-us-citizen-stay-in-canada/", "section": "Guides", "section_path": "/blog/", "breadcrumb": "US citizen stay in Canada",
    "type": "BlogPosting",
    "title": "How Long Can a US Citizen Stay in Canada? — Whereday",
    "headline": "How long can a US citizen stay in Canada? (6 months, re-entry, 183 days)",
    "description": "Most visitors can stay up to 6 months per entry, and the officer's date wins. See how it is counted, what leaving and returning does, and how the 183-day tax rule differs.",
    "lede": "The six-month limit, how Canada records your entries and exits, how to extend, and an invented year counted against the 183-day tax test.",
    "published": "2026-12-11", "modified": "2026-12-11",
    "source": "how-long-can-us-citizen-stay-in-canada.html",
})

PAGES.append({
    "path": "/blog/how-long-can-us-citizen-stay-in-mexico/", "section": "Guides", "section_path": "/blog/", "breadcrumb": "US citizen stay in Mexico",
    "type": "BlogPosting",
    "title": "How Long Can a US Citizen Stay in Mexico? — Whereday",
    "headline": "How long can a US citizen stay in Mexico? (180 days, FMM, re-entry)",
    "description": "Up to 180 days per entry, but the immigration officer decides and your FMM date counts. How to read and count it, what re-entry does, and why tax residence differs.",
    "lede": "The 180-day visitor limit, where to see the days you were given, an invented count, what leaving and returning does, and how tax residence differs.",
    "published": "2026-12-11", "modified": "2026-12-11",
    "source": "how-long-can-us-citizen-stay-in-mexico.html",
})

PAGES.append({
    "path": "/blog/how-long-can-us-citizen-stay-in-costa-rica/", "section": "Guides", "section_path": "/blog/", "breadcrumb": "US citizen stay in Costa Rica",
    "type": "BlogPosting",
    "title": "How Long Can a US Citizen Stay in Costa Rica? — Whereday",
    "headline": "How long can a US citizen stay in Costa Rica? (up to 180 days, the officer’s stamp)",
    "description": "No visa for tourism and up to 180 days per entry, but the officer sets the number and stamps it. Onward ticket, extensions, re-entry and counting your days.",
    "lede": "Up to 180 days is a maximum, not a default: what the officer looks at, who can extend, what the rules do not say about leaving and returning, and an invented count.",
    "published": "2026-12-20", "modified": "2026-12-20",
    "source": "how-long-can-us-citizen-stay-in-costa-rica.html",
    "image": "/screenshots/map-home.png",
    "image_alt": "Whereday’s map home with a route coloured by place, using invented data",
})

PAGES.append({
    "path": "/blog/how-long-can-us-citizen-stay-in-uk/", "section": "Guides", "section_path": "/blog/", "breadcrumb": "US citizen stay in the UK",
    "type": "BlogPosting",
    "title": "How Long Can a US Citizen Stay in the UK? — Whereday",
    "headline": "How long can a US citizen stay in the UK? (6 months, ETA, repeat visits)",
    "description": "Up to 6 months per visit as a Standard Visitor with an ETA. No fixed yearly cap, but you cannot live in the UK through repeat visits, and UK tax residence is a separate test.",
    "lede": "The 6-month limit per visit, what the ETA changes, why repeat visits matter, an invented rolling-window count, and how the tax test differs.",
    "published": "2026-12-12", "modified": "2026-12-12",
    "source": "how-long-can-us-citizen-stay-in-uk.html",
})

PAGES.append({
    "path": "/blog/how-long-can-us-citizen-stay-in-europe/", "section": "Guides", "section_path": "/blog/", "breadcrumb": "US citizen stay in Europe",
    "type": "BlogPosting",
    "title": "How long can a US citizen stay in Europe? 90/180 days explained — Whereday",
    "headline": "How long can a US citizen stay in Europe? (90 days in 180, Schengen, EES)",
    "description": "Up to 90 days in any 180-day period across all Schengen countries. Country-hopping does not reset it; a worked example with the last legal day, EES and ETIAS, and how to stay longer.",
    "lede": "One shared 90-in-180 clock for the Schengen area, how the rolling window works, an invented winter counted day by day, and what EES and ETIAS change.",
    "published": "2026-12-12", "modified": "2026-12-12",
    "source": "how-long-can-us-citizen-stay-in-europe.html",
})

PAGES.append({
    "path": "/blog/how-long-can-us-citizen-stay-in-philippines/", "section": "Guides", "section_path": "/blog/", "breadcrumb": "US citizen stay in the Philippines",
    "type": "BlogPosting",
    "title": "How Long Can a US Citizen Stay in the Philippines? — Whereday",
    "headline": "How long can a US citizen stay in the Philippines? (30 days, extensions, ECC)",
    "description": "30 days visa-free, extendable at the Bureau of Immigration in steps. The ECC you need after six months, the Balikbayan 1-year privilege, and an invented day-by-day count.",
    "lede": "The 30-day entry, the extension ladder, the ECC before leaving after six months, who gets different rules, and an invented count of each deadline.",
    "published": "2026-12-13", "modified": "2026-12-13",
    "source": "how-long-can-us-citizen-stay-in-philippines.html",
})

PAGES.append({
    "path": "/blog/how-long-can-us-citizen-stay-in-japan/", "section": "Guides", "section_path": "/blog/", "breadcrumb": "US citizens in Japan",
    "type": "BlogPosting",
    "title": "How Long Can a US Citizen Stay in Japan? 90 Days, Re-entry — Whereday",
    "headline": "How long can a US citizen stay in Japan? (90 days, re-entry, long-stay options)",
    "description": "Up to 90 days per visa-free entry in Japan; the date is on your landing permission. Re-entry, extensions, long-stay options, JESTA and counting your days.",
    "lede": "The 90-day entry, what is officer discretion versus a published rule, extensions, long-stay and digital nomad options, JESTA, and an invented three-trip count.",
    "published": "2026-12-13", "modified": "2026-12-13",
    "source": "how-long-can-us-citizen-stay-in-japan.html",
})

PAGES.append({
    "path": "/blog/how-long-can-us-citizen-stay-in-thailand/", "section": "Guides", "section_path": "/blog/", "breadcrumb": "US citizens in Thailand",
    "type": "BlogPosting",
    "title": "How Long Can a US Citizen Stay in Thailand? (30 Days, 2026) — Whereday",
    "headline": "How long can a US citizen stay in Thailand? (30 days since Sept 2026, extension, 180-day tax rule)",
    "description": "30 days visa-exempt per entry since 15 September 2026, one extension of up to 30 days. Why sites still say 60, the TDAC, longer-stay visas, overstay and the 180-day tax rule.",
    "lede": "The 30-day entry since 15 September 2026, why some pages still say 60, the one extension, longer-stay visa options, and when a long stay becomes a tax question.",
    "published": "2026-12-14", "modified": "2026-12-14",
    "source": "how-long-can-us-citizen-stay-in-thailand.html",
})

PAGES.append({
    "path": "/blog/how-long-can-us-citizen-stay-in-india/", "section": "Guides", "section_path": "/blog/", "breadcrumb": "US citizens in India",
    "type": "BlogPosting",
    "title": "How Long Can a US Citizen Stay in India? (180 Days a Year) — Whereday",
    "headline": "How long can a US citizen stay in India? (180 days a calendar year, e-visa options, worked example)",
    "description": "180 days in one calendar year on e-Tourist and paper tourist visas combined; the 30-day e-visa is 30 days from first arrival. Visa table, a worked count and longer-stay options.",
    "lede": "The 180-day calendar-year cap, which visa gives what, an invented three-trip count, what you can't do on a tourist visa and when a long stay becomes a tax question.",
    "published": "2026-12-18", "modified": "2026-12-18",
    "source": "how-long-can-us-citizen-stay-in-india.html",
})

PAGES.append({
    "path": "/blog/how-long-can-us-citizen-stay-in-vietnam/", "section": "Guides", "section_path": "/blog/", "breadcrumb": "US citizens in Vietnam",
    "type": "BlogPosting",
    "title": "How Long Can a US Citizen Stay in Vietnam? (90-Day E-Visa) — Whereday",
    "headline": "How long can a US citizen stay in Vietnam? (90-day e-visa, Phu Quoc 30 days, 183-day tax rule)",
    "description": "Up to 90 days per e-visa entry; US citizens need a visa, with a 30-day Phu Quoc exception. Why sites say 30 days, how days are counted, longer stays and the 183-day tax rule.",
    "lede": "The 90-day e-visa, why some pages still say 30 days, the Phu Quoc exception, how your days are counted, longer-stay options and when a long stay becomes a tax question.",
    "published": "2026-12-18", "modified": "2026-12-18",
    "source": "how-long-can-us-citizen-stay-in-vietnam.html",
})

PAGES.append({
    "path": "/blog/how-long-can-us-citizen-stay-in-ireland/", "section": "Guides", "section_path": "/blog/", "breadcrumb": "US citizen stay in Ireland",
    "type": "BlogPosting",
    "title": "How Long Can a US Citizen Stay in Ireland? 90 Days, Explained — Whereday",
    "headline": "How long can a US citizen stay in Ireland? (90 days, the officer\u2019s stamp, not Schengen)",
    "description": "Up to 90 days visa-free, but the officer\u2019s stamp sets your date. Ireland isn\u2019t in Schengen, and UK time is a separate clock. How to count and extend.",
    "lede": "Up to 90 days, set by the officer\u2019s stamp; why Ireland is a separate clock from Schengen and the UK, how extensions work and how to keep your own record.",
    "published": "2026-12-19", "modified": "2026-12-19",
    "image": "/screenshots/map-home.png", "image_alt": "Whereday map screen with invented sample data",
    "source": "how-long-can-us-citizen-stay-in-ireland.html",
})

PAGES.append({
    "path": "/blog/how-long-can-us-citizen-stay-in-australia/", "section": "Guides", "section_path": "/blog/", "breadcrumb": "US citizen stay in Australia",
    "type": "BlogPosting",
    "title": "How Long Can a US Citizen Stay in Australia? 3 Months per Entry — Whereday",
    "headline": "How long can a US citizen stay in Australia? (3 months per entry, ETA, 12 months)",
    "description": "Up to 3 months each time you enter on an ETA valid for 12 months. How the clock restarts, repeat visits, staying longer and how to keep count.",
    "lede": "Up to 3 months per entry on an ETA valid for 12 months; how repeat visits work, how to stay longer, why tax residency is a separate clock and how to keep your own record.",
    "published": "2026-12-19", "modified": "2026-12-19",
    "image": "/screenshots/map-home.png", "image_alt": "Whereday map screen with invented sample data",
    "source": "how-long-can-us-citizen-stay-in-australia.html",
})

PAGES.append({
    "path": "/blog/irish-citizenship-reckonable-residence/", "section": "Guides", "section_path": "/blog/", "breadcrumb": "Irish citizenship days",
    "type": "BlogPosting",
    "title": "Irish Citizenship: Count 1,826 Days and the 70-Day Rule — Whereday",
    "headline": "Irish citizenship: counting 1,826 days and the 70-day absence limit",
    "description": "What counts as reckonable residence, how the 70-day limit works in your final year, and how to rebuild the absences list, with an invented example worked through.",
    "lede": "The 1 + 4-in-8 structure, the 70 + 30-day limit and what is not reckonable, each tied to its statutory section, then a practical way to rebuild your absences.",
    "published": "2026-12-01", "modified": "2026-12-01",
    "source": "irish-citizenship-reckonable-residence.html",
})

PAGES.append({
    "path": "/blog/australian-citizenship-residence-requirement/", "section": "Guides", "section_path": "/blog/", "breadcrumb": "Australian citizenship days",
    "type": "BlogPosting",
    "title": "Australian citizenship residence requirement: counting the 4 years and 90 days — Whereday",
    "headline": "Australian citizenship residence requirement: counting the 4 years, 12 months and 90 days",
    "description": "The three counts in s.22 of the Citizenship Act, how to check them against the official Residence Calculator, and how to rebuild your trip list, with an invented example.",
    "lede": "The 4-year, 12-month and 90-day counts tied to s.22 of the Act, then a practical way to rebuild your trips and an invented example worked through under two day conventions.",
    "published": "2026-12-02", "modified": "2026-12-02",
    "source": "australian-citizenship-residence-requirement.html",
})

PAGES.append({
    "path": "/blog/new-zealand-citizenship-presence-requirement/", "section": "Guides", "section_path": "/blog/", "breadcrumb": "NZ citizenship days",
    "type": "BlogPosting",
    "title": "NZ Citizenship Presence: Count 1,350 Days and 240 a Year — Whereday",
    "headline": "NZ citizenship presence requirement: count 1,350 days and 240 a year",
    "description": "The 1,350-day and 240-days-a-year presence tests for NZ citizenship, what govt.nz leaves undefined, how to rebuild your dates, and an invented example worked two ways.",
    "lede": "The two day counts and their plain-English equivalents from govt.nz, the travel-day and 12-month questions the official pages do not answer, and a practical way to rebuild your dates.",
    "published": "2026-12-03", "modified": "2026-12-04",
    "source": "new-zealand-citizenship-presence-requirement.html",
})

PAGES.append({
    "path": "/blog/life360-location-history/", "section": "Guides", "section_path": "/blog/", "breadcrumb": "Life360 history",
    "type": "BlogPosting",
    "title": "Life360 Location History: How Far Back It Goes — Whereday",
    "headline": "Life360 location history: how far back it goes",
    "description": "Life360 shows 2 days on Free, 7 on Silver and 30 on Gold and Platinum. See why history has gaps and how to keep your own longer record.",
    "lede": "How many days of history Life360 shows on each plan, why you may see gaps or only 2 days, what it documents about exports, and how to keep a longer record of your own days.",
    "published": "2026-11-27", "modified": "2026-11-27",
    "source": "life360-location-history.html",
})

PAGES.append({
    "path": "/blog/apple-watch-location-history/", "section": "Guides", "section_path": "/blog/", "breadcrumb": "Apple Watch location history",
    "type": "BlogPosting",
    "title": "Apple Watch Location History: What It Keeps and How to Log It — Whereday",
    "headline": "Apple Watch location history: what it keeps and how to log it",
    "description": "Does Apple Watch keep a location history? See where workout routes, Find My and your iPhone store Watch location data, and how to keep your own log.",
    "lede": "Where each kind of Apple Watch location data lives, how to see a workout route, and how to record, sync and export your own continuous log.",
    "published": "2026-11-26", "modified": "2026-11-26",
    "source": "apple-watch-location-history.html",
})

PAGES.append({
    "path": "/blog/iphone-location-history-by-date/", "section": "Guides", "section_path": "/blog/", "breadcrumb": "Location history by date",
    "type": "BlogPosting",
    "title": "iPhone Location History by Date: See Where You Were on a Day — Whereday",
    "headline": "iPhone location history by date: see where you were on a specific day",
    "description": "Visited Places and Google Timeline can open a date. Significant Locations has no dates, iCloud and Find My keep no history. Photos can fill gaps.",
    "lede": "Which iPhone sources can jump to a date, how to rebuild a day when none were on, and how to make the next date answerable.",
    "published": "2026-11-22", "modified": "2026-12-08",
    "source": "iphone-location-history-by-date.html",
    "image": "/screenshots/map-home.png",
    "image_alt": "Whereday’s map home, with an invented day’s route coloured by place",
})

PAGES.append({
    "path": "/tools/visited-countries-map/", "section": "Tools", "section_path": "/tools/", "breadcrumb": "Visited countries map",
    "title": "Visited Countries Map From Your Location File — Whereday",
    "headline": "Map the countries you’ve visited from your own location file",
    "description": "Turn a GPX, KML, GeoJSON or Google Timeline file into a shaded map of visited countries, with dates for each. Nothing is uploaded; it runs in your browser.",
    "lede": "Drop in a file you already have. The map fills itself in from your points, and every country shows the dates behind it, so you can check each one.",
    "published": "2026-11-20", "modified": "2026-11-20", "local_file_tool": True, "source": "visited-countries-map.html",
})

PAGES.append({
    "path": "/tools/merge-gpx/", "section": "Tools", "section_path": "/tools/", "breadcrumb": "Merge GPX",
    "title": "Merge GPX Files: Combine or Join Tracks Free, No Upload — Whereday",
    "headline": "Merge, combine or join GPX files in your browser. Nothing is uploaded.",
    "description": "Combine or join GPX files in your browser. Three merge modes, duplicates dropped, gaps checked before you download. Nothing is uploaded.",
    "lede": "Join a recording split across days, devices or app restarts, a ride Strava split in two, or turn daily exports into one trip file. Choose what the merge does and check the result first.",
    "published": "2026-11-19", "modified": "2026-11-27", "local_file_tool": True, "source": "merge-gpx.html",
})

PAGES.append({
    "path": "/tools/gpx-editor/", "section": "Tools", "section_path": "/tools/", "breadcrumb": "GPX editor",
    "title": "GPX Editor Online, Free and Private (Nothing Uploaded) — Whereday",
    "headline": "Edit a GPX file in your browser: trim, split by day, hide home, reverse",
    "description": "Free GPX editor that runs in your browser. Trim, split by day or gap, hide your home, remove GPS spikes and reverse a track. Nothing is uploaded; no account.",
    "lede": "Clean up a recorded track before you share or archive it. Hide a home zone, split a long file by day, cut the ends and remove GPS spikes, then check what changed.",
    "published": "2026-11-25", "modified": "2026-11-25", "local_file_tool": True, "source": "gpx-editor.html",
})

PAGES.append({
    "path": "/tools/csv-to-gpx/", "section": "Tools", "section_path": "/tools/", "breadcrumb": "CSV to GPX",
    "title": "CSV to GPX Converter (and GPX to CSV), Free and Private — Whereday",
    "headline": "Convert CSV to GPX, or GPX to CSV, in your browser",
    "description": "Free CSV to GPX converter that runs in your browser. Detects latitude, longitude and time columns, writes a track or waypoints, and converts GPX back to CSV. Nothing is uploaded.",
    "lede": "Convert a CSV of coordinates to a GPX file, or a GPX file to CSV, in your browser. Nothing is uploaded.",
    "published": "2026-11-25", "modified": "2026-11-25", "local_file_tool": True, "source": "csv-to-gpx.html",
})

PAGES.append({
    "path": "/tools/kml-to-csv/", "section": "Tools", "section_path": "/tools/", "breadcrumb": "KML to CSV",
    "title": "KML to CSV Converter (KMZ too, no upload) — Whereday",
    "headline": "Convert KML or KMZ to CSV, and CSV to KML, in your browser",
    "description": "Convert KML or KMZ to CSV for Excel or Google Sheets, or CSV to KML, in your browser. One row per placemark or per vertex, a report of what was skipped, and nothing is uploaded.",
    "lede": "Drop a KML or KMZ to get a CSV for Excel or Google Sheets, or drop a CSV to get a KML. The file stays in your browser.",
    "published": "2026-11-26", "modified": "2026-11-26", "local_file_tool": True, "source": "kml-to-csv.html",
})

PAGES.append({
    "path": "/tools/kmz-to-gpx/", "section": "Tools", "section_path": "/tools/", "breadcrumb": "KMZ to GPX",
    "title": "KMZ to GPX Converter (and GPX to KMZ), No Upload — Whereday",
    "headline": "Convert KMZ to GPX, or GPX to KMZ, in your browser",
    "description": "Convert KMZ to GPX or GPX to KMZ in your browser. See which file inside the KMZ was read and what was kept or dropped before you download. Nothing is uploaded.",
    "lede": "Drop a KMZ, KML or GPX file. A report shows what was converted and what was left out, and the file never leaves this device.",
    "published": "2026-11-27", "modified": "2026-11-27", "local_file_tool": True, "source": "kmz-to-gpx.html",
})

PAGES.append({
    "path": "/tools/kml-to-gpx/", "section": "Tools", "section_path": "/tools/", "breadcrumb": "KML ⇄ GPX",
    "title": "KML to GPX Converter (and GPX to KML), Free and Private — Whereday",
    "headline": "Convert KML to GPX, or GPX to KML, in your browser",
    "description": "Convert KML to GPX or GPX to KML in your browser. Keeps gx:Track times and elevation, reports what was skipped, and nothing is uploaded. Free, no account.",
    "lede": "See what was kept and what was dropped before you download. Google Earth gx:Track timestamps become GPX times, and GPX times come back out as gx:Track.",
    "published": "2026-11-22", "modified": "2026-11-27", "local_file_tool": True, "source": "kml-to-gpx.html",
})

PAGES.append({
    "path": "/tools/kml-viewer/", "section": "Tools", "section_path": "/tools/", "breadcrumb": "KML viewer",
    "title": "KML & KMZ Viewer: See Your File on a Map, Nothing Uploaded — Whereday",
    "headline": "View a KML or KMZ file on a world map",
    "description": "Free KML and KMZ viewer: see your file on a world map, in your browser. Placemarks, paths and polygons over country borders. No upload, no account.",
    "lede": "See a KML or KMZ on a world map, in your browser, nothing uploaded: placemarks, paths and polygons over country borders, plus a plain list of what the viewer does not draw.",
    "published": "2026-11-23", "modified": "2026-12-18", "local_file_tool": True, "source": "kml-viewer.html",
})

PAGES.append({
    "path": "/tools/geojson-viewer/", "section": "Tools", "section_path": "/tools/", "breadcrumb": "GeoJSON viewer",
    "title": "GeoJSON Viewer, Free and Private (Nothing Uploaded) — Whereday",
    "headline": "Open a GeoJSON file in your browser",
    "description": "View and check a GeoJSON file in your browser: feature counts, times and what was skipped, then export points and lines to GPX or KML. Nothing is uploaded. Free, no account.",
    "lede": "See what is inside a GeoJSON file without uploading it, with an honest list of anything skipped, then save GPX or KML and see exactly what each export drops.",
    "published": "2026-11-24", "modified": "2026-11-24", "local_file_tool": True, "source": "geojson-viewer.html",
})

PAGES.append({
    "path": "/tools/substantial-presence-test-calculator/", "section": "Tools", "section_path": "/tools/", "breadcrumb": "Substantial presence test",
    "title": "Substantial Presence Test Calculator (IRS 183-Day Rule) — Whereday",
    "headline": "Substantial presence test calculator",
    "description": "Work out the IRS substantial presence test from your dates: weighted days for three years, the 31-day check and what is left this year. Nothing is uploaded.",
    "lede": "Count your US days, apply the IRS weights and see every step, in your browser. A count, not tax advice.",
    "published": "2026-11-23", "modified": "2026-11-23", "local_file_tool": True, "source": "substantial-presence-test-calculator.html",
})

PAGES.append({
    "path": "/tools/naturalization-physical-presence-calculator/", "section": "Tools", "section_path": "/tools/", "breadcrumb": "Citizenship physical presence",
    "title": "US Citizenship Physical Presence Calculator (N-400) — Whereday",
    "headline": "US citizenship physical presence calculator (N-400)",
    "description": "Check 913 days of physical presence, continuous residence breaks and your earliest N-400 filing date from your trips abroad. Local-only: nothing is uploaded.",
    "lede": "List your trips and see days present, absences that risk continuous residence and the 90-day early filing date, with the working. A count, not legal advice.",
    "published": "2026-11-28", "modified": "2026-11-28", "local_file_tool": True, "source": "naturalization-physical-presence-calculator.html",
})

PAGES.append({
    "path": "/tools/statutory-residence-test-calculator/", "section": "Tools", "section_path": "/tools/", "breadcrumb": "UK statutory residence test",
    "title": "UK Statutory Residence Test Calculator (Midnight Days) — Whereday",
    "headline": "UK statutory residence test day counter",
    "description": "Count UK midnight days by tax year from your own dates, then check the automatic tests, the 90-day and country ties and the deeming rule. Nothing is uploaded.",
    "lede": "Turn a Country Days CSV or typed stays into UK days under the midnight rule and see every step, in your browser. A count, not tax advice.",
    "published": "2026-11-29", "modified": "2026-11-29", "local_file_tool": True, "source": "statutory-residence-test-calculator.html",
})

PAGES.append({
    "path": "/tools/schengen-calculator/", "section": "Tools", "section_path": "/tools/", "breadcrumb": "Schengen calculator",
    "title": "Schengen Calculator: 90/180 Days Left and Last Legal Day — Whereday",
    "headline": "Schengen 90/180 calculator",
    "description": "Enter your Schengen trips to see days used, days left, your last legal day and when days come back. Runs in your browser; nothing is uploaded.",
    "lede": "Enter past and planned trips to see days used and left, the last legal day of a stay, the earliest date for your next stay and the day a planned trip would break the rule. A count, not a ruling.",
    "published": "2026-12-09", "modified": "2026-12-09", "local_file_tool": True, "source": "schengen-calculator.html",
})

PAGES.append({
    "path": "/tools/uk-ilr-absence-calculator/", "section": "Tools", "section_path": "/tools/", "breadcrumb": "UK ILR absences",
    "title": "UK ILR Absence Calculator: 180 Days in Any 12 Months — Whereday",
    "headline": "UK ILR and citizenship absence calculator",
    "description": "Check 180 days in any rolling 12-month window for ILR, plus the 450 and 90-day British citizenship limits, from your trips. Nothing is uploaded.",
    "lede": "List your trips outside the UK and find the worst rolling 12-month window, the 450 and 90-day citizenship check and the headroom, with every step shown. A count, not legal advice.",
    "published": "2026-11-30", "modified": "2026-11-30", "local_file_tool": True, "source": "uk-ilr-absence-calculator.html",
})

PAGES.append({
    "path": "/tools/pr-residency-obligation-calculator/", "section": "Tools", "section_path": "/tools/", "breadcrumb": "Canada PR residency days",
    "title": "Canada PR Residency Obligation Calculator (730 Days) — Whereday",
    "headline": "Canada PR residency obligation calculator",
    "description": "Check the 730-day PR residency obligation from your trips or a Country Days CSV: days in Canada, shortfall and how long you can still be away. Nothing is uploaded.",
    "lede": "List your trips outside Canada, pick the date you will apply or be examined, and see your 730-day count with every step. A count, not legal advice.",
    "published": "2026-12-03", "modified": "2026-12-03", "local_file_tool": True, "source": "pr-residency-obligation-calculator.html",
})

PAGES.append({
    "path": "/tools/nz-citizenship-presence-calculator/", "section": "Tools", "section_path": "/tools/", "breadcrumb": "NZ citizenship days",
    "title": "NZ Citizenship Presence Calculator (1,350 & 240 Days) — Whereday",
    "headline": "NZ citizenship presence calculator",
    "description": "Count the 1,350 days and 240 days a year for NZ citizenship from your trips or a Country Days CSV, and find the earliest date to apply. Nothing is uploaded.",
    "lede": "List your trips outside New Zealand and see your days in each of the 5 years before you apply, the total against 1,350, and the earliest date you could apply, with every step. A count, not legal advice.",
    "published": "2026-12-04", "modified": "2026-12-04", "local_file_tool": True, "source": "nz-citizenship-presence-calculator.html",
})

PAGES.append({
    "path": "/tools/irish-citizenship-calculator/", "section": "Tools", "section_path": "/tools/", "breadcrumb": "Irish citizenship calculator",
    "title": "Irish Citizenship Calculator: 1,825 Days and the 70-Day Rule — Whereday",
    "headline": "Irish citizenship calculator",
    "description": "Check the 70-day absence limit in your final year and 1,825 days of reckonable residence from your trips or a Country Days CSV, and find the earliest date to apply. Nothing is uploaded.",
    "lede": "Enter your trips and excluded periods to see full days abroad in the final year against 70, reckonable days in the 4-in-8 part against 1,460, and the earliest application date. A count, not legal advice; the official residency calculator is the one to confirm in.",
    "published": "2026-12-13", "modified": "2026-12-13", "local_file_tool": True, "source": "irish-citizenship-calculator.html",
})

PAGES.append({
    "path": "/tools/australian-citizenship-calculator/", "section": "Tools", "section_path": "/tools/", "breadcrumb": "Australian citizenship days",
    "title": "Australian Citizenship Calculator: 4 Years, 12 Months PR, 90 Days — Whereday",
    "headline": "Australian citizenship residence calculator",
    "description": "Check the three residence limits for Australian citizenship (4 years, 12 months as a permanent resident, 90 days away) from your trips or a Country Days CSV, and find the earliest date to apply. Nothing is uploaded.",
    "lede": "Enter your dates and trips to see each of the three checks with its margin, the earliest day you could lodge, and how the two travel-day conventions compare. A guide only; the official Residence Calculator is the authority.",
    "published": "2026-12-10", "modified": "2026-12-10", "local_file_tool": True, "source": "australian-citizenship-calculator.html",
})

PAGES.append({
    "path": "/tools/canadian-citizenship-calculator/", "section": "Tools", "section_path": "/tools/", "breadcrumb": "Canadian citizenship calculator",
    "title": "Canadian Citizenship Calculator: 1,095 Days Physical Presence — Whereday",
    "headline": "Canadian citizenship calculator: 1,095 days of physical presence",
    "description": "Count the 1,095 days in the 5 years before you sign, the 730 PR days and the half-day credit, from your trips, and find the earliest date you could sign. Nothing is uploaded.",
    "lede": "Enter your PR date, your trips out of Canada and the date you plan to sign, and see your days with every step and the earliest signing date. A count, not legal advice: IRCC’s calculator is authoritative.",
    "published": "2026-12-06", "modified": "2026-12-06", "local_file_tool": True, "source": "canadian-citizenship-calculator.html",
})

RELATED = {
 '/blog/apple-maps-history/': [
     ('/blog/google-maps-visited-places/', 'Meant Google Maps instead?', 'See visited places in Google Maps Timeline.'),
     ('/compare/location-history-apps-iphone/', 'Which apps record places automatically?', 'Compare Apple, Google and third-party loggers on export and privacy.')],
 '/tools/geojson-viewer/': [
     ('/tools/gpx-viewer/', 'Check the GPX you saved',
      'Open the exported GPX and compare points, segments and times.'),
     ('/tools/kml-viewer/', 'Check the KML you saved',
      'Open the exported KML and see its placemarks and tracks.'),
     ('/blog/gpx-kml-geojson-location-history/', 'Choose between GPX, KML, GeoJSON and CSV',
      'See what each format keeps, with the same invented trip.')],
 '/tools/kml-viewer/': [
     ('/tools/kml-to-gpx/', 'Convert this to GPX',
      'Turn KML into GPX locally, keeping gx:Track times.'),
     ('/tools/kmz-to-gpx/', 'Convert this KMZ to GPX',
      'Unzip a KMZ in your browser and convert it, or turn a GPX into a KMZ.'),
     ('/tools/gpx-viewer/', 'Check a GPX file',
      'View a GPX route, points and timestamps without uploading it.'),
     ('/blog/gpx-kml-geojson-location-history/', 'Choose between GPX, KML, GeoJSON and CSV',
      'See what each format keeps, with the same invented trip.'),
     ('/tools/geojson-viewer/', 'Open a GeoJSON file',
      'View a GeoJSON file locally and save points and lines as GPX or KML.')],
 '/tools/kml-to-csv/': [
     ('/tools/kml-viewer/', 'Look inside a KML or KMZ first',
      'See placemarks, lines, polygons and what the viewer skips, without uploading the file.'),
     ('/tools/kml-to-gpx/', 'Convert KML to GPX',
      'Keep gx:Track times and see what was dropped.'),
     ('/tools/csv-to-gpx/', 'Convert a CSV to GPX',
      'Turn a spreadsheet of coordinates into a GPX track or waypoints.'),
     ('/blog/gpx-to-google-maps/', 'Put it on Google Maps',
      'Import a GPX into My Maps on a computer, then view it on iPhone.')],
 '/tools/csv-to-gpx/': [
     ('/tools/gpx-viewer/', 'Check the converted GPX',
      'Open it in the GPX viewer and compare points, segments and times.'),
     ('/tools/gpx-editor/', 'Trim or split the result',
      'Cut the ends, split by day or hide your home, without uploading it.'),
     ('/tools/merge-gpx/', 'Merge several GPX files',
      'Join converted files into one, without uploading them.'),
     ('/blog/record-iphone-route-gpx/', 'Record your next route',
      'Record in Whereday and export points as GPX.')],
 '/tools/gpx-editor/': [
     ('/tools/merge-gpx/', 'Merge several GPX files',
      'Join daily or split files into one, without uploading them.'),
     ('/tools/gpx-viewer/', 'Check the edited file',
      'Open it in the GPX viewer and compare points, segments and times.'),
     ('/tools/kml-to-gpx/', 'Convert KML to GPX or back',
      'Keep gx:Track times and see what was dropped.'),
     ('/blog/gpx-to-google-maps/', 'Too big for My Maps? Split it, then import',
      'Split by day, then import one file per layer.'),
     ('/blog/record-iphone-route-gpx/', 'Record your next route',
      'Record in Whereday and export points as GPX.')],
 '/tools/kmz-to-gpx/': [
     ('/tools/kml-viewer/', 'Look inside the KMZ first',
      'See placemarks, lines, polygons and what the viewer skips, without uploading the file.'),
     ('/tools/kml-to-csv/', 'Convert KML or KMZ to CSV',
      'Get one row per placemark or per vertex for Excel or Google Sheets.'),
     ('/tools/gpx-viewer/', 'Check the GPX you saved',
      'Open it in the GPX viewer and compare points, segments and times.'),
     ('/blog/record-iphone-route-gpx/', 'Record your next route',
      'Record in Whereday and export points as GPX.')],
 '/tools/kml-to-gpx/': [
     ('/tools/kmz-to-gpx/', 'Have a KMZ? Convert it to GPX',
      'Unzip the KMZ in your browser and see which files were ignored.'),
     ('/tools/gpx-viewer/', 'Check the converted GPX',
      'Open it in the GPX viewer and compare points, segments and times.'),
     ('/tools/merge-gpx/', 'Merge several converted files',
      'Combine GPX files into one, without uploading them.'),
     ('/blog/gpx-kml-geojson-location-history/', 'Choose between GPX, KML, GeoJSON and CSV',
      'See what each format keeps, with the same invented trip.'),
     ('/blog/gpx-to-google-maps/', 'Put it on Google Maps or Earth', 'Import the GPX into My Maps on a computer, then view it on iPhone.')],
 '/blog/google-maps-timeline/': [
     ('/blog/google-maps-visited-places/', 'See every place you’ve been', 'Places tab, one place’s visits, and why the list is empty.'),
     ('/blog/google-maps-timeline-iphone/', 'Timeline on iPhone', 'Find, back up and export it on iPhone.'),
     ('/blog/android-location-history/', 'Timeline on Android', 'Open it, fix gaps and export it.'),
     ('/blog/import-google-timeline-iphone/', 'Import a Google Timeline export', 'Preview visits and points before saving anything.'),
     ('/compare/google-maps-timeline/', 'Compare Whereday and Google Timeline', 'Recording, storage, backup and export side by side.')],
 '/blog/android-location-history/': [
     ('/blog/google-maps-visited-places/', 'See every place you’ve been', 'Places tab, one place’s visits, and why the list is empty.'),
     ('/blog/google-maps-timeline/', 'Is Timeline still available?', 'Where to find it on each device, and why it may be empty.'),
     ('/blog/google-maps-timeline-iphone/', 'On iPhone instead?', 'Find Timeline, back it up and export it on iPhone.'),
     ('/blog/import-google-timeline-iphone/', 'Import a Google Timeline export', 'Preview visits and points before saving anything.'),
     ('/tools/google-timeline-inspector/', 'Check what is inside your export', 'Inspect a Timeline JSON locally in your browser.'),
     ('/blog/google-timeline-json-formats/', 'Understand the JSON formats', 'See what each Google Timeline export contains.')],
 '/blog/google-maps-timeline-iphone/': [
     ('/blog/google-maps-timeline/', 'Is Timeline still available?', 'Where to find it on each device, and why it may be empty.'),
     ('/blog/import-google-timeline-iphone/', 'Import a saved Google JSON', 'Preview visits and points before saving anything.'),
     ('/tools/google-timeline-inspector/', 'Check what is inside your export', 'Inspect a Timeline JSON locally in your browser.'),
     ('/compare/google-maps-timeline/', 'Compare Whereday and Google Timeline', 'Recording, storage, backup and export side by side.'),
     ('/compare/google-timeline-alternatives-iphone/', 'Leaving Timeline?', 'Compare apps that can replace it, by Google export format.')],
 '/blog/iphone-photos-map/': [
     ('/docs/photos/', 'Read the photo feature reference',
      'Matching order, the 15-minute window, privacy and controls.'),
     ('/blog/view-location-history-iphone/', 'Looking for where you were?',
      'Check Apple Maps, Google Timeline and Whereday.'),
     ('/blog/missing-location-history-iphone/', 'Gaps on a day?',
      'Photos can only be matched on days with records; check why records are missing.')],
 '/tools/visited-countries-map/': [
     ('/tools/country-days-calculator/', 'Count days instead of countries',
      'Check Schengen 90/180, rolling windows and 183-day totals from a Country Days CSV.'),
     ('/blog/track-days-in-country-iphone/', 'Record the countries automatically',
      'See how Whereday records country days on your iPhone.'),
     ('/tools/merge-gpx/', 'Merge several files first',
      'Combine daily GPX files into one before you map them.')],
 '/tools/merge-gpx/': [
     ('/tools/kmz-to-gpx/', 'Have KMZ? Convert it to GPX first',
      'Convert KMZ to GPX in your browser and see what was kept.'),
     ('/tools/kml-to-gpx/', 'Have KML? Convert it to GPX first',
      'Convert KML to GPX in your browser and see what was kept.'),
     ('/tools/gpx-viewer/', 'Check the merged file',
      'Open it in the GPX viewer and compare points, segments and times.'),
     ('/blog/check-gpx-file/', 'Understand GPX warnings',
      'Follow a worked example of gaps, missing times and segments.'),
     ('/blog/record-iphone-route-gpx/', 'Record your next route',
      'Record in Whereday and export points as GPX.'),
     ('/tools/gpx-editor/', 'Cut or split the result',
      'Trim, split by day or hide your home in the GPX editor.'),
     ('/tools/csv-to-gpx/', 'Have a CSV of coordinates?',
      'Convert it to GPX first, then merge it with other files.')],
 '/tools/gpx-viewer/': [
     ('/tools/kml-to-gpx/', 'Have a KML file? Convert it first',
      'Convert KML to GPX locally, with a report of what was kept.'),
     ('/tools/merge-gpx/', 'Have several files? Merge them first',
      'Combine daily or split GPX files into one, without uploading them.'),
     ('/blog/check-gpx-file/', 'Follow the worked GPX check',
      'Expected counts and warnings for an invented five-point file.'),
     ('/tools/geojson-viewer/', 'Open a GeoJSON file',
      'View a GeoJSON file locally and save points and lines as GPX or KML.'),
     ('/tools/gpx-editor/', 'Trim or split this file',
      'Cut the ends, split by day or hide your home, without uploading it.'),
     ('/tools/csv-to-gpx/', 'Have a CSV and need GPX?',
      'Convert a CSV of coordinates to GPX, or a GPX to CSV, locally.')],
 '/blog/green-card-time-outside-us/': [
    ('/blog/i94-travel-history/', 'Read your I-94 history',
      'What the CBP list shows, what it misses and how to fix gaps.'),
     ('/tools/naturalization-physical-presence-calculator/', 'Counting for US citizenship?',
      'Check physical presence and continuous residence from your trip list.'),
     ('/blog/find-your-travel-history/', 'Find the dates for your trips',
      'Check past trips against official and personal records.'),
     ('/tools/country-days-calculator/', 'Count the days',
      'Count days per country from a Country Days CSV.'),
     ('/blog/track-days-in-country-iphone/', 'Record the dates automatically',
      'See how Whereday records country days and adds a missing stay.'),
     ('/blog/canada-pr-residency-obligation/', 'The Canadian equivalent', 'Count 730 days in 5 years to keep Canadian PR status.')],
 '/blog/i94-travel-history/': [
     ('/blog/find-your-travel-history/', 'Find the dates for your trips', 'Request CBP records and combine them with personal ones.'),
     ('/tools/naturalization-physical-presence-calculator/', 'Counting for US citizenship?', 'Check physical presence from your trip list.'),
     ('/blog/track-days-in-country-iphone/', 'Record the dates automatically', 'See how Whereday records country days.'),
     ('/tools/country-days-calculator/', 'Count the days', 'Count days per country from a Country Days CSV.')],
 '/blog/find-your-travel-history/': [
    ('/blog/i94-travel-history/', 'Read your I-94 history',
      'What the CBP list shows, what it misses and how to fix gaps.'),
     ('/tools/naturalization-physical-presence-calculator/', 'Counting for US citizenship?',
      'Turn a checked trip list into physical presence and continuous residence counts.'),
     ('/blog/track-days-in-country-iphone/', 'Record the dates automatically',
      'See how Whereday records country days and adds a missing stay.'),
     ('/tools/country-days-calculator/', 'Count the days',
      'Count days per country from a Country Days CSV.'),
     ('/tools/visited-countries-map/', 'Map the countries',
      'Turn a location file into a list of countries visited.'),
     ('/blog/how-long-can-us-citizen-stay-in-canada/', 'Going the other way? US citizens in Canada', 'Six months per entry, Entry/Exit records and the 183-day tax test.')],
 '/blog/gpx-to-google-maps/': [
     ('/tools/gpx-viewer/', 'View it without uploading',
      'See the route, point counts and dates locally in your browser.'),
     ('/tools/merge-gpx/', 'Combine several files first',
      'Merge daily GPX files into one trip file.'),
     ('/blog/record-iphone-route-gpx/', 'Record and export your own route',
      'Record in Whereday and export Points as GPX.'),
     ('/tools/kml-to-gpx/', 'Need KML for Google Earth?',
      'Convert GPX to KML in your browser, or KML back to GPX.')],
 '/blog/what-is-a-gpx-file/': [
     ('/tools/gpx-viewer/', 'Open your GPX file',
      'See the route, point counts and dates locally in your browser.'),
     ('/blog/check-gpx-file/', 'Check it before importing',
      'Follow a worked example of warnings, gaps and segments.'),
     ('/blog/record-iphone-route-gpx/', 'Record your own route',
      'Record in Whereday and export Points as GPX.'),
     ('/blog/view-location-history-iphone/', 'Find your iPhone location history',
      'See where Apple Maps, Google Timeline and Whereday keep your visits.'),
     ('/blog/gpx-to-google-maps/', 'Put it on Google Maps', 'Import the GPX into My Maps on a computer, then view it on iPhone.'),
     ('/tools/csv-to-gpx/', 'Convert a CSV to GPX',
      'Turn a spreadsheet of coordinates into a GPX track or waypoints, locally.')],
 '/blog/export-iphone-location-history/': [
     ('/blog/significant-locations-iphone/', 'Understand Significant Locations', 'What Apple keeps and why it has no export.'),
     ('/tools/google-timeline-inspector/', 'Convert Google Timeline JSON to GPX', 'Check the file and download GPX, locally.'),
     ('/blog/record-iphone-route-gpx/', 'Record a route as GPX', 'Record in Whereday and export points as GPX.'),
     ('/blog/gpx-kml-geojson-location-history/', 'Compare GPX, CSV and other formats', 'Pick a format using the same invented trip.'),
     ('/blog/gpx-to-google-maps/', 'Put the export on Google Maps', 'Import the GPX into My Maps on a computer, then view it on iPhone.')],
 '/blog/check-gpx-file/': [
     ('/tools/kml-to-gpx/', 'Convert KML to GPX or back',
      'Keep gx:Track times and see what was dropped.'),
     ('/tools/merge-gpx/', 'Merge several GPX files into one',
      'Keep segments separate so viewers don’t draw lines across gaps.'),
     ('/blog/gpx-kml-geojson-location-history/', 'Choose another file format',
      'Compare GPX, KML, GeoJSON and CSV with the same invented trip.')],
 '/blog/iphone-location-history-by-date/': [
     ('/blog/apple-maps-history/', 'Does Apple Maps have a timeline?', 'What Maps keeps.'),
     ('/blog/view-location-history-iphone/', 'Check every kind of iPhone history', 'Apple Maps, Google Timeline and Whereday, by source.'),
     ('/blog/iphone-photos-map/', 'See your photos on a map', 'Use photos as dated evidence of where you were.'),
     ('/docs/timeline-outings/', 'Review a day in Whereday', 'Date chips, Pick a day and outings.')],
 '/blog/find-my-location-history/': [
     ('/blog/apple-watch-location-history/', 'Using an Apple Watch?', 'See where workout routes, Find My and the iPhone keep Watch location data.'),
     ('/blog/iphone-location-history-by-date/', 'Looking for one specific day?', 'Which sources can jump to a date, and how to rebuild a day without them.'),
     ('/blog/find-your-travel-history/', 'Rebuild past travel', 'Find where you were on past trips from the sources that kept it.'),
     ('/blog/significant-locations-iphone/', 'Check Significant Locations and Visited Places',
      'See the two Apple features that do remember places, and why neither exports.'),
     ('/blog/view-location-history-iphone/', 'Find any iPhone location history',
      'Check Apple Maps, Google Timeline and Whereday, and choose the right download.')],
 '/blog/canada-pr-residency-obligation/': [
     ('/tools/pr-residency-obligation-calculator/', 'Count your 730 days', 'Enter your trips or a Country Days CSV and see how long you can still be away.'),
     ('/blog/canadian-citizenship-physical-presence/', 'Applying for citizenship?', 'Count 1,095 days and list your absences.'),
     ('/tools/country-days-calculator/', 'Count days from a CSV', 'Check rolling windows and calendar-year totals.'),
     ('/blog/track-days-in-country-iphone/', 'Record the dates automatically', 'See how Whereday records country days and exports the CSV.'),
     ('/blog/find-your-travel-history/', 'Find the dates for your trips', 'Check past trips against official and personal records.'),
     ('/blog/183-day-rule/', 'Which 183-day rule do you mean?', 'Tax residence is a separate test.')],
 '/blog/canadian-citizenship-physical-presence/': [
     ('/blog/irish-citizenship-reckonable-residence/', 'Applying for Irish citizenship?', 'Count 1,826 days and the 70-day limit.'),
     ('/blog/new-zealand-citizenship-presence-requirement/', 'Applying in New Zealand instead?', 'Count 1,350 days and 240 a year.'),
     ('/blog/canada-pr-residency-obligation/', 'Keeping PR status?', 'The 730-day residency obligation.'),
     ('/tools/canadian-citizenship-calculator/', 'Check your dates with our calculator', 'Count 1,095 days and find the earliest date you could sign.'),
     ('/tools/pr-residency-obligation-calculator/', 'Keeping PR status? Count your 730 days', 'Check days in Canada and how long you can still be away.')],
 '/blog/australian-citizenship-residence-requirement/': [
     ('/blog/how-long-can-us-citizen-stay-in-australia/', 'Visiting Australia first?', 'Up to 3 months per entry on an ETA.'),
     ('/tools/australian-citizenship-calculator/', 'Check your dates with the calculator', 'Three checks, the earliest lodgement day and both travel-day conventions.'),
     ('/blog/canadian-citizenship-physical-presence/', 'Applying in Canada instead?', 'Count 1,095 days and list your absences.'),
     ('/blog/irish-citizenship-reckonable-residence/', 'Applying in Ireland instead?', 'Count 1,826 days and the 70-day limit.'),
     ('/tools/country-days-calculator/', 'Count days outside Australia', 'Check 365-day and 1,461-day rolling windows.'),
     ('/blog/track-days-in-country-iphone/', 'Record the dates automatically', 'See how Whereday records country days and exports the CSV.'),
     ('/blog/new-zealand-citizenship-presence-requirement/', 'Applying in New Zealand instead?', 'Count 1,350 days and 240 a year.')],
 '/blog/irish-citizenship-reckonable-residence/': [
     ('/tools/country-days-calculator/', 'Count days in other countries', 'Check rolling windows and calendar-year totals.'),
     ('/blog/track-days-in-country-iphone/', 'Record the dates automatically', 'See how Whereday records country days and exports the CSV.'),
     ('/blog/find-your-travel-history/', 'Find the dates for your trips', 'Check past trips against official and personal records.'),
     ('/blog/canadian-citizenship-physical-presence/', 'Applying in Canada instead?', 'Count 1,095 days and list your absences.'),
     ('/tools/uk-ilr-absence-calculator/', 'Applying in the UK instead?', 'Check ILR absences and the British citizenship limits.'),
     ('/blog/new-zealand-citizenship-presence-requirement/', 'Applying in New Zealand instead?', 'Count 1,350 days and 240 a year.'),
     ('/tools/irish-citizenship-calculator/', 'Check your dates with the calculator', 'Full days abroad against 70, reckonable days against 1,460 and the earliest date.')],
 '/blog/how-long-can-us-citizen-stay-in-uk/': [
     ('/blog/how-long-can-us-citizen-stay-in-ireland/', 'Heading to Ireland too?', '90 days at most, set by the stamp; a separate clock from Schengen and the UK.'),
     ('/tools/country-days-calculator/', 'Count your days', 'Check rolling windows and calendar-year totals.'),
     ('/blog/track-days-in-country-iphone/', 'Record the dates automatically', 'See how Whereday records country days and exports the CSV.'),
     ('/blog/183-day-rule/', 'Which 183-day rule do you mean?', 'Why 183 days is a tax concept, not an immigration one.'),
     ('/blog/how-long-can-us-citizen-stay-in-philippines/', 'Heading to the Philippines?', 'Thirty days, extensions at BI and the ECC after six months.')],
 '/blog/how-long-can-us-citizen-stay-in-philippines/': [
     ('/blog/how-long-can-us-citizen-stay-in-australia/', 'Heading to Australia?', 'Up to 3 months per entry on an ETA.'),
     ('/blog/how-long-can-us-citizen-stay-in-mexico/', 'Heading to Mexico instead?', 'Up to 180 days per entry, the officer’s date and the FMM.'),
     ('/blog/how-long-can-us-citizen-stay-in-canada/', 'Heading to Canada instead?', 'Six months per entry, Entry/Exit records and the 183-day tax test.'),
     ('/blog/how-long-can-us-citizen-stay-in-uk/', 'Heading to the UK instead?', 'Six months per visit, the ETA and repeat visits.'),
     ('/blog/how-long-can-us-citizen-stay-in-europe/', 'Heading to Europe instead?', 'Ninety days in 180 across Schengen.'),
     ('/tools/country-days-calculator/', 'Count your days', 'Check rolling windows and calendar-year totals.'),
     ('/blog/track-days-in-country-iphone/', 'Record the dates automatically', 'See how Whereday records country days and exports the CSV.'),
     ('/blog/183-day-rule/', 'Which 183-day rule do you mean?', 'Why 183 days is a tax concept, not an immigration one.'),
     ('/blog/find-your-travel-history/', 'Find the dates for your trips', 'Check past trips against official and personal records.'),
     ('/compare/days-in-country-tracker-apps/', 'Compare days-in-country tracker apps', 'Side by side.'),
     ('/blog/how-long-can-us-citizen-stay-in-thailand/', 'Heading to Thailand?', '30 days since Sept 2026, one 30-day extension.'),
     ('/blog/how-long-can-us-citizen-stay-in-vietnam/', 'Heading to Vietnam?', 'Up to 90 days per e-visa entry; Phu Quoc 30 days.')],
  '/blog/how-long-can-us-citizen-stay-in-thailand/': [
     ('/blog/how-long-can-us-citizen-stay-in-australia/', 'Heading to Australia?', 'Up to 3 months per entry on an ETA.'),
     ('/tools/country-days-calculator/', 'Count your days', 'Check rolling windows and calendar-year totals.'),
     ('/blog/track-days-in-country-iphone/', 'Record the dates automatically', 'See how Whereday records country days and exports the CSV.'),
     ('/blog/183-day-rule/', 'Which 183-day rule do you mean?', 'Why 183 days is a tax concept, not an immigration one.'),
     ('/compare/days-in-country-tracker-apps/', 'Compare days-in-country tracker apps', 'Side by side.'),
     ('/blog/how-long-can-us-citizen-stay-in-philippines/', 'Heading to the Philippines?', 'Thirty days, extensions at BI and the ECC after six months.'),
     ('/blog/how-long-can-us-citizen-stay-in-japan/', 'Heading to Japan?', 'Up to 90 days per visa-free entry.'),
     ('/blog/how-long-can-us-citizen-stay-in-india/', 'Heading to India?', '180 days a calendar year on tourist visas.'),
     ('/blog/how-long-can-us-citizen-stay-in-vietnam/', 'Heading to Vietnam?', 'Up to 90 days per e-visa entry; Phu Quoc 30 days.')],
  '/blog/how-long-can-us-citizen-stay-in-japan/': [
     ('/blog/how-long-can-us-citizen-stay-in-australia/', 'Heading to Australia?', 'Up to 3 months per entry on an ETA.'),
     ('/tools/country-days-calculator/', 'Count your days', 'Check rolling windows and calendar-year totals.'),
     ('/blog/track-days-in-country-iphone/', 'Record the dates automatically', 'See how Whereday records country days and exports the CSV.'),
     ('/compare/days-in-country-tracker-apps/', 'Compare days-in-country tracker apps', 'Side by side.'),
     ('/blog/how-long-can-us-citizen-stay-in-thailand/', 'Heading to Thailand?', '30 days since Sept 2026, one 30-day extension.'),
     ('/blog/how-long-can-us-citizen-stay-in-india/', 'Heading to India?', '180 days a calendar year on tourist visas.')],
  '/blog/how-long-can-us-citizen-stay-in-india/': [
     ('/blog/how-long-can-us-citizen-stay-in-australia/', 'Heading to Australia?', 'Up to 3 months per entry on an ETA.'),
     ('/tools/country-days-calculator/', 'Count your days', 'Check rolling windows and calendar-year totals.'),
     ('/blog/track-days-in-country-iphone/', 'Record the dates automatically', 'See how Whereday records country days and exports the CSV.'),
     ('/blog/183-day-rule/', 'Which 183-day rule do you mean?', 'Why 183 days is a tax concept, not an immigration one.'),
     ('/compare/days-in-country-tracker-apps/', 'Compare days-in-country tracker apps', 'Side by side.'),
     ('/blog/how-long-can-us-citizen-stay-in-thailand/', 'Heading to Thailand?', '30 days since Sept 2026, one 30-day extension.'),
     ('/blog/how-long-can-us-citizen-stay-in-japan/', 'Heading to Japan?', 'Up to 90 days per visa-free entry.'),
     ('/blog/how-long-can-us-citizen-stay-in-vietnam/', 'Heading to Vietnam?', 'Up to 90 days per e-visa entry; Phu Quoc 30 days.')],
  '/blog/how-long-can-us-citizen-stay-in-australia/': [
     ('/blog/australian-citizenship-residence-requirement/', 'Applying for Australian citizenship?', 'The three counts, the 90-day wording and an invented example.'),
     ('/tools/australian-citizenship-calculator/', 'Check your dates with the calculator', 'Three checks, the earliest lodgement day and both travel-day conventions.'),
     ('/tools/country-days-calculator/', 'Count your days', 'Check rolling windows and calendar-year totals.'),
     ('/blog/183-day-rule/', 'Which 183-day rule do you mean?', 'Why 183 days is a tax concept, not an immigration one.'),
     ('/blog/track-days-in-country-iphone/', 'Record the dates automatically', 'See how Whereday records country days and exports the CSV.'),
     ('/compare/days-in-country-tracker-apps/', 'Compare days-in-country tracker apps', 'Side by side.'),
     ('/blog/how-long-can-us-citizen-stay-in-japan/', 'Heading to Japan?', 'Up to 90 days per visa-free entry.'),
     ('/blog/how-long-can-us-citizen-stay-in-thailand/', 'Heading to Thailand?', '30 days since Sept 2026, one 30-day extension.')],
  '/blog/how-long-can-us-citizen-stay-in-ireland/': [
     ('/blog/how-long-can-us-citizen-stay-in-europe/', 'Heading to Europe too?', 'Ninety days in 180 across Schengen; Ireland is outside it.'),
     ('/blog/how-long-can-us-citizen-stay-in-uk/', 'Heading to the UK too?', 'Six months per visit, the ETA and repeat visits.'),
     ('/tools/country-days-calculator/', 'Count your days', 'Check rolling windows and calendar-year totals.'),
     ('/blog/track-days-in-country-iphone/', 'Record the dates automatically', 'See how Whereday records country days and exports the CSV.'),
     ('/blog/183-day-rule/', 'Which 183-day rule do you mean?', 'Why 183 days is a tax concept, not an immigration one.')],
 '/blog/how-long-can-us-citizen-stay-in-vietnam/': [
     ('/blog/how-long-can-us-citizen-stay-in-australia/', 'Heading to Australia?', 'Up to 3 months per entry on an ETA.'),
     ('/tools/country-days-calculator/', 'Count your days', 'Check rolling windows and calendar-year totals.'),
     ('/blog/track-days-in-country-iphone/', 'Record the dates automatically', 'See how Whereday records country days and exports the CSV.'),
     ('/blog/183-day-rule/', 'Which 183-day rule do you mean?', 'Why 183 days is a tax concept, not an immigration one.'),
     ('/compare/days-in-country-tracker-apps/', 'Compare days-in-country tracker apps', 'Side by side.'),
     ('/blog/how-long-can-us-citizen-stay-in-thailand/', 'Heading to Thailand?', '30 days since Sept 2026, one 30-day extension.'),
     ('/blog/how-long-can-us-citizen-stay-in-india/', 'Heading to India?', '180 days a calendar year on tourist visas.')],
  '/blog/how-long-can-us-citizen-stay-in-europe/': [
     ('/blog/how-long-can-us-citizen-stay-in-ireland/', 'Heading to Ireland too?', '90 days at most, set by the stamp; a separate clock from Schengen and the UK.'),
     ('/tools/schengen-calculator/', 'Count your Schengen days', 'Days used, days left and your last legal day.'),
     ('/blog/how-long-can-us-citizen-stay-in-uk/', 'Heading to the UK instead?', 'Six months per visit, the ETA and repeat visits.'),
     ('/tools/country-days-calculator/', 'Count days from a CSV', 'Check rolling windows and calendar-year totals.'),
     ('/blog/track-days-in-country-iphone/', 'Record the dates automatically', 'See how Whereday records country days and exports the CSV.'),
     ('/blog/183-day-rule/', 'Which 183-day rule do you mean?', 'Why 183 days is a tax concept, not an immigration one.'),
     ('/blog/how-long-can-us-citizen-stay-in-philippines/', 'Heading to the Philippines?', 'Thirty days, extensions at BI and the ECC after six months.')],
  '/blog/how-long-can-us-citizen-stay-in-costa-rica/': [
     ('/blog/how-long-can-us-citizen-stay-in-mexico/', 'Sister guide: Mexico', 'Up to 180 days per entry, the officer’s date and the FMM.'),
     ('/blog/how-long-can-us-citizen-stay-in-canada/', 'Heading to Canada instead?', 'Six months per entry, Entry/Exit records and the 183-day tax test.'),
     ('/tools/country-days-calculator/', 'Count your days', 'Check rolling windows and calendar-year totals.'),
     ('/blog/track-days-in-country-iphone/', 'Record the dates automatically', 'See how Whereday records country days and exports the CSV.'),
     ('/blog/183-day-rule/', 'Which 183-day rule do you mean?', 'Why 183 days is a tax concept, not an immigration one.'),
     ('/blog/find-your-travel-history/', 'Find the dates for your trips', 'Check past entries and exits against official and personal records.'),
     ('/compare/days-in-country-tracker-apps/', 'Compare days-in-country tracker apps', 'Side by side.')],
  '/blog/how-long-can-us-citizen-stay-in-mexico/': [
     ('/blog/how-long-can-us-citizen-stay-in-costa-rica/', 'Heading to Costa Rica instead?', 'Up to 180 days per entry, set by the officer’s stamp.'),
     ('/blog/how-long-can-us-citizen-stay-in-canada/', 'Sister guide: US citizens in Canada', 'Six months per entry, Entry/Exit records and the 183-day tax test.'),
     ('/tools/country-days-calculator/', 'Count your days', 'Check rolling windows and calendar-year totals.'),
     ('/blog/track-days-in-country-iphone/', 'Record the dates automatically', 'See how Whereday records country days and exports the CSV.'),
     ('/blog/183-day-rule/', 'Which 183-day rule do you mean?', 'Why 183 days is a tax concept, not an immigration one.'),
     ('/blog/find-your-travel-history/', 'Find the dates for your trips', 'Check past entries and exits against official and personal records.'),
     ('/compare/days-in-country-tracker-apps/', 'Compare days-in-country tracker apps', 'Side by side.'),
     ('/blog/how-long-can-us-citizen-stay-in-uk/', 'Heading to the UK instead?', 'Six months per visit, the ETA and repeat visits.'),
     ('/blog/how-long-can-us-citizen-stay-in-philippines/', 'Heading to the Philippines?', 'Thirty days, extensions at BI and the ECC after six months.')],
  '/blog/how-long-can-us-citizen-stay-in-canada/': [
     ('/blog/how-long-can-us-citizen-stay-in-costa-rica/', 'Heading to Costa Rica instead?', 'Up to 180 days per entry, set by the officer’s stamp.'),
     ('/blog/canadian-snowbird-days-in-us/', 'The mirror case', 'Canadians counting US days: admission, registration, tax and health coverage.'),
     ('/blog/183-day-rule/', 'Which 183-day rule do you mean?', 'The US, UK and treaty tests compared.'),
     ('/tools/country-days-calculator/', 'Count days from a CSV', 'Check rolling windows and calendar-year totals.'),
     ('/blog/track-days-in-country-iphone/', 'Record the dates automatically', 'See how Whereday records country days and exports the CSV.'),
     ('/blog/find-your-travel-history/', 'Find the dates for your trips', 'Request your CBSA Traveller History Report and check it against your own records.'),
     ('/tools/substantial-presence-test-calculator/', 'Check the US tax side', 'Apply the IRS weighted three-year formula.'),
     ('/tools/pr-residency-obligation-calculator/', 'Hold Canadian PR?', 'A different status with a different count: 730 days in 5 years.'),
     ('/blog/how-long-can-us-citizen-stay-in-mexico/', 'Heading to Mexico instead?', 'Up to 180 days per entry, the officer’s date and the FMM.'),
     ('/blog/how-long-can-us-citizen-stay-in-uk/', 'Heading to the UK instead?', 'Six months per visit, the ETA and repeat visits.'),
     ('/blog/how-long-can-us-citizen-stay-in-philippines/', 'Heading to the Philippines?', 'Thirty days, extensions at BI and the ECC after six months.')],
 '/blog/canadian-snowbird-days-in-us/': [
     ('/tools/substantial-presence-test-calculator/', 'Check the IRS weighted test', 'Enter your US days or a Country Days CSV.'),
     ('/blog/183-day-rule/', 'Which 183-day rule do you mean?', 'The US, UK and treaty tests compared.'),
     ('/tools/country-days-calculator/', 'Count days from a CSV', 'Check rolling windows and calendar-year totals.'),
     ('/blog/track-days-in-country-iphone/', 'Record the dates automatically', 'See how Whereday records country days and exports the CSV.'),
     ('/blog/canada-pr-residency-obligation/', 'Canadian PR wintering abroad?', 'Count 730 days in 5 years.'),
     ('/blog/green-card-time-outside-us/', 'Compare the US green card rule', 'Time outside the US for permanent residents.'),
     ('/blog/how-long-can-us-citizen-stay-in-canada/', 'Going the other way? US citizens in Canada', 'Six months per entry, Entry/Exit records and the 183-day tax test.'),
     ('/blog/how-long-can-us-citizen-stay-in-mexico/', 'Heading to Mexico instead?', 'Up to 180 days per entry, the officer’s date and the FMM.')],
 '/blog/183-day-rule/': [
     ('/tools/nz-citizenship-presence-calculator/', 'Counting for NZ citizenship?', 'Check 1,350 days and 240 a year.'),
     ('/tools/australian-citizenship-calculator/', 'Counting for Australian citizenship?', 'Check the 4-year, 12-month and 90-day limits.'),
     ('/blog/irish-citizenship-reckonable-residence/', 'Applying for Irish citizenship?', 'Count 1,826 days and the 70-day limit.'),
     ('/blog/canadian-citizenship-physical-presence/', 'Applying for Canadian citizenship?', 'Count 1,095 days and list your absences.'),
     ('/tools/substantial-presence-test-calculator/', 'Apply the US weighted test', 'Use a Country Days CSV or US stays you type in.'),
     ('/tools/country-days-calculator/', 'Count calendar years and rolling windows', 'Check 183-day totals, any window and Schengen 90/180.'),
     ('/blog/track-days-in-country-iphone/', 'See how Whereday counts days', 'Travel days, time zones, manual stays and the CSV.'),
     ('/blog/find-your-travel-history/', 'Rebuild past trips', 'Find dates from official and personal records.'),
     ('/blog/canadian-snowbird-days-in-us/', 'Canadian snowbird?', 'Four clocks for US winters: admission, registration, tax and health coverage.'),
     ('/blog/how-long-can-us-citizen-stay-in-canada/', 'Going the other way? US citizens in Canada', 'Six months per entry, Entry/Exit records and the 183-day tax test.'),
     ('/blog/how-long-can-us-citizen-stay-in-mexico/', 'Heading to Mexico instead?', 'Up to 180 days per entry, the officer’s date and the FMM.'),
     ('/blog/how-long-can-us-citizen-stay-in-uk/', 'Heading to the UK instead?', 'Six months per visit, the ETA and repeat visits.'),
     ('/blog/how-long-can-us-citizen-stay-in-philippines/', 'Heading to the Philippines?', 'Thirty days, extensions at BI and the ECC after six months.')],
 '/blog/life360-location-history/': [
     ('/blog/find-my-location-history/', 'Looking in Find My instead?', 'Find My keeps no history, only a current or last known location.'),
     ('/compare/location-history-apps-iphone/', 'Compare location history apps', 'Family sharing apps and personal journals, side by side.'),
     ('/blog/iphone-location-history-by-date/', 'Looking for one specific day?', 'Which sources can jump to a date, and how to rebuild a day without them.')],
 '/blog/apple-watch-location-history/': [
     ('/docs/apple-watch/', 'Record on the Watch', 'Start, sync and check a Watch recording.'),
     ('/blog/record-iphone-route-gpx/', 'Export a route as GPX', 'Save and check a GPX file from the phone copy.'),
     ('/blog/find-my-location-history/', 'Looking in Find My instead?', 'Find My keeps no history, only a current or last known location.')],
 '/blog/import-google-timeline-iphone/': [
     ('/blog/back-up-iphone-location-history/', 'Keep a restorable Whereday copy', 'Choose supported visit and point exports after checking the import.'),
     ('/compare/google-maps-timeline/', 'Compare recording workflows', 'Review access, backups, privacy, and portability before switching.'),
     ('/compare/google-timeline-alternatives-iphone/', 'Compare Timeline alternatives', 'See which apps read which Google export.')],
 '/integrations/dawarich/': [('/docs/webhooks/', 'Review send modes and queue limits', 'Check realtime, batching, retries, and manual-send behavior.'), ('/blog/back-up-iphone-location-history/', 'Keep a separate backup', 'A receiver copy is different from a restorable Whereday journal.')],
 '/tools/naturalization-physical-presence-calculator/': [
     ('/blog/irish-citizenship-reckonable-residence/', 'Applying in Ireland instead?', 'Count 1,826 days and the 70-day limit.'),
     ('/blog/canadian-citizenship-physical-presence/', 'Applying in Canada instead?', 'Count 1,095 days and list your absences.'),
     ('/tools/uk-ilr-absence-calculator/', 'Applying in the UK instead?',
      'Check ILR absences and the British citizenship 450 and 90-day limits.'),
     ('/tools/substantial-presence-test-calculator/', 'Asking about US tax instead?',
      'The IRS substantial presence test is a different 183-day weighted rule.'),
     ('/tools/country-days-calculator/', 'Count days in other countries',
      'Check Schengen 90/180, any rolling window and calendar-year totals.'),
     ('/blog/find-your-travel-history/', 'Find the dates for your trips',
      'Get your I-94 travel history and check it against other records.'),
     ('/blog/track-days-in-country-iphone/', 'Record the dates automatically',
      'See how Whereday records country days instead of rebuilding them later.'),
     ('/blog/new-zealand-citizenship-presence-requirement/', 'Applying in New Zealand instead?', 'Count 1,350 days and 240 a year.')],
 '/tools/canadian-citizenship-calculator/': [
     ('/blog/canadian-citizenship-physical-presence/', 'Read the rules behind the count', 'What counts, departure and return days, and an invented worked example.'),
     ('/tools/pr-residency-obligation-calculator/', 'Keeping PR status instead?', 'Count 730 days in 5 years.'),
     ('/blog/find-your-travel-history/', 'Find the dates for your trips', 'Check past trips against official and personal records.'),
     ('/blog/track-days-in-country-iphone/', 'Record the dates automatically', 'See how Whereday records country days and exports the CSV.'),
     ('/tools/nz-citizenship-presence-calculator/', 'Counting for NZ citizenship?', 'Check 1,350 days and 240 a year.'),
     ('/tools/australian-citizenship-calculator/', 'Counting for Australian citizenship?', 'Check the 4-year, 12-month and 90-day limits.'),
     ('/tools/irish-citizenship-calculator/', 'Counting for Irish citizenship?', 'Check 70 days in the final year and 1,825 days.')],
 '/tools/pr-residency-obligation-calculator/': [
     ('/blog/canada-pr-residency-obligation/', 'Read the rule behind the count', 'Which window applies, what counts and what to do if you are short.'),
     ('/tools/canadian-citizenship-calculator/', 'Applying for citizenship next?', 'Count 1,095 days and find the earliest date you could sign.'),
     ('/blog/canadian-citizenship-physical-presence/', 'Applying for citizenship instead?', 'Count 1,095 days and list your absences.'),
     ('/tools/country-days-calculator/', 'Count days in other countries', 'Check Schengen 90/180, any rolling window and calendar-year totals.'),
     ('/blog/find-your-travel-history/', 'Find the dates for your trips', 'Check past trips against official and personal records.'),
     ('/blog/back-up-iphone-location-history/', 'Keep the records behind the count', 'Back up the visits and points your Country Days summarise.'),
     ('/blog/green-card-time-outside-us/', 'US green card instead?', 'Time outside the US and your green card.')],
 '/tools/schengen-calculator/': [
     ('/tools/country-days-calculator/', 'Count other countries or 183 days', 'Check any rolling window and calendar-year totals.'),
     ('/blog/track-days-in-country-iphone/', 'Record the dates automatically', 'See how Whereday records country days and exports the CSV.'),
     ('/compare/days-in-country-tracker-apps/', 'Compare days-in-country apps', 'What each app counts, exports and costs.'),
     ('/blog/183-day-rule/', 'Which 183-day rule do you mean?', 'What counts as a day under the US, UK and treaty tests.'),
     ('/tools/visited-countries-map/', 'Map the countries you have visited', 'Shade the countries in a location file.')],
 '/tools/uk-ilr-absence-calculator/': [
     ('/blog/irish-citizenship-reckonable-residence/', 'Applying in Ireland instead?', 'Count 1,826 days and the 70-day limit.'),
     ('/tools/statutory-residence-test-calculator/', 'Counting for UK tax instead?', 'Count UK midnight days by tax year: a different rule from absences.'),
     ('/tools/country-days-calculator/', 'Count days in other countries', 'Check Schengen 90/180, any rolling window and calendar-year totals.'),
     ('/blog/track-days-in-country-iphone/', 'Record the dates automatically', 'See how Whereday records country days and exports the CSV.'),
     ('/blog/find-your-travel-history/', 'Find the dates for your trips', 'Check past trips against official and personal records.'),
     ('/blog/183-day-rule/', 'Which 183-day rule do you mean?', 'What counts as a day under the US, UK and treaty tests.'),
     ('/blog/new-zealand-citizenship-presence-requirement/', 'Applying in New Zealand instead?', 'Count 1,350 days and 240 a year.'),
     ('/tools/pr-residency-obligation-calculator/', 'Keeping Canadian PR status?', 'Count 730 days in 5 years.')],
 '/tools/statutory-residence-test-calculator/': [
     ('/tools/uk-ilr-absence-calculator/', 'Counting for UK immigration instead?',
      'Check 180 days in any 12 months for ILR and the 450 and 90-day citizenship limits.'),
     ('/tools/country-days-calculator/', 'Count days in other countries',
      'Check Schengen 90/180, any rolling window and calendar-year totals.'),
     ('/blog/183-day-rule/', 'Which 183-day rule do you mean?', 'What counts as a day under the US, UK and treaty tests, with a worked count.'),
     ('/tools/substantial-presence-test-calculator/', 'Asking about US tax instead?',
      'The IRS substantial presence test counts any part of a day and weights three years.'),
     ('/blog/how-long-can-us-citizen-stay-in-uk/', 'Visiting the UK as a US citizen?', 'Six months per visit and the ETA: a different clock from tax residence.')],
 '/tools/substantial-presence-test-calculator/': [
     ('/tools/statutory-residence-test-calculator/', 'Counting for UK tax instead?',
      'Count UK midnight days by tax year and check the automatic tests and ties.'),
     ('/tools/country-days-calculator/', 'Count days in other countries',
      'Check Schengen 90/180, any rolling window and calendar-year totals.'),
     ('/blog/find-your-travel-history/', 'Check your dates against official records',
      'Find past trips to fill gaps before you rely on a count.'),
     ('/blog/track-days-in-country-iphone/', 'Record the dates automatically',
      'See how Whereday records country days and exports the CSV.'),
     ('/tools/naturalization-physical-presence-calculator/', 'Counting for US citizenship?',
      'Physical presence, continuous residence and the earliest N-400 filing date.'),
     ('/blog/canadian-snowbird-days-in-us/', 'Canadian snowbird?', 'Four clocks for US winters: admission, registration, tax and health coverage.')],
 '/tools/irish-citizenship-calculator/': [
     ('/blog/irish-citizenship-reckonable-residence/', 'Read the rule behind the count', 'The 1 + 4-in-8 structure, the 70 + 30 days and an invented example.'),
     ('/blog/track-days-in-country-iphone/', 'Record the dates automatically', 'See how Whereday records country days and exports the CSV.'),
     ('/blog/find-your-travel-history/', 'Rebuild your past trips', 'Check past trips against official and personal records.'),
     ('/tools/country-days-calculator/', 'Count days in other countries', 'Check Schengen 90/180, any rolling window and calendar-year totals.'),
     ('/compare/days-in-country-tracker-apps/', 'Compare days-in-country apps', 'What each app counts, exports and costs.'),
     ('/tools/uk-ilr-absence-calculator/', 'Applying in the UK instead?', 'Check ILR absences and the British citizenship limits.')],
 '/tools/australian-citizenship-calculator/': [
     ('/blog/australian-citizenship-residence-requirement/', 'Read the rule behind the checks', 'The three counts, the 90-day wording and an invented example.'),
     ('/tools/country-days-calculator/', 'Count days in other countries', 'Check Schengen 90/180, any rolling window and calendar-year totals.'),
     ('/blog/track-days-in-country-iphone/', 'Record the dates automatically', 'See how Whereday records country days and exports the CSV.'),
     ('/blog/find-your-travel-history/', 'Rebuild your past trips', 'Check past trips against official and personal records.'),
     ('/tools/nz-citizenship-presence-calculator/', 'Counting for NZ citizenship?', 'Check 1,350 days and 240 a year.'),
     ('/tools/canadian-citizenship-calculator/', 'Counting for Canadian citizenship?', 'Count 1,095 days and find the earliest date you could sign.'),
     ('/tools/irish-citizenship-calculator/', 'Applying in Ireland instead?', 'Check 70 days in the final year and 1,825 days.')],
 '/tools/nz-citizenship-presence-calculator/': [
     ('/blog/new-zealand-citizenship-presence-requirement/', 'Read the rule behind the count', 'What govt.nz leaves open, and an invented example worked two ways.'),
     ('/tools/country-days-calculator/', 'Count days in other countries', 'Check Schengen 90/180, any rolling window and calendar-year totals.'),
     ('/blog/track-days-in-country-iphone/', 'Record the dates automatically', 'See how Whereday records country days and exports the CSV.'),
     ('/blog/find-your-travel-history/', 'Find the dates for your trips', 'Check past trips against official and personal records.'),
     ('/tools/australian-citizenship-calculator/', 'Applying in Australia instead?', 'Check the 4-year, 12-month and 90-day limits.'),
     ('/tools/pr-residency-obligation-calculator/', 'Keeping Canadian PR status?', 'Count 730 days in 5 years.'),
     ('/tools/irish-citizenship-calculator/', 'Counting for Irish citizenship?', 'Check 70 days in the final year and 1,825 days.')],
 '/blog/new-zealand-citizenship-presence-requirement/': [
     ('/tools/nz-citizenship-presence-calculator/', 'Count your 1,350 days and 240 a year', 'Enter your trips or a Country Days CSV and find the earliest date to apply.'),
     ('/tools/country-days-calculator/', 'Count days from a CSV', 'Check rolling windows and calendar-year totals.'),
     ('/blog/track-days-in-country-iphone/', 'Record the dates automatically', 'See how Whereday records country days and exports the CSV.'),
     ('/blog/find-your-travel-history/', 'Find the dates for your trips', 'Check past trips against official and personal records.'),
     ('/tools/australian-citizenship-calculator/', 'Applying in Australia instead?', 'Check the 4-year, 12-month and 90-day limits.')],
 '/tools/country-days-calculator/': [
     ('/tools/nz-citizenship-presence-calculator/', 'Counting for NZ citizenship?', 'Check 1,350 days and 240 a year, and the earliest date to apply.'),
     ('/tools/australian-citizenship-calculator/', 'Counting for Australian citizenship?', 'Check the three residence limits and the earliest date to lodge.'),
     ('/tools/uk-ilr-absence-calculator/', 'Counting UK absences for ILR?',
      'Check 180 days in any rolling 12 months and the 450 and 90-day citizenship limits.'),
     ('/tools/substantial-presence-test-calculator/', 'Apply the US substantial presence test',
      'Use the same CSV with the IRS weighted three-year formula.'),
     ('/tools/visited-countries-map/', 'Map the countries instead of counting days',
      'Shade the countries in a location file and see the dates behind each one.'),
     ('/blog/track-days-in-country-iphone/', 'Record the dates automatically',
      'See how Whereday records country days, adds a missing stay and analyses older records.'),
     ('/blog/183-day-rule/', 'Which 183-day rule do you mean?', 'What counts as a day under the US, UK and treaty tests, with a worked count.'),
     ('/blog/back-up-iphone-location-history/', 'Keep the records behind the count',
      'A country-date CSV is a summary, not a backup of your visits and points.'),
     ('/blog/how-long-can-us-citizen-stay-in-canada/', 'Going the other way? US citizens in Canada', 'Six months per entry, Entry/Exit records and the 183-day tax test.')],
 '/blog/track-days-in-country-iphone/': [
     ('/compare/travel-tracker-apps/', 'Not sure which kind of app?', 'Travel trackers sorted by job: routes, tick-offs, day counts or always-on history.'),
     ('/blog/irish-citizenship-reckonable-residence/', 'Applying for Irish citizenship?', 'Count 1,826 days and the 70-day limit.'),
     ('/blog/canadian-citizenship-physical-presence/', 'Applying for Canadian citizenship?', 'Count 1,095 days and list your absences.'),
     ('/tools/uk-ilr-absence-calculator/', 'Counting UK absences for ILR?',
      'Turn a Country Days CSV into trips and check 180 days in any 12 months.'),
     ('/tools/naturalization-physical-presence-calculator/', 'Counting for US citizenship?',
      'Physical presence, continuous residence and the earliest N-400 filing date.'),
     ('/blog/private-location-journal-iphone/', 'Record your next trip',
      'Start a local journal before you leave.'),
     ('/blog/back-up-iphone-location-history/', 'Keep the underlying records',
      'A country-date summary is not a complete backup.'),
     ('/blog/canadian-snowbird-days-in-us/', 'Canadian snowbird?', 'Four clocks for US winters: admission, registration, tax and health coverage.'),
     ('/blog/how-long-can-us-citizen-stay-in-philippines/', 'Heading to the Philippines?', 'Thirty days, extensions at BI and the ECC after six months.')],
 '/blog/significant-locations-iphone/': [
     ('/blog/apple-maps-history/', 'Does Apple Maps have a timeline?', 'What Maps keeps.'),
     ('/blog/find-my-location-history/', 'Looking in Find My instead?',
      'Find My keeps no history, only a current or last known location.'),
     ('/blog/view-location-history-iphone/', 'Find any iPhone location history',
      'Check Apple Maps, Google Timeline and Whereday, and choose the right download.'),
     ('/blog/back-up-iphone-location-history/', 'Keep a copy of the history you record',
      'Export visits and points as Whereday JSON and check the files.'),
     ('/blog/iphone-photos-map/', 'See your photos on a map',
      'Use the Photos map and place photos that have no GPS.')],
 '/blog/view-location-history-iphone/': [
     ('/blog/google-maps-timeline/', 'Is Timeline still available?', 'Where to find it on each device, and why it may be empty.'),('/blog/apple-maps-history/',
                                          'Does Apple Maps have a timeline?',
                                          'What Maps keeps.'),
                                         ('/blog/apple-watch-location-history/',
                                          'Check what an Apple Watch keeps',
                                          'See where workout routes, Find My and the iPhone store '
                                          'Watch location data.'),
                                         ('/blog/significant-locations-iphone/',
                                          'Understand Significant Locations and Visited Places',
                                          'See where each Apple feature lives, why it shows '
                                          'little, and why neither exports.'),
                                         ('/blog/missing-location-history-iphone/',
                                          'Check missing Whereday records',
                                          'Diagnose recording gaps, hidden points, Watch '
                                          'transfers, and export filters.'),
                                         ('/blog/private-location-journal-iphone/',
                                          'Start a journal for future trips',
                                          'Set up recording before the next trip you want to '
                                          'remember.'),
                                         ('/blog/iphone-photos-map/',
                                          'See your photos on a map',
                                          'Use the Photos map and place photos that have no '
                                          'GPS.')],
 '/blog/record-iphone-route-gpx/': [('/blog/back-up-iphone-location-history/',
                                     'Keep a restorable copy',
                                     'GPX is a map file; retain supported visits and points '
                                     'separately for import.'),
                                    ('/blog/missing-location-history-iphone/',
                                     'Investigate an incomplete route',
                                     'Check recording state and filters before repeating the '
                                     'export.')],
 '/blog/back-up-iphone-location-history/': [('/blog/significant-locations-iphone/',
                                             'Why Apple’s location history can’t be backed up',
                                             'Significant Locations and Visited Places have no '
                                             'export; record your own from now on.'),
                                            ('/blog/iphone-location-journal-obsidian/',
                                             'Make a readable Markdown note',
                                             'Copy a visit table into a desktop Obsidian vault.'),
                                            ('/docs/automatic-exports/',
                                             'Check scheduled copies',
                                             'Understand current-day exports, rewrite behavior, '
                                             'and background limits.')],
 '/blog/iphone-location-tracking-battery/': [('/blog/missing-location-history-iphone/',
                                              'Check a gap in your recording',
                                              'Separate missing records from hidden glitches and '
                                              'incomplete transfers.'),
                                             ('/blog/record-iphone-route-gpx/',
                                              'Save the route you recorded',
                                              'Preview points and write a portable GPX file.')],
 '/blog/missing-location-history-iphone/': [('/blog/back-up-iphone-location-history/',
                                             'Preserve the records you have',
                                             'Keep supported visit and point files before changing '
                                             'your setup.'),
                                            ('/docs/apple-watch/',
                                             'Check Watch recording and sync',
                                             'Read the status messages and verify the transferred '
                                             'day on your phone.')],
 '/blog/iphone-location-journal-obsidian/': [('/blog/back-up-iphone-location-history/',
                                              'Keep a separate restore copy',
                                              'A readable note with omitted fields may not be '
                                              'suitable for import.'),
                                             ('/docs/automatic-exports/',
                                              'Review automatic export behavior',
                                              'Check what a scheduled run writes and which files '
                                              'it can replace.')],
 '/compare/gps-logger-apps-iphone/': [
     ('/blog/record-iphone-route-gpx/', 'Record a route as GPX', 'Start, stop and export Points as GPX with Whereday.'),
     ('/tools/gpx-viewer/', 'Check a GPX file', 'Open a track in your browser without uploading it.'),
     ('/blog/android-location-history/', 'On Android?', 'Where Android keeps location history.')],
 '/compare/countries-visited-apps/': [
     ('/compare/travel-tracker-apps/', 'Not sure which kind of app?', 'Travel trackers sorted by job: routes, tick-offs, day counts or always-on history.'),
     ('/tools/visited-countries-map/', 'Make a map from your files', 'Shade the countries in a Timeline, GPX, KML, GeoJSON or Country Days file.'),
     ('/compare/days-in-country-tracker-apps/', 'Count days, not just countries', 'Compare apps that count days in each country.'),
     ('/blog/find-your-travel-history/', 'Rebuild past trips', 'Fill gaps from official and personal records.')],
 '/compare/days-in-country-tracker-apps/': [
     ('/compare/travel-tracker-apps/', 'Not sure which kind of app?', 'Travel trackers sorted by job: routes, tick-offs, day counts or always-on history.'),
     ('/tools/country-days-calculator/', 'Check your dates', 'Count days from any app’s dates, with Schengen 90/180 and rolling windows.'),
     ('/blog/183-day-rule/', 'Understand what counts as a day', 'See how the IRS, UK and other tests count days differently.')],
 '/compare/polarsteps-alternatives/': [
     ('/compare/travel-tracker-apps/', 'Not sure which kind of app?', 'Travel trackers sorted by job: routes, tick-offs, day counts or always-on history.')],
 '/compare/arc-timeline-alternatives/': [
     ('/compare/google-timeline-alternatives-iphone/', 'Bringing a Google Timeline?', 'See which apps read which Google export.'),
     ('/compare/gps-logger-apps-iphone/', 'Just need a GPS track?', 'Compare iPhone GPS loggers.'),
     ('/tools/visited-countries-map/', 'Map your Arc GPX', 'Shade countries from a GPX file locally.')],
 '/compare/travel-journal-apps-iphone/': [
     ('/compare/travel-tracker-apps/', 'Not sure which kind of app?', 'Travel trackers sorted by job: routes, tick-offs, day counts or always-on history.'),
     ('/compare/polarsteps-alternatives/', 'Leaving Polarsteps?', 'See alternatives sorted by why you are leaving.'),
     ('/blog/iphone-location-journal-obsidian/', 'Turn your visits into journal notes', 'Export Markdown and copy it into a vault you control.'),
     ('/blog/record-iphone-route-gpx/', 'Record a route as GPX', 'Check recording access and preview the route before you export.')],
 '/compare/location-history-apps-android/': [
     ('/blog/android-location-history/', 'Open or export Google Timeline', 'Open, back up and export Timeline on Android.'),
     ('/blog/google-maps-timeline/', 'Is Timeline still available?', 'Where to find it on each device, and why it may be empty.'),
     ('/tools/google-timeline-inspector/', 'Check your export', 'Inspect a Timeline file in your browser before importing.'),
     ('/integrations/dawarich/', 'Send points to Dawarich', 'Pair Whereday with your own Dawarich server.')],
 '/compare/location-history-apps-iphone/': [
     ('/blog/view-location-history-iphone/', 'Find your existing history', 'Check Apple Maps, Google Timeline and Whereday before choosing an app.'),
     ('/docs/export-import/', 'Check the export formats', 'See the files Whereday writes and the files it can import.')],
 '/compare/google-timeline-alternatives-iphone/': [
     ('/blog/google-maps-timeline/', 'Is Timeline still available?', 'Where to find it on each device, and why it may be empty.'),
     ('/blog/import-google-timeline-iphone/', 'Import a Google Timeline export', 'Preview visits and points before saving anything.'),
     ('/compare/google-maps-timeline/', 'Compare Whereday and Google Timeline', 'Recording, storage, backup and export side by side.')],
 '/compare/google-maps-timeline/': [
     ('/blog/google-maps-timeline/', 'Is Timeline still available?', 'Where to find it on each device, and why it may be empty.'),('/blog/view-location-history-iphone/',
                                     'Find your existing records',
                                     'Check the service that recorded them before changing apps.'),
                                    ('/blog/record-iphone-route-gpx/',
                                     'Try the route export workflow',
                                     'Check recording access and preview steps before writing a '
                                     'GPX file.')]}


def related_navigation(path):
    items = RELATED.get(path, [])
    if not items:
        return ""
    links = "".join(f'<li><a href="{escape(url, quote=True)}">{escape(label)}</a><p>{escape(reason)}</p></li>' for url, label, reason in items)
    return f'<nav class="article-toc" aria-labelledby="read-next-title"><h2 id="read-next-title">Read next</h2><ul>{links}</ul></nav>'


def render(page):
    path = page["path"]
    url = BASE + path
    content = (MARKETING / "content" / page["source"]).read_text() if "source" in page else page["content"]
    section = page.get("section", "Compare")
    section_path = page.get("section_path", "/compare/")
    is_article = page.get("type") == "BlogPosting"
    image = BASE + page.get("image", "/screenshots/map-home.png")
    image_alt = page.get("image_alt", "Whereday’s map home, with today’s route coloured by place")
    crumbs = [("Whereday", "/"), (section, section_path)]
    if path != section_path:
        crumbs.append((page.get("breadcrumb", "Google Timeline"), path))
    breadcrumb = {
        "@type": "BreadcrumbList",
        "itemListElement": [{"@type": "ListItem", "position": i, "name": name, "item": BASE + target} for i, (name, target) in enumerate(crumbs, 1)],
    }
    webpage = {"@type": "WebPage", "@id": url, "url": url, "name": page["title"], "description": page["description"], "inLanguage": "en", "dateModified": page.get("modified", REVIEWED), "author": {"@type": "Person", "name": "Cody Bontecou", "url": "https://isolated.tech"}}
    if is_article:
        webpage.update({"@type": "BlogPosting", "headline": page["headline"], "datePublished": page.get("published", REVIEWED), "mainEntityOfPage": url, "image": image, "publisher": {"@type": "Organization", "name": "isolated.tech", "url": "https://isolated.tech"}})
    # Apple public US lookup confirmed Whereday 1.8 on October 30, 2026.
    store_notice = ""
    modified = page.get("modified", REVIEWED)
    reviewed_date = date.fromisoformat(modified)
    reviewed_label = f"{reviewed_date:%B} {reviewed_date.day}, {reviewed_date.year}"
    schema = json.dumps({"@context": "https://schema.org", "@graph": [webpage, breadcrumb]}, ensure_ascii=False, indent=2)
    nav_crumbs = "".join(f'<li>{escape(name)}</li>' if target == path else f'<li><a href="{target}">{escape(name)}</a></li>' for name, target in crumbs)
    # Preserve the site's existing production-host and analytics-gate behavior.
    home = (PUBLIC / "index.html").read_text()
    analytics = home[home.index("<!-- Cloudflare Web Analytics -->"):home.index("<!-- End Cloudflare Web Analytics -->") + len("<!-- End Cloudflare Web Analytics -->")]
    local_head = ""
    if page.get("local_file_tool"):
        analytics = ""
        local_head = ("<meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'none'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; font-src 'self'; connect-src 'none'; base-uri 'none'; form-action 'none'; object-src 'none'\">\n"
                      "  <meta name=\"referrer\" content=\"no-referrer\">\n  ")
    return f'''<!DOCTYPE html>
<html lang="en">
<head>
  {local_head}<meta charset="UTF-8">
  <meta name="viewport" content="width=device-width, initial-scale=1.0">
  <title>{escape(page["title"])}</title>
  <meta name="description" content="{escape(page["description"], quote=True)}">
  <meta name="robots" content="{page.get('robots', 'index,follow')}">
  <link rel="canonical" href="{url}">
  <meta name="theme-color" content="#F3EFE6" media="(prefers-color-scheme: light)">
  <meta name="theme-color" content="#0F1626" media="(prefers-color-scheme: dark)">
  <meta property="og:title" content="{escape(page["title"], quote=True)}">
  <meta property="og:description" content="{escape(page["description"], quote=True)}">
  <meta property="og:type" content="{'article' if is_article else 'website'}">
  <meta property="og:url" content="{url}">
  <meta property="og:image" content="{image}">
  <meta property="og:image:alt" content="{escape(image_alt, quote=True)}">
  <meta name="twitter:card" content="summary_large_image">
  <meta name="twitter:title" content="{escape(page['title'], quote=True)}">
  <meta name="twitter:description" content="{escape(page['description'], quote=True)}">
  <meta name="twitter:image" content="{image}">
  <link rel="icon" href="/favicon.ico" sizes="any">
  <link rel="apple-touch-icon" href="/apple-touch-icon.png">
  <style>{(PUBLIC / 'assets' / 'seo.css').read_text()}</style>
  <script type="application/ld+json">{schema}</script>
</head>
<body>
  <a class="skip-link" href="#main">Skip to content</a>
  <nav class="site-nav" aria-label="Primary navigation">
    <a class="brand" href="/"><img src="/app-icon-28.webp" srcset="/app-icon-28.webp 1x, /app-icon-84.webp 3x" width="28" height="28" alt="">Whereday</a>
    <div class="nav-links"><a href="/blog/"{' aria-current="true"' if section == 'Guides' else ''}>Guides</a><a href="/compare/"{' aria-current="page"' if path == '/compare/' else ' aria-current="true"' if section == 'Compare' else ''}>Compare</a><a href="/docs/">Docs</a><a href="/#pricing">Pricing</a><a class="button" href="{APP}">Download free</a></div>
  </nav>
  <main id="main">
    <nav class="breadcrumbs" aria-label="Breadcrumb"><ol>{nav_crumbs}</ol></nav>
    {'<article aria-labelledby="article-title">' if is_article else ''}
    <header><p class="eyebrow">{page.get('eyebrow') or ('Practical iPhone guides' if is_article else 'iPhone location journals')}</p><h1 id="article-title">{escape(page["headline"])}</h1><p class="lede">{escape(page["lede"])}</p><p class="byline">By <a href="https://isolated.tech">Cody Bontecou</a>, Whereday’s developer · Reviewed <time datetime="{modified}">{reviewed_label}</time></p>{store_notice}</header>
    {content}
    {'</article>' if is_article else ''}
    {related_navigation(path)}
  </main>
  <footer class="site-footer"><a class="brand" href="/">Whereday · isolated.tech</a><div class="footer-links"><a href="/blog/">Guides</a><a href="/compare/">Compare</a><a href="/docs/">Docs</a><a href="/about">About</a><a href="/contact">Contact</a><a href="/privacy">Privacy</a><a href="/terms">Terms</a><!--email_off--><a href="mailto:cody.bontecou@gmail.com">Support</a><!--/email_off--><a href="{APP}">App Store</a><a href="https://play.google.com/store/apps/details?id=com.bontecou.whereday">Google Play</a></div></footer>
  {analytics}
</body>
</html>
'''


def build():
    for page in PAGES:
        output = PUBLIC / page["path"].strip("/") / "index.html"
        output.parent.mkdir(parents=True, exist_ok=True)
        output.write_text(render(page))
        print(f"wrote {output.relative_to(PUBLIC)}")
    from blog_inventory import sync
    sync(PUBLIC)


if __name__ == "__main__":
    build()
