// UK Statutory Residence Test, day-based parts: pure counting logic shared by the page and its tests.
// Sources: Finance Act 2013, Sch. 45 paras 22, 23, 37, 38; HMRC RDR3 sections 2 to 4.
// Nothing here reads the clock, the network or the page.
import { parseCountryDaysCSV, makeStay, buildIndex, parseDay, formatDay, yearOf } from './country-days-core.mjs';

export { parseCountryDaysCSV, makeStay, buildIndex, parseDay, formatDay, yearOf };

export const UK = 'GB';
export const NONE = 'NONE'; // a hand-picked "in transit / none" end of day
export const EXCEPTIONAL_CAP = 60;
export const DEEMING_FREE_DAYS = 30;
export const UK_TEST_1 = 183;
export const OVERSEAS_1_BELOW = 16;
export const OVERSEAS_2_BELOW = 46;
export const TIE_90_MORE_THAN = 90;
// Day bands (lowest day count in the band, ties needed). RDR3 section 4.
export const TABLE_A = Object.freeze([[16, 4], [46, 3], [91, 2], [121, 1]]);
export const TABLE_B = Object.freeze([[46, 4], [91, 3], [121, 2]]);

/** Tax year starting in calendar year `start`: 6 April `start` to 5 April `start + 1`. */
export const taxYearFirst = start => parseDay(`${start}-04-06`);
export const taxYearLast = start => parseDay(`${start + 1}-04-05`);
export const taxYearOf = day => (day >= taxYearFirst(yearOf(day)) ? yearOf(day) : yearOf(day) - 1);
export const taxYearLabel = start => `${start}–${String((start + 1) % 100).padStart(2, '0')}`;

/** Countries per date (every country, not only GB): Map day → sorted array. */
export function countriesByDay(index) {
  const days = new Map();
  for (const [country, dates] of index) for (const day of dates.keys()) {
    if (!days.has(day)) days.set(day, []);
    days.get(day).push(country);
  }
  for (const list of days.values()) list.sort();
  return days;
}

/**
 * End-of-day country for every date in the data.
 * One country: that country. Two or more: the one that also appears on the next date, if exactly one does.
 * Otherwise unresolved, unless `picks` (day → country code or NONE) names an answer for that date.
 * Returns Map day → { day, countries, eod (code or null), how: single | inferred | manual | unresolved }.
 */
export function resolveDays(index, picks = new Map()) {
  const byDay = countriesByDay(index);
  const out = new Map();
  for (const day of [...byDay.keys()].sort((a, b) => a - b)) {
    const countries = byDay.get(day);
    if (countries.length === 1) { out.set(day, { day, countries, eod: countries[0], how: 'single' }); continue; }
    const next = byDay.get(day + 1) ?? [];
    const matches = countries.filter(c => next.includes(c));
    if (matches.length === 1) { out.set(day, { day, countries, eod: matches[0], how: 'inferred' }); continue; }
    const pick = picks.get(day);
    if (pick === NONE) out.set(day, { day, countries, eod: null, how: 'manual' });
    else if (pick && countries.includes(pick)) out.set(day, { day, countries, eod: pick, how: 'manual' });
    else out.set(day, { day, countries, eod: null, how: 'unresolved' });
  }
  return out;
}

/**
 * UK midnight days for one tax year.
 * marks: Map day → 'transit' | 'exceptional'. Marks only apply to dates whose end-of-day country is GB.
 * Exceptional days are excluded counting forward, up to 60 a tax year; later ones count again.
 */
