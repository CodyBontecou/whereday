// Canada PR residency obligation (730 days in a 5-year period): pure counting logic shared by the page and its tests.
// Sources: IRPA s.28(2)(a)-(b); IRCC operational bulletin "Permanent resident status determination".
// Dates are whole calendar days held as integers (days since 1970-01-01). No clock, network or page access here.
import { parseCountryDaysCSV, parseDay, formatDay, yearOf } from './country-days-core.mjs';

export { parseCountryDaysCSV, parseDay, formatDay, yearOf };

export const HOME = 'CA';
export const REQUIRED = 730;
export const MAX_TRIPS = 2000;
export const MAX_RANGES = 200;
const MS = 86400000;
const FORWARD_DAYS = 1830; // how far the "stay away" look-ahead scans past the assessment date

/** The same calendar date `years` years later (negative: earlier). A missing 29 February becomes 1 March. */
export function addYears(day, years) {
  const d = new Date(day * MS);
  return Date.UTC(d.getUTCFullYear() + years, d.getUTCMonth(), d.getUTCDate()) / MS;
}

/** A typed trip outside Canada. An empty return date means still abroad. Returns { trip } or { error }. */
export function makeTrip(depText, retText, note = '') {
  const dep = parseDay(depText);
  if (dep === null) return { error: 'Enter a valid departure date.' };
  const retEmpty = String(retText ?? '').trim() === '';
  const ret = retEmpty ? null : parseDay(retText);
  if (!retEmpty && ret === null) return { error: 'Enter a valid return date, or leave it empty if you are still abroad.' };
  if (ret !== null && ret < dep) return { error: 'The return date is before the departure date. Check the order of the dates.' };
  return { trip: { dep, ret, note: String(note ?? '').trim().slice(0, 200) } };
}

/** A range of days abroad that count under s.28(2)(a). The evidence box is mandatory. */
export function makeRange(firstText, lastText, evidence, note = '') {
  const first = parseDay(firstText), last = parseDay(lastText);
  if (first === null) return { error: 'Enter a valid first date.' };
  if (last === null) return { error: 'Enter a valid last date.' };
  if (last < first) return { error: 'The last date is before the first date.' };
  if (!evidence) return { error: 'Tick the box to confirm you have evidence that the exception applies.' };
  return { range: { first, last, note: String(note ?? '').trim().slice(0, 200) } };
}

/** Days outside Canada for a trip: the days strictly between departure and return. A same-day trip has none. */
export const tripAbroadDays = trip => (trip.ret === null ? null : Math.max(0, trip.ret - trip.dep - 1));

/** Pairs of typed trips whose dates overlap. A departure on the day another trip returns is not an overlap. */
export function overlaps(trips) {
  const sorted = [...trips].sort((a, b) => a.dep - b.dep || (a.ret ?? Infinity) - (b.ret ?? Infinity));
  const out = [];
  for (let i = 0; i < sorted.length; i++) {
    for (let j = i + 1; j < sorted.length; j++) {
      if (sorted[i].ret !== null && sorted[j].dep >= sorted[i].ret) break;
      if (sorted[j].dep === sorted[i].dep && sorted[j].ret === sorted[j].dep) continue; // a same-day trip is not an absence
      out.push([sorted[i], sorted[j]]);
    }
  }
  return out;
}

/** The window the 730 days are counted in. `under` is true when the assessment date is before the 5th anniversary. */
export function windowFor(landing, assessment) {
  const anniversary = addYears(landing, 5);
  if (assessment < anniversary) return { under: true, anniversary, start: landing, end: anniversary - 1 };
  return { under: false, anniversary, start: Math.max(landing, addYears(assessment, -5)), end: assessment - 1 };
}

/**
 * Count the days. `records` is the parsed Country Days CSV records (or null when none is loaded):
 * with no CSV every day not inside a typed trip is a day in Canada; with a CSV a date is a day in Canada when it
 * has a CA row, abroad when it has only other rows, and "no record" when it has none (those are not counted).
 */
