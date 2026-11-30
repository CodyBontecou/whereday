// UK ILR continuous residence (180 days in any 12 months) and British citizenship (450 / 90) absence counting.
// Sources: Immigration Rules Appendix Continuous Residence (CR 1.1, 3.1, 3.2, 3.4); Home Office "Indefinite leave to
// remain: calculating continuous period in UK"; Form AN guidance. Pure logic: no clock, network or page access.
// All dates are UTC calendar-day numbers (days since 1970-01-01), so there are no daylight-saving errors.
import { parseCountryDaysCSV, buildIndex, parseDay, formatDay } from './country-days-core.mjs';

export { parseCountryDaysCSV, buildIndex, parseDay, formatDay };

export const UK = 'GB';
export const LIMIT_12 = 180;
export const LIMIT_5Y = 450;
export const LIMIT_NAT_12 = 90;
export const MAX_TRIPS = 2000;
export const YEARS = Object.freeze([2, 3, 5, 10]);
export const MAX_ANCHOR_SHIFT = 28;
const MS = 86400000;

const parts = day => { const d = new Date(day * MS); return [d.getUTCFullYear(), d.getUTCMonth(), d.getUTCDate()]; };

/** The same calendar date `years` years later (negative: earlier). A missing 29 February becomes 1 March. */
export function addYears(day, years) {
  const [y, m, d] = parts(day);
  return Date.UTC(y + years, m, d) / MS;
}

/** First day of the 12 months that end on `end` (inclusive): the day after the same date a year earlier. */
export const windowStart = end => addYears(end + 1, -1);
/** First day of a period of `years` years that ends on `end` (inclusive). */
export const periodStart = (end, years) => addYears(end + 1, -years);

/** Validate a trip. Returns { trip } or { error }. Dates are departure from the UK and return to the UK. */
export function makeTrip(depText, retText, exception = false, note = '') {
  const dep = parseDay(depText), ret = parseDay(retText);
  if (dep === null) return { error: 'Enter a valid departure date.' };
  if (ret === null) return { error: 'Enter a valid return date.' };
  if (ret < dep) return { error: 'The return date is before the departure date.' };
  return { trip: { dep, ret, exception: !!exception, note: String(note ?? '').trim().slice(0, 200) } };
}

/** Days of one trip counted as absent. Default: the days between departure and return. Inclusive: both ends too. */
export const tripDays = (trip, inclusive = false) => (inclusive ? trip.ret - trip.dep + 1 : Math.max(0, trip.ret - trip.dep - 1));

/** Sorted, de-duplicated list of absent day numbers. Overlapping trips do not count a day twice. */
export function absentDays(trips, inclusive = false) {
  const set = new Set();
  for (const t of trips) {
    const first = inclusive ? t.dep : t.dep + 1, last = inclusive ? t.ret : t.ret - 1;
    for (let d = first; d <= last; d++) set.add(d);
  }
  return [...set].sort((a, b) => a - b);
}

const lowerBound = (arr, x) => { let lo = 0, hi = arr.length; while (lo < hi) { const mid = (lo + hi) >> 1; if (arr[mid] < x) lo = mid + 1; else hi = mid; } return lo; };
/** Number of absent days in [first, last]. */
export const countIn = (days, first, last) => (last < first ? 0 : lowerBound(days, last + 1) - lowerBound(days, first));

/** Trips with the number of their absent days inside [first, last], in date order. Trips with none are left out. */
export function tripsInWindow(trips, inclusive, first, last) {
  const out = [];
  for (const t of [...trips].sort((a, b) => a.dep - b.dep || a.ret - b.ret)) {
    const f = Math.max(inclusive ? t.dep : t.dep + 1, first), l = Math.min(inclusive ? t.ret : t.ret - 1, last);
    if (l >= f) out.push({ trip: t, days: l - f + 1 });
  }
  return out;
}

/**
 * Rolling scan (leave granted on or after 11 January 2018): every 12-month window that ends on a day of the
 * qualifying period and starts inside it. Returns the worst window (the first one if several tie).
 */
export function rollingScan(days, anchor, years) {
  const first = periodStart(anchor, years);
  const firstEnd = addYears(first, 1) - 1;
  const windows = [];
  for (let end = firstEnd; end <= anchor; end++) windows.push({ start: windowStart(end), end, count: countIn(days, windowStart(end), end) });
  let worst = windows[0];
  for (const w of windows) if (w.count > worst.count) worst = w;
  return { mode: 'rolling', anchor, first, last: anchor, windows, worst, over: worst.count > LIMIT_12 };
}

