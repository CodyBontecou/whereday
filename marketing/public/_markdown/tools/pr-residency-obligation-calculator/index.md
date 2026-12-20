- [Whereday](https://whereday.com/)
- [Tools](https://whereday.com/tools/)
- Canada PR residency days

iPhone location journals

# Canada PR residency obligation calculator

List your trips outside Canada, pick the date you will apply or be examined, and see your 730-day count with every step. A count, not legal advice.

By [Cody Bontecou](https://isolated.tech), Whereday’s developer · Reviewed December 3, 2026

On this page
- [The calculator](https://whereday.com/tools/pr-residency-obligation-calculator/#calculator)
- [The rule in brief](https://whereday.com/tools/pr-residency-obligation-calculator/#the-rule)
- [Which 5-year window applies](https://whereday.com/tools/pr-residency-obligation-calculator/#which-window)
- [What counts as a day](https://whereday.com/tools/pr-residency-obligation-calculator/#what-counts)
- [Worked examples](https://whereday.com/tools/pr-residency-obligation-calculator/#worked-examples)
- [What the tool does not do](https://whereday.com/tools/pr-residency-obligation-calculator/#not-covered)
- [Where your dates come from](https://whereday.com/tools/pr-residency-obligation-calculator/#where-your-dates-come-from)
- [Questions](https://whereday.com/tools/pr-residency-obligation-calculator/#faq)

## Count your 730 days

A count, not legal advice. Enter the date you became a permanent resident (PR) and the date you will apply or be examined, then list your trips outside Canada, load a Whereday Country Days CSV, or both. The page shows your days in Canada, whether you meet the 730-day requirement and how long you can still be away, with each step. Missing or wrong dates change every result, and an IRCC officer decides. [Read the rule](https://whereday.com/tools/pr-residency-obligation-calculator/#the-rule). Rules are described from IRPA s.28 and the IRCC operational bulletin, checked on 3 December 2026.

Nothing is uploaded or stored, there is no analytics and the page makes no network requests after it loads.

JavaScript is needed to count dates in your browser. The explanations and worked examples below work without it.

Your dates

Date you became a PR (landing date)

Assessment date (defaults to today)

The assessment date is the date IRCC receives your application, or the date you are examined at the border. The IRCC operational bulletin says officers use the date an application is received. [Why it matters](https://whereday.com/tools/pr-residency-obligation-calculator/#which-window).

Add a trip outside Canada

Departure date (leaving Canada)

Return date (empty: still abroad)

Note (optional)

Add trip

### Your trips

None yet. Without any trips or CSV, every day since landing counts as a day in Canada. The day you leave and the day you return count as days in Canada, and a same-day trip is not an absence.

Or load a Whereday Country Days CSV Choose a CSV (columns `country_code` and `local_date`; up to 10 MiB)

The file is read with the [same rules and row checks as the days-in-country calculator](https://whereday.com/tools/country-days-calculator/#csv-format). A date with a `CA` row is a day in Canada, even if it also has a row for another country. A date with only other countries is a day abroad. A date with no row at all is not counted and is listed as a gap. Typed trips take priority over the file where they overlap.

Optional: days abroad that count under s.28(2)(a)

Days spent outside Canada accompanying a Canadian citizen spouse, common-law partner or parent, or employed full-time abroad by a Canadian business or public administration (or accompanying a PR who is). They are shown as a separate line and never merged silently into the days in Canada. [What counts](https://whereday.com/tools/pr-residency-obligation-calculator/#what-counts).

First day

Last day

Note (optional)

I have evidence this exception applies.

Add counted days

None added. This tool cannot judge whether an exception applies.

Try the invented example: PR under 5 yearsTry the invented example: PR 5 years or moreClear everything

Invented sample CSVs: [synthetic-pr-under-5-years.csv](https://whereday.com/samples/synthetic-pr-under-5-years.csv) and [synthetic-pr-over-5-years.csv](https://whereday.com/samples/synthetic-pr-over-5-years.csv).

Enter your dates, add trips or load a CSV. The examples and sample files contain invented dates, not anyone’s real trips.

### CSV rows that were not used

| File line | Problem | Row text

### Result

## The rule in brief

A permanent resident must be physically present in Canada for at least 730 days in every 5-year period. The days do not have to be consecutive. The rule is in [IRPA s.28](https://laws-lois.justice.gc.ca/eng/acts/I-2.5/section-28.html), and IRCC says the same in [Understand PR status](https://www.canada.ca/en/immigration-refugees-citizenship/services/new-immigrants/pr-card/understand-pr-status.html). IRCC also points to a travel journal for keeping track. This tool does the arithmetic. The [PR residency obligation guide](https://whereday.com/blog/canada-pr-residency-obligation/) explains the rule in full, including [when it is checked](https://whereday.com/blog/canada-pr-residency-obligation/#when-checked) and [what to do if you are short](https://whereday.com/blog/canada-pr-residency-obligation/#if-short).

## Which 5-year window applies

IRPA s.28(2)(b) and the [IRCC operational bulletin](https://www.canada.ca/en/immigration-refugees-citizenship/corporate/publications-manuals/operational-bulletins-manuals/permanent-residence/card/permanent-resident-determination.html) treat two cases differently, counted from the date the application is received (or the examination date).

The window depends on how long you have been a PR on the assessment date
| On the assessment date | Window | The question
| PR for less than 5 years | Your landing date up to your 5th anniversary as a PR | Can you still reach 730 days by the anniversary? Days so far plus days left.
| PR for 5 years or more | The 5 years immediately before the assessment date | Do you have 730 days in that window? It rolls forward, so old days drop out.

How the tool draws the edges: the window ends on the day before the assessment date (or before the 5th anniversary), so a PR who landed on 1 December 2021 and is assessed on 1 December 2026 has exactly 5 years of window, 1 December 2021 to 30 November 2026. A landing date on 29 February is treated as 1 March in the fifth year, and the 5 years before a 29 February assessment date start on 1 March. These edge choices are the tool’s reading; the sources describe the 5-year period without spelling them out.

## What counts as a day

- The day you leave and the day you return count as days in Canada. The operational bulletin treats them as days in Canada, so each trip’s absence is the days strictly between them.
- A same-day trip out and back is not an absence. The bulletin says you do not need to record it.
- Each date counts at most once. Overlapping trips cannot count a day twice.
- Days before your landing date never count. For a PR under 5 years the period starts on the day you became a PR.
- Some days abroad count. IRPA s.28(2)(a) counts days spent outside Canada accompanying a Canadian citizen spouse, common-law partner or parent, or employed full-time abroad by a Canadian business or public administration. The tool lets you enter them as a separate line, with a box confirming you have evidence. Read [days outside Canada that still count](https://whereday.com/blog/canada-pr-residency-obligation/#abroad-counts), because the definitions are narrow.

## Worked examples

Both examples are invented. They are not anyone’s real travel. Each has a sample CSV and an example button in the calculator that reproduce these numbers. In the CSVs, days abroad are recorded as another country, and departure and return days have a row for both countries.

### PR for less than 5 years

Landed 1 February 2025, assessed on 1 December 2026, so the days counted run from 1 February 2025 to 30 November 2026. Download [synthetic-pr-under-5-years.csv](https://whereday.com/samples/synthetic-pr-under-5-years.csv). Trips:

Invented trips, PR under 5 years
| Left | Returned | Days abroad
| 2025-05-15 | 2025-08-14 | 90
| 2025-12-01 | 2026-01-30 | 59
| 2026-06-10 | 2026-08-09 | 59

- Window: 1 February 2025 to 31 January 2030, 1,826 days (it includes 29 February 2028). The 5th anniversary is 1 February 2030.
- Days from 1 February 2025 to 30 November 2026: 668. Days abroad: 90 + 59 + 59 = 208. Days in Canada so far: 668 − 208 = 460.
- Still needed: 730 − 460 = 270. Days left from 1 December 2026 to 31 January 2030: 1,826 − 668 = 1,158. So you can still meet it, with 1,158 − 270 = 888 days to spend abroad.
- Latest date to be back in Canada and stay: 270 days before 1 February 2030 is 7 May 2029. From 7 May 2029 to 31 January 2030 is exactly 270 days.

By calendar year: 2025 has 214 days in Canada (334 days, 120 abroad) and 2026 has 246 (334 days, 88 abroad).

### PR for 5 years or more

Landed 15 June 2019, assessed on 1 December 2026. The window is the 5 years before: 1 December 2021 to 30 November 2026, 1,826 days (it includes 29 February 2024). Earlier years do not matter. Download [synthetic-pr-over-5-years.csv](https://whereday.com/samples/synthetic-pr-over-5-years.csv). Trips:

Invented trips, PR 5 years or more
| Left | Returned | Days abroad | In the window
| 2021-11-10 | 2021-12-10 | 29 | 9 (1 to 9 Dec)
| 2022-03-01 | 2023-03-01 | 364 | 364
| 2024-02-10 | 2024-04-10 | 59 | 59 (includes 29 Feb)
| 2025-01-15 | 2025-11-20 | 308 | 308
| 2026-05-20 | 2026-05-20 | 0 | 0 (same-day trip)
| 2026-10-01 | 2026-11-10 | 39 | 39

- Days abroad in the window: 9 + 364 + 59 + 308 + 39 = 779. The first trip started before the window, so only its last 9 days count against it.
- Days in Canada: 1,826 − 779 = 1,047. That is 317 more than 730.
- By calendar year: 2021, 22; 2022, 60; 2023, 306; 2024, 307; 2025, 57; 2026, 295. They add up to 1,047.
- Forward look. Leave on 1 December 2026 and stay away: that day counts, and later days do not. The count stays at or above 730 while the 1,047 days plus the departure day (1,048) lose no more than 318 days in Canada as old days roll out. Rolling out starts at 1 December 2021: the first 9 days abroad cost nothing, 10 December 2021 to 1 March 2022 is 82 days in Canada, then the 364 days abroad cost nothing, and the next 236 days in Canada run from 1 March 2023 to 22 October 2023. So the last assessment date with 730 days is 23 October 2028, 692 days after 1 December 2026.

## What the tool does not do

- No humanitarian and compassionate (H&C) assessment. IRPA s.28(2)(c) lets an officer consider H&C factors. The tool only counts days.
- No legal advice, and no decision. An officer decides, on the evidence you give. A count here does not predict the outcome.
- No judgement on the exceptions. Whether you were employed full-time by a Canadian business, or accompanying someone who was, is not something the tool can check. It adds the days you enter, as a separate line, when you confirm you have evidence.
- No citizenship count. Citizenship uses a different rule and different dates. Applying for citizenship next? Use the [citizenship calculator](https://whereday.com/tools/canadian-citizenship-calculator/) or read the [Canadian citizenship physical presence guide](https://whereday.com/blog/canadian-citizenship-physical-presence/); IRCC’s own citizenship calculator is the authority there.
- No guess for dates you did not give. A date with no record is left out and flagged, not assumed.

US green card holder instead? [See time outside the US for green card holders](https://whereday.com/blog/green-card-time-outside-us/).

## Where your dates come from

With Whereday, open Timeline → Country Days, choose All time and tap Export. The CSV has `country_code` and `local_date` columns, which this tool reads. Recorded days only cover the time the app was recording, so any earlier period needs another source. [How Whereday records country days](https://whereday.com/blog/track-days-in-country-iphone/) explains travel days and adding a missing stay.

Other sources: a request for your CBSA travel history, passport stamps and airline records. [Find your travel history](https://whereday.com/blog/find-your-travel-history/) covers how to get them, and [backing up your iPhone location history](https://whereday.com/blog/back-up-iphone-location-history/) covers keeping a restorable copy of what you record. Check what the tool builds against them before you rely on it. To count days in other countries, use the [days-in-country calculator](https://whereday.com/tools/country-days-calculator/).

Don’t have your dates? Whereday logs the country you’re in each day on your iPhone and exports Country Days as CSV.

[Download free for iPhone](https://apps.apple.com/app/id6761960794)

## Questions

### Does the day I leave Canada count?

Yes. The IRCC operational bulletin treats the day of departure and the day of return as days in Canada. A same-day trip out and back is not an absence.

### Can I renew my PR card with fewer than 730 days?

You can apply. IRCC says you keep your PR status until an official decision is made that you have lost it ([Understand PR status](https://www.canada.ca/en/immigration-refugees-citizenship/services/new-immigrants/pr-card/understand-pr-status.html)). An officer can also consider humanitarian and compassionate factors under [IRPA s.28(2)(c)](https://laws-lois.justice.gc.ca/eng/acts/I-2.5/section-28.html). Whether that applies to you is outside what this tool does; see [if you are short](https://whereday.com/blog/canada-pr-residency-obligation/#if-short).

### Is this the same as the 1,095 days for citizenship?

No. Citizenship counts a different number of days in a different period. See the [citizenship guide](https://whereday.com/blog/canadian-citizenship-physical-presence/).

### What date does IRCC use?

The operational bulletin says the date the application is received. For a PR under 5 years it starts the count at the date you became a PR. For a border examination, enter the date you will be examined. The tool defaults to today.

### Do I have to be in Canada for 730 days in a row?

No. IRCC says the 730 days do not have to be continuous.

### My CSV has gaps. What happens?

Dates with no row are not counted as days in Canada, and are not counted as days abroad either. The tool flags them and shows the range the count could fall in. Gaps make the count uncertain, not zero.

Sources: [IRPA s.28](https://laws-lois.justice.gc.ca/eng/acts/I-2.5/section-28.html); [IRCC, Permanent resident status determination](https://www.canada.ca/en/immigration-refugees-citizenship/corporate/publications-manuals/operational-bulletins-manuals/permanent-residence/card/permanent-resident-determination.html); [IRCC, Understand PR status](https://www.canada.ca/en/immigration-refugees-citizenship/services/new-immigrants/pr-card/understand-pr-status.html); [IRCC Help Centre, question 727](https://ircc.canada.ca/english/helpcentre/answer.asp?qnum=727).

## Keep the dates behind your 730-day count.

Whereday logs the country you’re in each day on your iPhone and exports Country Days as CSV, so you do not have to rebuild trips from memory.

[Download free for iPhone](https://apps.apple.com/app/id6761960794)

## Read next

- [Read the rule behind the count](https://whereday.com/blog/canada-pr-residency-obligation/)

Which window applies, what counts and what to do if you are short.

- [Applying for citizenship next?](https://whereday.com/tools/canadian-citizenship-calculator/)

Count 1,095 days and find the earliest date you could sign.

- [Applying for citizenship instead?](https://whereday.com/blog/canadian-citizenship-physical-presence/)

Count 1,095 days and list your absences.

- [Count days in other countries](https://whereday.com/tools/country-days-calculator/)

Check Schengen 90/180, any rolling window and calendar-year totals.

- [Find the dates for your trips](https://whereday.com/blog/find-your-travel-history/)

Check past trips against official and personal records.

- [Keep the records behind the count](https://whereday.com/blog/back-up-iphone-location-history/)

Back up the visits and points your Country Days summarise.

- [US green card instead?](https://whereday.com/blog/green-card-time-outside-us/)

Time outside the US and your green card.

Source: https://whereday.com/tools/pr-residency-obligation-calculator/
