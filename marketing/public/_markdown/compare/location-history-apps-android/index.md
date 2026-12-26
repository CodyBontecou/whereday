- [Whereday](https://whereday.com/)
- [Compare](https://whereday.com/compare/)
- Location history apps for Android

Practical Android guides

# Location history apps for Android, compared

Which Android app keeps your location history now that Google Timeline lives on the phone? Compared by need. Whereday publishes this page and is one of the apps compared.

By [Cody Bontecou](https://isolated.tech), Whereday’s developer · Reviewed December 26, 2026

## Which Android app should replace Google Timeline?

There is no single replacement, because Android apps that keep location history do three different jobs. Pick by what you need: Whereday for a private journal of visits and routes kept on the phone, Google Maps Timeline if you are happy with Google, Dawarich for your own server or web dashboard, and GPSLogger or BasicAirData GPS Logger for a plain GPX file of a trip.

- A private journal of visits and routes on the phone, no server: Whereday.
- Free, already installed, and you are happy with Google: Google Maps Timeline.
- Your own server or a web dashboard: Dawarich, fed by its own app, OwnTracks or GPSLogger.
- Just a GPX file of a trip, free and open source: GPSLogger or BasicAirData GPS Logger.

Disclosure: Whereday publishes this page and is one of the apps compared. Every claim about another product links to that developer’s own page, or says “Not documented”. We did not test the other apps.

In this post
- [Journal, server tracker or GPS logger](https://whereday.com/compare/location-history-apps-android/#three-kinds)
- [Comparison table](https://whereday.com/compare/location-history-apps-android/#comparison-table)
- [Google Maps Timeline](https://whereday.com/compare/location-history-apps-android/#google-timeline)
- [Whereday](https://whereday.com/compare/location-history-apps-android/#whereday)
- [Dawarich](https://whereday.com/compare/location-history-apps-android/#dawarich)
- [OwnTracks](https://whereday.com/compare/location-history-apps-android/#owntracks)
- [GPSLogger](https://whereday.com/compare/location-history-apps-android/#gpslogger)
- [BasicAirData GPS Logger](https://whereday.com/compare/location-history-apps-android/#basicairdata)
- [Why Android apps stop recording](https://whereday.com/compare/location-history-apps-android/#background-limits)
- [Bring your Google Timeline with you](https://whereday.com/compare/location-history-apps-android/#switching)
- [Before you commit](https://whereday.com/compare/location-history-apps-android/#before-you-commit)
- [Common questions](https://whereday.com/compare/location-history-apps-android/#faq)

## Journal, server tracker or GPS logger: which kind of app do you need?

Lists of “location history apps” mix up three kinds of app. They answer different questions.

- A visit and route journal records the places you stop and the routes between them and lets you browse them on the phone. Google Maps Timeline and Whereday are in this group.
- A tracker that sends points to a server publishes location points to a server you run or pay for, and you look at the history there. OwnTracks and the Dawarich app are in this group, so you need a server or hosted plan behind them.
- A plain GPS logger writes points to a file, usually GPX, that you open somewhere else. GPSLogger and BasicAirData GPS Logger are in this group.

Some apps cross over: GPSLogger can also upload to a server such as Dawarich, and Whereday can export files for other tools. For the iPhone equivalents, see [location history apps for iPhone](https://whereday.com/compare/location-history-apps-iphone/).

## Comparison table

Android location history apps, compared on the same criteria
| App | Records visits or points | Where data lives | Account or server needed | Reads a Google Timeline export | Export formats | Built-in map | Price model
| Google Maps Timeline | Visits and routes, off by default ([Google](https://support.google.com/accounts/answer/14200149)) | Saved on each device, with an optional encrypted backup on Google’s servers ([Google](https://support.google.com/maps/answer/6258979?co=GENIE.Platform%3DAndroid&hl=en)) | Google Account; Google Maps 11.106 or later; not on Android Go | Not applicable: it is the source of the export | Export from Android Settings → Location → Location services → Timeline ([Google](https://support.google.com/maps/answer/6258979?co=GENIE.Platform%3DAndroid&hl=en)) | Yes, in Google Maps | Not documented as a paid product
| Whereday (publisher of this page) | Visits and GPS routes, started by you | On the phone; Android cloud backup is off for its data ([privacy](https://whereday.com/privacy#android)) | No Whereday account, no server | Yes, with a review before saving | JSON, CSV, Markdown, GPX, KML, GeoJSON, OwnTracks, Overland | Yes | Weekly $2.99, Yearly $29.99 with a 7-day free trial for new subscribers, or Lifetime $49.99, on Google Play
| Dawarich | Official app: records in the background and keeps working offline ([Dawarich](https://dawarich.app/docs/getting-started/track-your-location/)) | Your Dawarich server, hosted or self-hosted | Yes: a hosted plan or your own server | Yes: its import page lists Google Timeline JSON ([Dawarich](https://dawarich.app/docs/features/imports/)) | Not documented on the pages cited | Web dashboard | Hosted plans, or free self-hosting ([Dawarich](https://dawarich.app/pricing))
| OwnTracks | Points, in four monitoring modes ([OwnTracks](https://owntracks.org/booklet/features/android/)) | An MQTT broker or HTTP URL you set up | Yes: a server behind it | Not documented | Not documented on its Android page | Its Android page describes no history view | Not documented
| GPSLogger (mendhak) | Points to files | Files on the phone, or uploaded to the destinations you set | No | Not documented | GPX, KML, CSV, NMEA ([GPSLogger](https://gpslogger.app/)) | Not documented | GPLv2 open source; F-Droid and GitHub
| BasicAirData GPS Logger | Points, in foreground and background | Files in the /GPSLogger folder on the phone | No | Not documented | KML, GPX, TXT ([BasicAirData](https://www.basicairdata.eu/projects/android/android-gps-logger/)) | No integrated map | Free and open source

Last checked December 26, 2026. Prices change; check each developer’s page.

## Is Google Maps Timeline still the easiest option?

It suits you if you already use Google Maps and are comfortable with Google holding an optional encrypted backup. Google says Timeline is off by default, saves visits and routes on each signed-in device, offers an optional encrypted backup, and can auto-delete after 3, 18 or 36 months. You can export from Android Settings. It isn’t available on Android Go devices. Skip it if you want a record outside Google or want to keep days beyond your auto-delete period without exporting by hand.

Sources: [Google Maps Help (Android)](https://support.google.com/maps/answer/6258979?co=GENIE.Platform%3DAndroid&hl=en) and [Google Account Help](https://support.google.com/accounts/answer/14200149). How to open, back up and export it: [Google Maps Timeline on Android](https://whereday.com/blog/android-location-history/). Current status: [is Google Maps Timeline still available?](https://whereday.com/blog/google-maps-timeline/)

## Whereday: a private journal on the phone

Whereday for Android (Android 10 and later) records visits and GPS routes and keeps them on the phone, with no Whereday account. Android cloud backup is off for its data. It imports a Google Timeline export and shows a review before saving, and it exports JSON, CSV, Markdown, GPX, KML, GeoJSON, OwnTracks and Overland files. You can back up the whole journal to a file and restore it on Android or iPhone (version 2.0.4 and later).

Plans on Android: Weekly $2.99, Yearly $29.99 with a 7-day free trial for new subscribers, or Lifetime $49.99. A plan is needed to record and to export files. Import and preview don’t need one. Ending a subscription doesn’t delete your records.

Limits, plainly:

- You start recording yourself. It doesn’t begin on its own.
- An ongoing notification stays visible while it runs.
- The “Visits only” mode does not restart by itself after a phone restart or force-stop. Open Whereday and start it again.
- Whereday can’t read Google’s on-device Timeline directly, only an exported file, and it can’t recover days that weren’t recorded.

Who should skip it: anyone who wants a web dashboard or a free app. Read [what Whereday does on the network](https://whereday.com/privacy#android).

[Get it on Google Play](https://play.google.com/store/apps/details?id=com.bontecou.whereday) [Download free for iPhone](https://apps.apple.com/app/id6761960794)

![Whereday for Android’s map home, with an invented day’s route and range chips](https://whereday.com/screenshots/android-map-home-480.webp)

Whereday for Android’s map home. This illustrative screenshot uses an invented journal, not real location data.

## Dawarich: your own server or a hosted dashboard

Dawarich’s [tracking docs](https://dawarich.app/docs/getting-started/track-your-location/) say its official app “records your location in the background, keeps working offline” and uploads points once connectivity returns. The same page lists a separate “independent, community-built Android client”; that is a different app, and the docs we read don’t say whether it records in the background. This page’s statements about background recording apply to the official app only.

The [pricing page](https://dawarich.app/pricing) lists hosted plans and says you can self-host for free. Its [import page](https://dawarich.app/docs/features/imports/) lists Google Timeline JSON among supported files. It suits you if you want a web dashboard and are willing to run or pay for a server. Skip it if you want nothing beyond the phone. See [sending Whereday points to Dawarich](https://whereday.com/integrations/dawarich/).

## OwnTracks: publish points to a broker or URL

The [OwnTracks Android page](https://owntracks.org/booklet/features/android/) describes MQTT and HTTP modes and four monitoring modes: Move, Significant location change, Manual and Quiet. It says the ongoing notification is required to run in the background. It describes no history view, so you need a server behind it. It suits you if you already run an MQTT broker or HTTP endpoint. Skip it if you want to browse history on the phone.

## GPSLogger: files and uploads, from F-Droid or GitHub

[GPSLogger](https://gpslogger.app/) by mendhak logs to GPX, KML, CSV and NMEA files, and can upload to destinations including Dawarich. It is licensed under GPLv2. Its site says it has been removed from Google Play and moved to F-Droid, so get it from [F-Droid](https://f-droid.org/packages/com.mendhak.gpslogger/) or GitHub, not Google Play. It suits you if you want a free open source GPX logger. Skip it if you want a day-by-day journal in the app; its page documents no map.

## BasicAirData GPS Logger: a simple track recorder

The [BasicAirData GPS Logger page](https://www.basicairdata.eu/projects/android/android-gps-logger/) lists foreground and background recording and export to KML, GPX and TXT. It says the app is free and open source and “has no integrated maps”; you open tracks in an external viewer, such as the [GPX viewer](https://whereday.com/tools/gpx-viewer/). It suits you for the occasional trip file. Skip it if you want visits or a journal.

## Why do Android apps stop recording in the background?

Android limits background location. [Android Developers](https://developer.android.com/develop/sensors-and-location/location/background) says that on Android 8.0 and higher, an app running in the background can receive location updates only a few times each hour, and that apps needing all-the-time access must justify it. An app that shows an ongoing notification can run in the foreground, which is why OwnTracks and Whereday keep one visible. Phone makers add their own limits: [Don’t kill my app](https://dontkillmyapp.com/), a third-party project, says some manufacturers prefer battery life over apps’ functionality and close them.

Settings to check on any app:

- Location access set to allow all the time, with precise location on.
- Notifications allowed, so the ongoing notification is visible.
- Battery optimization turned off for the app (BasicAirData’s page advises this on Android 6 and later).
- Your phone maker’s own app-closing or battery settings.

Whereday is subject to the same limits: its “Visits only” mode uses balanced-power location, can be delayed or unavailable when location quality is poor, and has to be restarted by you after a restart or force-stop. We make no battery or reliability claims for any app here.

## How do I bring my Google Timeline with me?

- Export your Timeline first, following [the Android export steps](https://whereday.com/blog/android-location-history/).
- Keep the original file somewhere safe.
- Check it in the [Google Timeline inspector](https://whereday.com/tools/google-timeline-inspector/), which runs in your browser. See [Google Timeline JSON formats](https://whereday.com/blog/google-timeline-json-formats/) if it doesn’t open.
- Import it into the app you chose, and read the review before saving.

## What should I check before I commit to an app?

- Record one short outing.
- Export it and open the file in the [GPX viewer](https://whereday.com/tools/gpx-viewer/).
- Read the trial terms, and how you cancel in Google Play.
- Confirm you know how recording restarts after a phone restart.

## Common questions

### Is there an alternative to Google Maps Timeline?

Yes. Whereday keeps visits and routes on the phone, Dawarich keeps them on a server, and GPSLogger and BasicAirData GPS Logger write track files.

### Is there a free one?

GPSLogger and BasicAirData GPS Logger are free and open source per their own pages, Google Maps Timeline is part of Google Maps, and Dawarich can be self-hosted for free. Whereday needs a plan to record and export.

### Can I import my old Timeline?

Whereday imports an exported Timeline file and shows a review first. Dawarich’s import page lists Google Timeline JSON. Export it first: [Android export steps](https://whereday.com/blog/android-location-history/).

### Which apps work without a server?

Google Maps Timeline, Whereday, GPSLogger and BasicAirData GPS Logger. Dawarich and OwnTracks need a server behind them.

### Can any app recover days before I installed it?

No. An app records only from when it starts. An export of an earlier Timeline can be imported, but it only contains what Google recorded.

## Start a location history you keep yourself.

Whereday records your own visits and routes on your Android phone and exports them as files. Looking for iPhone apps? See [location history apps for iPhone](https://whereday.com/compare/location-history-apps-iphone/).

[Get it on Google Play](https://play.google.com/store/apps/details?id=com.bontecou.whereday)

[Download free for iPhone](https://apps.apple.com/app/id6761960794)

Competitor details checked December 26, 2026 against the developers’ pages linked above. Menus and prices change. Whereday facts follow the Android app and the [privacy page](https://whereday.com/privacy#android). The screenshot shows invented data.

## Read next

- [Open or export Google Timeline](https://whereday.com/blog/android-location-history/)

Open, back up and export Timeline on Android.

- [Is Timeline still available?](https://whereday.com/blog/google-maps-timeline/)

Where to find it on each device, and why it may be empty.

- [Check your export](https://whereday.com/tools/google-timeline-inspector/)

Inspect a Timeline file in your browser before importing.

- [Send points to Dawarich](https://whereday.com/integrations/dawarich/)

Pair Whereday with your own Dawarich server.

Source: https://whereday.com/compare/location-history-apps-android/