export function ukYear(resolved, start, marks = new Map()) {
  const first = taxYearFirst(start), last = taxYearLast(start);
  const stats = { single: 0, inferred: 0, manual: 0, unresolved: 0, total: 0 };
  const eodCounts = {};
  const r = { year: start, first, last, gbEod: 0, transit: 0, exceptionalMarked: 0, exceptionalExcluded: 0, exceptionalCounted: 0,
    midnight: 0, qualifying: 0, unresolvedUK: 0, fromSingle: 0, fromInferred: 0, fromManual: 0, ignoredMarks: 0, midnightDays: [], qualifyingDays: [], unresolvedDays: [] };
  const days = [...resolved.keys()].filter(d => d >= first && d <= last).sort((a, b) => a - b);
  for (const day of days) {
    const row = resolved.get(day);
    stats[row.how]++; stats.total++;
    if (row.how === 'unresolved') {
      r.unresolvedDays.push(day);
      if (row.countries.includes(UK)) r.unresolvedUK++;
      continue;
    }
    if (row.eod === UK) {
      r.gbEod++;
      const mark = marks.get(day);
      if (mark === 'transit') { r.transit++; continue; }
      if (mark === 'exceptional') {
        r.exceptionalMarked++;
        if (r.exceptionalExcluded < EXCEPTIONAL_CAP) { r.exceptionalExcluded++; continue; }
        r.exceptionalCounted++;
      }
      r.midnight++; r.midnightDays.push(day);
      if (row.how === 'single') r.fromSingle++; else if (row.how === 'inferred') r.fromInferred++; else r.fromManual++;
    } else if (row.countries.includes(UK)) {
      r.qualifying++; r.qualifyingDays.push(day);
    }
    if (row.eod && row.eod !== UK) eodCounts[row.eod] = (eodCounts[row.eod] ?? 0) + 1;
  }
  for (const [day, mark] of marks) if (day >= first && day <= last && !(resolved.get(day)?.eod === UK)) r.ignoredMarks++;
  eodCounts[UK] = r.midnight;
  return { ...r, stats, eodCounts };
}

/** Para 38: the UK has the most end-of-day dates, and a tie for the most counts. Needs at least one UK day. */
export function countryTie(eodCounts) {
  const uk = eodCounts[UK] ?? 0;
  const others = Object.entries(eodCounts).filter(([c]) => c !== UK);
  const top = others.reduce((m, [, n]) => Math.max(m, n), 0);
  return { met: uk > 0 && uk >= top, uk, top, draw: uk > 0 && uk === top && others.some(([, n]) => n === top) };
}

/** Para 37: more than 90 UK midnight days in either of the two previous tax years. Midnight days only; deemed days never count. */
export const ninetyDayTie = (prev1, prev2) => prev1 > TIE_90_MORE_THAN || prev2 > TIE_90_MORE_THAN;

/** Para 23: qualifying days after the 30th are added, only if resident in 1+ of the previous 3 years and at least 3 ties. */
export function deeming(qualifying, residentPrev, ties) {
  const extra = Math.max(0, qualifying - DEEMING_FREE_DAYS);
  const applies = residentPrev && ties >= 3 && extra > 0;
  return { qualifying, extra, applies, added: applies ? extra : 0, reasonNot: applies ? '' : (extra === 0 ? 'there are not more than 30 qualifying days' : (!residentPrev ? 'you were not UK resident in any of the previous 3 tax years' : 'you have fewer than 3 ties')) };
}

/** Ties needed for a day count, or null when a day count settles it outright (below the table, or 183+). */
export function tiesNeeded(residentPrev, days) {
  if (days >= UK_TEST_1) return null;
  const table = residentPrev ? TABLE_A : TABLE_B;
  let needed = null;
  for (const [from, ties] of table) if (days >= from) needed = ties;
  return needed;
}

/** Days you can still add before the day count reaches the next band's first day; null at 183 or more. */
export function daysBeforeNextBand(residentPrev, days) {
  const edges = [...(residentPrev ? TABLE_A : TABLE_B).map(([from]) => from), UK_TEST_1].filter(from => from > days);
  if (!edges.length) return null;
  return { next: edges[0], left: edges[0] - 1 - days };
}

/**
 * Full day-based result.
 * input: { resolved, year, marks, residentPrev, family, accommodation, work, typedPrev: {year: number}, today, dataFirst, dataLast }
 */
