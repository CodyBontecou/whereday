import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { test } from 'node:test';
import {
  parseDay as D, formatDay as F, makeTrip, analyse, windows, overlaps, parseCountryDaysCSV, csvFromTrips, addYears,
  EXAMPLE_PASS, EXAMPLE_FAIL, MODE_KEYS,
} from '../public/assets/au-core.mjs';

const T = (a, b = '') => makeTrip(a, b).trip;
const run = ({ application = '2027-03-01', lawful = '2020-01-01', pr = '2021-01-01', mode = 'between', trips = [], records = null }) =>
  analyse({ application: D(application), lawful: D(lawful), pr: D(pr), mode, trips: trips.map(t => T(...t)), records });
const ex = (e, extra = {}) => ({ application: e.application, lawful: e.lawful, pr: e.pr, trips: e.trips, ...extra });
const sample = async name => parseCountryDaysCSV(await readFile(new URL(`../public/samples/${name}`, import.meta.url), 'utf8'));
const SAMPLES = [['synthetic-au-citizenship-pass.csv', EXAMPLE_PASS], ['synthetic-au-citizenship-90-day-fail.csv', EXAMPLE_FAIL]];

test('windows end the day before the application day: 1,461 days over 4 years (with 29 Feb 2024) and 365 for the final year', () => {
  const w = windows(D('2027-03-01'));
  assert.deepEqual([F(w.four.first), F(w.four.last), F(w.final.first), F(w.final.last)], ['2023-03-01', '2027-02-28', '2026-03-01', '2027-02-28']);
  const r = run({});
  assert.equal(r.fourDays, 1461);
  assert.equal(r.finalDays, 365);
});

test('the passing example matches the guide: 130 / 135 absence days, 39 / 41 in the final year, under both conventions', () => {
  const a = run(ex(EXAMPLE_PASS, { mode: 'between' })), b = run(ex(EXAMPLE_PASS, { mode: 'both' }));
  assert.deepEqual([a.checks.absences4.days, a.checks.absences90.days, a.checks.absences90.margin], [130, 39, 51]);
  assert.deepEqual([b.checks.absences4.days, b.checks.absences90.days, b.checks.absences90.margin], [135, 41, 49]);
  for (const r of [a, b]) {
    assert.equal(r.overall, 'pass');
    assert.equal(F(r.earliest), '2027-03-01');
    assert.equal(r.disagree, false);
  }
});

test('the failing example fails the 90-day check only, with earliest dates 11 and 13 April 2027', () => {
  const a = run(ex(EXAMPLE_FAIL, { mode: 'between' })), b = run(ex(EXAMPLE_FAIL, { mode: 'both' }));
  assert.deepEqual([a.checks.absences90.days, a.checks.absences90.status, a.checks.absences4.days], [100, 'fail', 149]);
  assert.deepEqual([b.checks.absences90.days, b.checks.absences90.status, b.checks.absences4.days], [102, 'fail', 153]);
  for (const r of [a, b]) {
    assert.deepEqual([r.checks.lawful.status, r.checks.absences4.status, r.checks.pr.status], ['pass', 'pass', 'pass']);
    assert.equal(r.overall, 'fail');
  }
  assert.equal(F(a.earliest), '2027-04-11');
  assert.equal(F(b.earliest), '2027-04-13');
  assert.equal(a.disagree, true); // same verdicts, different earliest dates
  // The earliest date passes when entered and the day before fails.
  for (const mode of MODE_KEYS) {
    const e = run(ex(EXAMPLE_FAIL, { mode })).earliest;
    assert.equal(run(ex(EXAMPLE_FAIL, { mode, application: F(e) })).overall, 'pass');
    assert.equal(run(ex(EXAMPLE_FAIL, { mode, application: F(e - 1) })).overall, 'fail');
  }
});

test('the sample CSVs give the same results as the typed trips under both conventions', async () => {
  for (const [name, e] of SAMPLES) {
    const csv = await sample(name);
    assert.equal(csv.rejected.length, 0);
    for (const mode of MODE_KEYS) {
      const typed = run(ex(e, { mode }));
      const fromCsv = run({ application: e.application, lawful: e.lawful, pr: e.pr, mode, records: csv.records });
      assert.equal(fromCsv.gaps.length, 0);
      assert.deepEqual(fromCsv.checks, typed.checks);
      assert.equal(fromCsv.earliest, typed.earliest);
    }
  }
});

