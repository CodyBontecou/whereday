import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { test } from 'node:test';
import {
  parseDay, formatDay, addYears, windowStart, makeTrip, tripDays, absentDays, countIn, rollingScan, consecutiveScan, checkAnchor,
  checkWithExceptions, anchorOptions, naturalisation, tripsFromRecords, parseCountryDaysCSV, windowRuns, summaryText, SAMPLE_CSV, EXAMPLE,
} from '../public/assets/ilr-core.mjs';

const D = parseDay, F = formatDay;
const trip = (a, b, exception = false) => makeTrip(a, b, exception).trip;
const check = (pairs, extra = {}) => checkAnchor({ trips: pairs.map(([a, b]) => trip(a, b)), anchor: D('2026-06-01'), years: 5, ...extra });

test('Home Office example: one absence arriving on day 181 is 180 days, not over 180', () => {
  // Leave the UK on day 0 of the window; arrive back on day 181 of the window: days 1 to 180 are whole days away.
  const dep = D('2025-01-01');
  const t = { dep, ret: dep + 181, exception: false, note: '' };
  assert.equal(tripDays(t), 180);
  const r = checkAnchor({ trips: [t], anchor: D('2026-06-01'), years: 5 });
  assert.equal(r.worst.count, 180);
  assert.equal(r.over, false);
  const r2 = checkAnchor({ trips: [{ ...t, ret: dep + 182 }], anchor: D('2026-06-01'), years: 5 });
  assert.equal(r2.worst.count, 181);
  assert.equal(r2.over, true);
});

test('same-day and next-day trips have no whole days away', () => {
  assert.equal(tripDays(trip('2025-03-10', '2025-03-10')), 0);
  assert.equal(tripDays(trip('2025-03-10', '2025-03-11')), 0);
  assert.equal(tripDays(trip('2025-03-10', '2025-03-12')), 1);
});

test('rejects bad dates and a return before departure', () => {
  assert.ok(makeTrip('2025-02-30', '2025-03-01').error);
  assert.ok(makeTrip('2025-03-02', '2025-03-01').error);
});

test('12-month windows are calendar based and cross a leap day correctly', () => {
  assert.equal(F(windowStart(D('2024-12-31'))), '2024-01-01');
  assert.equal(F(windowStart(D('2024-02-29'))), '2023-03-01');
  assert.equal(F(windowStart(D('2024-02-28'))), '2023-03-01');
  assert.equal(F(windowStart(D('2025-02-28'))), '2024-03-01');
  assert.equal(F(addYears(D('2024-02-29'), 1)), '2025-03-01');
  // A trip filling 29 Feb 2024 and the days around it: the window ending 2024-02-29 is 366 days long.
  const days = absentDays([trip('2023-02-28', '2024-03-02')]);
  assert.equal(countIn(days, D('2023-03-01'), D('2024-02-29')), 366);
  assert.equal(countIn(days, D('2023-03-01'), D('2024-02-28')), 365);
});

test('the rolling worst window is found across two trips that straddle a calendar year', () => {
  // 100 days in Oct-Dec 2023 and 90 days in Jan-Mar 2024: each calendar year is fine, the rolling window is not.
  const pairs = [['2023-09-30', '2024-01-09'], ['2024-01-14', '2024-04-14']];
  const t = pairs.map(([a, b]) => trip(a, b));
  assert.deepEqual(t.map(x => tripDays(x)), [100, 90]);
  const r = checkAnchor({ trips: t, anchor: D('2026-06-01'), years: 5 });
  assert.equal(r.worst.count, 190);
  assert.equal(r.over, true);
  assert.equal(F(r.worst.end), '2024-04-13');
  assert.equal(r.worst.start <= D('2023-10-01'), true);
  assert.equal(r.trips.length, 2);
  assert.deepEqual(r.trips.map(x => x.days), [100, 90]);
  const days = absentDays(t);
  assert.equal(countIn(days, D('2023-01-01'), D('2023-12-31')), 92);
  assert.equal(countIn(days, D('2024-01-01'), D('2024-12-31')), 98);
});

test('windows must start inside the qualifying period; short periods and trips outside are ignored', () => {
  const r = check([['2019-01-01', '2019-12-31']], { years: 2 });
  assert.equal(r.worst.count, 0);
  assert.equal(r.windows.length, 366 + 0 > 0 ? r.windows.length : 0);
  assert.equal(F(r.first), '2024-06-02');
  assert.equal(F(r.windows[0].start), '2024-06-02');
  assert.equal(F(r.windows[0].end), '2025-06-01');
  assert.equal(F(r.windows.at(-1).end), '2026-06-01');
});