export function evaluate(input) {
  const { resolved, year, marks = new Map(), residentPrev = false, typedPrev = {}, today = null } = input;
  const cur = ukYear(resolved, year, marks);
  const days = [...resolved.keys()];
  const dataFirst = days.length ? Math.min(...days) : null, dataLast = days.length ? Math.max(...days) : null;
  const prev = [year - 1, year - 2].map(y => {
    const c = ukYear(resolved, y, marks);
    const covered = dataFirst !== null && dataFirst <= c.first && dataLast >= c.last;
    const typed = typedPrev[y];
    const typedUsed = typed !== undefined && typed !== null && typed !== '';
    return { year: y, covered, typed: typedUsed ? typed : null, fromData: c.midnight, count: typedUsed ? typed : c.midnight, source: typedUsed ? 'typed' : 'data', unresolvedUK: c.unresolvedUK };
  });
  const tie90 = ninetyDayTie(prev[0].count, prev[1].count);
  const ctie = countryTie(cur.eodCounts);
  const tieList = [
    { key: 'ninety', label: '90-day tie', have: tie90, applies: true, computed: true },
    { key: 'country', label: 'Country tie', have: residentPrev && ctie.met, applies: residentPrev, computed: true },
    { key: 'family', label: 'Family tie', have: !!input.family, applies: true, computed: false },
    { key: 'accommodation', label: 'Accommodation tie', have: !!input.accommodation, applies: true, computed: false },
    { key: 'work', label: 'Work tie', have: !!input.work, applies: true, computed: false },
  ];
  const ties = tieList.filter(t => t.applies && t.have).length;
  const deem = deeming(cur.qualifying, residentPrev, ties);
  const total = cur.midnight + deem.added;
  const inProgress = today !== null && today <= cur.last;
  const overseas1 = { applies: residentPrev, met: residentPrev && total < OVERSEAS_1_BELOW };
  const overseas2 = { applies: !residentPrev, met: !residentPrev && total < OVERSEAS_2_BELOW };
  const uk1 = total >= UK_TEST_1;
  const needed = tiesNeeded(residentPrev, total);
  const band = daysBeforeNextBand(residentPrev, total);
  let outcome, text;
  const at = `${total} ${total === 1 ? 'day' : 'days'}`;
  if (overseas1.met || overseas2.met) {
    outcome = 'overseas';
    text = `the automatic overseas test ${overseas1.met ? '1' : '2'} is met (${at} is fewer than ${overseas1.met ? OVERSEAS_1_BELOW : OVERSEAS_2_BELOW}), which points to non-residence`;
  } else if (uk1) {
    outcome = 'uk1';
    text = `the automatic UK test 1 is met (${at} is 183 or more), which points to UK residence`;
  } else if (ties >= needed) {
    outcome = 'ties-met';
    text = `the sufficient ties test is met (${at} needs ${needed} ${needed === 1 ? 'tie' : 'ties'} and you have ${ties}), which points to UK residence`;
  } else {
    outcome = 'ties-not-met';
    text = `the sufficient ties test is not met (${at} needs ${needed} ${needed === 1 ? 'tie' : 'ties'} and you have ${ties}), which points to non-residence`;
  }
  return { year, label: taxYearLabel(year), cur, prev, tie90, countryTie: ctie, tieList, ties, deeming: deem, midnight: cur.midnight, total,
    inProgress, overseas1, overseas2, uk1, table: residentPrev ? 'A' : 'B', needed, band, outcome, text, dataFirst, dataLast };
}

