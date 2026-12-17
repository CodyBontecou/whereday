- [Whereday](https://whereday.com/)
- [Tools](https://whereday.com/tools/)
- Irish citizenship calculator

iPhone location journals

# Irish citizenship calculator

Enter your trips and excluded periods to see full days abroad in the final year against 70, reckonable days in the 4-in-8 part against 1,460, and the earliest application date. A count, not legal advice; the official residency calculator is the one to confirm in.

By [Cody Bontecou](https://isolated.tech), Whereday’s developer · Reviewed December 13, 2026

On this page
- [Short answer](https://whereday.com/tools/irish-citizenship-calculator/#short-answer)
- [The calculator](https://whereday.com/tools/irish-citizenship-calculator/#calculator)
- [How does it count?](https://whereday.com/tools/irish-citizenship-calculator/#how-it-counts)
- [Worked example](https://whereday.com/tools/irish-citizenship-calculator/#worked-example)
- [What the tool does not do](https://whereday.com/tools/irish-citizenship-calculator/#not-covered)
- [How do I build my trip list?](https://whereday.com/tools/irish-citizenship-calculator/#build-list)
- [Questions](https://whereday.com/tools/irish-citizenship-calculator/#faq)

## Do I have 1,825 days, and is my last year under 70 days abroad?

This free Irish citizenship calculator checks two counts side by side from a list of trips: the full days abroad in your final continuous year against the 70-day limit, and your reckonable residence in the 4 years within the 8 before that year against 1,460 days (1,825 or 1,826 days in all). It then finds the earliest application date on which both pass. It runs in your browser: nothing is uploaded.

The rule: you need 1 year of continuous residence immediately before the application, plus a total of 4 years’ residence in the 8 years before that year ([Irish Nationality and Citizenship Act 1956, s.15](https://revisedacts.lawreform.ie/eli/1956/act/26/section/15/revised/en/html)). In that final year, absences totalling up to 70 days still count as residence, and up to 30 more can count in exceptional circumstances; a day does not include part of a day ([s.15C](https://revisedacts.lawreform.ie/eli/1956/act/26/section/15C/revised/en/html), inserted by [s.8 of the Courts and Civil Law (Miscellaneous Provisions) Act 2023](https://www.irishstatutebook.ie/2023/en/act/pub/0018/sec0008.html)).

This is not legal advice and not the authority. The Irish Immigration Service’s [official residency calculator](https://irishimmigration.ie/residency-calculator) is the one to confirm in before you apply. Use this page to check your trips and see the dates behind every number.

## Calculate your Irish citizenship dates

A count, not legal advice. Enter the day you plan to apply and the date your reckonable residence began. Add any periods that are not reckonable ([s.16A](https://revisedacts.lawreform.ie/eli/1956/act/26/section/16A/revised/en/html)), then your trips outside Ireland. Confirm everything in the [official residency calculator](https://irishimmigration.ie/residency-calculator).

Nothing is uploaded or stored, there is no analytics and the page makes no network requests after it loads, including when you calculate or paste a CSV. It works offline once loaded.

JavaScript is needed to count dates in your browser. The explanations and worked example below work without it.

Your dates

Application date (defaults to today)

Date reckonable residence began

How the day you leave and the day you return count

The default counts the full days between departure and return. The stricter view also counts both dates. The results show both; the choice sets the headline. [More](https://whereday.com/tools/irish-citizenship-calculator/#how-it-counts).

Excluded periods (not reckonable)

Time that does not count under s.16A, such as time on a permission granted for a course of education or study. Which of your permissions fall in these categories is for the [official guide](https://www.irishimmigration.ie/citizenship/become-an-irish-citizen-by-naturalisation/); this tool only removes the dates you enter.

First day

Last day

Label (optional)

Add excluded period

None yet.

Trips outside Ireland

Departure date

Return date (empty: flagged)

Note (optional)

Add trip

Or paste a CSV (one trip per line as `departure,return`, dates as YYYY-MM-DD or DD/MM/YYYY; or a whole Whereday Country Days CSV)

Add pasted trips

A Country Days CSV has the columns `country_code` and `local_date`. Consecutive dates with a country other than `IE` and no `IE` row make one trip, from the day before the first to the day after the last. A boundary day with no row is flagged, and a run that reaches the last date in the file has no return date. Every row that is not used is listed below.

### Your trips

None yet. With no trips, every day counts as a day in Ireland.

Load exampleClear everything

Invented sample CSV: [synthetic-ie-country-days.csv](https://whereday.com/samples/synthetic-ie-country-days.csv) (the example’s final year). Paste its contents above and add the example’s dates from [the worked example](https://whereday.com/tools/irish-citizenship-calculator/#worked-example).

Enter your dates and trips, or load the example. The example contains invented dates, not anyone’s real trips.

### Rows that were not used

| Line | Problem | Row text

### Result

## How does the calculator count?

| Count | Window | Limit | Source
| Final continuous year | The year ending the day before the application date (365 or 366 days) | Absences up to 70 days; up to 30 more in exceptional circumstances | [s.15C](https://revisedacts.lawreform.ie/eli/1956/act/26/section/15C/revised/en/html)
| The 4-in-8 part | The 8 years before that year | 4 years of reckonable residence: 1,460 days on the official guide’s figures | [s.15](https://revisedacts.lawreform.ie/eli/1956/act/26/section/15/revised/en/html), [guide](https://www.irishimmigration.ie/citizenship/become-an-irish-citizen-by-naturalisation/)
| Total | Both parts together | 1,825 or 1,826 days, including 365 or 366 of continuous residence | [guide](https://www.irishimmigration.ie/citizenship/become-an-irish-citizen-by-naturalisation/)
| Not reckonable | Any day in an excluded period you enter | Removed, never added | [s.16A](https://revisedacts.lawreform.ie/eli/1956/act/26/section/16A/revised/en/html)

- Window boundaries. For an application on 1 June 2026 the continuous year is 1 June 2025 to 31 May 2026, and the 8 years before it run from 1 June 2017 to 31 May 2025. A trip that crosses a boundary is clipped: only the days inside each window count there.
- The full-day rule. Section 15C(5) says a day does not include part of a day. The default therefore counts the full days between departure and return, so a trip from 12 to 26 July is 13 days. The stricter view also counts the departure and return dates (15 days). The Act does not spell out how departure and return dates are treated, so the tool shows both and flags a different verdict or earliest date. This page does not say how the official calculator counts them.
- Leap years. The continuous year has 365 or 366 days, depending on whether it contains 29 February. The tool needs 1,460 days in the 4-in-8 part plus the length of the continuous year, which gives the official guide’s 1,825 or 1,826.
- Excluded periods. The days in each excluded period are removed once, even if periods or trips overlap. They are never added. An excluded period inside the continuous year means that year is not wholly reckonable, and the tool says so.
- Days abroad in the earlier 8 years. The tool also leaves out days abroad on trips you enter that fall in the 8-year window, so the count is of days in Ireland. The official guide’s example does not use any, and the statute section above sets no separate limit for them. Check those years in the official calculator.
- Earliest date. The tool moves the application date forward one day at a time, for up to 5 years, and reports the first date on which the final year has at most 70 days abroad, the 4-in-8 part has at least 1,460 reckonable days and the continuous year is wholly reckonable. It assumes no further trips and does not count the extra 30 days, because those depend on the Minister’s decision.
- Overlaps and gaps. Overlapping trips are flagged and each day is counted once. A trip with no return date is flagged and counted as still away.

## Worked example (invented data)

This example is invented for illustration, not anyone’s real history. It is the same as in the [Irish citizenship guide](https://whereday.com/blog/irish-citizenship-reckonable-residence/#example). Press Load example in the calculator to reproduce it. Application date 1 June 2026; reckonable residence began 1 September 2018, on a student permission from 1 September 2018 to 31 August 2020 that is excluded.

| Trip | Left | Returned | Full days abroad | Both ends counted
| A | 12 Jul 2025 | 26 Jul 2025 | 13 | 15
| B | 20 Dec 2025 | 6 Jan 2026 | 16 | 18
| C | 9 Mar 2026 | 22 Mar 2026 | 12 | 14
| D | 2 May 2026 | 5 May 2026 | 2 | 4
| Total |  |  | 43 | 51

- Final year: 43 full days abroad, 27 days of margin under 70 (51 with both ends counted, 19 under).
- The 4-in-8 part: 1 September 2020 to 31 May 2025 is 1,734 days, which is at least 1,460, with the 731 student days excluded.
- Total: 365 + 1,734 = 2,099 days against 1,825. The earliest date is the one entered, 1 June 2026.

The sample file [synthetic-ie-country-days.csv](https://whereday.com/samples/synthetic-ie-country-days.csv) holds the same final year as a Country Days CSV and gives the same four trips.

## What does this tool not do?

- The 3-year route for spouses and civil partners. Not covered. The [official guide](https://www.irishimmigration.ie/citizenship/become-an-irish-citizen-by-naturalisation/) sets it out.
- The extra 30 days. It shows where you stand against 70 and against 100, but cannot predict whether the Minister will accept exceptional circumstances ([s.15C](https://revisedacts.lawreform.ie/eli/1956/act/26/section/15C/revised/en/html)).
- Deciding which stamps are reckonable. You enter the excluded periods. Which permissions fall under [s.16A](https://revisedacts.lawreform.ie/eli/1956/act/26/section/16A/revised/en/html) is for the [official guide](https://www.irishimmigration.ie/citizenship/become-an-irish-citizen-by-naturalisation/).
- Anything else about your application. It says nothing about processing times, fees or whether an application succeeds. The [official residency calculator](https://irishimmigration.ie/residency-calculator) and the Irish Immigration Service decide.

Counting for another country? See the [UK ILR and citizenship absence calculator](https://whereday.com/tools/uk-ilr-absence-calculator/), the [Australian](https://whereday.com/tools/australian-citizenship-calculator/), [Canadian](https://whereday.com/tools/canadian-citizenship-calculator/) and [NZ](https://whereday.com/tools/nz-citizenship-presence-calculator/) calculators, or the [days-in-country calculator](https://whereday.com/tools/country-days-calculator/).

## How do I build my trip list?

List every trip out of Ireland with its departure and return dates. The [guide’s section on building your absences list](https://whereday.com/blog/irish-citizenship-reckonable-residence/#absences-list) covers passport stamps, booking emails and permission letters, and [how to find your travel history](https://whereday.com/blog/find-your-travel-history/) covers more sources. If you have a Whereday Country Days export, paste it into the box above. See [how Whereday records country days](https://whereday.com/blog/track-days-in-country-iphone/), and compare options on the [days-in-country apps comparison](https://whereday.com/compare/days-in-country-tracker-apps/).

## Questions

### What happened to the six-week rule?

Section 15C, in force from 31 July 2023, now sets the limit for the continuous year: up to 70 days of absence, plus up to 30 in exceptional circumstances ([s.15C](https://revisedacts.lawreform.ie/eli/1956/act/26/section/15C/revised/en/html)). It replaced the older administrative “six weeks” practice for that year.

### Does a day trip to Northern Ireland count as a day abroad?

Section 15C says a day does not include part of a day, so on a reading of the wording a day you spent partly in Ireland is not a full day abroad. That is a reading, not a ruling: check the [official guide](https://www.irishimmigration.ie/citizenship/become-an-irish-citizen-by-naturalisation/) if it decides your case. Enter the trip as a same-day trip to see both conventions.

### Do student years count?

Time on a permission granted for a course of education or study is not reckonable ([s.16A](https://revisedacts.lawreform.ie/eli/1956/act/26/section/16A/revised/en/html)). Enter it as an excluded period. The [official guide](https://www.irishimmigration.ie/citizenship/become-an-irish-citizen-by-naturalisation/) explains how this applies to your permission.

### What if I am a few days short?

The earliest-date line shows the first date your entered trips pass both counts. Check that date in the [official residency calculator](https://irishimmigration.ie/residency-calculator), and plan to apply with a margin. If you are over 70 days abroad, the extra 30 are not automatic.

### Is my data sent anywhere?

No. Dates and pasted text are processed in your browser, and the page has no analytics.

## Keep a day-by-day record of where you were

Whereday records the countries you’re in on your iPhone, so your next count starts from dated records instead of a reconstruction, and its Country Days CSV can be pasted into this tool. The record starts when you install the app and does not cover earlier years.

[Download free for iPhone](https://apps.apple.com/app/id6761960794)

## Read next

- [Read the rule behind the count](https://whereday.com/blog/irish-citizenship-reckonable-residence/)

The 1 + 4-in-8 structure, the 70 + 30 days and an invented example.

- [Record the dates automatically](https://whereday.com/blog/track-days-in-country-iphone/)

See how Whereday records country days and exports the CSV.

- [Rebuild your past trips](https://whereday.com/blog/find-your-travel-history/)

Check past trips against official and personal records.

- [Count days in other countries](https://whereday.com/tools/country-days-calculator/)

Check Schengen 90/180, any rolling window and calendar-year totals.

- [Compare days-in-country apps](https://whereday.com/compare/days-in-country-tracker-apps/)

What each app counts, exports and costs.

- [Applying in the UK instead?](https://whereday.com/tools/uk-ilr-absence-calculator/)

Check ILR absences and the British citizenship limits.

Source: https://whereday.com/tools/irish-citizenship-calculator/
