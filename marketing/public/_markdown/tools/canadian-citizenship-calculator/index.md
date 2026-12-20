- [Whereday](https://whereday.com/)
- [Tools](https://whereday.com/tools/)
- Canadian citizenship calculator

iPhone location journals

# Canadian citizenship calculator: 1,095 days of physical presence

Enter your PR date, your trips out of Canada and the date you plan to sign, and see your days with every step and the earliest signing date. A count, not legal advice: IRCC’s calculator is authoritative.

By [Cody Bontecou](https://isolated.tech), Whereday’s developer · Reviewed December 6, 2026

On this page
- [The calculator](https://whereday.com/tools/canadian-citizenship-calculator/#calculator)
- [How it counts](https://whereday.com/tools/canadian-citizenship-calculator/#how-it-counts)
- [What the tool does not do](https://whereday.com/tools/canadian-citizenship-calculator/#not-covered)
- [Where to get your trip dates](https://whereday.com/tools/canadian-citizenship-calculator/#where-your-dates-come-from)
- [Questions](https://whereday.com/tools/canadian-citizenship-calculator/#faq)

## Count your 1,095 days

Count your days for Canadian citizenship: 1,095 in the 5 years before you sign, at least 730 as a PR. This is a count, not legal advice, and [IRCC’s Physical Presence Calculator](https://eservices.cic.gc.ca/rescalc/) is the authoritative one. Enter the date you plan to sign, the date you became a permanent resident (PR) and, if you lived in Canada as a temporary resident or protected person first, the date that started. Then add your trips out of Canada. The page shows the arithmetic and the earliest date you could sign. Rules are from [IRCC eligibility](https://www.canada.ca/en/immigration-refugees-citizenship/services/canadian-citizenship/become-canadian-citizen/eligibility.html) and the [IRCC operational manual](https://www.canada.ca/en/immigration-refugees-citizenship/corporate/publications-manuals/operational-bulletins-manuals/canadian-citizenship/grant/residence/calculate-physical-presence.html); details are in the [guide](https://whereday.com/blog/canadian-citizenship-physical-presence/).

Nothing is uploaded or stored, there is no analytics and the page makes no network requests after it loads.

JavaScript is needed to count dates in your browser. The explanations below work without it.

Your dates

Date you plan to sign (defaults to today)

Date you became a PR

Temporary resident or protected person from (optional)

Skip the last date if you arrived as a PR. Use one start date: the tool does not model gaps in status. [IRCC says](https://www.canada.ca/en/immigration-refugees-citizenship/services/canadian-citizenship/become-canadian-citizen/eligibility.html) days without status, days in prison or on parole or probation, and days waiting for a refugee claim decision do not count. The tool does not subtract them, so enter those days as absences or use IRCC’s calculator.

Add a trip out of Canada

Departure date (left Canada)

Return date (back in Canada)

Add trip

### Your trips

None yet. Without trips, every day counts as a day in Canada. Absence days are the full days between the departure and return dates; those two dates count as days in Canada.

Or paste or import a list of trips Paste CSV text (two columns, `left,returned`, as YYYY-MM-DD, one trip per line; a header row is optional)

Add pasted trips

Or choose a CSV file (up to 10 MiB)

The file is read in your browser. Lines that are not two valid dates are listed below and not used.

Load example (invented data)Clear trips

Enter your dates and add trips. The example is synthetic: it contains invented dates, not anyone’s real trips.

### Lines that were not used

| Line | Problem | Text

### Result

## How it counts

- The rule. [IRCC eligibility](https://www.canada.ca/en/immigration-refugees-citizenship/services/canadian-citizenship/become-canadian-citizen/eligibility.html) says an adult needs 1,095 days (3 years) of physical presence in Canada in the 5 years before the date you sign, with at least 730 days as a permanent resident. IRCC suggests applying with more than 1,095 days in case of calculation problems.
- Half-day credit. Days in Canada as a temporary resident or protected person before you became a PR count as 0.5 days each, with a maximum of 365 days of credit ([IRCC eligibility](https://www.canada.ca/en/immigration-refugees-citizenship/services/canadian-citizenship/become-canadian-citizen/eligibility.html); [operational manual](https://www.canada.ca/en/immigration-refugees-citizenship/corporate/publications-manuals/operational-bulletins-manuals/canadian-citizenship/grant/residence/calculate-physical-presence.html)). PR days count as 1 each.
- Travel days. For applications received on or after 11 October 2017, the [operational manual](https://www.canada.ca/en/immigration-refugees-citizenship/corporate/publications-manuals/operational-bulletins-manuals/canadian-citizenship/grant/residence/calculate-physical-presence.html) counts as absences only days with no time at all in Canada. The departure and return dates are therefore days in Canada, a same-day trip is 0 absence days, and a trip’s absence days are the full days between its two dates.
- The 5-year window. The tool counts from the same calendar date 5 years before the signing date up to the day before it, which is 1,826 or 1,827 days depending on whether a 29 February falls inside. The [guide’s worked example](https://whereday.com/blog/canadian-citizenship-physical-presence/#example) describes its period as 1 July 2021 to 30 June 2026 for a signing date of 30 June 2026, which includes the signing day itself. That is the same window the tool uses for a signing date of 1 July 2026, so the example button enters 1 July 2026 and gets the guide’s numbers. IRCC’s own calculator is the authority on the exact window for your date. Check it there.
- Earliest date. The tool steps the signing date forward a day at a time, moves the window with it, assumes you are in Canada on every day with no trip, and reports the first date where both the 1,095 and the 730 tests are met. If you enter trips after your signing date, they are counted.

For the rules in more detail, including how the manual’s wording changed over time, read the [Canadian citizenship physical presence guide](https://whereday.com/blog/canadian-citizenship-physical-presence/). Keeping PR status is a different test: use the [PR residency obligation calculator](https://whereday.com/tools/pr-residency-obligation-calculator/) or read [the 730-day residency obligation](https://whereday.com/blog/canada-pr-residency-obligation/).

Checked against the guide’s example (invented data). Signing date 1 July 2026, PR on 1 March 2023, temporary resident from 1 July 2021, trips 10–20 Aug 2022, 15 Dec 2023–5 Jan 2024, 14 Mar–2 Apr 2025 and 6–9 Feb 2026 give 599 days before PR, 299.5 days of credit, 1,178 PR days and a total of 1,477.5.

## What the tool does not do

- It is not IRCC’s calculator. [IRCC’s Physical Presence Calculator](https://eservices.cic.gc.ca/rescalc/) is authoritative. If you apply online you must use it in your IRCC online account; paper applicants can include its printout or fill in form CIT 0407 ([IRCC physical presence page](https://www.canada.ca/en/immigration-refugees-citizenship/services/canadian-citizenship/adult-minor/how/physical-presence.html)).
- Not legal advice. It counts days. IRCC decides.
- No special cases. It does not count Crown servant days, subtract time in prison or on parole or probation, or time waiting for a refugee claim decision, and it does not cover applications received before 11 October 2017 ([operational manual](https://www.canada.ca/en/immigration-refugees-citizenship/corporate/publications-manuals/operational-bulletins-manuals/canadian-citizenship/grant/residence/calculate-physical-presence.html)).
- Adult rule only. It does not check the other requirements, such as the tax filing requirement ([IRCC eligibility](https://www.canada.ca/en/immigration-refugees-citizenship/services/canadian-citizenship/become-canadian-citizen/eligibility.html)).

## Where to get your trip dates

- The CBSA [Traveller History Report](https://www.cbsa-asfc.gc.ca/agency-agence/reports-rapports/pia-efvp/atip-aiprp/thr-rav-eng.html). The CBSA says exit information is limited and included only when specifically requested.
- The US CBP I-94 history, for entries to the US by land.
- Airline and booking emails, and passport stamps.
- Location history on your phone.

The guide’s [absences list section](https://whereday.com/blog/canadian-citizenship-physical-presence/#absences-list) walks through them and how to cross-check, and [find your travel history](https://whereday.com/blog/find-your-travel-history/) covers more sources. Snowbird in the US? See [Canadian snowbird days in the US](https://whereday.com/blog/canadian-snowbird-days-in-us/). To count days in several countries, use the [days-in-country calculator](https://whereday.com/tools/country-days-calculator/).

Counting for another country? See the [US physical presence calculator](https://whereday.com/tools/naturalization-physical-presence-calculator/) or the [NZ citizenship presence calculator](https://whereday.com/tools/nz-citizenship-presence-calculator/).

## Questions

### Do days before PR count?

Some do. Days in Canada as a temporary resident or protected person in the 5 years count as half days, up to 365 days of credit, but at least 730 days must be as a PR ([IRCC eligibility](https://www.canada.ca/en/immigration-refugees-citizenship/services/canadian-citizenship/become-canadian-citizen/eligibility.html)).

### Does a day trip to the US count as an absence?

Under the current [operational manual](https://www.canada.ca/en/immigration-refugees-citizenship/corporate/publications-manuals/operational-bulletins-manuals/canadian-citizenship/grant/residence/calculate-physical-presence.html) wording, an absence is a day with no time at all in Canada, so a day trip that starts and ends in Canada the same day is not one. Enter it as a same-day trip, or leave it out.

### What if I’m a few days short?

The earliest-date result shows when you would pass with no more trips. [IRCC suggests](https://www.canada.ca/en/immigration-refugees-citizenship/services/canadian-citizenship/become-canadian-citizen/eligibility.html) applying with more than 1,095 days, so aim a little later than that date.

### Is this the same as the PR residency obligation?

No. Keeping PR status is a separate test of 730 days in 5 years. Use the [PR residency obligation calculator](https://whereday.com/tools/pr-residency-obligation-calculator/).

### Do minors use this test?

No. This tool covers the adult rule only. For applicants under 18, see [IRCC’s physical presence page](https://www.canada.ca/en/immigration-refugees-citizenship/services/canadian-citizenship/adult-minor/how/physical-presence.html) and [IRCC eligibility](https://www.canada.ca/en/immigration-refugees-citizenship/services/canadian-citizenship/become-canadian-citizen/eligibility.html).

Sources: [IRCC eligibility](https://www.canada.ca/en/immigration-refugees-citizenship/services/canadian-citizenship/become-canadian-citizen/eligibility.html); [IRCC operational manual: calculate physical presence](https://www.canada.ca/en/immigration-refugees-citizenship/corporate/publications-manuals/operational-bulletins-manuals/canadian-citizenship/grant/residence/calculate-physical-presence.html); [IRCC physical presence](https://www.canada.ca/en/immigration-refugees-citizenship/services/canadian-citizenship/adult-minor/how/physical-presence.html); [IRCC Physical Presence Calculator](https://eservices.cic.gc.ca/rescalc/); [CBSA Traveller History Report](https://www.cbsa-asfc.gc.ca/agency-agence/reports-rapports/pia-efvp/atip-aiprp/thr-rav-eng.html).

## Keep a day-by-day record of where you were

Whereday records the countries you’re in on your iPhone, so your next list of absences starts from dates instead of memory. Its record starts when you install it, and its Country Days export lists dates per country, not departure and return pairs, so you still read your trips from those dates. Whereday’s record is for your own checking; IRCC has its own rules about what to submit.

[Download free for iPhone](https://apps.apple.com/app/id6761960794)

## Read next

- [Read the rules behind the count](https://whereday.com/blog/canadian-citizenship-physical-presence/)

What counts, departure and return days, and an invented worked example.

- [Keeping PR status instead?](https://whereday.com/tools/pr-residency-obligation-calculator/)

Count 730 days in 5 years.

- [Find the dates for your trips](https://whereday.com/blog/find-your-travel-history/)

Check past trips against official and personal records.

- [Record the dates automatically](https://whereday.com/blog/track-days-in-country-iphone/)

See how Whereday records country days and exports the CSV.

- [Counting for NZ citizenship?](https://whereday.com/tools/nz-citizenship-presence-calculator/)

Check 1,350 days and 240 a year.

- [Counting for Australian citizenship?](https://whereday.com/tools/australian-citizenship-calculator/)

Check the 4-year, 12-month and 90-day limits.

- [Counting for Irish citizenship?](https://whereday.com/tools/irish-citizenship-calculator/)

Check 70 days in the final year and 1,825 days.

Source: https://whereday.com/tools/canadian-citizenship-calculator/