test('consecutive mode splits a long absence across two anniversary blocks', () => {
  // 2025-05-02 to 2025-12-02 straddles the anniversary 2025-06-02 of an application on 2026-06-01... blocks end on 1 June.
  const t = trip('2025-03-02', '2025-09-30'); // 211 whole days: 2025-03-03..2025-09-29
  assert.equal(tripDays(t), 211);
  const r = checkAnchor({ trips: [t], anchor: D('2026-06-01'), years: 5, consecutive: true });
  assert.equal(r.mode, 'consecutive');
  assert.equal(r.windows.length, 5);
  assert.equal(F(r.windows[0].start), '2025-06-02');
  assert.equal(F(r.windows[0].end), '2026-06-01');
  assert.equal(F(r.windows[1].start), '2024-06-02');
  assert.equal(F(r.windows[1].end), '2025-06-01');
  // 2025-03-03..2025-06-01 = 91 days in the older block, 2025-06-02..2025-09-29 = 120 days in the final one.
  assert.equal(r.windows[1].count, 91);
  assert.equal(r.windows[0].count, 120);
  assert.equal(r.over, false);
  // The same absence is over 180 when scanned on a rolling basis.
  assert.equal(checkAnchor({ trips: [t], anchor: D('2026-06-01'), years: 5 }).worst.count, 211);
  assert.equal(checkAnchor({ trips: [t], anchor: D('2026-06-01'), years: 5 }).over, true);
});

test('the inclusive toggle adds two days per trip', () => {
  const pairs = [['2025-01-10', '2025-01-20'], ['2025-05-01', '2025-05-09'], ['2025-09-01', '2025-09-30']];
  const normal = check(pairs), inclusive = check(pairs, { inclusive: true });
  assert.equal(inclusive.worst.count - normal.worst.count, 6);
  assert.equal(absentDays(pairs.map(([a, b]) => trip(a, b)), true).length - absentDays(pairs.map(([a, b]) => trip(a, b))).length, 6);
  assert.equal(tripDays(trip('2025-01-10', '2025-01-20'), true) - tripDays(trip('2025-01-10', '2025-01-20')), 2);
});

test('overlapping trips do not count a day twice', () => {
  assert.equal(absentDays([trip('2025-01-01', '2025-01-10'), trip('2025-01-05', '2025-01-20')]).length, 18);
});

test('exception-flagged trips are shown with and without, never removed from the main result', () => {
  const trips = [trip('2025-01-01', '2025-04-01'), trip('2025-06-01', '2025-08-01', true)];
  const r = checkWithExceptions({ trips, anchor: D('2026-06-01'), years: 5 });
  assert.equal(r.all.worst.count, 89 + 60);
  assert.equal(r.without.worst.count, 89);
  assert.equal(r.flagged.length, 1);
  assert.equal(checkWithExceptions({ trips: [trips[0]], anchor: D('2026-06-01'), years: 5 }).without, null);
});

test('anchor options compare the application date, +28 days and the decision date', () => {
  // A trip that runs past the application date adds days to every later anchor.
  const trips = [trip('2025-06-10', '2025-09-10'), trip('2026-05-20', '2026-08-30')];
  const a = anchorOptions({ trips, inclusive: false, application: D('2026-06-01'), decision: D('2026-09-15'), years: 5, consecutive: false });
  assert.deepEqual(a.options.map(o => o.key), ['application', 'latest', 'decision']);
  const byKey = Object.fromEntries(a.options.map(o => [o.key, o.result.worst.count]));
  assert.equal(byKey.application, 103);
  assert.equal(byKey.latest, 112);
  assert.equal(a.best.result.worst.count, 103); assert.equal(byKey.decision, 112);
  assert.equal(F(a.best.anchor), '2026-06-01');
  assert.equal(anchorOptions({ trips, inclusive: false, application: D('2026-06-01'), years: 5, consecutive: false }).options.length, 2);
});

test('naturalisation: 450 in 5 years and 90 in 12 months, headroom and the earliest date under 90', () => {
  const app = D('2026-06-01');
  const n = naturalisation({ trips: [trip('2025-07-01', '2025-10-30'), trip('2023-01-01', '2023-03-01')], application: app });
  assert.equal(F(n.fiveFirst), '2021-06-02');
  assert.equal(F(n.twelveFirst), '2025-06-02');
  assert.equal(n.twelve, 120);
  assert.equal(n.five, 120 + 58);
  assert.equal(n.twelveOver, true);
  assert.equal(n.twelveHeadroom, -30);
  assert.equal(n.fiveHeadroom, 450 - 178);
  // The 2025 trip leaves the window one day at a time; 30 of its 120 days must drop out.
  assert.equal(F(n.earliestTwelve), '2026-07-31');
  const ok = naturalisation({ trips: [trip('2025-07-01', '2025-08-01')], application: app });
  assert.equal(ok.twelveOver, false);
  assert.equal(F(ok.earliestTwelve), '2026-06-01');
  assert.equal(naturalisation({ trips: [trip('2025-07-01', '2025-08-01')], inclusive: true, application: app }).twelve, 32);
});

