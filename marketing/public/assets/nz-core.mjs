// NZ citizenship by grant, presence requirement (1,350 days in the 5 years before the application date, 240 in each of those 5 years):
// pure counting logic shared by the page and its tests. Sources are linked on the page.
// Dates are whole calendar days held as integers (days since 1970-01-01). No clock, network or page access here.
import { parseCountryDaysCSV, parseDay, formatDay, yearOf } from './country-days-core.mjs';
import { addYears } from './pr-core.mjs';

export { parseCountryDaysCSV, parseDay, formatDay, yearOf, addYears };

export const HOME = 'NZ';
export const TOTAL_REQUIRED = 1350;
export const YEAR_REQUIRED = 240;
export const ROLLING_LENGTH = 365;
export const MAX_TRIPS = 2000;
export const SEARCH_YEARS = 6;
// govt.nz says "longer than 4 months" in any 12 months and "more than 15 months" in total, and defines neither in days.
// These are 4 and 15 average months (365 / 12 days each), rounded down, used only for the plain-English warnings.
export const FOUR_MONTHS_DAYS = 121;
export const FIFTEEN_MONTHS_DAYS = 456;

/** How the day you leave and the day you arrive are counted. Official pages do not say; "away" is the strictest. */
export const MODES = Object.freeze({
  away: 'Both travel days count as away (strictest)',
  nz: 'Both travel days count as in NZ',
  split: 'Departure day away, arrival day in NZ',
});
export const MODE_KEYS = Object.freeze(['away', 'nz', 'split']);

const NZ = 1, AWAY = 2, GAP = 3, BEFORE = 0;

/** A typed trip outside NZ. An empty return date means still away. Returns { trip } or { error }. */
export function makeTrip(depText, retText, note = '', crown = false) {
  const dep = parseDay(depText);
  if (dep === null) return { error: 'Enter a valid departure date.' };
  const retEmpty = String(retText ?? '').trim() === '';
  const ret = retEmpty ? null : parseDay(retText);
  if (!retEmpty && ret === null) return { error: 'Enter a valid return date, or leave it empty if you are still away.' };
  if (ret !== null && ret < dep) return { error: 'The return date is before the departure date. Check the order of the dates.' };
  if (crown && ret === null) return { error: 'Crown service needs a return date.' };
  return { trip: { dep, ret, note: String(note ?? '').trim().slice(0, 200), crown: !!crown } };
}

/** Pairs of typed trips whose dates overlap. A departure on the day another trip returns is not an overlap. */
export function overlaps(trips) {
  const sorted = [...trips].sort((a, b) => a.dep - b.dep || (a.ret ?? Infinity) - (b.ret ?? Infinity));
  const out = [];
  for (let i = 0; i < sorted.length; i++) {
    for (let j = i + 1; j < sorted.length; j++) {
      if (sorted[i].ret !== null && sorted[j].dep >= sorted[i].ret) break;
      out.push([sorted[i], sorted[j]]);
    }
  }
  return out;
}

/** The 5 fixed years counted back from the application date. Year 1 is the one ending the day before the application date. */
export function fixedYears(application) {
  const out = [];
  for (let k = 1; k <= 5; k++) {
    const first = addYears(application, -k), last = addYears(application, -k + 1) - 1;
    out.push({ n: k, first, last, days: last - first + 1 });
  }
  return out;
}

/**
 * Build the per-day timeline. `today` is the first date for which a day with no CSV row is assumed to be in NZ
 * (no trip entered); earlier dates with no row are gaps. Returns a function grid(mode) -> Uint8Array over [lo, hi].
 */