export function analyse({ landing, assessment, trips = [], records = null, ranges = [] }) {
  if (landing === null || landing === undefined) return { error: 'Enter the date you became a permanent resident.' };
  if (assessment === null || assessment === undefined) return { error: 'Enter the assessment date.' };
  if (assessment < landing) return { error: 'The assessment date is before the date you became a permanent resident.' };
  const w = windowFor(landing, assessment);
  const hi = Math.max(w.end, assessment) + FORWARD_DAYS + 5;
  const lo = Math.min(landing, w.start);

  // Typed trips: the days strictly between departure and return are abroad. No return date: abroad from the next day on.
  const abroadTyped = new Set(), canadaTyped = new Set();
  for (const t of trips) {
    canadaTyped.add(t.dep);
    if (t.ret !== null) canadaTyped.add(t.ret);
    const last = t.ret === null ? hi : t.ret - 1;
    for (let d = t.dep + 1; d <= last; d++) abroadTyped.add(d);
  }
  const csv = records ? new Map() : null;
  let csvFirst = null, csvLast = null;
  if (records) {
    for (const r of records) {
      const e = csv.get(r.day) ?? { ca: false, other: false };
      if (r.country === HOME) e.ca = true; else e.other = true;
      csv.set(r.day, e);
      if (csvFirst === null || r.day < csvFirst) csvFirst = r.day;
      if (csvLast === null || r.day > csvLast) csvLast = r.day;
    }
  }
  const conflicts = [];
  const statusOf = d => {
    if (d < landing) return 'before';
    if (abroadTyped.has(d)) {
      if (csv?.get(d)?.ca) conflicts.push(d);
      return 'abroad';
    }
    if (!csv) return 'canada';
    const e = csv.get(d);
    if (e?.ca || canadaTyped.has(d)) return 'canada';
    return e?.other ? 'abroad' : 'norecord';
  };
  const rangeDays = new Set();
  for (const r of ranges) for (let d = r.first; d <= r.last; d++) rangeDays.add(d);

  const pastEnd = Math.min(w.end, assessment - 1);
  const counts = { canada: 0, abroad: 0, norecord: 0, exception: 0 };
  const byYear = new Map();
  const bump = (d, key) => {
    counts[key]++;
    const y = yearOf(d);
    if (!byYear.has(y)) byYear.set(y, { year: y, days: 0, canada: 0, abroad: 0, norecord: 0, exception: 0 });
    const row = byYear.get(y); row.days++; row[key]++;
  };
  const noRecordDays = [];
  for (let d = w.start; d <= pastEnd; d++) {
    const s = statusOf(d);
    if (s === 'canada') bump(d, 'canada');
    else if (rangeDays.has(d)) bump(d, 'exception');
    else { bump(d, s); if (s === 'norecord') noRecordDays.push(d); }
  }
  const windowDays = w.end - w.start + 1;
  const total = counts.canada + counts.exception;
  const out = {
    window: w, windowDays, counts, total, years: [...byYear.values()].sort((a, b) => a.year - b.year),
    assessment, landing, noRecordDays,
    shortfall: REQUIRED - total, // positive: days still missing; negative: margin
    upper: total + counts.norecord, // if every day with no record was a day in Canada
    warnings: {
      overlaps: overlaps(trips), conflicts: [...new Set(conflicts)].sort((a, b) => a - b),
      noRecord: counts.norecord, csvFirst, csvLast, csvLoaded: !!records,
      sameDay: trips.filter(t => t.ret === t.dep).length, openTrips: trips.filter(t => t.ret === null).length,
      beforeLanding: trips.filter(t => (t.ret ?? Infinity) < landing).length,
      rangesOutside: ranges.filter(r => r.last < w.start || r.first > pastEnd).length,
    },
  };
  if (w.under) {
    const left = w.end - assessment + 1; // the assessment date itself to the day before the 5th anniversary
    const need = Math.max(0, REQUIRED - total);
    out.under = {
      left, need, canStillMeet: need <= left, spare: left - need,
      mustBeBackBy: need > 0 && need <= left ? w.anniversary - need : null,
      alreadyMet: need === 0,
    };
  } else {
    out.forward = forwardLook({ landing, assessment, w, statusOf, rangeDays, pastEnd, hi });
  }
  return out;
}

// If you left Canada on the assessment date and did not return: for each later assessment date D, the window is the 5 years
// before D. Days after the assessment date are abroad, except that the departure day counts as a day in Canada.
function forwardLook({ landing, assessment, statusOf, rangeDays, hi }) {
  const lo = Math.max(landing, addYears(assessment, -5)) - 1;
  const prefix = new Map();
  let run = 0;
  for (let d = lo; d <= hi; d++) {
    const s = statusOf(d);
    let c = 0;
    if (d < assessment) c = s === 'canada' || (s !== 'before' && rangeDays.has(d)) ? 1 : 0;
    else if (d === assessment) c = s === 'abroad' || s === 'before' ? 0 : 1;
    run += c;
    prefix.set(d, run);
  }
  const at = d => (d < lo ? 0 : prefix.get(d));
  const countFor = D => at(D - 1) - at(Math.max(landing, addYears(D, -5)) - 1);
  const now = countFor(assessment);
  if (now < REQUIRED) return { available: false, now };
  let last = assessment;
  for (let D = assessment + 1; D <= assessment + FORWARD_DAYS; D++) if (countFor(D) >= REQUIRED) last = D;
  return { available: true, now, lastDate: last, daysAfter: last - assessment, atLast: countFor(last) };
}

/** A Country Days CSV for the worked examples: `away` rows between each departure and return, CA rows on every other day. */
export function csvFromTrips({ first, last, trips, away = 'JP' }) {
  const lines = ['country_code,local_date'];
  const dep = new Set(trips.map(t => t.dep)), ret = new Set(trips.map(t => t.ret));
  const abroad = new Set();
  for (const t of trips) for (let d = t.dep + 1; d < t.ret; d++) abroad.add(d);
  for (let d = first; d <= last; d++) {
    const day = formatDay(d);
    if (abroad.has(d)) lines.push(`${away},${day}`);
    else if (dep.has(d) && !ret.has(d) && !trips.some(t => t.dep === t.ret && t.dep === d)) lines.push(`${HOME},${day}`, `${away},${day}`);
    else if (ret.has(d) && !dep.has(d)) lines.push(`${away},${day}`, `${HOME},${day}`);
    else if (trips.some(t => t.dep === d && t.ret === d)) lines.push(`${HOME},${day}`, `${away},${day}`);
    else lines.push(`${HOME},${day}`);
  }
  return lines.join('\n') + '\n';
}

export const EXAMPLE_UNDER = Object.freeze({
  landing: '2025-02-01', assessment: '2026-12-01',
  trips: Object.freeze([['2025-05-15', '2025-08-14'], ['2025-12-01', '2026-01-30'], ['2026-06-10', '2026-08-09']]),
});
export const EXAMPLE_OVER = Object.freeze({
  landing: '2019-06-15', assessment: '2026-12-01',
  trips: Object.freeze([['2021-11-10', '2021-12-10'], ['2022-03-01', '2023-03-01'], ['2024-02-10', '2024-04-10'],
    ['2025-01-15', '2025-11-20'], ['2026-05-20', '2026-05-20'], ['2026-10-01', '2026-11-10']]),
});