/** Consecutive-period mode (leave granted before 11 January 2018): 12-month blocks ending on each anniversary of the anchor. */
export function consecutiveScan(days, anchor, years) {
  const blocks = [];
  for (let k = 0; k < years; k++) {
    const end = k === 0 ? anchor : addYears(anchor + 1, -k) - 1;
    const start = windowStart(end);
    blocks.push({ start, end, count: countIn(days, start, end), label: k === 0 ? 'Final 12 months' : `${k + 1} years back` });
  }
  let worst = blocks[0];
  for (const b of blocks) if (b.count > worst.count) worst = b;
  return { mode: 'consecutive', anchor, first: periodStart(anchor, years), last: anchor, windows: blocks, worst, over: worst.count > LIMIT_12 };
}

/** Collapse consecutive windows with the same count into runs: { from, to, count }, from/to being window end dates. */
export function windowRuns(windows) {
  const runs = [];
  for (const w of windows) {
    const last = runs.at(-1);
    if (last && last.count === w.count && last.to === w.end - 1) last.to = w.end;
    else runs.push({ from: w.end, to: w.end, count: w.count });
  }
  return runs;
}

/** Full ILR check for one anchor date. */
export function checkAnchor({ trips, inclusive = false, anchor, years = 5, consecutive = false }) {
  const days = absentDays(trips, inclusive);
  const scan = (consecutive ? consecutiveScan : rollingScan)(days, anchor, years);
  return { ...scan, trips: tripsInWindow(trips, inclusive, scan.worst.start, scan.worst.end) };
}

/** The same check with every trip, and with exception-flagged trips left out (for comparison only). */
export function checkWithExceptions(args) {
  const all = checkAnchor(args);
  const flagged = args.trips.filter(t => t.exception);
  const without = flagged.length ? checkAnchor({ ...args, trips: args.trips.filter(t => !t.exception) }) : null;
  return { all, without, flagged };
}

/** Result for the application date, the latest allowed date (+28 days), the decision date, and the best date in the span. */
export function anchorOptions({ trips, inclusive, application, decision = null, years, consecutive }) {
  const run = anchor => checkAnchor({ trips, inclusive, anchor, years, consecutive });
  const options = [{ key: 'application', label: 'Application date', anchor: application, result: run(application) }];
  options.push({ key: 'latest', label: `${MAX_ANCHOR_SHIFT} days after the application date`, anchor: application + MAX_ANCHOR_SHIFT, result: run(application + MAX_ANCHOR_SHIFT) });
  if (decision !== null) options.push({ key: 'decision', label: 'Decision date', anchor: decision, result: run(decision) });
  let best = null;
  for (let shift = 0; shift <= MAX_ANCHOR_SHIFT; shift++) {
    const r = shift === 0 ? options[0].result : shift === MAX_ANCHOR_SHIFT ? options[1].result : run(application + shift);
    if (!best || r.worst.count < best.result.worst.count) best = { anchor: application + shift, result: r };
  }
  return { options, best };
}

/** Naturalisation (Form AN): 450 days in the 5 years and 90 days in the 12 months before the application date. */
export function naturalisation({ trips, inclusive = false, application }) {
  const days = absentDays(trips, inclusive);
  const at = date => ({ five: countIn(days, periodStart(date, 5), date), twelve: countIn(days, windowStart(date), date) });
  const now = at(application);
  const earliest = pick => {
    for (let d = application; d <= application + 3660; d++) if (pick(at(d))) return d;
    return null;
  };
  return {
    fiveFirst: periodStart(application, 5), twelveFirst: windowStart(application), last: application,
    five: now.five, twelve: now.twelve,
    fiveOver: now.five > LIMIT_5Y, twelveOver: now.twelve > LIMIT_NAT_12,
    fiveHeadroom: LIMIT_5Y - now.five, twelveHeadroom: LIMIT_NAT_12 - now.twelve,
    earliestFive: now.five > LIMIT_5Y ? earliest(c => c.five <= LIMIT_5Y) : application,
    earliestTwelve: now.twelve > LIMIT_NAT_12 ? earliest(c => c.twelve <= LIMIT_NAT_12) : application,
  };
}

/**
 * Trips from Country Days records: a date is a day outside the UK when the file lists countries for it and none is GB.
 * Each run of consecutive such dates becomes a trip leaving the day before the run and returning the day after it.
 * A date with no rows breaks a run.
 */