function timeline({ trips, records, residence, lo, hi, today }) {
  const n = hi - lo + 1;
  const interior = new Uint8Array(n), dep = new Uint8Array(n), arr = new Uint8Array(n), same = new Uint8Array(n), crown = new Uint8Array(n);
  const at = d => d - lo;
  const inside = d => d >= lo && d <= hi;
  for (const t of trips) {
    const last = t.ret === null ? hi : t.ret;
    if (t.crown) {
      for (let d = Math.max(t.dep, lo); d <= Math.min(last, hi); d++) crown[at(d)] = 1;
      continue;
    }
    if (t.ret === t.dep) { if (inside(t.dep)) same[at(t.dep)] = 1; continue; }
    if (inside(t.dep)) dep[at(t.dep)] = 1;
    if (t.ret !== null && inside(t.ret)) arr[at(t.ret)] = 1;
    for (let d = Math.max(t.dep + 1, lo); d <= Math.min(last - (t.ret === null ? 0 : 1), hi); d++) interior[at(d)] = 1;
  }
  let csv = null;
  if (records) {
    csv = new Map();
    for (const r of records) {
      const e = csv.get(r.day) ?? { nz: false, other: false };
      if (r.country === HOME) e.nz = true; else e.other = true;
      csv.set(r.day, e);
    }
  }
  const make = mode => {
    const g = new Uint8Array(n);
    for (let d = lo; d <= hi; d++) {
      const i = at(d);
      let s;
      if (residence !== null && d < residence) { g[i] = BEFORE; continue; }
      if (crown[i]) s = NZ;
      else if (interior[i]) s = AWAY;
      else if (dep[i] || arr[i] || same[i]) {
        s = mode === 'away' ? AWAY : mode === 'nz' ? NZ : (dep[i] ? AWAY : NZ);
      } else if (!csv) s = NZ;
      else {
        const e = csv.get(d);
        if (!e) s = d >= today ? NZ : GAP;
        else if (e.nz && e.other) {
          if (mode === 'away') s = AWAY;
          else if (mode === 'nz') s = NZ;
          else {
            // Departure when the day before has an NZ row and the day after has none; otherwise an arrival (or a quick out and back).
            const before = csv.get(d - 1), after = csv.get(d + 1);
            s = before?.nz && !after?.nz ? AWAY : NZ;
          }
        } else s = e.nz ? NZ : AWAY;
      }
      g[i] = s;
    }
    return g;
  };
  return { make, csv };
}

function prefixOf(grid, code) {
  const p = new Int32Array(grid.length + 1);
  for (let i = 0; i < grid.length; i++) p[i + 1] = p[i] + (grid[i] === code ? 1 : 0);
  return p;
}
const countIn = (p, lo, a, b) => (a > b ? 0 : p[b - lo + 1] - p[a - lo]);

/** Evaluate one application date on prepared prefix sums. */
function evaluate(application, ctx, withRolling) {
  const { lo, nzP, awayP, gapP, befP, residence } = ctx;
  const years = fixedYears(application).map(y => {
    const nz = countIn(nzP, lo, y.first, y.last), away = countIn(awayP, lo, y.first, y.last);
    const gap = countIn(gapP, lo, y.first, y.last), before = countIn(befP, lo, y.first, y.last);
    return { ...y, nz, away, gap, before, pass: nz >= YEAR_REQUIRED, maybe: nz < YEAR_REQUIRED && nz + gap >= YEAR_REQUIRED };
  });
  const total = years.reduce((s, y) => s + y.nz, 0);
  const start = years[4].first, end = application - 1;
  const residentOk = residence === null || residence <= start;
  const out = {
    application, start, end, years, total, residentOk,
    headroom: total - TOTAL_REQUIRED,
    primary: total >= TOTAL_REQUIRED && years.every(y => y.pass) && residentOk,
  };
  if (withRolling) {
    out.rolling = rollingMin(ctx, start, end);
    out.strict = out.primary && out.rolling.nz >= YEAR_REQUIRED;
  }
  return out;
}

/** The lowest count of NZ days in any ROLLING_LENGTH-day window inside [start, end], and the first window with it. */
function rollingMin(ctx, start, end) {
  const { lo, nzP, awayP } = ctx;
  let best = null, worstAway = null;
  for (let s = start; s + ROLLING_LENGTH - 1 <= end; s++) {
    const e = s + ROLLING_LENGTH - 1;
    const c = countIn(nzP, lo, s, e);
    if (best === null || c < best.nz) best = { nz: c, first: s, last: e };
    const a = countIn(awayP, lo, s, e);
    if (worstAway === null || a > worstAway.away) worstAway = { away: a, first: s, last: e };
  }
  return { ...(best ?? { nz: 0, first: start, last: end }), worstAway };
}

function gapRuns(grid, lo, a, b) {
  const runs = [];
  let from = null;
  for (let d = a; d <= b + 1; d++) {
    const isGap = d <= b && grid[d - lo] === GAP;
    if (isGap && from === null) from = d;
    else if (!isGap && from !== null) { runs.push({ first: from, last: d - 1 }); from = null; }
  }
  return runs;
}

/**
 * Analyse an application. Options:
 *   application, residence (day or null), mode ('away' | 'nz' | 'split'), trips, records (parsed CSV records or null), today.
 * Trips entered take priority over the CSV where they overlap. With no CSV every day outside a typed trip is a day in NZ.
 */
