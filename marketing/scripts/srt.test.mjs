import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { test } from 'node:test';
import {
  parseCountryDaysCSV, makeStay, buildIndex, parseDay, resolveDays, ukYear, countryTie, ninetyDayTie, deeming, tiesNeeded, daysBeforeNextBand, evaluate,
  taxYearOf, taxYearFirst, taxYearLast, NONE, LEAVER_EXAMPLE, ARRIVER_EXAMPLE, evaluateExample, exampleCSV, summaryText,
} from '../public/assets/srt-core.mjs';

const read = path => readFile(new URL(path, import.meta.url), 'utf8');
const page = await read('../content/statutory-residence-test-calculator.html');
const D = parseDay;
const TODAY = D('2026-11-29');
const stays = list => buildIndex([], list.map(([c, a, b]) => makeStay(c, a, b).stay));
const csv = rows => parseCountryDaysCSV('country_code,local_date\n' + rows.map(r => r.join(',')).join('\n') + '\n');
const resolve = (list, picks) => resolveDays(stays(list), picks);

test('tax year boundary: 5 April is the old year, 6 April the new', () => {
  assert.equal(taxYearOf(D('2026-04-05')), 2025);
  assert.equal(taxYearOf(D('2026-04-06')), 2026);
  const r = resolve([['GB', '2026-04-04', '2026-04-07']]);
  assert.equal(ukYear(r, 2025).midnight, 2);
  assert.equal(ukYear(r, 2026).midnight, 2);
  assert.equal(taxYearLast(2025) + 1, taxYearFirst(2026));
});

test('a travel day is inferred from the next date', () => {
  const r = resolve([['FR', '2025-05-01', '2025-05-03'], ['GB', '2025-05-03', '2025-05-05']]);
  assert.deepEqual([r.get(D('2025-05-03')).eod, r.get(D('2025-05-03')).how], ['GB', 'inferred']);
  assert.equal(r.get(D('2025-05-02')).how, 'single');
  const back = resolve([['GB', '2025-05-01', '2025-05-03'], ['FR', '2025-05-03', '2025-05-05']]);
  assert.equal(back.get(D('2025-05-03')).eod, 'FR');
  const y = ukYear(back, 2025);
  assert.equal(y.midnight, 2);
  assert.equal(y.qualifying, 1);
});

test('unresolved dates are not counted until picked, and picks are counted as manual', () => {
  const list = [['GB', '2025-05-01', '2025-05-02'], ['FR', '2025-05-02', '2025-05-02'], ['GB', '2025-05-05', '2025-05-06']];
  const r = resolve(list);
  assert.equal(r.get(D('2025-05-02')).how, 'unresolved');
  const y = ukYear(r, 2025);
  assert.equal(y.midnight, 3); // 1 May, 5 May, 6 May
  assert.equal(y.stats.unresolved, 1);
  assert.equal(y.unresolvedUK, 1);
  assert.equal(y.qualifying, 0);
  const picked = ukYear(resolve(list, new Map([[D('2025-05-02'), 'GB']])), 2025);
  assert.equal(picked.midnight, 4);
  assert.equal(picked.fromManual, 1);
  const none = resolve(list, new Map([[D('2025-05-02'), NONE]]));
  assert.equal(none.get(D('2025-05-02')).eod, null);
  assert.equal(ukYear(none, 2025).qualifying, 1);
  // several matches also stay unresolved
  const both = resolve([['GB', '2025-05-01', '2025-05-02'], ['FR', '2025-05-01', '2025-05-02']]);
  assert.equal(both.get(D('2025-05-01')).how, 'unresolved');
});

test('transit days are excluded; marks on non-UK dates are ignored', () => {
  const r = resolve([['GB', '2025-05-01', '2025-05-10'], ['FR', '2025-05-11', '2025-05-12']]);
  const marks = new Map([[D('2025-05-03'), 'transit'], [D('2025-05-11'), 'transit']]);
  const y = ukYear(r, 2025, marks);
  assert.equal(y.midnight, 9);
  assert.equal(y.transit, 1);
  assert.equal(y.ignoredMarks, 1);
});

test('exceptional days are capped at 60 counting forward; later ones count again', () => {
  const r = resolve([['GB', '2025-06-01', '2025-09-30']]); // 122 days
  const marks = new Map();
  for (let d = D('2025-06-01'); d < D('2025-06-01') + 65; d++) marks.set(d, 'exceptional');
  const y = ukYear(r, 2025, marks);
  assert.equal(y.exceptionalExcluded, 60);
  assert.equal(y.exceptionalCounted, 5);
  assert.equal(y.midnight, 122 - 60);
  assert.ok(!y.midnightDays.includes(D('2025-06-01')));
  assert.ok(y.midnightDays.includes(D('2025-07-31'))); // the 61st marked day counts
  assert.ok(!y.midnightDays.includes(D('2025-07-30'))); // the 60th is still excluded
});