/** Plain-language summary for the copy button. */
export function summaryText(r, ctx = {}) {
  const L = [];
  L.push(`UK statutory residence test, day-based parts: tax year ${r.label} (${formatDay(r.cur.first)} to ${formatDay(r.cur.last)})`);
  L.push(`On these inputs the day tests point to this: ${r.text}.`);
  L.push(`UK midnight days: ${r.midnight} (${r.cur.fromSingle} from dates with one country, ${r.cur.fromInferred} inferred, ${r.cur.fromManual} picked by hand).`);
  if (r.cur.unresolvedDays.length) L.push(`Unresolved dates in this tax year: ${r.cur.unresolvedDays.length}, not counted until you pick an end-of-day country.`);
  L.push(`Excluded: ${r.cur.transit} transit, ${r.cur.exceptionalExcluded} exceptional circumstances (cap ${EXCEPTIONAL_CAP}).`);
  L.push(`Qualifying days: ${r.cur.qualifying}. Deeming rule: ${r.deeming.applies ? `applies, ${r.deeming.added} added` : `not applied (${r.deeming.reasonNot})`}. Total days used: ${r.total}.`);
  L.push(`UK resident in one or more of the previous 3 tax years: ${ctx.residentPrev ? 'yes' : 'no'}. Ties: ${r.ties} (${r.tieList.filter(t => t.applies && t.have).map(t => t.label).join(', ') || 'none'}). Table ${r.table}: ${r.needed === null ? 'not used at this day count' : `${r.needed} needed`}.`);
  for (const p of r.prev) L.push(`UK midnight days in ${taxYearLabel(p.year)}: ${p.count} (${p.source === 'typed' ? 'typed' : 'from your dates'}${p.covered || p.source === 'typed' ? '' : ', file does not cover this year'}).`);
  if (r.band) L.push(`Days left before the next band (${r.band.next} days): ${r.band.left}.`);
  L.push('Not calculated: overseas test 3, UK tests 2 and 3, split year, temporary non-residence, treaties. A count, not tax advice.');
  return L.join('\n');
}

// ---- Invented examples. Each is mirrored in the worked-examples table on the page. ----
const stay = (country, first, last) => ({ country, first, last });
export const LEAVER_EXAMPLE = Object.freeze({
  id: 'leaver', year: 2025, residentPrev: true, family: false, accommodation: true, work: false, picks: Object.freeze({}),
  stays: Object.freeze([
    stay('GB', '2024-04-06', '2025-07-19'), stay('ES', '2025-07-19', '2025-10-10'), stay('GB', '2025-10-10', '2025-10-16'),
    stay('ES', '2025-10-16', '2025-12-20'), stay('GB', '2025-12-20', '2025-12-28'), stay('ES', '2025-12-28', '2026-04-05'),
  ]),
});
export const ARRIVER_EXAMPLE = Object.freeze({
  id: 'arriver', year: 2025, residentPrev: false, family: true, accommodation: true, work: false, picks: Object.freeze({ '2026-02-14': 'GB' }),
  stays: Object.freeze([
    stay('FR', '2025-04-06', '2025-12-15'), stay('GB', '2025-12-15', '2026-02-14'), stay('FR', '2026-02-14', '2026-02-14'),
    stay('GB', '2026-02-18', '2026-03-30'), stay('FR', '2026-03-30', '2026-04-05'),
  ]),
});
export const EXAMPLES = Object.freeze({ leaver: LEAVER_EXAMPLE, arriver: ARRIVER_EXAMPLE });

export function exampleIndex(example) {
  return buildIndex([], example.stays.map(s => makeStay(s.country, s.first, s.last).stay));
}
export const examplePicks = example => new Map(Object.entries(example.picks).map(([d, c]) => [parseDay(d), c]));
export function evaluateExample(example, today = parseDay('2026-11-29')) {
  return evaluate({ resolved: resolveDays(exampleIndex(example), examplePicks(example)), year: example.year, residentPrev: example.residentPrev,
    family: example.family, accommodation: example.accommodation, work: example.work, today });
}
/** The text of the sample CSV for an example, as the Whereday Country Days export would list it. */
export function exampleCSV(example) {
  const rows = [];
  for (const [country, days] of exampleIndex(example)) for (const day of days.keys()) rows.push([day, country]);
  rows.sort((a, b) => a[0] - b[0] || (a[1] < b[1] ? -1 : 1));
  return 'country_code,local_date,source\n' + rows.map(([d, c]) => `${c},${formatDay(d)},synthetic`).join('\n') + '\n';
}