export function analyse({ application, residence = null, mode = 'away', trips = [], records = null, today = null }) {
  if (application === null || application === undefined) return { error: 'Enter the application date.' };
  if (!MODE_KEYS.includes(mode)) return { error: 'Choose how travel days are counted.' };
  const todayDay = today ?? application;
  const lo = addYears(application, -5) - 2;
  const hi = addYears(application, SEARCH_YEARS) + 3;
  const tl = timeline({ trips, records, residence, lo, hi, today: todayDay });
  const ctxFor = m => {
    const grid = tl.make(m);
    return { lo, grid, nzP: prefixOf(grid, NZ), awayP: prefixOf(grid, AWAY), gapP: prefixOf(grid, GAP), befP: prefixOf(grid, BEFORE), residence };
  };
  const ctxs = {};
  for (const m of MODE_KEYS) ctxs[m] = ctxFor(m);
  const ctx = ctxs[mode];
  const main = evaluate(application, ctx, true);
  const alternatives = MODE_KEYS.map(m => ({ mode: m, years: fixedYears(application).map(y => countIn(ctxs[m].nzP, lo, y.first, y.last)) }))
    .map(a => ({ ...a, total: a.years.reduce((s, v) => s + v, 0) }));

  const totalAway = main.years.reduce((s, y) => s + y.away, 0);
  const totalGap = main.years.reduce((s, y) => s + y.gap, 0);
  const warnings = {
    overlaps: overlaps(trips),
    openTrips: trips.filter(t => t.ret === null).length,
    crownTrips: trips.filter(t => t.crown).length,
    beforeResidence: residence === null ? 0 : trips.filter(t => (t.ret ?? Infinity) < residence).length,
    futureTrips: trips.filter(t => t.dep >= application).length,
    csvLoaded: !!records,
    fourMonths: main.rolling.worstAway && main.rolling.worstAway.away > FOUR_MONTHS_DAYS ? main.rolling.worstAway : null,
    fifteenMonths: totalAway > FIFTEEN_MONTHS_DAYS ? totalAway : null,
  };
  const gaps = gapRuns(ctx.grid, lo, Math.max(main.start, residence ?? main.start), main.end);

  // Earliest date, stepping the application date forward from the one entered. Days from `today` on are assumed in NZ unless typed.
  const last = addYears(application, SEARCH_YEARS);
  let earliest = null, earliestStrict = null;
  for (let a = application; a <= last && (!earliest || !earliestStrict); a++) {
    const e = a === application ? main : evaluate(a, ctx, false);
    if (!earliest && e.primary) earliest = a;
    if (!earliestStrict && e.primary) {
      const r = e.rolling ?? rollingMin(ctx, e.start, e.end);
      if (r.nz >= YEAR_REQUIRED) earliestStrict = a;
    }
  }
  return {
    ...main, mode, totalAway, totalGap, upper: main.total + totalGap, warnings, gaps, alternatives,
    earliest, earliestStrict, searchedTo: last,
    window: { first: main.start, last: main.end, days: main.end - main.start + 1 },
    notYetFiveYears: residence !== null && residence > main.start,
    fiveYearsOn: residence === null ? null : addYears(residence, 5),
    failingYears: main.years.filter(y => !y.pass).map(y => y.n),
  };
}

/** A Country Days CSV for the worked examples: other-country rows between each departure and return, NZ rows elsewhere, both on travel days. */
export function csvFromTrips({ first, last, trips, away = 'AU' }) {
  const lines = ['country_code,local_date'];
  const dep = new Set(trips.map(t => t.dep)), ret = new Set(trips.map(t => t.ret));
  const inside = new Set();
  for (const t of trips) for (let d = t.dep + 1; d < t.ret; d++) inside.add(d);
  for (let d = first; d <= last; d++) {
    const day = formatDay(d);
    if (inside.has(d)) lines.push(`${away},${day}`);
    else if (dep.has(d) || ret.has(d)) {
      if (ret.has(d) && !dep.has(d)) lines.push(`${away},${day}`, `${HOME},${day}`);
      else lines.push(`${HOME},${day}`, `${away},${day}`);
    } else lines.push(`${HOME},${day}`);
  }
  return lines.join('\n') + '\n';
}

export const EXAMPLE_PASS = Object.freeze({
  application: '2026-12-01', residence: '2020-03-10',
  trips: Object.freeze([['2022-01-10', '2022-02-05'], ['2023-06-01', '2023-06-20'], ['2024-04-02', '2024-05-10'], ['2025-08-15', '2025-09-30'], ['2026-03-01', '2026-03-14']]),
});
export const EXAMPLE_FAIL = Object.freeze({
  application: '2027-03-01', residence: '2020-06-01',
  trips: Object.freeze([['2022-07-10', '2022-08-03'], ['2023-12-20', '2024-01-08'], ['2024-08-14', '2024-12-22'], ['2025-06-02', '2025-06-20'], ['2026-11-04', '2026-11-25']]),
});
