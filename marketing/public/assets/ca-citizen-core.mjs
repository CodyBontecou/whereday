// Canadian citizenship physical presence (adult rule): 1,095 days in the 5 years before signing, 730 as a PR,
// half-day credit (max 365) for time in Canada before PR. Pure counting logic shared by the page and its tests.
// Sources: IRCC eligibility page; IRCC operational manual "Calculate physical presence".
// Dates are whole calendar days held as integers (days since 1970-01-01). No clock, network or page access here.
import { parseDay, formatDay } from './country-days-core.mjs';

export { parseDay, formatDay };

export const TOTAL_REQUIRED = 1095;
export const PR_REQUIRED = 730;
export const CREDIT_CAP = 365;
export const MAX_TRIPS = 1000;
const MS = 86400000;
const SEARCH_YEARS = 6; // how far past the entered signing date the earliest-date search looks

/** The same calendar date `years` years later (negative: earlier). A missing 29 February becomes 1 March. */
export function addYears(day, years) {
  const d = new Date(day * MS);
  return Date.UTC(d.getUTCFullYear() + years, d.getUTCMonth(), d.getUTCDate()) / MS;
}

/** The counting window for a signing date: the same calendar date 5 years earlier up to the day before signing. */
export function windowFor(sign) {
  const start = addYears(sign, -5), end = sign - 1;
  return { start, end, days: end - start + 1 };
}

/** A trip out of Canada. Returns { trip } or { error }. */
export function makeTrip(depText, retText) {
  const dep = parseDay(depText), ret = parseDay(retText);
  if (dep === null) return { error: 'Enter a valid departure date.' };
  if (ret === null) return { error: 'Enter a valid return date.' };
  if (ret < dep) return { error: 'The return date is before the departure date. Check the order of the dates.' };
  return { trip: { dep, ret } };
}

/** Absence days for a trip: the full days between departure and return. A same-day trip is 0. */
export const absenceDays = trip => Math.max(0, trip.ret - trip.dep - 1);

/** Parse CSV text with two columns, left and returned (YYYY-MM-DD). A header row is optional. */
export function parseTripsCSV(text) {
  const trips = [], rejected = [];
  String(text).replace(/^﻿/, '').split(/\r\n|\r|\n/).forEach((raw, i) => {
    const line = raw.trim();
    if (!line) return;
    const cells = line.split(/[,;\t]/).map(c => c.trim().replace(/^"|"$/g, ''));
    if (i === 0 && cells.length >= 2 && /^[a-z_ ]+$/i.test(cells[0]) && !/\d/.test(cells[0])) return; // header
    if (cells.length !== 2) { rejected.push({ line: i + 1, reason: 'Expected two columns: left,returned.', text: line.slice(0, 80) }); return; }
    const r = makeTrip(cells[0], cells[1]);
    if (r.error) rejected.push({ line: i + 1, reason: r.error, text: line.slice(0, 80) }); else trips.push(r.trip);
  });
  return { trips, rejected };
}

/** Pairs of trips whose absence days overlap (a departure on the day another trip returns is not an overlap). */
export function overlaps(trips) {
  const real = trips.filter(t => absenceDays(t) > 0).sort((a, b) => a.dep - b.dep || a.ret - b.ret);
  const out = [];
  for (let i = 0; i < real.length; i++) {
    for (let j = i + 1; j < real.length; j++) {
      if (real[j].dep >= real[i].ret - 1) break; // real[j]'s first absence day (dep+1) is after real[i]'s last (ret-1)
      out.push([real[i], real[j]]);
    }
  }
  return out;
}

function absentSet(trips) {
  const s = new Set();
  for (const t of trips) for (let d = t.dep + 1; d < t.ret; d++) s.add(d);
  return s;
}

