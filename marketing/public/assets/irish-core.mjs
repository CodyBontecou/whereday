// Irish citizenship by naturalisation (Irish Nationality and Citizenship Act 1956, ss.15, 15C, 16A):
// pure counting logic shared by the page and its tests. Sources are linked on the page.
// Dates are whole calendar days held as integers (days since 1970-01-01). No clock, network or page access here.
import { parseCountryDaysCSV, parseDay, formatDay, yearOf, MIN_YEAR, MAX_YEAR } from './country-days-core.mjs';
import { addYears } from './pr-core.mjs';

export { parseCountryDaysCSV, parseDay, formatDay, yearOf, addYears };

export const HOME = 'IE';
/** s.15C: absences totalling up to 70 days in the continuous year still count as residence. */
export const ABSENCE_LIMIT = 70;
/** s.15C: up to 30 more days can count in exceptional circumstances (the Minister decides; the tool does not predict it). */
export const EXTRA_LIMIT = 30;
/** The official guide: 1,825 or 1,826 days in all, including 365 or 366 days of continuous residence; so 1,460 in the 4-in-8 part. */
export const EARLIER_REQUIRED = 1460;
export const MAX_TRIPS = 2000;
export const MAX_PERIODS = 200;
export const SEARCH_YEARS = 5;

export const MODES = Object.freeze({
  between: 'Full days between departure and return (s.15C(5): a day does not include part of a day)',
  both: 'Stricter: departure and return dates also counted as days abroad',
});
export const MODE_KEYS = Object.freeze(['between', 'both']);

/** A trip outside Ireland. An empty return date means still away (flagged). Returns { trip } or { error }. */
export function makeTrip(depText, retText, note = '') {
  const dep = parseDay(depText);
  if (dep === null) return { error: 'Enter a valid departure date.' };
  const retEmpty = String(retText ?? '').trim() === '';
  const ret = retEmpty ? null : parseDay(retText);
  if (!retEmpty && ret === null) return { error: 'Enter a valid return date, or leave it empty if you are still away.' };
  if (ret !== null && ret < dep) return { error: 'The return date is before the departure date. Check the order of the dates.' };
  return { trip: { dep, ret, note: String(note ?? '').trim().slice(0, 200) } };
}

/** An excluded (non-reckonable, s.16A) period, first and last day inclusive. */
export function makePeriod(firstText, lastText, label = '') {
  const first = parseDay(firstText), last = parseDay(lastText);
  if (first === null) return { error: 'Enter a valid start date for the excluded period.' };
  if (last === null) return { error: 'Enter a valid end date for the excluded period.' };
  if (last < first) return { error: 'The end date is before the start date. Check the order of the dates.' };
  return { period: { first, last, label: String(label ?? '').trim().slice(0, 200) } };
}

/** Pairs of trips whose dates overlap. A departure on the day another trip returns is not an overlap. */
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

/** The continuous year and the 8 years before it, for an application day. Both end the day before what follows. */
export function windows(application) {
  const finalFirst = addYears(application, -1);
  return {
    final: { first: finalFirst, last: application - 1 },
    earlier: { first: addYears(finalFirst, -8), last: finalFirst - 1 },
  };
}

/** The days of a trip counted as abroad, as [first, last] (empty when first > last). `hi` closes an open trip. */
export function abroadRange(trip, mode, hi = Infinity) {
  const last = trip.ret === null ? hi : trip.ret;
  return mode === 'both' ? [trip.dep, last] : [trip.dep + 1, trip.ret === null ? hi : trip.ret - 1];
}
const overlap = ([a, b], first, last) => Math.max(0, Math.min(b, last) - Math.max(a, first) + 1);

function prefix(arr) {
  const p = new Int32Array(arr.length + 1);
  for (let i = 0; i < arr.length; i++) p[i + 1] = p[i] + arr[i];
  return p;
}
const countIn = (p, lo, a, b) => (a > b ? 0 : p[b - lo + 1] - p[a - lo]);

