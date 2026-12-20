- [Whereday](https://whereday.com/)
- [Tools](https://whereday.com/tools/)
- UK ILR absences

iPhone location journals

# UK ILR and citizenship absence calculator

List your trips outside the UK and find the worst rolling 12-month window, the 450 and 90-day citizenship check and the headroom, with every step shown. A count, not legal advice.

By [Cody Bontecou](https://isolated.tech), Whereday’s developer · Reviewed November 30, 2026

On this page
- [The calculator](https://whereday.com/tools/uk-ilr-absence-calculator/#calculator)
- [How the rules count absences](https://whereday.com/tools/uk-ilr-absence-calculator/#how-it-counts)
- [Rolling or consecutive 12 months](https://whereday.com/tools/uk-ilr-absence-calculator/#rolling-vs-consecutive)
- [Whole days: departure and arrival days](https://whereday.com/tools/uk-ilr-absence-calculator/#whole-days)
- [Exceptions](https://whereday.com/tools/uk-ilr-absence-calculator/#exceptions)
- [British citizenship: 450 and 90 days](https://whereday.com/tools/uk-ilr-absence-calculator/#citizenship)
- [Find your trip dates](https://whereday.com/tools/uk-ilr-absence-calculator/#find-your-dates)
- [Questions](https://whereday.com/tools/uk-ilr-absence-calculator/#faq)

## Check 180 days in any 12 months, and the 450 and 90 citizenship limits

A count, not legal advice. List your trips outside the UK and this page tests every rolling 12-month window in your qualifying period, shows the worst one with its dates and the trips inside it, then checks the British citizenship limits of 450 days in 5 years and 90 days in the last 12 months. Missing or wrong trips change every result, and the caseworker decides. [Read the rules](https://whereday.com/tools/uk-ilr-absence-calculator/#how-it-counts). Rules change: check the current [Appendix Continuous Residence](https://www.gov.uk/guidance/immigration-rules/immigration-rules-appendix-continuous-residence) and [Form AN guidance](https://www.gov.uk/government/publications/form-an-guidance/form-an-guidance-accessible). Page checked against them on 30 November 2026.

Type trips or load a Whereday Country Days CSV. Nothing is uploaded, nothing is stored and there is no analytics; the page makes no network requests after it loads.

JavaScript is needed to count dates in your browser. The explanations and the worked example below work without it.

Your application

Application date

Qualifying period2 years3 years5 years (default)10 years

Count back fromThe application dateA date up to 28 days after itThe decision date

Days after the application date (0 to 28)

Decision date (optional)

The table in the result shows every option side by side, because the rules let you count back from the most beneficial one.

My leave was granted before 11 January 2018 (count consecutive 12-month blocks, not rolling windows)

Count the departure day and the return day as absent too (conservative)

By default only whole days are counted, so a trip’s absence is return date − departure date − 1. Ticking the box adds 2 days to every trip that returns after it left, for a figure that cannot be too low on this point. Neither is a ruling: the guidance says only whole days are included, and the box lets you see how much that matters. [Why](https://whereday.com/tools/uk-ilr-absence-calculator/#whole-days).

Add a trip outside the UK

Departure date (leaving the UK)

Return date (back in the UK)

Note (optional)

Flag as an exception under CR 3.4 (never removed from the main result)

Add trip

### Your trips

None yet. A trip that returns the same or the next day has no whole days away.

Or load a Whereday Country Days CSV Choose a CSV (columns `country_code` and `local_date`; up to 10 MiB)

Every date with a country other than `GB`, and no `GB` row on the same date, is a day outside the UK. Each run of consecutive such dates becomes one trip, leaving on the UK date before the run and returning on the UK date after it. A date with no row ends a run, so gaps in the recording never count as absence.

Try the invented exampleDownload an invented sample CSVClear trips

Add trips or load a CSV. The example and the sample file contain invented dates, not anyone’s real trips.

### Rows that were not used

| File line | Problem | Row text

### Result

### Summary to copy

Copy as text

## How the rules count absences

Every rule below comes from three gov.uk pages: the [Immigration Rules, Appendix Continuous Residence](https://www.gov.uk/guidance/immigration-rules/immigration-rules-appendix-continuous-residence), the Home Office guidance [Indefinite leave to remain: calculating continuous period in UK](https://www.gov.uk/government/publications/indefinite-leave-to-remain-calculating-continuous-period-in-uk/indefinite-leave-to-remain-calculating-continuous-period-in-uk-accessible) and the [Form AN guidance](https://www.gov.uk/government/publications/form-an-guidance/form-an-guidance-accessible).

- 180 days in any 12 months (CR 3.1). “To meet the continuous residence requirement, the applicant must not have been outside the UK for more than 180 days in any 12-month period,” subject to the other rules in the appendix and to the exceptions in CR 3.4. The tool tests that for the qualifying period you pick: 2, 3, 5 or 10 years.
- Where the count starts (CR 1.1). The qualifying period is counted back from whichever of these is most beneficial to the applicant: the date of application, any date up to 28 days after it, or the date of decision. The tool shows the result for each.
- Leave granted before 11 January 2018 (CR 3.2). For absences under permission granted under the earlier rules, the limit is 180 days “during any consecutive 12-month period, ending on the same date of their current application”. The tool’s consecutive mode does that.
- Whole days. The Home Office guidance says: “You must only include whole days in this calculation.” and “Part day absences, for example, less than 24 hours, are not counted.”
- Long residence. Appendix Continuous Residence CR 3.3 sets different limits for applications under Appendix Long Residence (548 days in total or 184 days at one time, in the cases it describes for absences before 11 April 2024). This tool does not test them; see the [long residence eligibility page](https://www.gov.uk/long-residence/eligibility).

Where the tool makes a choice the sources do not spell out, it says so: the window boundaries (below) and how a Country Days CSV is turned into trips.

The rolling windows tested are the 12 months ending on each day of the qualifying period, counting only windows that start inside the period. The first window starts on the first day of the period; the last ends on the date you count back from. A window ending on 31 December starts on 1 January of the same year; a window ending on 28 February in a non-leap year starts on 1 March a year earlier.

## Rolling or consecutive 12 months

The Home Office guidance says absences during leave granted on or after 11 January 2018 “are considered on a rolling basis”, and for leave granted before that date, absences “are considered in consecutive 12-month periods ending on the date of application”. A rolling check can fail when a calendar-year or anniversary-year check passes, because a window may straddle two of those years.

Worked example (invented). “Example traveller” applies on 1 June 2026 and has three trips with whole-day absences of 40, 95 and 60 days. These dates are invented, not anyone’s real trips; press Try the invented example for a different set.

Example traveller: three invented trips
| Departure | Return | Whole days away
| 2025-02-01 | 2025-03-14 | 40
| 2025-05-01 | 2025-08-05 | 95
| 2025-11-01 | 2026-01-01 | 60

Same trips, two methods (application date 2026-06-01)
| Method | Worst period | Days | Against 180
| Rolling windows | 2025-01-01 to 2025-12-31 | 195 (40 + 95 + 60) | Over by 15
| Consecutive blocks ending 1 June | 2025-06-02 to 2026-06-01 | 124 (64 + 60); the block before has 71 | Within

The 95-day trip is split by the 1 June anniversary (31 days fall before it and 64 after), so no consecutive block holds more than 124 days. The rolling window from 1 January to 31 December 2025 holds all three trips. Which method applies depends on when your leave was granted: use the guidance and the checkbox above, not the more favourable result.

## Whole days: the departure day and the return day

The guidance says only whole days are included and part-day absences, “for example, less than 24 hours, are not counted”. On the day you fly out you are in the UK for part of it, and on the day you land you are back for part of it, so neither is a whole day outside the UK. The tool therefore defaults to counting only the days between: leave on 1 March, return on 11 March, and 9 whole days (2 to 10 March) are absent, which is return − departure − 1.

The Form AN guidance says: “We only count whole days’ absences from the UK.” Days you leave and re-enter the UK are not counted as absences.

The tool does not claim either choice is official beyond what those quotes say. If your travel was overnight or your records only show a date, the safe approach is to see both figures: tick the box to count the departure and return days as absent, which adds 2 days to every trip, and compare. If a result is near a limit, the inclusive figure is the conservative one. Trips that depart and return on the same day count 0 by default and 1 day when the box is ticked.

## Exceptions: when a period outside the UK may not count

CR 3.4 says that when calculating absence under CR 3.1, 3.2 or 3.3, a period outside the UK will not count where certain circumstances apply. Three of them, in the appendix’s words, are: assisting “with a national or international humanitarian or environmental crisis overseas” (on a sponsored route, with the sponsor’s agreement); “travel disruption due to natural disaster, military conflict or pandemic”; and “compelling and compassionate personal circumstances, such as the life-threatening illness of the applicant, or the life-threatening illness or death of a close family member”. CR 3.4 also lists further cases, including research activity and absences for some family and Crown service situations; read [the appendix](https://www.gov.uk/guidance/immigration-rules/immigration-rules-appendix-continuous-residence) for the full list.

The tool only lets you flag a trip. Flagged trips are listed separately and the result is shown twice, with every trip counted and with the flagged trips left out for comparison. The main result always counts every trip. Whether an exception applies, and what evidence is enough, is for the caseworker to decide.

## British citizenship by naturalisation: 450 days and 90 days

The [Form AN guidance](https://www.gov.uk/government/publications/form-an-guidance/form-an-guidance-accessible) says that if you are applying under the 5-year route (section 6(1)) you should not have been absent for more than 450 days, and not more than 90 days during the final 12 months before applying. The tool counts both back from the application date, shows how many days of headroom are left, and, if the last 12 months are over 90, the first application date on which that window falls to 90 days or fewer, counting only the trips you entered.

The Home Office has discretion above these limits. This page does not model it and gives no figures for it: a result over a limit is a reason to read the guidance and take advice, not a prediction. The tool tests only the 5-year route’s 450 and 90 lines.

## Find your trip dates with Whereday

The online forms ask for your absences, and most people do not remember exact dates. Passports, flight bookings and the [records covered in this guide to finding your travel history](https://whereday.com/blog/find-your-travel-history/#uk-sar) are one source. Your iPhone’s location history is another: Whereday records the countries you’re in on your iPhone and shows days per country in Timeline → Country Days. Choose All time and tap Export to get a CSV with `country_code` and `local_date` columns, which this tool reads. [How Whereday records country days](https://whereday.com/blog/track-days-in-country-iphone/) explains travel days, time zones and adding a missing stay.

Recorded days only cover the time the app was recording, so check the trips the tool builds against your passport and bookings before you rely on them. To count days in other countries, use the [days-in-country calculator](https://whereday.com/tools/country-days-calculator/). For UK tax residence, which counts midnights by tax year and is a different rule, use the [UK statutory residence test day counter](https://whereday.com/tools/statutory-residence-test-calculator/); [the 183-day rule explained](https://whereday.com/blog/183-day-rule/) compares the tests.

Don’t have your trip dates? Whereday rebuilds them from your iPhone’s location history and exports a Country Days CSV this tool reads.

[Download free for iPhone](https://apps.apple.com/app/id6761960794)

## Questions

### Does the day I leave count as a day outside the UK?

Not by default. Only whole days are included, so the departure day and the return day are not counted. Tick the box to count them for a conservative figure. See [whole days](https://whereday.com/tools/uk-ilr-absence-calculator/#whole-days).

### Is the 180-day limit per rolling 12 months or per calendar year?

For leave granted on or after 11 January 2018, the Home Office guidance says absences are considered on a rolling basis, so every 12-month window counts, not only calendar or anniversary years. For leave granted before that, consecutive 12-month periods ending on the date of application apply.

### What date do I count back from?

Under CR 1.1, whichever of the application date, any date up to 28 days after it, or the decision date is most beneficial to you. The tool shows each.

### Do absences under an earlier visa count?

The Home Office guidance says that, where the rolling basis applies, “you must not include any absences from the previous grant of leave when you assess this.” Enter only trips within the qualifying period for your current application; the tool also ignores absences outside the period you pick.

### Does arriving on day 181 put me over?

No. The guidance’s example is a single absence in a 12-month period with arrival in the UK on day 181, and it concludes the period does not exceed 180 days, which matches not counting the arrival day as a day away. The tool’s tests include this case.

### Is this legal advice?

No. It is a count of the dates you give it. Check the current rules and take advice before you apply.

## Keep the dates behind your absence count.

Whereday records the countries you’re in on your iPhone and exports Country Days as CSV, so you do not have to rebuild trips from memory.

[Download free for iPhone](https://apps.apple.com/app/id6761960794) [Get it on Google Play](https://play.google.com/store/apps/details?id=com.bontecou.whereday)

## Read next

- [Applying in Ireland instead?](https://whereday.com/blog/irish-citizenship-reckonable-residence/)

Count 1,826 days and the 70-day limit.

- [Counting for UK tax instead?](https://whereday.com/tools/statutory-residence-test-calculator/)

Count UK midnight days by tax year: a different rule from absences.

- [Count days in other countries](https://whereday.com/tools/country-days-calculator/)

Check Schengen 90/180, any rolling window and calendar-year totals.

- [Record the dates automatically](https://whereday.com/blog/track-days-in-country-iphone/)

See how Whereday records country days and exports the CSV.

- [Find the dates for your trips](https://whereday.com/blog/find-your-travel-history/)

Check past trips against official and personal records.

- [Which 183-day rule do you mean?](https://whereday.com/blog/183-day-rule/)

What counts as a day under the US, UK and treaty tests.

- [Applying in New Zealand instead?](https://whereday.com/blog/new-zealand-citizenship-presence-requirement/)

Count 1,350 days and 240 a year.

- [Keeping Canadian PR status?](https://whereday.com/tools/pr-residency-obligation-calculator/)

Count 730 days in 5 years.

Source: https://whereday.com/tools/uk-ilr-absence-calculator/