export function tripsFromRecords(records) {
  const index = buildIndex(records);
  const uk = new Set(index.get(UK)?.keys() ?? []);
  const outside = new Set();
  for (const [country, dates] of index) if (country !== UK) for (const d of dates.keys()) if (!uk.has(d)) outside.add(d);
  const sorted = [...outside].sort((a, b) => a - b);
  const trips = [];
  let runStart = null, prev = null;
  const close = () => { if (runStart !== null) trips.push({ dep: runStart - 1, ret: prev + 1, exception: false, note: 'from CSV' }); };
  for (const d of sorted) {
    if (runStart !== null && d === prev + 1) { prev = d; continue; }
    close(); runStart = prev = d;
  }
  close();
  return trips;
}

/** Plain-text summary for copying. */
export function summaryText({ input, check, anchors, nat }) {
  const f = formatDay, plural = (n, w) => `${n} ${w}${n === 1 ? '' : 's'}`;
  const L = [];
  L.push('UK ILR and citizenship absence count (a count, not legal advice)');
  L.push(`Application date: ${f(input.application)}. Qualifying period: ${input.years} years. Mode: ${input.consecutive ? 'consecutive 12-month blocks (leave granted before 11 January 2018)' : 'rolling 12-month windows'}.`);
  L.push(`Day counting: ${input.inclusive ? 'departure and return days counted as absent (conservative)' : 'whole days only; departure and return days not counted'}.`);
  L.push(`Trips: ${input.trips.length}${input.trips.some(t => t.exception) ? ` (${input.trips.filter(t => t.exception).length} flagged as an exception, counted below)` : ''}.`);
  const a = check.all;
  L.push('');
  L.push(`ILR, ${a.mode === 'rolling' ? 'worst rolling window' : 'worst block'}: ${f(a.worst.start)} to ${f(a.worst.end)} = ${plural(a.worst.count, 'day')} outside the UK; limit ${LIMIT_12}. ${a.over ? `Over by ${a.worst.count - LIMIT_12}.` : `Within the limit; ${LIMIT_12 - a.worst.count} to spare.`}`);
  for (const t of a.trips) L.push(`  ${f(t.trip.dep)} to ${f(t.trip.ret)}: ${plural(t.days, 'day')} in this window${t.trip.exception ? ' (flagged exception)' : ''}`);
  if (check.without) L.push(`Without the flagged trips (comparison only): worst ${plural(check.without.worst.count, 'day')}, ${check.without.over ? 'over' : 'within'} ${LIMIT_12}.`);
  L.push('');
  L.push('Anchor dates:');
  for (const o of anchors.options) L.push(`  ${o.label} (${f(o.anchor)}): worst ${plural(o.result.worst.count, 'day')}, ${o.result.over ? 'over' : 'within'} ${LIMIT_12}`);
  L.push(`  Best date in the ${MAX_ANCHOR_SHIFT}-day span: ${f(anchors.best.anchor)}, worst ${plural(anchors.best.result.worst.count, 'day')}`);
  L.push('');
  L.push(`Citizenship (Form AN), application ${f(input.application)}:`);
  L.push(`  5 years (${f(nat.fiveFirst)} to ${f(nat.last)}): ${plural(nat.five, 'day')}; limit ${LIMIT_5Y}; ${nat.fiveOver ? `over by ${-nat.fiveHeadroom}` : `${nat.fiveHeadroom} to spare`}`);
  L.push(`  12 months (${f(nat.twelveFirst)} to ${f(nat.last)}): ${plural(nat.twelve, 'day')}; limit ${LIMIT_NAT_12}; ${nat.twelveOver ? `over by ${-nat.twelveHeadroom}; first application date at or under ${LIMIT_NAT_12}: ${nat.earliestTwelve === null ? 'none found' : f(nat.earliestTwelve)}` : `${nat.twelveHeadroom} to spare`}`);
  L.push('');
  L.push('Counted by whereday.com/tools/uk-ilr-absence-calculator/ in the browser. Check the current Appendix Continuous Residence and Form AN guidance.');
  return L.join('\n');
}

export const SAMPLE_CSV = 'country_code,local_date\n' + [
  ...[['FR', '2025-03-01', 4], ['ES', '2025-08-10', 11], ['US', '2026-01-05', 9]].flatMap(([c, d, n]) =>
    Array.from({ length: n }, (_, i) => `${c},${formatDay(parseDay(d) + i)}`)),
  'GB,2025-02-28', 'GB,2025-03-05', 'GB,2025-08-09', 'GB,2025-08-21', 'GB,2026-01-04', 'GB,2026-01-14',
].join('\n') + '\n';
export const EXAMPLE = Object.freeze([['2024-02-10', '2024-03-23', false], ['2024-09-01', '2024-12-05', false], ['2025-06-20', '2025-08-21', true]]);