/** Evaluate one application day on prepared prefix sums. */
function evaluate(application, ctx) {
  const { lo, abroadP, exclP, reckP, start } = ctx;
  const w = windows(application);
  const finalLen = w.final.last - w.final.first + 1;
  const earlierLen = w.earlier.last - w.earlier.first + 1;
  const finalAbs = countIn(abroadP, lo, w.final.first, w.final.last);
  const finalExcl = countIn(exclP, lo, w.final.first, w.final.last);
  const finalBefore = Math.max(0, Math.min(finalLen, start - w.final.first));
  const earlierReck = countIn(reckP, lo, w.earlier.first, w.earlier.last);
  const earlierExcl = countIn(exclP, lo, w.earlier.first, w.earlier.last);
  const earlierAbs = countIn(abroadP, lo, w.earlier.first, w.earlier.last);
  const earlierBefore = Math.max(0, Math.min(earlierLen, start - w.earlier.first));
  const finalReck = Math.max(0, finalLen - finalBefore - finalExcl);
  const required = EARLIER_REQUIRED + finalLen;
  const total = earlierReck + finalReck;
  const continuous = finalBefore === 0 && finalExcl === 0;
  const absStatus = finalAbs <= ABSENCE_LIMIT ? 'pass' : finalAbs <= ABSENCE_LIMIT + EXTRA_LIMIT ? 'discretion' : 'fail';
  const checks = {
    year: { status: continuous ? 'pass' : 'fail', before: finalBefore, excluded: finalExcl, length: finalLen },
    absence: { status: absStatus, days: finalAbs, margin: ABSENCE_LIMIT - finalAbs, marginExtra: ABSENCE_LIMIT + EXTRA_LIMIT - finalAbs },
    earlier: { status: earlierReck >= EARLIER_REQUIRED ? 'pass' : 'fail', days: earlierReck, required: EARLIER_REQUIRED, margin: earlierReck - EARLIER_REQUIRED, excluded: earlierExcl, abroad: earlierAbs, before: earlierBefore, length: earlierLen },
    total: { status: total >= required ? 'pass' : 'fail', days: total, required, margin: total - required },
  };
  const all = Object.values(checks).map(c => c.status);
  const overall = all.includes('fail') ? 'fail' : all.includes('discretion') ? 'discretion' : 'pass';
  return { application, windows: w, checks, overall };
}

/**
 * Analyse trips for an application day. `start` is the first day of reckonable residence. Days before it and days in an
 * excluded period are never reckonable; days abroad in the 8 earlier years are subtracted too. Overlapping days are counted once.
 */