test('the sample CSVs are exactly what the generator writes', async () => {
  for (const [name, e] of SAMPLES) {
    const app = D(e.application);
    const want = csvFromTrips({ first: addYears(app, -4), last: app - 1, trips: e.trips.map(([a, b]) => ({ dep: D(a), ret: D(b) })) });
    assert.equal(await readFile(new URL(`../public/samples/${name}`, import.meta.url), 'utf8'), want);
  }
});

// A single trip of N full days in the final year, taken while a PR.
const trip = days => [['2026-06-01', F(D('2026-06-01') + days)]];

test('90 days passes and 91 fails (full days between the dates)', () => {
  assert.equal(run({ trips: trip(90) }).checks.absences90.status, 'pass');
  assert.equal(run({ trips: trip(90) }).checks.absences90.margin, 0);
  assert.equal(run({ trips: trip(91) }).checks.absences90.status, 'fail');
  assert.equal(run({ trips: trip(90) }).overall, 'pass');
  assert.equal(run({ trips: trip(91) }).overall, 'fail');
});

test('with both end dates counted, 89 full days is 90 and passes, 90 full days is 91 and fails', () => {
  assert.equal(run({ mode: 'both', trips: trip(89) }).checks.absences90.days, 90);
  assert.equal(run({ mode: 'both', trips: trip(89) }).checks.absences90.status, 'pass');
  assert.equal(run({ mode: 'both', trips: trip(90) }).checks.absences90.status, 'fail');
  const r = run({ mode: 'between', trips: trip(90) });
  assert.equal(r.disagree, true);
  assert.equal(r.byMode.both.checks.absences90.status, 'fail');
});

test('a same-day trip is 0 days between the dates and 1 day with both counted', () => {
  assert.equal(run({ trips: [['2026-06-01', '2026-06-01']] }).checks.absences90.days, 0);
  assert.equal(run({ mode: 'both', trips: [['2026-06-01', '2026-06-01']] }).checks.absences90.days, 1);
});

test('12 months uses 365 days: 365 passes and 366 fails across the 4 years', () => {
  const long = n => [['2023-04-01', F(D('2023-04-01') + n)]];
  assert.equal(run({ trips: long(365) }).checks.absences4.status, 'pass');
  assert.equal(run({ trips: long(366) }).checks.absences4.status, 'fail');
  assert.equal(run({ trips: long(366) }).checks.absences4.margin, -1);
  // that long trip is outside the final 12 months, so the 90-day check is untouched
  assert.equal(run({ trips: long(366) }).checks.absences90.days, 0);
});

test('an absence before the PR grant counts toward 12 months but not toward the 90 days', () => {
  // PR on 1 January 2026; a 120-day trip from 1 September 2025 is before it and inside the 4-year window.
  const pre = run({ pr: '2025-12-01', trips: [['2025-09-01', '2025-12-30']] });
  assert.equal(pre.checks.absences4.days, 120);
  assert.equal(pre.checks.absences90.days, 0);
  // A trip in the final year before the grant is in the 12-month count and not the 90-day count (and check 3 fails: under 12 months as a PR).
  const inFinal = run({ application: '2027-03-01', pr: '2026-04-01', trips: [['2026-03-05', '2026-03-25'], ['2026-07-01', '2026-07-11']] });
  assert.equal(inFinal.checks.absences4.days, 30);
  assert.equal(inFinal.checks.absences90.days, 10);
  assert.equal(inFinal.checks.absences90.preGrant, 20);
  assert.equal(inFinal.checks.pr.status, 'fail');
});

test('PR for the 12 months before the application day: the grant must be on or before the first day of the final window', () => {
  assert.equal(run({ pr: '2026-03-01' }).checks.pr.status, 'pass');
  assert.equal(run({ pr: '2026-03-02' }).checks.pr.status, 'fail');
  const r = run({ pr: '2026-03-02' });
  assert.equal(F(r.earliest), '2027-03-02');
});

