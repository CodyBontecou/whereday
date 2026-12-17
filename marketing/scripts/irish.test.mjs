import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { test } from 'node:test';
import {
  parseDay as D, formatDay as F, makeTrip, makePeriod, analyse, windows, overlaps, parseTripText, parseTripDate,
  tripsFromCountryDays, parseCountryDaysCSV, exampleCountryDaysCSV, EXAMPLE, MODE_KEYS,
} from '../public/assets/irish-core.mjs';

const T = (a, b = '', n = '') => makeTrip(a, b, n).trip;
const P = (a, b) => makePeriod(a, b).period;
const run = ({ application = '2026-06-01', start = '2015-01-01', excluded = [], trips = [], mode = 'between' }) =>
  analyse({ application: D(application), start: D(start), excluded: excluded.map(e => P(...e)), trips: trips.map(t => T(...t)), mode });
const example = (mode = 'between') => run({ application: EXAMPLE.application, start: EXAMPLE.start, excluded: EXAMPLE.excluded.map(e => e.slice(0, 2)), trips: EXAMPLE.trips, mode });

test('windows: the continuous year is the year before the application date, the 8 years before that', () => {
  const w = windows(D('2026-06-01'));
  assert.deepEqual([F(w.final.first), F(w.final.last), F(w.earlier.first), F(w.earlier.last)], ['2025-06-01', '2026-05-31', '2017-06-01', '2025-05-31']);
  assert.equal(w.final.last - w.final.first + 1, 365);
});

test('the example matches the guide: 43 full days (51 with both ends), 27 days of margin, 1,734 days in the 4-in-8 part', () => {
  const a = example('between'), b = example('both');
  assert.deepEqual([a.checks.absence.days, a.checks.absence.margin, a.checks.earlier.days, a.checks.total.days], [43, 27, 1734, 2099]);
  assert.equal(b.checks.absence.days, 51);
  assert.ok(a.checks.earlier.days >= 1460);
  assert.equal(a.checks.earlier.excluded, 731);
  assert.equal(a.overall, 'pass');
  assert.equal(F(a.earliest), '2026-06-01');
  assert.deepEqual(a.rows.map(r => r.between.final), [13, 16, 12, 2]);
  assert.deepEqual(a.rows.map(r => r.both.final), [15, 18, 14, 4]);
});

test('the example Country Days CSV gives the same trips and counts as the typed trips', () => {
  const p = parseTripText(exampleCountryDaysCSV());
  assert.equal(p.kind, 'country-days');
  assert.equal(p.rejected.length, 0);
  assert.deepEqual(p.trips.map(t => [F(t.dep), F(t.ret)]), EXAMPLE.trips.map(t => [t[0], t[1]]));
  const r = analyse({ application: D(EXAMPLE.application), start: D(EXAMPLE.start), excluded: [P('2018-09-01', '2020-08-31')], trips: p.trips });
  assert.equal(r.checks.absence.days, 43);
});

test('the sample CSV file matches the generated example', async () => {
  const file = await readFile(new URL('../public/samples/synthetic-ie-country-days.csv', import.meta.url), 'utf8');
  assert.equal(file, exampleCountryDaysCSV());
  assert.equal(parseCountryDaysCSV(file).rejected.length, 0);
});

test('70 passes, 71 needs the exceptional-circumstances discretion, 101 fails', () => {
  const trip = n => [['2025-07-01', F(D('2025-07-01') + n + 1)]];
  assert.equal(run({ trips: trip(70) }).checks.absence.status, 'pass');
  assert.equal(run({ trips: trip(70) }).checks.absence.days, 70);
  const r71 = run({ trips: trip(71) });
  assert.equal(r71.checks.absence.status, 'discretion');
  assert.equal(r71.overall, 'discretion');
  assert.equal(run({ trips: trip(100) }).checks.absence.status, 'discretion');
  assert.equal(run({ trips: trip(101) }).checks.absence.status, 'fail');
});

test('a trip spanning the window boundary is clipped to the window', () => {
  const r = run({ trips: [['2025-05-20', '2025-06-10']] }); // final year starts 2025-06-01
  assert.equal(r.rows[0].between.final, 9); // 1 to 9 June
  assert.equal(r.rows[0].between.earlier, 11); // 21 to 31 May
  assert.equal(r.checks.absence.days, 9);
  assert.ok(r.rows[0].flags.some(f => f.includes('window boundary')));
  assert.equal(r.checks.earlier.abroad, 11);
});

test('overlapping trips are flagged and each day is counted once', () => {
  const r = run({ trips: [['2025-07-01', '2025-07-21'], ['2025-07-10', '2025-07-31']] });
  assert.equal(r.checks.absence.days, 29); // 2 to 30 July
  assert.equal(r.warnings.overlaps.length, 1);
  assert.ok(r.rows.every(x => x.flags.includes('overlaps another trip')));
  assert.equal(overlaps([T('2025-07-01', '2025-07-10'), T('2025-07-10', '2025-07-20')]).length, 0);
});