test('deeming adds qualifying days after the 30th, only when resident before and 3+ ties', () => {
  assert.deepEqual({ ...deeming(40, true, 3) }, { qualifying: 40, extra: 10, applies: true, added: 10, reasonNot: '' });
  assert.equal(deeming(30, true, 5).applies, false);
  assert.equal(deeming(31, true, 5).added, 1);
  assert.equal(deeming(40, true, 2).added, 0);
  assert.equal(deeming(40, false, 4).added, 0);
  // end to end: 100 midnight + 40 qualifying, resident before, ties ticked
  const list = [['GB', '2025-04-06', '2025-07-14']]; // 100 days
  for (let i = 0; i < 40; i++) {
    const day = D('2025-08-01') + i * 2;
    list.push(['GB', new Date(day * 86400000).toISOString().slice(0, 10), new Date(day * 86400000).toISOString().slice(0, 10)]);
    list.push(['FR', new Date(day * 86400000).toISOString().slice(0, 10), new Date((day + 1) * 86400000).toISOString().slice(0, 10)]);
  }
  const resolved = resolve(list);
  const base = { resolved, year: 2025, residentPrev: true, family: true, accommodation: true, work: true, today: TODAY };
  const withTies = evaluate(base);
  assert.equal(withTies.midnight, 100);
  assert.equal(withTies.cur.qualifying, 40);
  assert.equal(withTies.total, 110);
  assert.equal(evaluate({ ...base, work: false, accommodation: false, family: false }).total, 100);
});

test('deemed days do not count for the 90-day tie', () => {
  assert.equal(ninetyDayTie(90, 90), false);
  assert.equal(ninetyDayTie(91, 0), true);
  assert.equal(ninetyDayTie(0, 91), true);
  // Previous year: 85 midnight days plus 40 qualifying days would be 95 if deemed.
  const list = [['GB', '2024-04-06', '2024-06-29']]; // 85 days
  for (let i = 0; i < 40; i++) {
    const t = new Date((D('2024-08-01') + i * 2) * 86400000).toISOString().slice(0, 10);
    const n = new Date((D('2024-08-01') + i * 2 + 1) * 86400000).toISOString().slice(0, 10);
    list.push(['GB', t, t], ['FR', t, n]);
  }
  const r = evaluate({ resolved: resolve(list), year: 2025, residentPrev: true, family: true, accommodation: true, work: true, today: TODAY });
  assert.equal(r.prev[0].count, 85);
  assert.equal(r.tie90, false);
  // a typed number replaces the counted one
  assert.equal(evaluate({ resolved: resolve(list), year: 2025, typedPrev: { 2024: 120 }, today: TODAY }).tie90, true);
});

test('country tie: a draw counts, a smaller UK count does not, zero UK days never does', () => {
  assert.equal(countryTie({ GB: 100, FR: 100, ES: 50 }).met, true);
  assert.equal(countryTie({ GB: 100, FR: 100 }).draw, true);
  assert.equal(countryTie({ GB: 99, FR: 100 }).met, false);
  assert.equal(countryTie({ GB: 101, FR: 100 }).draw, false);
  assert.equal(countryTie({ GB: 0 }).met, false);
  // from data: 6 April to 5 October is 183 days; split evenly gives a draw
  const r = resolve([['GB', '2025-04-06', '2025-07-04'], ['FR', '2025-07-05', '2025-10-01']]);
  const y = ukYear(r, 2025);
  assert.equal(y.eodCounts.GB, 90); assert.equal(y.eodCounts.FR, 89);
  const draw = resolve([['GB', '2025-04-06', '2025-07-04'], ['FR', '2025-07-05', '2025-10-02']]);
  assert.equal(countryTie(ukYear(draw, 2025).eodCounts).draw, true);
});

test('Table A band edges', () => {
  const edges = [[15, null], [16, 4], [45, 4], [46, 3], [90, 3], [91, 2], [120, 2], [121, 1], [182, 1], [183, null]];
  for (const [days, ties] of edges) assert.equal(tiesNeeded(true, days), ties, `A ${days}`);
});

test('Table B band edges', () => {
  const edges = [[45, null], [46, 4], [90, 4], [91, 3], [120, 3], [121, 2], [182, 2], [183, null]];
  for (const [days, ties] of edges) assert.equal(tiesNeeded(false, days), ties, `B ${days}`);
});

test('days left before the next band', () => {
  assert.deepEqual(daysBeforeNextBand(true, 118), { next: 121, left: 2 });
  assert.deepEqual(daysBeforeNextBand(true, 120), { next: 121, left: 0 });
  assert.deepEqual(daysBeforeNextBand(true, 5), { next: 16, left: 10 });
  assert.deepEqual(daysBeforeNextBand(false, 5), { next: 46, left: 40 });
  assert.deepEqual(daysBeforeNextBand(false, 182), { next: 183, left: 0 });
  assert.equal(daysBeforeNextBand(true, 183), null);
});