export function analyse({ application, start, excluded = [], trips = [], mode = 'between' }) {
  if (application === null || application === undefined) return { error: 'Enter the application date.' };
  if (start === null || start === undefined) return { error: 'Enter the date your reckonable residence began.' };
  const searchTo = addYears(application, SEARCH_YEARS);
  const lo = addYears(application, -9) - 1, hi = searchTo + 1;
  const n = hi - lo + 1;
  const fill = (arr, a, b) => { for (let d = Math.max(a, lo); d <= Math.min(b, hi); d++) arr[d - lo] = 1; };
  const excl = new Uint8Array(n);
  for (const p of excluded) fill(excl, p.first, p.last);
  const exclP = prefix(excl);

  const byMode = {};
  for (const m of MODE_KEYS) {
    const abroad = new Uint8Array(n);
    for (const t of trips) { const [a, b] = abroadRange(t, m, hi); fill(abroad, a, b); }
    const reck = new Uint8Array(n);
    for (let d = lo; d <= hi; d++) { const i = d - lo; reck[i] = d >= start && !excl[i] && !abroad[i] ? 1 : 0; }
    const ctx = { lo, abroadP: prefix(abroad), exclP, reckP: prefix(reck), start };
    const here = evaluate(application, ctx);
    let earliest = null;
    for (let d = application; d <= searchTo; d++) {
      const r = d === application ? here : evaluate(d, ctx);
      if (r.overall === 'pass') { earliest = d; break; }
    }
    byMode[m] = { ...here, earliest };
  }
  const main = byMode[mode] ?? byMode.between;
  const other = mode === 'both' ? 'between' : 'both';
  const w = main.windows;

  const rows = trips.map(t => {
    const row = { trip: t, flags: [] };
    for (const m of MODE_KEYS) {
      const r = abroadRange(t, m, hi);
      row[m] = { final: overlap(r, w.final.first, w.final.last), earlier: overlap(r, w.earlier.first, w.earlier.last) };
    }
    if (t.ret === null) row.flags.push('no return date: counted as still away');
    if (t.note && /^\(check\)/.test(t.note)) row.flags.push('boundary day has no record in the CSV');
    return row;
  });
  const ov = overlaps(trips);
  for (const [a, b] of ov) for (const row of rows) if (row.trip === a || row.trip === b) { if (!row.flags.includes('overlaps another trip')) row.flags.push('overlaps another trip'); }
  const clipped = rows.filter(r => {
    const [a, b] = abroadRange(r.trip, 'both', hi);
    return (a < w.final.first && b >= w.final.first) || (a < w.earlier.first && b >= w.earlier.first);
  });
  for (const r of clipped) r.flags.push('crosses a window boundary: only the days inside are counted');
  const periodOverlaps = [];
  const sp = [...excluded].sort((a, b) => a.first - b.first);
  for (let i = 1; i < sp.length; i++) if (sp[i].first <= Math.max(...sp.slice(0, i).map(p => p.last))) periodOverlaps.push([sp[i - 1], sp[i]]);

  return {
    mode, other, byMode, windows: w, checks: main.checks, overall: main.overall, earliest: main.earliest, searchedTo: searchTo,
    disagree: byMode.between.overall !== byMode.both.overall || byMode.between.earliest !== byMode.both.earliest,
    rows,
    warnings: {
      overlaps: ov, openTrips: trips.filter(t => t.ret === null).length, periodOverlaps,
      startAfterWindow: start > w.final.first, startAfterApplication: start >= application,
      excludedInFinal: main.checks.year.excluded,
    },
  };
}

// ---- Reading trips from pasted text ------------------------------------------------------------------

/** ISO YYYY-MM-DD, or day-first D/M/YYYY, D.M.YYYY and D-M-YYYY (Irish order). Returns a day number or null. */
export function parseTripDate(text) {
  const t = String(text ?? '').trim();
  const iso = parseDay(t);
  if (iso !== null) return iso;
  const m = /^(\d{1,2})[/.-](\d{1,2})[/.-](\d{4})$/.exec(t);
  if (!m) return null;
  const [d, mo, y] = [Number(m[1]), Number(m[2]), Number(m[3])];
  if (y < MIN_YEAR || y > MAX_YEAR) return null;
  const time = Date.UTC(y, mo - 1, d), date = new Date(time);
  if (date.getUTCFullYear() !== y || date.getUTCMonth() !== mo - 1 || date.getUTCDate() !== d) return null;
  return time / 86400000;
}

/**
 * Turn Country Days rows into trips: consecutive dates with a non-IE row and no IE row are one trip. The trip's
 * departure is the day before the run and its return the day after, so the full days abroad equal the run length.
 */
export function tripsFromCountryDays(records, home = HOME) {
  const days = new Map();
  for (const r of records) {
    const e = days.get(r.day) ?? { home: false, other: false };
    if (r.country === home) e.home = true; else e.other = true;
    days.set(r.day, e);
  }
  const away = [...days].filter(([, e]) => e.other && !e.home).map(([d]) => d).sort((a, b) => a - b);
  const lastDay = days.size ? Math.max(...days.keys()) : null;
  const trips = [], notes = [];
  for (let i = 0; i < away.length;) {
    let j = i;
    while (j + 1 < away.length && away[j + 1] === away[j] + 1) j++;
    const a = away[i], b = away[j];
    const open = b === lastDay;
    const flags = [];
    if (!days.has(a - 1)) flags.push('no record the day before');
    if (!open && !days.has(b + 1)) flags.push('no record the day after');
    const trip = { dep: a - 1, ret: open ? null : b + 1, note: flags.length ? `(check) ${flags.join('; ')}` : 'from Country Days CSV' };
    trips.push(trip);
    if (flags.length) notes.push(`${formatDay(a)} to ${formatDay(b)}: ${flags.join('; ')}`);
    i = j + 1;
  }
  return { trips, notes };
}

