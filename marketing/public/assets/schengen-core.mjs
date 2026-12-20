// Schengen 90/180 calculator: pure counting logic shared by the page and its tests.
// Dates are whole calendar days held as integers (days since 1970-01-01). Entry and exit
// days count as full days, as in Regulation (EU) 2016/399, Article 6(1).
// The country list, date parsing and CSV parsing come from country-days-core.mjs.
// Nothing here reads the clock, the network or the page.

import { SCHENGEN, MAX_STAY_DAYS, parseDay, formatDay, parseCountryDaysCSV, isSchengen } from './country-days-core.mjs';

export { SCHENGEN, parseDay, formatDay, parseCountryDaysCSV };
export const LIMIT = SCHENGEN.limit;
export const WINDOW = SCHENGEN.window;
export const MAX_TRIPS = 200;
const SEARCH_DAYS = 800;

/** Validate a trip. Dates are inclusive. Returns { trip } or { error }. */
export function makeTrip(entryText, exitText, planned = false) {
  const entry = parseDay(entryText), exit = parseDay(exitText);
  if (entry === null) return { error: 'Enter a valid entry date.' };
  if (exit === null) return { error: 'Enter a valid exit date.' };
  if (exit < entry) return { error: 'The exit date must be on or after the entry date.' };
  if (exit - entry + 1 > MAX_STAY_DAYS) return { error: 'A single trip can cover at most 3,660 days.' };
  return { trip: { entry, exit, planned: Boolean(planned) } };
}

/** The set of distinct day numbers covered by the trips, overlaps counted once. */
export function dayset(trips) {
  const days = new Set();
  for (const t of trips) for (let d = t.entry; d <= t.exit; d++) days.add(d);
  return days;
}

/** Days of stay in the 180 days ending on and including `day`. */
export function usedOn(days, day) {
  let n = 0;
  for (let d = day - WINDOW + 1; d <= day; d++) if (days.has(d)) n++;
  return n;
}

/**
 * Stay continuously from `entry`. Returns the last day on which the 180-day count is still
 * at most 90, and how many days that is. `days` is 0 when the entry day itself is over.
 * Days already in the set (later trips) are counted once.
 */
export function lastLegalDay(days, entry) {
  const added = [];
  let count = 0;
  for (let d = entry; d < entry + LIMIT + 1; d++) {
    if (!days.has(d)) { days.add(d); added.push(d); }
    if (usedOn(days, d) > LIMIT) break;
    count++;
  }
  for (const d of added) days.delete(d);
  return { days: count, last: count ? entry + count - 1 : null };
}

/** Earliest date from `from` on which a continuous stay of `want` days stays within 90/180. */
export function nextEntry(days, from, want) {
  const n = Math.min(LIMIT, Math.max(1, Math.floor(want) || 1));
  for (let d = from; d < from + SEARCH_DAYS; d++) if (lastLegalDay(days, d).days >= n) return d;
  return null;
}

/** First day in `onlyDays` (all days if null) where the 180-day count passes 90. */
export function firstBreach(days, onlyDays = null) {
  const list = [...(onlyDays ?? days)].sort((a, b) => a - b);
  for (const d of list) { const used = usedOn(days, d); if (used > LIMIT) return { day: d, used, over: used - LIMIT }; }
  return null;
}

/** Runs of consecutive days (as {first, last}) inside [from, to]. */
export function runs(days, from, to) {
  const list = [...days].filter(d => d >= from && d <= to).sort((a, b) => a - b);
  const out = [];
  for (const d of list) {
    const last = out.at(-1);
    if (last && last.last === d - 1) last.last = d; else out.push({ first: d, last: d });
  }
  return out.map(r => ({ ...r, days: r.last - r.first + 1, dropsFrom: r.first + WINDOW, dropsUntil: r.last + WINDOW }));
}

/**
 * Everything the page shows. `entry` (planned entry day) is optional; `want` is the number of
 * days wanted for the next-entry answer. All entered trips count, planned or not.
 */
export function analyse({ trips, reference, entry = null, want = 30 }) {
  const days = dayset(trips);
  const windowStart = reference - WINDOW + 1;
  const used = usedOn(days, reference);
  const plannedDays = dayset(trips.filter(t => t.planned));
  const windowRuns = runs(days, windowStart, reference).map(r => ({
    ...r, planned: trips.some(t => t.planned && t.entry <= r.last && t.exit >= r.first),
  }));
  const wanted = Math.min(LIMIT, Math.max(1, Math.floor(want) || 1));
  return {
    reference, windowStart, used, left: Math.max(0, LIMIT - used), over: Math.max(0, used - LIMIT), windowRuns,
    entry, stay: entry === null ? null : lastLegalDay(days, entry),
    want: wanted, next: nextEntry(days, reference, wanted),
    plannedBreach: firstBreach(days, plannedDays), anyBreach: firstBreach(days),
    pastBreach: firstBreach(dayset(trips.filter(t => !t.planned))),
  };
}

const plural = (n, word) => `${n} ${word}${n === 1 ? '' : 's'}`;

/** The one-sentence answer, then the planned-trip line. */
export function summaryText(r) {
  const parts = [`On ${formatDay(r.reference)} you have used ${plural(r.used, 'day')} of ${LIMIT} in the 180 days from ${formatDay(r.windowStart)} to ${formatDay(r.reference)}, so ${r.over ? `you are ${plural(r.over, 'day')} over` : `${plural(r.left, 'day')} are left`}.`];
  if (r.stay) parts.push(r.stay.days ? `If you enter on ${formatDay(r.entry)} and stay continuously, your last legal day is ${formatDay(r.stay.last)} (${plural(r.stay.days, 'day')}).` : `If you enter on ${formatDay(r.entry)}, you are already over the limit on the entry day.`);
  parts.push(r.next === null ? `No ${r.want}-day stay fits within the next ${SEARCH_DAYS} days.` : r.next === r.reference ? `You can enter on ${formatDay(r.reference)} for ${plural(r.want, 'day')}.` : `You can enter for ${plural(r.want, 'day')} from ${formatDay(r.next)}.`);
  return parts.join(' ');
}

export function breachText(r) {
  if (r.plannedBreach) return `Planned trip breaks the rule on ${formatDay(r.plannedBreach.day)}: ${r.plannedBreach.used} days in the 180 days ending that day, ${plural(r.plannedBreach.over, 'day')} over ${LIMIT}.`;
  if (r.pastBreach) return `No planned day breaks the rule, but your other trips already exceed ${LIMIT} on ${formatDay(r.pastBreach.day)} (${r.pastBreach.used} days).`;
  return 'No day in your planned trips is over 90 in the 180 days before it.';
}

/** Trips from Country Days CSV records: Schengen dates only, consecutive dates joined. */
export function tripsFromRecords(records) {
  const set = new Set(records.filter(r => isSchengen(r.country)).map(r => r.day));
  return runs(set, -Infinity, Infinity).map(r => ({ entry: r.first, exit: r.last, planned: false }));
}

// The page's worked example. Invented dates.
export const EXAMPLE = Object.freeze({
  trips: Object.freeze([['2026-02-01', '2026-03-02', false], ['2026-05-10', '2026-06-18', false], ['2026-09-01', '2026-10-31', true]]),
  reference: '2026-07-01', entry: '2026-09-01', want: 30,
});