test('a trip with no return date is flagged and counted as away to the application date', () => {
  const r = run({ trips: [['2026-05-01', '']] });
  assert.equal(r.warnings.openTrips, 1);
  assert.equal(r.checks.absence.days, 30); // 2 to 31 May
  assert.ok(r.rows[0].flags.some(f => f.includes('no return date')));
  assert.equal(r.earliest, D("2026-06-01")); // passes on the entered date; a later date counts the open trip as still away
  assert.equal(makeTrip('2026-05-01', '2026-04-01').error.includes('before'), true);
});

test('leap years: the window is 366 days when it contains 29 February, and the total needed is 1,826', () => {
  const r = run({ application: '2024-06-01', start: '2010-01-01' });
  assert.equal(r.checks.year.length, 366);
  assert.equal(r.checks.total.required, 1826);
  assert.equal(run({ application: '2026-06-01' }).checks.total.required, 1825);
});

test('excluded periods are subtracted once, even where they overlap each other or a trip', () => {
  const base = run({});
  const one = run({ excluded: [['2020-01-01', '2020-12-31']] });
  assert.equal(base.checks.earlier.days - one.checks.earlier.days, 366);
  const two = run({ excluded: [['2020-01-01', '2020-12-31'], ['2020-06-01', '2021-01-31']], trips: [['2020-03-01', '2020-04-01']] });
  assert.equal(base.checks.earlier.days - two.checks.earlier.days, 366 + 31); // 2020-01-01..2021-01-31 = 397 days; the trip's 30 days are inside it
  assert.equal(two.warnings.periodOverlaps.length, 1);
  assert.equal(two.checks.earlier.abroad, 30);
});

test('excluded time in the final year breaks the continuous year; a late start fails the 4-in-8 part', () => {
  const r = run({ excluded: [['2025-09-01', '2025-09-30']] });
  assert.equal(r.checks.year.status, 'fail');
  assert.equal(r.checks.year.excluded, 30);
  assert.equal(r.overall, 'fail');
  const late = run({ start: '2024-01-01' });
  assert.equal(late.checks.earlier.status, 'fail');
  assert.equal(late.checks.year.status, 'pass');
  const inside = run({ start: '2025-12-01' });
  assert.equal(inside.checks.year.status, 'fail');
  assert.equal(inside.warnings.startAfterWindow, true);
});

test('earliest date: the first day both tests pass, and the day before fails', () => {
  const trips = [['2025-12-01', '2026-01-31'], ['2026-03-10', '2026-05-01']]; // 60 + 50 days
  for (const mode of MODE_KEYS) {
    const r = run({ trips, mode });
    assert.equal(r.overall, 'fail');
    const e = r.earliest;
    assert.ok(e > D('2026-06-01'));
    assert.equal(run({ trips, mode, application: F(e) }).overall, 'pass');
    assert.notEqual(run({ trips, mode, application: F(e - 1) }).overall, 'pass');
  }
});

test('a short residence fails now and the search finds the date the 4-in-8 part reaches 1,460', () => {
  const r = run({ start: '2022-06-01' }); // only 3 years before the continuous year... earlier part = 2022-06-01..2025-05-31 = 1,096
  assert.equal(r.checks.earlier.days, 1096);
  assert.equal(r.overall, 'fail');
  // The final year moves forward with the application day, so the earlier window gains a day for each day of delay.
  assert.equal(run({ start: '2022-06-01', application: F(r.earliest) }).overall, 'pass');
  assert.equal(run({ start: '2022-06-01', application: F(r.earliest - 1) }).overall, 'fail');
});

test('day-first dates and header lines are read in a pasted trip list; bad lines are listed', () => {
  assert.equal(F(parseTripDate('05/03/2026')), '2026-03-05');
  assert.equal(parseTripDate('31/02/2026'), null);
  const p = parseTripText('departure,return\n2025-07-12,2025-07-26\n20/12/2025;06/01/2026\n2026-03-09,\nnonsense,2026-01-01\n2026-05-05,2026-05-02\n');
  assert.equal(p.kind, 'trips');
  assert.equal(p.trips.length, 3);
  assert.equal(p.trips[2].ret, null);
  assert.equal(p.rejected.length, 2);
  assert.deepEqual(p.rejected.map(r => r.row), [5, 6]);
  assert.equal(p.notes.length, 1);
});

test('Country Days rows: consecutive non-IE dates make a trip, gaps are flagged, a final away run is open', () => {
  const rows = [['IE', '2026-01-01'], ['IE', '2026-01-02'], ['FR', '2026-01-02'], ['FR', '2026-01-03'], ['FR', '2026-01-04'], ['FR', '2026-01-05'], ['IE', '2026-01-05'],
    ['IE', '2026-01-06'], ['DE', '2026-01-08'], ['IE', '2026-01-10'], ['GB', '2026-01-11']].map(([country, d]) => ({ country, day: D(d) }));
  const t = tripsFromCountryDays(rows);
  assert.deepEqual(t.trips.map(x => [F(x.dep), x.ret === null ? null : F(x.ret)]), [['2026-01-02', '2026-01-05'], ['2026-01-07', '2026-01-09'], ['2026-01-10', null]]);
  assert.equal(t.notes.length, 1);
  assert.ok(t.trips[1].note.startsWith('(check)'));
  assert.ok(analyse({ application: D('2026-06-01'), start: D('2015-01-01'), trips: t.trips }).rows[1].flags.some(f => f.includes('no record')));
});
