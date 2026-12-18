// Australian citizenship by conferral, general residence requirement (Australian Citizenship Act 2007, s.22(1), (1A), (1B)):
// pure counting logic shared by the page and its tests. Sources are linked on the page.
// Dates are whole calendar days held as integers (days since 1970-01-01). No clock, network or page access here.
import { parseCountryDaysCSV, parseDay, formatDay, yearOf } from './country-days-core.mjs';
import { addYears } from './pr-core.mjs';

export { parseCountryDaysCSV, parseDay, formatDay, yearOf, addYears };

export const HOME = 'AU';
/** s.22(1A) says "12 months". The tool uses 365 days for it and says so on the page. */
export const FOUR_YEAR_ABSENCE_LIMIT = 365;
/** s.22(1B): "not more than 90 days". */
export const FINAL_YEAR_ABSENCE_LIMIT = 90;
export const MAX_TRIPS = 2000;
export const SEARCH_YEARS = 5;

/** The Act does not define how the day you leave and the day you return count, so the tool shows both conventions. */
export const MODES = Object.freeze({
  between: 'Full days between the dates (return date minus departure date)',
  both: 'Both the departure and return dates counted as days away',
});
export const MODE_KEYS = Object.freeze(['between', 'both']);

const PRESENT = 1, ABSENT = 2, GAP = 3, BEFORE = 0;