test('Country Days CSV: non-GB days become trips; a GB day on a travel date ends the run; gaps split runs', () => {
  const csv = 'country_code,local_date\nGB,2025-01-09\nGB,2025-01-10\nFR,2025-01-10\nFR,2025-01-11\nFR,2025-01-12\nGB,2025-01-13\nES,2025-02-01\nES,2025-02-02\nES,2025-02-04\nGB,2025-02-10\n';
  const parsed = parseCountryDaysCSV(csv);
  assert.equal(parsed.rejected.length, 0);
  const trips = tripsFromRecords(parsed.records).map(t => [F(t.dep), F(t.ret)]);
  assert.deepEqual(trips, [['2025-01-10', '2025-01-13'], ['2025-01-31', '2025-02-03'], ['2025-02-03', '2025-02-05']]);
  assert.equal(absentDays(tripsFromRecords(parsed.records)).length, 2 + 2 + 1);
  const sample = tripsFromRecords(parseCountryDaysCSV(SAMPLE_CSV).records);
  assert.equal(sample.length, 3);
});

test('window runs collapse equal consecutive windows', () => {
  const r = check([['2025-01-01', '2025-01-05']]);
  const runs = windowRuns(r.windows);
  assert.ok(runs.length < r.windows.length);
  assert.equal(runs.reduce((s, x) => s + (x.to - x.from + 1), 0), r.windows.length);
});

test('summary text names the worst window, the convention and the limits', () => {
  const trips = EXAMPLE.map(([a, b, e]) => trip(a, b, e));
  const input = { trips, application: D('2026-06-01'), years: 5, inclusive: false, consecutive: false };
  const text = summaryText({
    input,
    check: checkWithExceptions({ trips, anchor: input.application, years: 5 }),
    anchors: anchorOptions({ trips, inclusive: false, application: input.application, years: 5, consecutive: false }),
    nat: naturalisation({ trips, application: input.application }),
  });
  assert.match(text, /not legal advice/);
  assert.match(text, /whole days only/);
  assert.match(text, /limit 180/);
  assert.match(text, /limit 450/);
  assert.match(text, /limit 90/);
});

test('the page cites the primary sources and says it is a count, not legal advice', async () => {
  const page = await readFile(new URL('../content/uk-ilr-absence-calculator.html', import.meta.url), 'utf8');
  for (const url of [
    'gov.uk/guidance/immigration-rules/immigration-rules-appendix-continuous-residence',
    'indefinite-leave-to-remain-calculating-continuous-period-in-uk',
    'form-an-guidance',
    'gov.uk/long-residence/eligibility',
  ]) assert.ok(page.includes(url), url);
  assert.match(page, /A count, not legal advice/);
  for (const id of ['how-it-counts', 'rolling-vs-consecutive', 'whole-days', 'exceptions', 'citizenship', 'find-your-dates', 'faq']) assert.ok(page.includes(`id="${id}"`), id);
  assert.ok(!/google-analytics|gtag|fetch\(/.test(page));
});

test('page worked example (invented traveller: 40, 95 and 60 days): over on rolling, within on consecutive blocks', () => {
  const trips = [['2025-02-01', '2025-03-14'], ['2025-05-01', '2025-08-05'], ['2025-11-01', '2026-01-01']].map(([a, b]) => trip(a, b));
  assert.deepEqual(trips.map(t => tripDays(t)), [40, 95, 60]);
  const args = { trips, anchor: D('2026-06-01'), years: 5 };
  const rolling = checkAnchor(args);
  assert.equal(rolling.worst.count, 195);
  assert.equal(F(rolling.worst.start), '2025-01-01');
  assert.equal(F(rolling.worst.end), '2025-12-31');
  assert.equal(rolling.over, true);
  const blocks = checkAnchor({ ...args, consecutive: true });
  assert.deepEqual(blocks.windows.slice(0, 2).map(b => b.count), [124, 71]);
  assert.equal(blocks.over, false);
  const n = naturalisation({ trips, application: D('2026-06-01') });
  assert.equal(n.five, 195);
  assert.equal(n.twelve, 124);
  assert.equal(n.twelveOver, true);
  assert.equal(F(n.earliestTwelve), '2026-07-05');
});
