- [Whereday](https://whereday.com/)
- [Tools](https://whereday.com/tools/)
- NZ citizenship days

iPhone location journals

# NZ citizenship presence calculator

List your trips outside New Zealand and see your days in each of the 5 years before you apply, the total against 1,350, and the earliest date you could apply, with every step. A count, not legal advice.

By [Cody Bontecou](https://isolated.tech), Whereday’s developer · Reviewed December 4, 2026

On this page
- [The calculator](https://whereday.com/tools/nz-citizenship-presence-calculator/#calculator)
- [The rule in brief](https://whereday.com/tools/nz-citizenship-presence-calculator/#the-rule)
- [Which 12-month periods](https://whereday.com/tools/nz-citizenship-presence-calculator/#which-years)
- [What counts as a day](https://whereday.com/tools/nz-citizenship-presence-calculator/#what-counts)
- [Worked examples](https://whereday.com/tools/nz-citizenship-presence-calculator/#worked-examples)
- [What the tool does not do](https://whereday.com/tools/nz-citizenship-presence-calculator/#not-covered)
- [Where your dates come from](https://whereday.com/tools/nz-citizenship-presence-calculator/#where-your-dates-come-from)
- [Questions](https://whereday.com/tools/nz-citizenship-presence-calculator/#faq)

## Count your 1,350 days and 240 a year

A count, not legal advice. Enter the date you will apply and the date your resident visa started, then list your trips outside New Zealand, load a Whereday Country Days CSV, or both. The page shows your days in New Zealand in each of the 5 years before the application date, the total against 1,350, the earliest date you could apply, and the working. Missing or wrong dates change every result, and the Department of Internal Affairs decides. [Read the rule](https://whereday.com/tools/nz-citizenship-presence-calculator/#the-rule). Described from the [govt.nz presence requirements](https://www.govt.nz/browse/passports-citizenship-and-identity/nz-citizenship/requirements-for-nz-citizenship/presence-requirements) and a DIA reply, checked on 4 December 2026.

Nothing is uploaded or stored, there is no analytics and the page makes no network requests after it loads.

JavaScript is needed to count dates in your browser. The explanations and worked examples below work without it.

Your dates

Application date (defaults to today)

Resident visa start (optional)

The residence start is the date you first became entitled to stay in New Zealand indefinitely. Days before it never count, and your 5 years must start on or after it. Leave it empty to count every day. [Why it matters](https://whereday.com/tools/nz-citizenship-presence-calculator/#what-counts).

How the day you leave and the day you arrive back count

The official pages do not say how these two days count, so the tool lets you choose. The first option is the default because it gives the lowest count. The results show what each choice changes. [More](https://whereday.com/tools/nz-citizenship-presence-calculator/#what-counts).

Add a trip outside New Zealand

Departure date (leaving NZ)

Return date (empty: still away)

Note (optional)

Crown service for the NZ Government (counts as in NZ)

Add trip

### Your trips

None yet. Without any trips or CSV, every day since your residence start counts as a day in New Zealand. Days between the departure and return dates are away; the two travel days follow the choice above.

Or load a Whereday Country Days CSV Choose a CSV (columns `country_code` and `local_date`; up to 10 MiB)

The file is read with the [same rules and row checks as the days-in-country calculator](https://whereday.com/tools/country-days-calculator/#csv-format). A date with an `NZ` row is a day in New Zealand. A date with only other countries is away. A date with both `NZ` and another country is a travel day and follows the choice above. A date with no row is a gap: it is listed and not counted, never filled in. From today on, a date with no row is assumed to be in New Zealand so the earliest-date search can look ahead. Typed trips take priority over the file where they overlap.

Try the invented example: passesTry the invented example: one year shortClear everything

Invented sample CSVs: [synthetic-nz-citizenship-pass.csv](https://whereday.com/samples/synthetic-nz-citizenship-pass.csv) and [synthetic-nz-citizenship-one-year-short.csv](https://whereday.com/samples/synthetic-nz-citizenship-one-year-short.csv). Load a CSV with the file box, and set the application date and residence start from [the worked examples](https://whereday.com/tools/nz-citizenship-presence-calculator/#worked-examples).

Enter your dates, add trips or load a CSV. The examples and sample files contain invented dates, not anyone’s real trips.

### CSV rows that were not used

| File line | Problem | Row text

### Result

## The rule in brief

For citizenship by grant, [govt.nz](https://www.govt.nz/browse/passports-citizenship-and-identity/nz-citizenship/requirements-for-nz-citizenship/presence-requirements) says you need at least 1,350 days in New Zealand across the 5 years, and at least 240 days in each 12-month period. In plain English, govt.nz says you might not meet it if you have been out of New Zealand for longer than 4 months in any 12-month period, or for more than 15 months in total in the 5 years before you apply. It also says time overseas on Crown service for the New Zealand Government counts as time in New Zealand. The 5 years are the 5 years before the application date.

The [NZ citizenship presence guide](https://whereday.com/blog/new-zealand-citizenship-presence-requirement/) explains the rule and why the 240-day test usually binds first. This tool does the arithmetic. govt.nz also has a [self-check tool](https://www.govt.nz/browse/passports-citizenship-and-identity/nz-citizenship/requirements-for-nz-citizenship/check-you-meet-the-requirements-for-nz-citizenship/) for a yes or no answer.

## Which 12-month periods

The main result uses 5 fixed years counted back from the application date. That reading comes from a Department of Internal Affairs reply to an official information request, [published on FYI.org.nz on 18 March 2022](https://fyi.org.nz/request/18902-what-the-term-each-12-month-period-in-the-presence-requirement-having-been-in-new-zealand-for-at-least-240-days-in-each-12-month-period-in-the-last-5-years-means-exactly-for-citizenship-by-grant). The reply says the period is the five years immediately before you apply, and that “the 12 month periods referred to are each of the years in that five years.” Its example for an application on 17 March 2022 gives blocks from 17 Mar 2017 – 16 Mar 2018 to 17 Mar 2021 – 16 Mar 2022. That is a reply to one person, not a published rule; the legal source is section 8 of the [Citizenship Act 1977](https://www.legislation.govt.nz/act/public/1977/61/en/latest/), so read its wording there.

The tool also shows the lowest number of days in New Zealand in any rolling 365-day window inside your 5 years. It is labelled “stricter check, not the DIA reading”. It is there so a person with a long trip can see their margin: a window that straddles two fixed years can be lower than either. The earliest-date search reports both: the first date that passes on the fixed years and the total, and the first date that also passes the rolling check.

If you are choosing a date to apply, ask the Citizenship Office which reading they use. See [DIA citizenship regulatory information](https://www.dia.govt.nz/Regulatory-Stewardship---Citizenship).

## What counts as a day

- The day you leave and the day you arrive back. Neither govt.nz nor the DIA reply says how these count. The selector offers three readings: both away (the default, because it gives the lowest count), both in New Zealand, or departure day away and arrival day in New Zealand. The results show how many days each choice moves in each year. These are the tool’s options, not DIA positions. A same-day trip out and back is away only under the first reading.
- Crown service. govt.nz says time overseas on Crown service for the New Zealand Government counts as time in New Zealand. Tick the box on a trip and every day from departure to return, including the travel days, counts as in New Zealand. Only tick it if it applies.
- Days before residence. The DIA reply quotes the statutory wording about days on which you were entitled under the Immigration Act 2009 to be in New Zealand indefinitely. Enter the date you first became entitled (your resident visa start) and the tool counts nothing before it. If your 5 years start before that date, it shows “not yet 5 years as a resident” and the date they are complete.
- The Minister can reduce the requirement in some cases. The tool does not apply that. Ask the Citizenship Office, using the [govt.nz presence requirements](https://www.govt.nz/browse/passports-citizenship-and-identity/nz-citizenship/requirements-for-nz-citizenship/presence-requirements) page as the starting point.
- Each date counts at most once. Overlapping trips cannot count a day twice.

## Worked examples

Both examples are invented, not anyone’s real travel. Each has a sample CSV and an example button in the calculator that reproduce these numbers. In the CSVs, days away are recorded as `AU` and the departure and arrival days have a row for both countries. To use a CSV, load it and enter the application date and residence start shown below.

### Example 1: passes

Resident visa start 10 March 2020, application date 1 December 2026, so the 5 years run from 1 December 2021 to 30 November 2026 (1,826 days). Download [synthetic-nz-citizenship-pass.csv](https://whereday.com/samples/synthetic-nz-citizenship-pass.csv). Trips:

| Left | Returned
| 2022-01-10 | 2022-02-05
| 2023-06-01 | 2023-06-20
| 2024-04-02 | 2024-05-10
| 2025-08-15 | 2025-09-30
| 2026-03-01 | 2026-03-14

With both travel days counted as away (the default), days in New Zealand in the 5 fixed years, newest first, are 351, 318, 327, 345 and 338: 1,679 in total, 329 above 1,350, and every year is above 240. Days away total 147. The lowest rolling 365-day count is 304 (15 March 2025 to 14 March 2026). With both travel days in New Zealand the years are 353, 320, 329, 347 and 340 (1,689); with departure away and arrival in New Zealand they are 352, 319, 328, 346 and 339 (1,684). The year from 1 December 2023 has 366 days because it contains 29 February 2024. The earliest passing date is the date entered, 1 December 2026.

### Example 2: one year short

Resident visa start 1 June 2020, application date 1 March 2027, so the 5 years run from 1 March 2022 to 28 February 2027 (1,826 days, including 29 February 2024). This uses the same invented trips as the [NZ guide’s worked example](https://whereday.com/blog/new-zealand-citizenship-presence-requirement/#example). Download [synthetic-nz-citizenship-one-year-short.csv](https://whereday.com/samples/synthetic-nz-citizenship-one-year-short.csv). Trips:

| Left | Returned | Note
| 2022-07-10 | 2022-08-03 |
| 2023-12-20 | 2024-01-08 |
| 2024-08-14 | 2024-12-22 | 130 days between the travel days
| 2025-06-02 | 2025-06-20 |
| 2026-11-04 | 2026-11-25 |

| Reading | Year 1 | Year 2 | Year 3 | Year 4 | Year 5 | Total
| Both away (default) | 343 | 346 | 234 | 346 | 340 | 1,609
| Both in NZ | 345 | 348 | 236 | 348 | 342 | 1,619
| Leave away, arrive in NZ (the guide’s) | 344 | 347 | 235 | 347 | 341 | 1,614

Year 1 is 1 March 2026 to 28 February 2027, and year 3 is 1 March 2024 to 28 February 2025, which holds the 130-day trip. Under every reading year 3 is under 240 while the total is far above 1,350, so the 240-day test fails and the total does not matter. The lowest rolling 365-day count is 215 (21 June 2024 to 20 June 2025) under the default reading, and the worst 12 months have 150 days away, more than 4 months. The earliest passing application dates are 8 September 2027 (default), 5 September 2027 (both in NZ) and 6 September 2027 (the guide’s reading), assuming no further trips. Also passing the stricter check: 8 September 2029, 5 September 2029 and 6 September 2029. Entering the earliest date as the application date passes, and the day before fails.

## What the tool does not do

- No legal advice, and no decision. It counts days. The Department of Internal Affairs decides.
- No other requirements. It does not check resident visa conditions, character, language or the intention to stay in New Zealand. See the [govt.nz self-check](https://www.govt.nz/browse/passports-citizenship-and-identity/nz-citizenship/requirements-for-nz-citizenship/check-you-meet-the-requirements-for-nz-citizenship/).
- No ministerial discretion. It never reduces the requirement.
- No guess for dates you did not give. A date with no record is left out and flagged, not assumed.

Counting for another country? See the [Australian](https://whereday.com/blog/australian-citizenship-residence-requirement/) or [Canadian](https://whereday.com/blog/canadian-citizenship-physical-presence/) citizenship guides, or the [Canada PR residency calculator](https://whereday.com/tools/pr-residency-obligation-calculator/).

## Where your dates come from

New Zealand Customs lets you request your own travel movements with form NZCS 150 ([travel movements request](https://www.customs.govt.nz/about-us/travel-movements-request)). Check them against passport stamps and booking emails. [Find your travel history](https://whereday.com/blog/find-your-travel-history/) covers more sources.

With Whereday, open Timeline → Country Days, choose All time and tap Export. The CSV has `country_code` and `local_date` columns, which this tool reads. Recorded days only cover the time the app was recording, so earlier periods need another source. [How Whereday records country days](https://whereday.com/blog/track-days-in-country-iphone/) explains travel days and adding a missing stay. To count days in other countries or any rolling window, use the [days-in-country calculator](https://whereday.com/tools/country-days-calculator/).

Don’t have your dates? Whereday logs the country you’re in each day on your iPhone and exports Country Days as CSV.

[Download free for iPhone](https://apps.apple.com/app/id6761960794)

## Questions

### Does the day I leave count?

The official pages do not say. Neither [govt.nz](https://www.govt.nz/browse/passports-citizenship-and-identity/nz-citizenship/requirements-for-nz-citizenship/presence-requirements) nor the [DIA reply](https://fyi.org.nz/request/18902-what-the-term-each-12-month-period-in-the-presence-requirement-having-been-in-new-zealand-for-at-least-240-days-in-each-12-month-period-in-the-last-5-years-means-exactly-for-citizenship-by-grant) addresses departure or arrival days. The tool defaults to counting both as away because that gives the lowest count, and shows what the other readings change.

### Is it any 12 months or 5 fixed years?

The DIA reply says the 12-month periods are each of the years in the five years before you apply, which is 5 fixed blocks counted back from the application date. The tool uses that, and shows the lowest rolling 365-day count separately as a stricter check. See [which 12-month periods](https://whereday.com/tools/nz-citizenship-presence-calculator/#which-years).

### Does time before my resident visa count?

The tool does not count it. Enter the date you first became entitled to stay indefinitely. If your 5 years start before it, the tool says you are not yet 5 years as a resident.

### What if my CSV has gaps?

Dates with no row are listed and not counted as days in New Zealand, and not counted as days away either. The result shows the range the total could fall in. Gaps make the count uncertain, not zero.

### When is the earliest I can apply?

The tool steps the application date forward a day at a time, up to 6 years, and reports the first date where the total and every fixed year pass with your chosen reading. It assumes no future trips unless you enter them. Whether to apply that day is for you to confirm with the Citizenship Office.

Sources: [govt.nz presence requirements](https://www.govt.nz/browse/passports-citizenship-and-identity/nz-citizenship/requirements-for-nz-citizenship/presence-requirements); [govt.nz self-check](https://www.govt.nz/browse/passports-citizenship-and-identity/nz-citizenship/requirements-for-nz-citizenship/check-you-meet-the-requirements-for-nz-citizenship/); [DIA reply on FYI.org.nz, 18 March 2022](https://fyi.org.nz/request/18902-what-the-term-each-12-month-period-in-the-presence-requirement-having-been-in-new-zealand-for-at-least-240-days-in-each-12-month-period-in-the-last-5-years-means-exactly-for-citizenship-by-grant); [Citizenship Act 1977](https://www.legislation.govt.nz/act/public/1977/61/en/latest/); [DIA citizenship regulatory information](https://www.dia.govt.nz/Regulatory-Stewardship---Citizenship); [NZ Customs travel movements request](https://www.customs.govt.nz/about-us/travel-movements-request).

## Keep the dates behind your 1,350-day count

Whereday logs the country you’re in each day on your iPhone and exports Country Days as CSV, so you do not have to rebuild trips from memory.

[Download free for iPhone](https://apps.apple.com/app/id6761960794)

## Read next

- [Read the rule behind the count](https://whereday.com/blog/new-zealand-citizenship-presence-requirement/)

What govt.nz leaves open, and an invented example worked two ways.

- [Count days in other countries](https://whereday.com/tools/country-days-calculator/)

Check Schengen 90/180, any rolling window and calendar-year totals.

- [Record the dates automatically](https://whereday.com/blog/track-days-in-country-iphone/)

See how Whereday records country days and exports the CSV.

- [Find the dates for your trips](https://whereday.com/blog/find-your-travel-history/)

Check past trips against official and personal records.

- [Applying in Australia instead?](https://whereday.com/tools/australian-citizenship-calculator/)

Check the 4-year, 12-month and 90-day limits.

- [Keeping Canadian PR status?](https://whereday.com/tools/pr-residency-obligation-calculator/)

Count 730 days in 5 years.

- [Counting for Irish citizenship?](https://whereday.com/tools/irish-citizenship-calculator/)

Check 70 days in the final year and 1,825 days.

Source: https://whereday.com/tools/nz-citizenship-presence-calculator/
