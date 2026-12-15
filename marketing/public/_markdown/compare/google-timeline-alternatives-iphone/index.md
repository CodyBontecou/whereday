- [Whereday](https://whereday.com/)
- [Compare](https://whereday.com/compare/)
- Google Timeline alternatives

Practical iPhone guides

# Google Maps Timeline alternatives for iPhone, compared

Leaving Google Timeline? Compare apps on which Google export they can read and what you keep. Whereday publishes this page and is one of the apps compared.

By [Cody Bontecou](https://isolated.tech), Whereday’s developer · Reviewed December 7, 2026

## Short answer: what replaces Google Maps Timeline on iPhone?

No app can pull your history out of Google for you, so export it from Google first. Then pick by job: for an on-device diary with portable files and no account, use Whereday (formerly iso.me), which imports Google’s on-device and Takeout JSON, or Arc Timeline 4; for your own server, use Dawarich; or keep using Google Timeline on the phone.

Disclosure: Whereday publishes this page and is one of the apps compared. Each app is judged on what someone leaving Timeline needs: which Google export it can read, whether it records visits and routes, whether it has a day view, where the data lives, and what you keep if you stop paying. Every claim about another product links to its own listing or documentation. For family location sharing and Apple’s built-in features, see [location history apps for iPhone compared](https://whereday.com/compare/location-history-apps-iphone/).

In this post
- [Step 0: save your Google Timeline](https://whereday.com/compare/google-timeline-alternatives-iphone/#export-first)
- [Comparison table](https://whereday.com/compare/google-timeline-alternatives-iphone/#comparison-table)
- [Whereday](https://whereday.com/compare/google-timeline-alternatives-iphone/#whereday)
- [Arc Timeline 4](https://whereday.com/compare/google-timeline-alternatives-iphone/#arc-timeline)
- [Self-hosted with Dawarich](https://whereday.com/compare/google-timeline-alternatives-iphone/#dawarich)
- [Newer iPhone timeline apps](https://whereday.com/compare/google-timeline-alternatives-iphone/#newer-apps)
- [Staying with Google Maps Timeline](https://whereday.com/compare/google-timeline-alternatives-iphone/#staying-on-google)
- [How to switch without losing days](https://whereday.com/compare/google-timeline-alternatives-iphone/#switch-checklist)
- [FAQ](https://whereday.com/compare/google-timeline-alternatives-iphone/#faq)
- [Download](https://whereday.com/compare/google-timeline-alternatives-iphone/#start)

## Step 0: how do I save my Google Timeline before I switch?

On iPhone, open your profile picture in Google Maps, then Settings → Location & Privacy → Export Timeline data. It saves `location-history.json`. Per [Google’s Timeline help for iPhone](https://support.google.com/maps/answer/6258979?co=GENIE.Platform%3DiOS&hl=en), Timeline now lives on your device rather than in your Google account. Auto-delete can remove older activity at 3, 18 or 36 months, and the optional encrypted backup requires auto-delete to be off. See also Google’s [Timeline account help](https://support.google.com/accounts/answer/4388034).

Not sure which file you have? Read [the Google Timeline JSON formats](https://whereday.com/blog/google-timeline-json-formats/) and check the file locally with the [Timeline inspector](https://whereday.com/tools/google-timeline-inspector/). For where Timeline sits on iPhone today, see [Google Maps Timeline on iPhone](https://whereday.com/blog/google-maps-timeline-iphone/).

## Which Timeline alternative does what? Comparison table

Google Maps Timeline alternatives for iPhone, compared on a leaver’s criteria
| App | Records visits / routes | Day view | Where data lives | Account | Imports Google on-device JSON | Imports Takeout JSON | Export formats | If you stop paying | Price model
| Whereday, formerly iso.me (publisher of this page) | Visits and GPS routes; the Apple Watch records on its own ([docs](https://whereday.com/docs/apple-watch/)) | Yes ([docs](https://whereday.com/docs/)) | On your iPhone ([privacy and data](https://whereday.com/docs/privacy-data/)) | No Whereday account | Yes, free, since version 1.8 | Yes, raw and legacy semantic formats, free, since version 1.8 | JSON, CSV, Markdown, GPX, KML, GeoJSON, OwnTracks, Overland ([docs](https://whereday.com/docs/export-import/)) | New users keep file export after a subscription ends. Existing free users keep their earlier export-unlock requirement. | New users: trial, subscription or Lifetime. [App Store listing](https://apps.apple.com/app/id6761960794)
| Arc Timeline 4 (Big Paua) | “Automatically detects and records your visits and trips” ([listing](https://apps.apple.com/us/app/arc-timeline-4/id6740688708)) | “a detailed, searchable timeline of your daily life” (listing) | “All data stored on your device” (listing); optional iCloud backup ([Big Paua](https://www.bigpaua.com/arcapp/)) | “No accounts, no sign-ups” (listing) | Not documented | Not documented | JSON or GPX (Big Paua) | Not documented for Arc Timeline 4 | “A free trial is included. An active subscription or lifetime purchase is required after the trial period.” (listing)
| Dawarich with OwnTracks or Overland | The points your tracking app sends ([Dawarich docs](https://dawarich.app/docs/getting-started/track-your-location/)) | Not documented | Your own server ([OwnTracks: “a server of your choice”](https://owntracks.org/booklet/)) | Not documented | Yes: `Timeline.json` and `location-history.json` ([Dawarich docs](https://dawarich.app/docs/tutorials/import-existing-data)) | Yes: `Records.json` and Semantic Location History ([Dawarich imports](https://dawarich.app/docs/features/imports/)) | Not documented on the imports page | “Self-host for free — every Pro feature, your server, zero cost”; paid hosted plans ([pricing](https://dawarich.app/pricing)) | Free to self-host; hosted plans are paid
| Google Maps Timeline (staying put) | Visits and routes saved on signed-in devices ([Google Help](https://support.google.com/maps/answer/6258979?co=GENIE.Platform%3DiOS&hl=en)) | Yes, Your Timeline (Google Help) | On your device; optional encrypted backup on Google’s servers (Google Help) | Google account | Not applicable | Not applicable | JSON (`location-history.json`, Google Help) | Not documented | Not documented
| Apple Visited Places / Significant Locations (built in) | Places and predictive routes ([Apple](https://support.apple.com/en-us/HT207056)) | Not documented | On your devices, end-to-end encrypted (Apple) | Apple Account for sync | Apple documents no import | Apple documents no import | Apple documents no export | Not a paid service | Part of iOS
| Replay: Life & Travel Map | “places visited, routes taken, and photos from that moment” ([listing](https://apps.apple.com/app/id6759650866)) | Not documented | “All data operations and storage occur locally on your device”; optional iCloud sync (listing) | “No sign-in necessary” (listing) | Not documented | Not documented | “Download your complete timeline data anytime” (format not stated) | Not documented | Free with in-app purchase (listing)
| Mapling: Location History Map | “records the places you visit and the journeys between them” ([listing](https://apps.apple.com/app/id6794524903)) | “See where you were, when, and how you got there” (listing) | Observations kept on the device for up to fourteen days, then synced to your account (listing) | Yes: the listing mentions deleting the account | “Import your exported file and keep years of history.” Which Google file is not stated. | Not documented | Not documented | Not documented | “It is free to start.” (listing)
| Where was I? My Travel Map | Visits: “quietly records when you arrive and leave places”; routes not documented ([listing](https://apps.apple.com/app/id6758056060)) | Not documented | “Your location data stays on your device” (listing) | “No accounts required” (listing) | Lists “Google Timeline (Google Maps export or Google Takeout)”; which files is not stated | Same listing line | “Export capabilities”; formats not stated | Not documented | Free with in-app purchases (listing)

Checked December 7, 2026. “Not documented” means we found no statement in the linked sources, not that the feature is absent. WHIB and other apps are left out because we could not check their listings for these cells. Prices are not copied because they change; follow each listing. Whereday cells are checked against the app and its [documentation](https://whereday.com/docs/).

## Whereday: what does it do for someone leaving Timeline?

We make Whereday (formerly iso.me), so weigh this section accordingly. It records visits and GPS routes on your iPhone, and the Apple Watch records on its own ([Apple Watch docs](https://whereday.com/docs/apple-watch/)). Records are stored locally and there is no Whereday account ([privacy and data](https://whereday.com/docs/privacy-data/)).

Export writes eight formats: JSON, CSV, Markdown, GPX, KML, GeoJSON, OwnTracks and Overland ([export and import docs](https://whereday.com/docs/export-import/)). Since version 1.8 it imports Google Timeline JSON in the raw, legacy semantic and on-device formats, with a preview of new records, approximate duplicates and skipped entries before anything is saved. Import and Export Preview are free. It does not import Arc, Apple or GPX, KML or GeoJSON data.

Access rules. From version 1.8, new users need an eligible trial, subscription or Lifetime purchase to track. Existing users keep free tracking and prior purchase rights. New users keep file export after a subscription ends. Existing free users keep their earlier export-unlock requirement.

[Download free for iPhone](https://apps.apple.com/app/id6761960794)

## Arc Timeline 4: how does it compare?

This is Arc Timeline from Big Paua, not the Arc browser. The [Arc Timeline 4 listing](https://apps.apple.com/us/app/arc-timeline-4/id6740688708) says “All data stored on your device”, “No accounts, no sign-ups”, and “A free trial is included. An active subscription or lifetime purchase is required after the trial period.” [Big Paua’s Arc page](https://www.bigpaua.com/arcapp/) says your timeline is stored on your iPhone, backups to your own iCloud account are optional, and you can export “as JSON or GPX”.

Leaving Arc? See [Arc Timeline alternatives, sorted by why you’re leaving](https://whereday.com/compare/arc-timeline-alternatives/).

Google Timeline import: not documented in the sources checked. The original [Arc Timeline listing](https://apps.apple.com/us/app/arc-timeline-trips-places/id1063151918) stays in place for existing subscribers, while new subscriptions and Lifetime purchases happen in Arc Timeline 4.

## Self-hosted with Dawarich: when does it make sense?

Dawarich’s docs say it accepts the Google Maps app export (`Timeline.json` and `location-history.json`) and Google Takeout `Records.json` and Semantic Location History ([import guide](https://dawarich.app/docs/tutorials/import-existing-data), [imports](https://dawarich.app/docs/features/imports/)). On iPhone you send points with OwnTracks or Overland ([OwnTracks booklet](https://owntracks.org/booklet/)), or with Whereday’s [Dawarich integration](https://whereday.com/integrations/dawarich/). Its [pricing page](https://dawarich.app/pricing) says self-hosting is free, with paid hosted plans.

The trade-off is effort: you run, secure and back up the server yourself.

## Which newer iPhone timeline apps are there?

These entries are limited to what each App Store listing says on the day we checked, and we have not tested them.

- [Replay: Life & Travel Map](https://apps.apple.com/app/id6759650866) says it records “places visited, routes taken, and photos from that moment”, with local storage and no sign-in. It does not mention Google import.
- [Mapling: Location History Map](https://apps.apple.com/app/id6794524903) says “Import your exported file and keep years of history.” Its listing describes syncing to an account, so read it for the data location.
- [Where was I? My Travel Map](https://apps.apple.com/app/id6758056060) lists “Google Timeline (Google Maps export or Google Takeout)” as an import source, says “No accounts required”, and records visits.

## Should I stay with Google Maps Timeline?

It is a fair choice. Per [Google Help](https://support.google.com/maps/answer/6258979?co=GENIE.Platform%3DiOS&hl=en), Timeline is still available on iPhone, saved on your device, with an optional encrypted backup. The costs are a Google account, auto-delete at 3, 18 or 36 months unless you turn it off, and a backup that needs auto-delete off. For the head-to-head, read [Whereday and Google Timeline compared](https://whereday.com/compare/google-maps-timeline/).

## How do I switch without losing days?

- Export from Google and keep the original file.
- Install the new app and grant Always location access.
- Run both for a week, so nothing is missed while you compare.
- Import the old file and check the dates on a few days you remember.
- Keep the original export, even after a successful import.

For Whereday, follow [the Google Timeline import walkthrough](https://whereday.com/blog/import-google-timeline-iphone/) and [back up your history](https://whereday.com/blog/back-up-iphone-location-history/) afterwards. See [export and import docs](https://whereday.com/docs/export-import/) for supported files.

## FAQ

### Is Google Timeline going away on iPhone?

Google Help describes Timeline on iPhone as available and stored on your device. We did not find a shutdown notice in the sources checked. Its auto-delete setting can still remove old activity, so export a copy.

### Can I import Google Timeline into Apple Maps?

Apple documents no import for Visited Places or Significant Locations ([Apple](https://support.apple.com/en-us/HT207056)).

### Does Apple Maps have a timeline?

Not one Apple documents. [Does Apple Maps have a timeline?](https://whereday.com/blog/apple-maps-history/#timeline) compares Visited Places with Google Timeline.

### Which alternative keeps data off the cloud?

Whereday (formerly iso.me) stores records on your iPhone with no Whereday account. Arc Timeline 4’s listing says “All data stored on your device”, with optional iCloud backup. Dawarich keeps data on a server you run.

### Can I move my history from Arc to Whereday?

No. Whereday does not import Arc, Apple, GPX, KML or GeoJSON data. You can inspect GPX files in the [GPX viewer](https://whereday.com/tools/gpx-viewer/). See [Arc Timeline alternatives](https://whereday.com/compare/arc-timeline-alternatives/) for what to do with the files.

### Is there a free option?

Self-hosting Dawarich is free according to its pricing page, and Google Timeline has no listed fee. Whereday import and Export Preview are free, but new users need an eligible trial, subscription or Lifetime purchase to track from version 1.8. Existing users keep free tracking.

### Does an app recover days Google never recorded?

No. An importer reads only what is in the file. See [missing location history](https://whereday.com/blog/missing-location-history-iphone/).

![Whereday’s map home: today’s route coloured by place, visit names, date range chips and the day card](https://whereday.com/screenshots/map-home-480.webp)

Whereday’s map of the day. The screenshot is illustrative and uses an invented journal.

## Start your next diary today.

Export from Google first, then record a short outing in the new app.

[Download free for iPhone](https://apps.apple.com/app/id6761960794)

Access rules for new and existing users are on the [homepage](https://whereday.com/#export-access).

## Read next

- [Is Timeline still available?](https://whereday.com/blog/google-maps-timeline/)

Where to find it on each device, and why it may be empty.

- [Import a Google Timeline export](https://whereday.com/blog/import-google-timeline-iphone/)

Preview visits and points before saving anything.

- [Compare Whereday and Google Timeline](https://whereday.com/compare/google-maps-timeline/)

Recording, storage, backup and export side by side.

- [Export it as GPX or CSV](https://whereday.com/blog/export-iphone-location-history/)

Which iPhone sources can be exported, and how to convert them locally.

Source: https://whereday.com/compare/google-timeline-alternatives-iphone/