/** Count the days for one signing date. `tr` is the temporary-resident start (or null). */
export function countFor({ sign, pr, tr = null, absent }) {
  const w = windowFor(sign);
  let prDays = 0, pre = 0, absPre = 0, absPr = 0;
  for (let d = w.start; d <= w.end; d++) {
    const away = absent.has(d);
    if (d >= pr) { if (away) absPr++; else prDays++; }
    else if (tr !== null && d >= tr) { if (away) absPre++; else pre++; }
  }
  const rawCredit = pre / 2;
  const credit = Math.min(rawCredit, CREDIT_CAP);
  const total = prDays + credit;
  return {
    window: w, prDays, preDays: pre, rawCredit, credit, capped: rawCredit > CREDIT_CAP, total, absPre, absPr,
    totalOk: total >= TOTAL_REQUIRED, prOk: prDays >= PR_REQUIRED,
    ok: total >= TOTAL_REQUIRED && prDays >= PR_REQUIRED,
    totalShort: Math.max(0, TOTAL_REQUIRED - total), prShort: Math.max(0, PR_REQUIRED - prDays),
  };
}

/** The first signing date from `from` (default: the day after PR) up to `to` where both tests are met, or null. */
export function earliestSigning({ pr, tr = null, trips, from = pr + 1, to }) {
  const absent = absentSet(trips);
  for (let s = from; s <= to; s++) if (countFor({ sign: s, pr, tr, absent }).ok) return s;
  return null;
}

/** Full analysis. Returns { error } for unusable input, else counts, per-trip rows, warnings and the earliest date. */
export function analyse({ sign, pr, tr = null, trips = [] }) {
  if (pr === null || pr === undefined) return { error: 'Enter the date you became a permanent resident.' };
  if (sign === null || sign === undefined) return { error: 'Enter the date you plan to sign the application.' };
  if (pr > sign) return { error: 'The date you became a permanent resident is after the signing date.' };
  const warnings = [];
  if (tr !== null && tr > pr) { warnings.push(`The temporary-resident start (${formatDay(tr)}) is after the PR date, so it was ignored.`); tr = null; }
  const absent = absentSet(trips);
  const c = countFor({ sign, pr, tr, absent });
  const w = c.window;
  const ov = overlaps(trips);
  if (ov.length) warnings.push(`${ov.length} pair${ov.length === 1 ? '' : 's'} of trips overlap (first: ${formatDay(ov[0][0].dep)} and ${formatDay(ov[0][1].dep)}). Each day is counted once. Check the dates.`);
  const rows = [...trips].sort((a, b) => a.dep - b.dep || a.ret - b.ret).map(t => {
    const total = absenceDays(t);
    let inWindow = 0, beforePr = 0;
    for (let d = Math.max(t.dep + 1, w.start); d <= Math.min(t.ret - 1, w.end); d++) { inWindow++; if (d < pr) beforePr++; }
    return { trip: t, absence: total, inWindow, inWindowBeforePr: beforePr, inWindowAsPr: inWindow - beforePr, outside: total - inWindow };
  });
  const outside = rows.filter(r => r.absence > 0 && r.outside > 0);
  if (outside.length) warnings.push(`${outside.length} trip${outside.length === 1 ? ' is' : 's are'} partly or wholly outside the 5-year window. Days outside it are ignored.`);
  const noTr = tr === null && w.start < pr;
  if (noTr) warnings.push(`No temporary-resident start date was entered, so days before ${formatDay(pr)} get no credit.`);
  const to = Math.max(sign, pr) + SEARCH_YEARS * 366;
  const earliest = earliestSigning({ pr, tr, trips, to });
  return { sign, pr, tr, ...c, rows, warnings, earliest, earliestAfterToday: earliest !== null && earliest > sign };
}

/** The guide's invented worked example. It is entered as 1 July 2026 so the window is 1 July 2021 to 30 June 2026. */
export const EXAMPLE = Object.freeze({
  sign: '2026-07-01', pr: '2023-03-01', tr: '2021-07-01',
  trips: Object.freeze([['2022-08-10', '2022-08-20'], ['2023-12-15', '2024-01-05'], ['2025-03-14', '2025-04-02'], ['2026-02-06', '2026-02-09']]),
});