test('lawful residence starting inside the 4-year window leaves check 1 unresolved, never passed, and is flagged', () => {
  const r = run({ lawful: '2024-01-01', pr: '2024-01-01' });
  assert.equal(r.checks.lawful.status, 'unresolved');
  assert.equal(r.overall, 'unresolved');
  assert.equal(r.warnings.lawfulInside, true);
  assert.equal(F(r.earliest), '2028-01-01'); // the first day the 4-year window starts on or after the lawful start
  assert.equal(run({ lawful: '2023-03-01' }).checks.lawful.status, 'pass');
  assert.equal(run({ lawful: '2023-03-02' }).checks.lawful.status, 'unresolved');
  // days before the lawful start are never counted as absences
  assert.equal(run({ lawful: '2024-01-01', trips: [['2023-04-01', '2023-05-01']] }).checks.absences4.days, 0);
});

test('CSV gaps are not counted and make a near-limit result unresolved', () => {
  const csv = parseCountryDaysCSV('country_code,local_date\nAU,2027-02-26\nAU,2027-02-27\nNZ,2027-02-27\nNZ,2027-02-28\n');
  const r = run({ records: csv.records });
  assert.equal(r.checks.absences90.days, 2); // 27 February (departure) and 28 February
  assert.ok(r.checks.absences90.gap > 300);
  assert.equal(r.checks.absences90.status, 'unresolved');
  assert.equal(r.overall, 'unresolved');
  assert.deepEqual(r.gaps.map(g => [F(g.first), F(g.last)]), [['2023-03-01', '2027-02-25']]);
});

test('typed trips take priority over the CSV where they overlap', () => {
  const csv = parseCountryDaysCSV('country_code,local_date\nAU,2027-02-26\nAU,2027-02-27\nNZ,2027-02-28\n');
  const r = run({ records: csv.records, mode: 'both', trips: [['2027-02-20', '2027-02-26']] });
  assert.equal(r.checks.absences90.days, 8); // 20 to 26 February (7) plus 28 February from the file
});

test('future trips and open trips change the earliest date; with none the search assumes no further trips', () => {
  const base = { trips: EXAMPLE_FAIL.trips, application: '2027-03-01', lawful: EXAMPLE_FAIL.lawful, pr: EXAMPLE_FAIL.pr };
  const none = run(base);
  const more = run({ ...base, trips: [...EXAMPLE_FAIL.trips, ['2027-03-20', '2027-08-01']] });
  assert.ok(more.earliest > none.earliest);
  assert.equal(more.warnings.futureTrips, 1);
  assert.equal(run({ ...base, trips: [...EXAMPLE_FAIL.trips, ['2027-04-01', '']] }).earliest, null);
});

test('trip validation, overlaps and missing inputs', () => {
  assert.ok(makeTrip('2026-03-02', '2026-03-01').error);
  assert.ok(makeTrip('2026-02-30', '2026-03-01').error);
  assert.ok(makeTrip('2026-03-01', '2026-13-01').error);
  assert.equal(makeTrip('2026-03-01', '').trip.ret, null);
  assert.equal(overlaps([T('2026-01-01', '2026-01-10'), T('2026-01-05', '2026-01-20')]).length, 1);
  assert.equal(overlaps([T('2026-01-01', '2026-01-10'), T('2026-01-10', '2026-01-20')]).length, 0);
  assert.ok(analyse({ application: null }).error);
  assert.ok(analyse({ application: D('2027-03-01'), lawful: null, pr: D('2026-01-01') }).error);
  assert.ok(analyse({ application: D('2027-03-01'), lawful: D('2020-01-01'), pr: null }).error);
  assert.ok(malformed());
});
function malformed() {
  const p = parseCountryDaysCSV('country_code,local_date\nAU,2027-02-26\nZZ,2027-02-27\nAU,2027-02-30\nAU,\n');
  assert.deepEqual(p.rejected.map(x => x.row), [3, 4, 5]);
  return p.records.length === 1;
}
