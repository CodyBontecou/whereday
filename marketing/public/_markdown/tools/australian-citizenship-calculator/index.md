- [Whereday](https://whereday.com/)
- [Tools](https://whereday.com/tools/)
- Australian citizenship days

iPhone location journals

# Australian citizenship residence calculator

Enter your dates and trips to see each of the three checks with its margin, the earliest day you could lodge, and how the two travel-day conventions compare. A guide only; the official Residence Calculator is the authority.

By [Cody Bontecou](https://isolated.tech), Whereday’s developer · Reviewed December 10, 2026

On this page
- [The calculator](https://whereday.com/tools/australian-citizenship-calculator/#calculator)
- [How do the three checks work?](https://whereday.com/tools/australian-citizenship-calculator/#how-the-checks-work)
- [Worked examples](https://whereday.com/tools/australian-citizenship-calculator/#worked-examples)
- [What if I arrived less than 4 years ago?](https://whereday.com/tools/australian-citizenship-calculator/#before-you-first-arrived)
- [How do I check it in the official calculator?](https://whereday.com/tools/australian-citizenship-calculator/#official-calculator)
- [What the tool does not do](https://whereday.com/tools/australian-citizenship-calculator/#not-covered)
- [Questions](https://whereday.com/tools/australian-citizenship-calculator/#faq)

This free calculator checks the three limits in the general residence requirement for Australian citizenship by conferral: lawful presence across the 4 years before you apply, no more than 12 months away in those 4 years, and 12 months as a permanent resident with no more than 90 days away in that final year. It shows each check with its margin and finds the earliest day you could lodge, and it runs on your device: nothing is uploaded.

It is a guide only. The [official Home Affairs Residence Calculator](https://immi.homeaffairs.gov.au/help-support/tools/residence-calculator) and the [Australian Citizenship Act 2007, s.22](https://www.legislation.gov.au/C2007A00020/latest/text) are the authority. Use this page to check your dates first, then confirm them in the official calculator. It is not legal advice.

## Can I apply for Australian citizenship yet?

A guide, not legal advice. Enter the day you plan to lodge, the date your lawful residence started (your first arrival on a visa) and your permanent residence grant date. Then list your trips outside Australia, load a Whereday Country Days CSV, or both. The tool checks s.22(1), s.22(1A) and s.22(1B) of the [Act](https://www.legislation.gov.au/C2007A00020/latest/text). Home Affairs decides, and its [Residence Calculator](https://immi.homeaffairs.gov.au/help-support/tools/residence-calculator) is the one to confirm in.

Nothing is uploaded or stored, there is no analytics and the page makes no network requests after it loads, including when you calculate or load a CSV. It works offline once loaded.

JavaScript is needed to count dates in your browser. The explanations and worked examples below work without it.

Your dates

Application (lodgement) date (defaults to today)

Lawful residence start (first arrival on a visa)

Permanent residence grant date

If your lawful residence started less than 4 years before the application date, the tool warns you and leaves check 1 unresolved. [Why](https://whereday.com/tools/australian-citizenship-calculator/#before-you-first-arrived).

How the day you leave and the day you return count

The Act does not define this, so the tool shows both and tells you when they disagree. The choice sets the headline result. [More](https://whereday.com/tools/australian-citizenship-calculator/#how-the-checks-work).

Add a trip outside Australia

Departure date (leaving Australia)

Return date (empty: still away)

Note (optional)

Add trip

### Your trips

None yet. Without any trips or CSV, every day since your lawful residence start counts as a day in Australia.

Or load a Whereday Country Days CSV Choose a CSV (columns `country_code` and `local_date`; up to 10 MiB)

The file is read with the [same rules and row checks as the days-in-country calculator](https://whereday.com/tools/country-days-calculator/#csv-format). A date with an `AU` row is a day in Australia. A date with only other countries is away. A date with both `AU` and another country is a travel day and follows the choice above. A date with no row is a gap: it is listed and not counted, never filled in, and a result close to a limit is marked unresolved. From the application day on, a date with no row is assumed to be in Australia so the earliest-date search can look ahead. Typed trips take priority over the file where they overlap.

Try the invented example: passesTry the invented example: fails the 90-day checkClear everything

Invented sample CSVs: [synthetic-au-citizenship-pass.csv](https://whereday.com/samples/synthetic-au-citizenship-pass.csv) and [synthetic-au-citizenship-90-day-fail.csv](https://whereday.com/samples/synthetic-au-citizenship-90-day-fail.csv). Load a CSV with the file box, and set the dates from [the worked examples](https://whereday.com/tools/australian-citizenship-calculator/#worked-examples).

Enter your dates, add trips or load a CSV. The examples and sample files contain invented dates, not anyone’s real trips.

### CSV rows that were not used

| File line | Problem | Row text

### Result

## How do the three checks work?

| Check | Window | Limit | Act
| 1. Lawful presence | The 4 years immediately before the application day | Never an unlawful non-citizen in that period | s.22(1)
| 2. Absences across the 4 years | The same 4 years | Absences count as presence if they total not more than 12 months. The tool uses 365 days. | s.22(1A)
| 3. Permanent resident for 12 months, and absences in that year | The 12 months immediately before the application day | Present as a permanent resident throughout; absences count as presence if they total not more than 90 days and you were a permanent resident during each absence | s.22(1), s.22(1B)

Each window ends on the day before the application day, because the Act counts the period “immediately before” the day the application is made. Lodge a day later and every window slides forward by a day: the oldest day drops out and a new one comes in. That is how the tool finds the earliest date: it moves the application day forward from the date you entered, for up to 5 years, and reports the first day all three checks pass. It assumes you take no further trips beyond those you enter.

The 12-month assumption. The Act says “12 months” in s.22(1A). The tool counts 365 days, and 366 days away fails. Check the margin if you are close.

90 days. The wording of s.22(1B) is “not more than 90 days”, so exactly 90 passes and 91 fails. Only absences taken while you were a permanent resident count toward the 90. An absence before your grant date counts toward the 12-month check, not the 90-day one, as the [guide explains](https://whereday.com/blog/australian-citizenship-residence-requirement/#ninety-days).

Travel days. The Act does not say how the day you leave and the day you return count. The tool shows two conventions and the result under each: full days between the dates (return date minus departure date, so a trip from 15 December to 12 January is 28 days) and both end dates counted (one more day per trip, 29). It flags when they give different verdicts or a different earliest date. This page does not say how the official calculator counts them.

Sources: [Australian Citizenship Act 2007, s.22](https://www.legislation.gov.au/C2007A00020/latest/text); [Home Affairs, become a citizen (permanent residents)](https://immi.homeaffairs.gov.au/citizenship/become-a-citizen/permanent-resident). The [Australian citizenship residence guide](https://whereday.com/blog/australian-citizenship-residence-requirement/) covers the rule in more detail.

## Worked examples (synthetic data)

Both examples are invented, not anyone’s real travel. Each has a sample CSV and an example button in the calculator that reproduce these numbers. In the CSVs, days away are recorded as `NZ` and the departure and return days have a row for both countries. To use a CSV, load it and enter the dates shown below.

### Example 1: passes all three checks

Lawful residence from 1 June 2022, permanent residence granted 15 January 2026, application day 1 March 2027. The 4-year window is 1 March 2023 to 28 February 2027 (1,461 days) and the final 12 months are 1 March 2026 to 28 February 2027 (365 days). Download [synthetic-au-citizenship-pass.csv](https://whereday.com/samples/synthetic-au-citizenship-pass.csv). This is the example in the [guide](https://whereday.com/blog/australian-citizenship-residence-requirement/#example). Trips:

| Left | Returned
| 2023-12-15 | 2024-01-12
| 2024-04-01 | 2024-05-06
| 2025-08-05 | 2025-09-02
| 2026-04-12 | 2026-04-30
| 2026-10-03 | 2026-10-24

| Convention | Days away, 4 years (limit 365) | Days away as PR, final 12 months (limit 90) | Result
| Full days between the dates | 130 (235 to spare) | 39 (51 to spare) | Pass
| Both end dates counted | 135 (230 to spare) | 41 (49 to spare) | Pass

Trips D and E fall in the final 12 months and both were after the grant, so both count toward the 90. The grant is 45 days before the final window begins, so check 3’s 12 months as a permanent resident pass. Lawful residence began 273 days before the 4-year window, so check 1 passes. Entering 1 March 2027 gives it as the earliest date under both conventions.

### Example 2: fails the 90-day check

Lawful residence from 1 February 2021, permanent residence granted 10 January 2023, application day 1 March 2027 (same windows as example 1). Download [synthetic-au-citizenship-90-day-fail.csv](https://whereday.com/samples/synthetic-au-citizenship-90-day-fail.csv). Trips:

| Left | Returned | In the final 12 months?
| 2023-07-10 | 2023-08-02 | No
| 2024-12-15 | 2025-01-10 | No
| 2026-04-01 | 2026-06-20 | Yes
| 2026-11-01 | 2026-11-21 | Yes

| Convention | Days away, 4 years (limit 365) | Days away as PR, final 12 months (limit 90) | Result | Earliest date
| Full days between the dates | 149 (pass) | 100 (10 over) | Fails the 90-day check | 11 April 2027
| Both end dates counted | 153 (pass) | 102 (12 over) | Fails the 90-day check | 13 April 2027

Checks 1 and 2 and the 12 months as a permanent resident pass; only the 90 days fail. The April trip is the long one, so the window has to slide past its first days before the final-year total drops to 90: the final window must start on 11 April 2026 (10 days into the trip) under the first convention, or 13 April 2026 under the second. These earliest dates assume no further trips. The two conventions give the same verdict but different earliest dates, and the tool flags that.

## What if I arrived less than 4 years ago?

Your lawful residence starts inside the 4-year window; check how the official calculator treats this. The Act asks for presence for the 4 years immediately before you apply, and the tool does not invent a rule for the days before your first arrival. When your lawful residence starts after the window begins, the tool shows this warning, marks check 1 as unresolved and does not count the earlier days as absences or as presence. Its earliest-date search then waits until the window starts on or after your lawful start. Enter your dates in the [official calculator](https://immi.homeaffairs.gov.au/help-support/tools/residence-calculator) to see how it handles that. The guide’s [Before you first arrived](https://whereday.com/blog/australian-citizenship-residence-requirement/#first-arrival) section has more.

## How do I check it in the official calculator?

Open the [Home Affairs Residence Calculator](https://immi.homeaffairs.gov.au/help-support/tools/residence-calculator). It asks for the exact dates of your permanent residence and lawful residence, your intended lodgement date, and each trip out of and into Australia in the last 4 years. Enter the same dates you used here, in the same order, and compare its totals with these. If the two differ, trust the official calculator and the Act, and look for the cause: a date typed differently, a missing trip, or the travel-day convention.

Need the dates? [Find your travel history](https://whereday.com/blog/find-your-travel-history/) covers where to get them, including your Australian movement records. With Whereday, open Timeline → Country Days, choose All time and tap Export. The CSV has the `country_code` and `local_date` columns this tool reads. Recorded days only cover the time the app was recording, so earlier periods need another source. [How Whereday records country days](https://whereday.com/blog/track-days-in-country-iphone/) explains travel days. To count days in other countries or any rolling window, use the [days-in-country calculator](https://whereday.com/tools/country-days-calculator/).

## What the tool does not do

- No legal advice, and no decision. It counts days. Home Affairs decides.
- Special residence requirements (ss.22A–22C). Not covered. Read [the sections](https://www.legislation.gov.au/C2007A00020/latest/text) if they may apply to you.
- The s.22(1C) exclusion. Time confined in prison, or in a psychiatric institution by court order connected with an offence, is not handled.
- Other requirements. It does not check identity, character, English, knowledge of Australia or the intention to live in Australia. See [Home Affairs](https://immi.homeaffairs.gov.au/citizenship/become-a-citizen/permanent-resident).
- Unlawful periods. It cannot see whether you were an unlawful non-citizen.

Counting for another country? See the [NZ citizenship presence calculator](https://whereday.com/tools/nz-citizenship-presence-calculator/) or the [Canadian citizenship calculator](https://whereday.com/tools/canadian-citizenship-calculator/).

## Questions

### Does exactly 90 days pass?

Yes. [s.22(1B)](https://www.legislation.gov.au/C2007A00020/latest/text) says “not more than 90 days”, so 90 passes and 91 fails. Under the “both end dates counted” convention a trip has one more day, so check both conventions.

### Do absences before I became a permanent resident count against the 90 days?

No. s.22(1B) applies to absences while you were a permanent resident. Earlier absences count toward the 12 months in s.22(1A) across the 4 years, which the tool also checks.

### Does the day I leave count?

The Act does not say, and this page does not say how the official calculator counts it. The tool shows the result with full days between the dates and with both end dates counted, and flags a disagreement.

### Can I lodge early?

The windows slide with the application day, so the date you lodge decides whether you pass. The tool finds the first day all three checks pass and assumes no further trips. Confirm that day in the [official calculator](https://immi.homeaffairs.gov.au/help-support/tools/residence-calculator) before you lodge.

### Is my data sent anywhere?

No. Dates and CSV files are processed in your browser, and the page has no analytics.

## Keep a day-by-day record of where you were

Whereday records the countries you’re in on your iPhone, so your next count starts from dated records instead of a reconstruction, and exports the Country Days CSV this tool reads.

[Download free for iPhone](https://apps.apple.com/app/id6761960794)

## Read next

- [Read the rule behind the checks](https://whereday.com/blog/australian-citizenship-residence-requirement/)

The three counts, the 90-day wording and an invented example.

- [Count days in other countries](https://whereday.com/tools/country-days-calculator/)

Check Schengen 90/180, any rolling window and calendar-year totals.

- [Record the dates automatically](https://whereday.com/blog/track-days-in-country-iphone/)

See how Whereday records country days and exports the CSV.

- [Rebuild your past trips](https://whereday.com/blog/find-your-travel-history/)

Check past trips against official and personal records.

- [Counting for NZ citizenship?](https://whereday.com/tools/nz-citizenship-presence-calculator/)

Check 1,350 days and 240 a year.

- [Counting for Canadian citizenship?](https://whereday.com/tools/canadian-citizenship-calculator/)

Count 1,095 days and find the earliest date you could sign.

- [Applying in Ireland instead?](https://whereday.com/tools/irish-citizenship-calculator/)

Check 70 days in the final year and 1,825 days.

Source: https://whereday.com/tools/australian-citizenship-calculator/
