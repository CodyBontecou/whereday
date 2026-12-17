- [Whereday](https://whereday.com/)
- [Tools](https://whereday.com/tools/)
- Schengen calculator

iPhone location journals

# Schengen 90/180 calculator

Enter past and planned trips to see days used and left, the last legal day of a stay, the earliest date for your next stay and the day a planned trip would break the rule. A count, not a ruling.

By [Cody Bontecou](https://isolated.tech), Whereday’s developer · Reviewed December 9, 2026

On this page
- [The calculator](https://whereday.com/tools/schengen-calculator/#calculator)
- [How the 90/180 rule is counted](https://whereday.com/tools/schengen-calculator/#how-counted)
- [Days left, last legal day and when days come back](https://whereday.com/tools/schengen-calculator/#numbers)
- [What the EES records and why your own record still helps](https://whereday.com/tools/schengen-calculator/#ees)
- [Where your dates come from](https://whereday.com/tools/schengen-calculator/#dates)
- [Limits](https://whereday.com/tools/schengen-calculator/#limits)
- [Questions](https://whereday.com/tools/schengen-calculator/#faq)

## How many Schengen days do you have left, and what is your last legal day?

A count, not a ruling. Enter your trips into the Schengen area, past and planned. The calculator shows the days used and left in the 180 days ending on a date you choose, the last legal day of a stay from a planned entry date, the earliest date you could enter for a stay of a chosen length, and the first day a planned trip would break the 90/180 rule. Entry and exit days count as full days. [Read the limits](https://whereday.com/tools/schengen-calculator/#limits).

Nothing is uploaded, nothing is stored and there is no analytics; the page makes no network requests after it loads. Counting other countries or totals? Use the [days-in-country calculator](https://whereday.com/tools/country-days-calculator/).

JavaScript is needed to count dates in your browser. The explanations and the worked example below work without it.

Add a trip to the Schengen area

Entry date (counts as a full day)

Exit date (inclusive, counts as a full day)

Planned trip (checked for the day it would break the rule)

Add trip

### Your trips

None yet. Overlapping trips count each date once. A trip with the same entry and exit date is one day.

Dates to check

Reference date (defaults to today)

Planned entry date (optional)

Days you want to stay (1 to 90)

The last legal day assumes you stay continuously from the planned entry date. The earliest entry date is the first date from the reference date onward that allows a continuous stay of the days you want. Both count every trip you entered, planned or not.

Or load a Whereday Country Days CSV Choose a CSV (columns `country_code` and `local_date`; up to 10 MiB)

Only rows for Schengen states are kept; each run of consecutive dates becomes one trip. A date with no row is not counted, so gaps in the recording make every count too low.

Try the synthetic exampleClear

Add trips or load a CSV. The example contains invented dates, not anyone’s real trips.

### Rows that were not used

| File line | Problem | Row text

### Result

### Summary to copy

Copy as text

## How is the Schengen 90/180 rule counted?

A short stay is limited to 90 days in any 180-day period ([Regulation (EU) 2016/399, Article 6(1)](https://eur-lex.europa.eu/eli/reg/2016/399/oj)), which entails considering the 180-day period preceding each day of stay. The European Commission’s [short-stay calculator](https://home-affairs.ec.europa.eu/policies/schengen/schengen-visas/short-stay-calculator_en) describes the same method: count back 180 days from each day of your stay and make sure the total does not exceed 90.

This calculator counts the day you enter and the day you leave as full days, and counts days in any Schengen state together. It looks back over the 180 days ending on and including each day, so a day stops counting 180 days after it. The [European Commission’s Schengen area page](https://home-affairs.ec.europa.eu/policies/schengen/schengen-area_en) lists the member states; the calculator uses the same list as the [days-in-country calculator](https://whereday.com/tools/country-days-calculator/#schengen-members), checked on 18 November 2026. For a plain-language walkthrough, see [how long a US citizen can stay in Europe](https://whereday.com/blog/how-long-can-us-citizen-stay-in-europe/).

### Worked example with invented dates

These trips are made up. Press Try the synthetic example above to load them. “Example traveller” spends 1 February to 2 March 2026 in Schengen states (30 days), 10 May to 18 June 2026 (40 days), and has planned 1 September to 31 October 2026 (61 days). The reference date is 1 July 2026, the planned entry date is 1 September 2026 and the traveller wants 30 days.

Calculator output: On 2026-07-01 you have used 70 days of 90 in the 180 days from 2026-01-03 to 2026-07-01, so 20 days are left. If you enter on 2026-09-01 and stay continuously, your last legal day is 2026-10-20 (50 days). You can enter for 30 days from 2026-07-11.

Planned trip: Planned trip breaks the rule on 2026-10-21: 91 days in the 180 days ending that day, 1 day over 90.

Dates in the window ending 2026-07-01, and when they stop counting
| Trip | Dates in the window | Days | Stop counting
| First (past) | 2026-02-01 to 2026-03-02 | 30 | 2026-07-31 to 2026-08-29
| Second (past) | 2026-05-10 to 2026-06-18 | 40 | 2026-11-06 to 2026-12-15

Entering on 1 September, the second trip’s 40 days are still in the window, so each day of the stay adds one: day 50 is 20 October and day 51, 21 October, is the 91st. On 1 July the traveller has 20 days left, but 30 days starting on 11 July work, because the first trip’s oldest days drop out from 31 July while the stay is under way.

## What are days left, last legal day and when do days come back?

- Days used and days left. Distinct dates of stay in the 180 days ending on the reference date, and 90 minus that. Choose a future reference date to see your allowance then.
- Last legal day. If you enter on the planned entry date and stay without leaving, the last date on which the 180-day count is still 90 or fewer. If the entry day itself is already over, the calculator says so.
- When days come back. Each past date stops counting 180 days later. The table shows when each run of dates drops out, and the earliest entry date finds the first date from which a continuous stay of the length you choose stays within the rule, counting days that drop out during the stay.
- The day that breaks the rule. For dates in trips marked planned, the first date on which the 180-day count passes 90.

## What does the EES record, and why does your own record still help?

The EU’s [Entry/Exit System (EES)](https://travel-europe.europa.eu/ees_en) registers entries and exits of non-EU short-stay travellers at the external border of the Schengen area; see that site for what it records and its rollout. It is the official record, and border authorities decide. Keeping your own dates lets you plan trips ahead and catch a mistake, such as a missing trip or a wrong date, before it matters.

## Where do your Schengen dates come from?

Passport stamps, airline and ferry bookings and accommodation receipts show entry and exit dates. In Whereday on iPhone, open Timeline → Country Days to see the local dates for each country recorded on your phone. Viewing the counts and adding manual stays are free; writing the CSV export follows current access rules, which differ for new and existing users (see [current pricing](https://whereday.com/#pricing)). The CSV has `country_code` and `local_date` columns that this page reads.

See [how Whereday records country days](https://whereday.com/blog/track-days-in-country-iphone/), [compare days-in-country tracker apps](https://whereday.com/compare/days-in-country-tracker-apps/), [which 183-day rule you mean](https://whereday.com/blog/183-day-rule/) or [map the countries you have visited](https://whereday.com/tools/visited-countries-map/).

## What does this calculator not cover?

- Not legal advice. It counts the dates you enter. Border authorities decide, using their own records.
- Long-stay visas and residence permits. Time under a national long-stay visa or a residence permit from a Schengen state is outside this short-stay count.
- Bilateral agreements. Some countries have visa-waiver agreements with individual Schengen states. This tool does not model them; check the official guidance for your passport.
- Non-Schengen states. Ireland and Cyprus are EU members outside the Schengen area, and the UK is not in the EU; their days do not count. A CSV row for them is ignored. Check the [EU’s current list](https://home-affairs.ec.europa.eu/policies/schengen/schengen-area_en), which can change.
- Microstates. The calculator has no rule for Monaco, San Marino or the Vatican; enter the dates you spent in Schengen states around them.
- A missing trip makes every count too low. Check against passports and bookings.

## Questions

### How do I calculate my Schengen days?

Count the distinct dates you were in any Schengen state in the 180 days ending on the day you check, entry and exit days included. The total must not be more than 90. Enter your trips above and the calculator does it for every day.

### Do the entry and exit days count?

This calculator counts both as full days, so a trip that enters and exits on the same date is one day. That is the cautious way to count; see [Regulation (EU) 2016/399](https://eur-lex.europa.eu/eli/reg/2016/399/oj) for the rule itself.

### When do my Schengen days reset?

They do not reset all at once. Each date stops counting 180 days after it, so days come back gradually. The window table shows the date each run drops out, and the earliest entry date shows when a stay of the length you want fits.

### Does time in Ireland or the UK count?

No. Ireland is not in the Schengen area and the UK is not in the EU. Time there is not added to the count. See the [EU’s Schengen area page](https://home-affairs.ec.europa.eu/policies/schengen/schengen-area_en) for the member list.

## Stop retyping trips.

Whereday records the countries you’re in on your iPhone and keeps the dates on your phone.

[Download free for iPhone](https://apps.apple.com/app/id6761960794)

## Read next

- [Count other countries or 183 days](https://whereday.com/tools/country-days-calculator/)

Check any rolling window and calendar-year totals.

- [Record the dates automatically](https://whereday.com/blog/track-days-in-country-iphone/)

See how Whereday records country days and exports the CSV.

- [Compare days-in-country apps](https://whereday.com/compare/days-in-country-tracker-apps/)

What each app counts, exports and costs.

- [Which 183-day rule do you mean?](https://whereday.com/blog/183-day-rule/)

What counts as a day under the US, UK and treaty tests.

- [Map the countries you have visited](https://whereday.com/tools/visited-countries-map/)

Shade the countries in a location file.

Source: https://whereday.com/tools/schengen-calculator/