test('overseas tests and UK test 1 follow the day count at the edges', () => {
  const run = (days, residentPrev) => evaluate({ resolved: resolve([['GB', '2025-04-06', new Date((D('2025-04-06') + days - 1) * 86400000).toISOString().slice(0, 10)]]), year: 2025, residentPrev, today: TODAY });
  assert.equal(run(15, true).outcome, 'overseas');
  assert.equal(run(16, true).outcome, 'ties-not-met');
  assert.equal(run(45, false).outcome, 'overseas');
  assert.equal(run(46, false).outcome, 'ties-not-met');
  assert.equal(run(182, true).outcome, 'ties-met');
  assert.equal(run(183, false).outcome, 'uk1');
  assert.equal(run(182, false).outcome, 'ties-not-met'); // needs 2 ties, has the 0 ticked ones
});

test('CSV: bad rows are listed with line numbers and repeated dates count once', () => {
  const parsed = csv([['GB', '2025-05-01'], ['gb', '2025-05-01'], ['XX', '2025-05-02'], ['GB', '2025-02-30']]);
  assert.deepEqual(parsed.rejected.map(r => r.row), [4, 5]);
  assert.equal(ukYear(resolveDays(buildIndex(parsed.records)), 2025).midnight, 1);
});

test('the sample CSVs equal the examples', async () => {
  assert.equal(await read('../public/samples/synthetic-srt-leaver.csv'), exampleCSV(LEAVER_EXAMPLE));
  assert.equal(await read('../public/samples/synthetic-srt-arriver.csv'), exampleCSV(ARRIVER_EXAMPLE));
});

function outputFor(example) {
  const r = evaluateExample(example);
  return {
    midnight: r.midnight, inferred: r.cur.fromInferred, manual: r.cur.fromManual, qualifying: r.cur.qualifying, added: r.deeming.added, total: r.total,
    prev1: r.prev[0].count, prev2: r.prev[1].count, ties: r.ties, needed: r.needed, left: r.band.left, outcome: r.outcome,
  };
}

test('both worked examples on the page match the calculator', () => {
  for (const example of [LEAVER_EXAMPLE, ARRIVER_EXAMPLE]) {
    const table = page.match(new RegExp(`<table data-example="${example.id}">[\\s\\S]*?</table>`))?.[0];
    assert.ok(table, example.id);
    const shown = Object.fromEntries([...table.matchAll(/<tr data-key="(\w+)" data-value="([^"]+)">/g)].map(([, k, v]) => [k, v]));
    const actual = outputFor(example);
    assert.deepEqual(Object.keys(shown).sort(), Object.keys(actual).sort());
    for (const [k, v] of Object.entries(actual)) assert.equal(shown[k], String(v), `${example.id} ${k}`);
  }
  // facts quoted in the prose
  assert.equal(evaluateExample(LEAVER_EXAMPLE).countryTie.top, 247);
  assert.equal(evaluateExample(ARRIVER_EXAMPLE).cur.stats.manual, 1);
});

test('arriver without the pick has 101 days and one unresolved date', () => {
  const r = evaluate({ resolved: resolveDays(buildIndex([], ARRIVER_EXAMPLE.stays.map(s => makeStay(s.country, s.first, s.last).stay))), year: 2025, residentPrev: false, today: TODAY });
  assert.equal(r.midnight, 101);
  assert.equal(r.cur.stats.unresolved, 1);
  assert.ok(page.includes('count is 101'));
});

test('the deeming example on the page matches', () => {
  const table = page.match(/<table id="srt-deeming-example">[\s\S]*?<\/table>/)[0];
  const rows = Object.fromEntries([...table.matchAll(/<tr data-key="(\w+)" data-value="(\d+)">/g)].map(([, k, v]) => [k, Number(v)]));
  const d = deeming(rows.qualifying, true, 3);
  assert.equal(d.added, rows.added);
  assert.equal(rows.midnight + d.added, rows.total);
});

test('summary text names the result and the limits', () => {
  const r = evaluateExample(LEAVER_EXAMPLE);
  const text = summaryText(r, { residentPrev: true });
  assert.ok(text.includes('On these inputs the day tests point to'));
  assert.ok(text.includes('A count, not tax advice'));
});

test('page: required sections, sources, advice limit before the tool, no remote script', () => {
  for (const id of ['calculator', 'midnight-rule', 'travel-days', 'how-the-srt-works', 'ties', 'deeming-rule', 'worked-examples', 'not-covered', 'where-your-dates-come-from', 'faq']) assert.ok(page.includes(`<h2 id="${id}">`), id);
  assert.ok(page.indexOf('id="limits-summary"') < page.indexOf('id="srt-file"'));
  for (const url of ['schedule/45/paragraph/22', 'schedule/45/paragraph/23', 'schedule/45/paragraph/37', 'schedule/45/paragraph/38', 'rdr3-statutory-residence-test-srt/guidance-note', 'rfig20500', 'rfig20720']) assert.ok(page.includes(url), url);
  assert.ok(page.includes('Download free for iPhone') && page.includes('Keep the dates behind your UK day count.'));
  assert.ok(!/<script[^>]+src="https?:/.test(page));
  assert.ok(page.includes('not tax advice'));
});

test('the generated page excludes analytics and blocks network connections', async () => {
  const out = await read('../public/tools/statutory-residence-test-calculator/index.html');
  assert.ok(!out.includes('acquisition.js') && !out.includes('cloudflareinsights'));
  assert.ok(out.includes("connect-src 'none'"));
});