/**
 * Read pasted text: either a Whereday Country Days CSV (country_code and local_date columns) or one trip per line as
 * "departure, return" (return may be empty). Every line is a trip, a note or a rejected row; none is dropped silently.
 */
export function parseTripText(text) {
  if (typeof text !== 'string') throw new Error('The text could not be read.');
  const lines = text.replace(/^﻿/, '').split(/\r\n|\n|\r/);
  const first = lines.find(l => l.trim() !== '') ?? '';
  const head = first.toLowerCase();
  if (head.includes('country_code') && head.includes('local_date')) {
    const p = parseCountryDaysCSV(text);
    const t = tripsFromCountryDays(p.records);
    return { kind: 'country-days', trips: t.trips, notes: t.notes, rejected: p.rejected, rows: p.records.length };
  }
  const trips = [], rejected = [], notes = [];
  let seenData = false;
  lines.forEach((line, i) => {
    if (line.trim() === '') return;
    const f = line.split(/[,;\t]/).map(s => s.trim());
    const dep = parseTripDate(f[0]);
    if (dep === null) {
      if (!seenData && /[a-z]/i.test(f[0])) { seenData = true; return; } // header line
      seenData = true;
      rejected.push({ row: i + 1, reason: `“${f[0].slice(0, 20)}” is not a valid departure date (use YYYY-MM-DD or DD/MM/YYYY)`, text: line.slice(0, 120) });
      return;
    }
    seenData = true;
    const retText = f[1] ?? '';
    const ret = retText === '' ? null : parseTripDate(retText);
    if (retText !== '' && ret === null) { rejected.push({ row: i + 1, reason: `“${retText.slice(0, 20)}” is not a valid return date`, text: line.slice(0, 120) }); return; }
    if (ret !== null && ret < dep) { rejected.push({ row: i + 1, reason: 'the return date is before the departure date', text: line.slice(0, 120) }); return; }
    if (ret === null) notes.push(`Line ${i + 1}: no return date, counted as still away.`);
    trips.push({ dep, ret, note: (f[2] ?? '').slice(0, 200) });
  });
  return { kind: 'trips', trips, notes, rejected, rows: trips.length };
}

// ---- The invented example, the same as the guide's -------------------------------------------------------

export const EXAMPLE = Object.freeze({
  application: '2026-06-01',
  start: '2018-09-01',
  excluded: Object.freeze([Object.freeze(['2018-09-01', '2020-08-31', 'Student permission (invented)'])]),
  trips: Object.freeze([
    ['2025-07-12', '2025-07-26', 'Trip A'],
    ['2025-12-20', '2026-01-06', 'Trip B'],
    ['2026-03-09', '2026-03-22', 'Trip C'],
    ['2026-05-02', '2026-05-05', 'Trip D'],
  ]),
});

/** Country Days CSV text for the example's final year, with the departure and return days carrying both countries. */
export function exampleCountryDaysCSV() {
  const rows = ['country_code,local_date'];
  const [a, b] = [parseDay('2025-06-01'), parseDay('2026-05-31')];
  const t = EXAMPLE.trips.map(([d, r]) => [parseDay(d), parseDay(r)]);
  for (let d = a; d <= b; d++) {
    const trip = t.find(([x, y]) => d >= x && d <= y);
    if (!trip) rows.push(`IE,${formatDay(d)}`);
    else if (d === trip[0] || d === trip[1]) rows.push(`IE,${formatDay(d)}`, `FR,${formatDay(d)}`);
    else rows.push(`FR,${formatDay(d)}`);
  }
  return rows.join('\n') + '\n';
}