/** A typed trip outside Australia. An empty return date means still away. Returns { trip } or { error }. */
export function makeTrip(depText, retText, note = '') {
  const dep = parseDay(depText);
  if (dep === null) return { error: 'Enter a valid departure date.' };
  const retEmpty = String(retText ?? '').trim() === '';
  const ret = retEmpty ? null : parseDay(retText);
  if (!retEmpty && ret === null) return { error: 'Enter a valid return date, or leave it empty if you are still away.' };
  if (ret !== null && ret < dep) return { error: 'The return date is before the departure date. Check the order of the dates.' };
  return { trip: { dep, ret, note: String(note ?? '').trim().slice(0, 200) } };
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

/** The two windows for an application day. Both end on the day before it. */
export function windows(application) {
  const end = application - 1;
  return {
    four: { first: addYears(application, -4), last: end },
    final: { first: addYears(application, -1), last: end },
  };
}

/**
 * Per-day timeline. A day on or after the application day with no CSV row is assumed present (no further trips);
 * an earlier day with no row is a gap. Days before `lawful` are BEFORE. Typed trips take priority over the CSV.
 */
function timeline({ trips, records, lawful, lo, hi, application }) {
  const n = hi - lo + 1;
  const interior = new Uint8Array(n), dep = new Uint8Array(n), arr = new Uint8Array(n), same = new Uint8Array(n);
  const at = d => d - lo;
  const inside = d => d >= lo && d <= hi;
  for (const t of trips) {
    const last = t.ret === null ? hi : t.ret;
    if (t.ret === t.dep) { if (inside(t.dep)) same[at(t.dep)] = 1; continue; }
    if (inside(t.dep)) dep[at(t.dep)] = 1;
    if (t.ret !== null && inside(t.ret)) arr[at(t.ret)] = 1;
    for (let d = Math.max(t.dep + 1, lo); d <= Math.min(last - (t.ret === null ? 0 : 1), hi); d++) interior[at(d)] = 1;
  }
  let csv = null;
  if (records) {
    csv = new Map();
    for (const r of records) {
      const e = csv.get(r.day) ?? { home: false, other: false };
      if (r.country === HOME) e.home = true; else e.other = true;
      csv.set(r.day, e);
    }
  }
  const make = mode => {
    const g = new Uint8Array(n);
    for (let d = lo; d <= hi; d++) {
      const i = at(d);
      let s;
      if (lawful !== null && d < lawful) { g[i] = BEFORE; continue; }
      if (interior[i]) s = ABSENT;
      else if (dep[i] || arr[i] || same[i]) {
        // "both": every travel day is away. "between": the departure day is away and the return day is present, so a trip
        // is (return - departure) days and a same-day trip is 0.
        s = mode === 'both' ? ABSENT : (dep[i] ? ABSENT : PRESENT);
      } else if (!csv) s = PRESENT;
      else {
        const e = csv.get(d);
        if (!e) s = d >= application ? PRESENT : GAP;
        else if (e.home && e.other) {
          if (mode === 'both') s = ABSENT;
          else {
            // Departure when the day before has a home row and the day after has none; otherwise an arrival.
            const before = csv.get(d - 1), after = csv.get(d + 1);
            s = before?.home && !after?.home ? ABSENT : PRESENT;
          }
        } else s = e.home ? PRESENT : ABSENT;
      }
      g[i] = s;
    }
    return g;
  };
  return { make };
}

function prefixOf(grid, code) {
  const p = new Int32Array(grid.length + 1);
  for (let i = 0; i < grid.length; i++) p[i + 1] = p[i] + (grid[i] === code ? 1 : 0);
  return p;
}
const countIn = (p, lo, a, b) => (a > b ? 0 : p[b - lo + 1] - p[a - lo]);

/** 'pass' when the count is within the limit even if every gap day were an absence; 'fail' when it is over already. */
function limitStatus(counted, gap, limit) {
  if (counted > limit) return 'fail';
  return counted + gap > limit ? 'unresolved' : 'pass';
}

/** Evaluate the three checks for one application day on prepared prefix sums. */
function evaluate(application, ctx) {
  const { lo, absP, gapP, befP, lawful, pr } = ctx;
  const w = windows(application);
  const fourAbs = countIn(absP, lo, w.four.first, w.four.last);
  const fourGap = countIn(gapP, lo, w.four.first, w.four.last);
  const fourBefore = countIn(befP, lo, w.four.first, w.four.last);
  // s.22(1B): only absences taken while a permanent resident count toward the 90 days.
  const finalFrom = Math.max(w.final.first, pr);
  const finalAbs = countIn(absP, lo, finalFrom, w.final.last);
  const finalGap = countIn(gapP, lo, finalFrom, w.final.last);
  const finalAbsAll = countIn(absP, lo, w.final.first, w.final.last);
  const preGrantAbs = finalAbsAll - finalAbs;

  const lawfulStatus = lawful <= w.four.first ? 'pass' : 'unresolved';
  const abs12 = limitStatus(fourAbs, fourGap, FOUR_YEAR_ABSENCE_LIMIT);
  const prStatus = pr <= w.final.first ? 'pass' : 'fail';
  const abs90 = limitStatus(finalAbs, finalGap, FINAL_YEAR_ABSENCE_LIMIT);
  const checks = {
    lawful: { status: lawfulStatus, margin: w.four.first - lawful },
    absences4: { status: abs12, days: fourAbs, gap: fourGap, before: fourBefore, limit: FOUR_YEAR_ABSENCE_LIMIT, margin: FOUR_YEAR_ABSENCE_LIMIT - fourAbs },
    pr: { status: prStatus, margin: w.final.first - pr },
    absences90: { status: abs90, days: finalAbs, gap: finalGap, preGrant: preGrantAbs, limit: FINAL_YEAR_ABSENCE_LIMIT, margin: FINAL_YEAR_ABSENCE_LIMIT - finalAbs },
  };
  const statuses = [checks.lawful.status, checks.absences4.status, checks.pr.status, checks.absences90.status];
  return {
    application, windows: w, checks,
    fourDays: w.four.last - w.four.first + 1, finalDays: w.final.last - w.final.first + 1,
    overall: statuses.every(s => s === 'pass') ? 'pass' : statuses.includes('fail') ? 'fail' : 'unresolved',
  };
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
 * Analyse an application day. Options: application, lawful (first day of lawful residence), pr (PR grant day),
 * mode ('between' | 'both'), trips, records (parsed CSV records or null). Both conventions are always computed.
 */
export function analyse({ application, lawful, pr, mode = 'between', trips = [], records = null }) {
  if (application === null || application === undefined) return { error: 'Enter the application date.' };
  if (lawful === null || lawful === undefined) return { error: 'Enter the date your lawful residence started (your first arrival on a visa).' };
  if (pr === null || pr === undefined) return { error: 'Enter your permanent residence grant date.' };
  if (!MODE_KEYS.includes(mode)) return { error: 'Choose how travel days are counted.' };
  const lo = addYears(application, -4) - 2;
  const hi = addYears(application, SEARCH_YEARS) + 3;
  const tl = timeline({ trips, records, lawful, lo, hi, application });
  const ctxs = {};
  for (const m of MODE_KEYS) {
    const grid = tl.make(m);
    ctxs[m] = { lo, grid, absP: prefixOf(grid, ABSENT), gapP: prefixOf(grid, GAP), befP: prefixOf(grid, BEFORE), lawful, pr };
  }
  const byMode = {};
  for (const m of MODE_KEYS) {
    const main = evaluate(application, ctxs[m]);
    // Earliest day all checks pass, stepping the application day forward with no further trips.
    const last = addYears(application, SEARCH_YEARS);
    let earliest = null;
    for (let a = application; a <= last; a++) {
      const e = a === application ? main : evaluate(a, ctxs[m]);
      if (e.overall === 'pass') { earliest = a; break; }
    }
    byMode[m] = { ...main, mode: m, earliest };
  }
  const chosen = byMode[mode];
  const other = byMode[MODE_KEYS.find(k => k !== mode)];
  const statusOf = r => [r.checks.lawful.status, r.checks.absences4.status, r.checks.pr.status, r.checks.absences90.status].join(',');
  const disagree = statusOf(byMode.between) !== statusOf(byMode.both) || byMode.between.earliest !== byMode.both.earliest;
  const w = chosen.windows;
  return {
    ...chosen, byMode, other, disagree, searchedTo: addYears(application, SEARCH_YEARS),
    gaps: gapRuns(ctxs[mode].grid, lo, Math.max(w.four.first, lawful), w.four.last),
    warnings: {
      overlaps: overlaps(trips),
      openTrips: trips.filter(t => t.ret === null).length,
      futureTrips: trips.filter(t => t.dep >= application).length,
      beforeLawful: trips.filter(t => (t.ret ?? Infinity) < lawful).length,
      straddlePr: trips.filter(t => t.dep < pr && (t.ret ?? Infinity) > pr).length,
      lawfulInside: lawful > w.four.first,
      csvLoaded: !!records,
    },
  };
}

/** A Country Days CSV for the worked examples: other-country rows between each departure and return, AU rows elsewhere, both on travel days. */
export function csvFromTrips({ first, last, trips, away = 'NZ' }) {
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

// The pass example is the AU guide's worked example (trips A to E), so its numbers match the guide.
export const EXAMPLE_PASS = Object.freeze({
  application: '2027-03-01', lawful: '2022-06-01', pr: '2026-01-15',
  trips: Object.freeze([['2023-12-15', '2024-01-12'], ['2024-04-01', '2024-05-06'], ['2025-08-05', '2025-09-02'], ['2026-04-12', '2026-04-30'], ['2026-10-03', '2026-10-24']]),
});
export const EXAMPLE_FAIL = Object.freeze({
  application: '2027-03-01', lawful: '2021-02-01', pr: '2023-01-10',
  trips: Object.freeze([['2023-07-10', '2023-08-02'], ['2024-12-15', '2025-01-10'], ['2026-04-01', '2026-06-20'], ['2026-11-01', '2026-11-21']]),
});
