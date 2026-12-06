import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { test } from 'node:test';
import {
  parseDay as D, formatDay as F, makeTrip, analyse, fixedYears, overlaps, parseCountryDaysCSV, csvFromTrips, addYears,
  EXAMPLE_PASS, EXAMPLE_FAIL, MODE_KEYS,
} from '../public/assets/nz-core.mjs';

const T = (a, b = '', note = '', crown = false) => makeTrip(a, b, note, crown).trip;
const run = ({ application, residence = null, mode = 'away', trips = [], records = null, today = null }) =>
  analyse({ application: D(application), residence: residence ? D(residence) : null, mode, trips: trips.map(t => T(...t)), records, today: today ? D(today) : null });
const ex = (e, extra = {}) => ({ application: e.application, residence: e.residence, trips: e.trips, ...extra });
const sample = async name => parseCountryDaysCSV(await readFile(new URL(`../public/samples/${name}`, import.meta.url), 'utf8'));
const nzs = r => r.years.map(y => y.nz);

test('the guide example under its own reading (departure away, arrival in NZ) gives 344/347/235/347/341 and 1,614', () => {
  const r = run(ex(EXAMPLE_FAIL, { mode: 'split' }));
  assert.deepEqual(nzs(r), [344, 347, 235, 347, 341]);
  assert.equal(r.total, 1614);
  assert.equal(r.totalAway + r.window.days - r.total - r.totalAway, 212);
  assert.equal(r.totalAway, 212);
  assert.deepEqual(r.years.map(y => y.days), [365, 365, 365, 366, 365]);
  assert.equal(r.window.days, 1826);
});

test('the default reading (both travel days away) and the other two reproduce the printed numbers', () => {
  const a = run(ex(EXAMPLE_FAIL));
  assert.equal(a.mode, 'away');
  assert.deepEqual(nzs(a), [343, 346, 234, 346, 340]);
  assert.equal(a.total, 1609);
  const b = run(ex(EXAMPLE_FAIL, { mode: 'nz' }));
  assert.deepEqual(nzs(b), [345, 348, 236, 348, 342]);
  assert.equal(b.total, 1619);
  assert.deepEqual(a.alternatives.map(x => x.total), [1609, 1619, 1614]);
});

test('a 130-day trip fails one fixed year while the 5-year total passes', () => {
  for (const mode of MODE_KEYS) {
    const r = run(ex(EXAMPLE_FAIL, { mode }));
    assert.deepEqual(r.failingYears, [3]);
    assert.ok(r.total >= 1350);
    assert.equal(r.primary, false);
    assert.ok(r.rolling.nz < 240);
  }
});

test('the passing example passes every year, the total and the rolling check', () => {
  for (const mode of MODE_KEYS) {
    const r = run(ex(EXAMPLE_PASS, { mode }));
    assert.equal(r.primary, true);
    assert.ok(r.years.every(y => y.pass));
    assert.ok(r.rolling.nz >= 240);
    assert.equal(F(r.earliest), EXAMPLE_PASS.application);
  }
  const r = run(ex(EXAMPLE_PASS));
  assert.deepEqual(nzs(r), [351, 318, 327, 345, 338]);
  assert.equal(r.total, 1679);
  assert.equal(r.headroom, 329);
});

test('the sample CSVs give the same numbers as the typed trips under every reading', async () => {
  for (const [name, e] of [['synthetic-nz-citizenship-pass.csv', EXAMPLE_PASS], ['synthetic-nz-citizenship-one-year-short.csv', EXAMPLE_FAIL]]) {
    const csv = await sample(name);
    assert.equal(csv.rejected.length, 0);
    for (const mode of MODE_KEYS) {
      const typed = run(ex(e, { mode }));
      const fromCsv = run({ application: e.application, residence: e.residence, mode, records: csv.records });
      assert.deepEqual(nzs(fromCsv), nzs(typed));
      assert.equal(fromCsv.total, typed.total);
      assert.equal(fromCsv.rolling.nz, typed.rolling.nz);
      assert.equal(fromCsv.gaps.length, 0);
    }
  }
});

test('the sample CSVs are exactly what the generator writes', async () => {
  for (const [name, e] of [['synthetic-nz-citizenship-pass.csv', EXAMPLE_PASS], ['synthetic-nz-citizenship-one-year-short.csv', EXAMPLE_FAIL]]) {
    const app = D(e.application);
    const want = csvFromTrips({ first: addYears(app, -5), last: app - 1, trips: e.trips.map(([a, b]) => ({ dep: D(a), ret: D(b) })) });
    assert.equal(await readFile(new URL(`../public/samples/${name}`, import.meta.url), 'utf8'), want);
  }
});

test('fixed years count back from the application date; a block with 29 February has 366 days', () => {
  const ys = fixedYears(D('2027-03-01'));
  assert.deepEqual(ys.map(y => [F(y.first), F(y.last), y.days]), [
    ['2026-03-01', '2027-02-28', 365], ['2025-03-01', '2026-02-28', 365], ['2024-03-01', '2025-02-28', 365],
    ['2023-03-01', '2024-02-29', 366], ['2022-03-01', '2023-02-28', 365]]);
  // The DIA example: an application on 17 March 2022 has a block of 17 Mar 2017 - 16 Mar 2018.
  const dia = fixedYears(D('2022-03-17'));
  assert.equal(F(dia[4].first), '2017-03-17');
  assert.equal(F(dia[4].last), '2018-03-16');
  assert.equal(F(dia[0].last), '2022-03-16');
  const leap = fixedYears(D('2028-03-01'));
  assert.equal(leap[0].days, 366);
});

test('days before the residence start date never count, and the window must fall after it', () => {
  const r = run({ application: '2027-03-01', residence: '2024-09-01' });
  assert.equal(r.notYetFiveYears, true);
  assert.equal(r.primary, false);
  assert.equal(F(r.fiveYearsOn), '2029-09-01');
  const before = r.years.reduce((s, y) => s + y.before, 0);
  assert.equal(before, D('2024-09-01') - D('2022-03-01'));
  assert.equal(r.total, 1826 - before);
  assert.equal(F(r.earliest), '2029-09-01'); // the first date with a 5-year window that starts on or after the residence start
  const ok = run({ application: '2029-09-01', residence: '2024-09-01' });
  assert.equal(ok.primary, true);
  assert.equal(run({ application: '2029-08-31', residence: '2024-09-01' }).primary, false);
  // A trip that ended before residence began is flagged and changes nothing.
  assert.equal(run({ application: '2027-03-01', residence: '2024-09-01', trips: [['2023-01-01', '2023-02-01']] }).warnings.beforeResidence, 1);
});

test('Crown service trips count as in NZ, including the travel days', () => {
  const away = run({ application: '2027-03-01', trips: [['2026-03-10', '2026-04-10']] });
  const crown = run({ application: '2027-03-01', trips: [['2026-03-10', '2026-04-10', '', true]] });
  assert.equal(away.years[0].away, 32);
  assert.equal(crown.years[0].away, 0);
  assert.equal(crown.years[0].nz, 365);
  assert.equal(crown.warnings.crownTrips, 1);
  assert.ok(makeTrip('2026-03-10', '', '', true).error);
});

test('travel-day readings differ by one day per travel day', () => {
  const t = [['2026-05-01', '2026-05-10']];
  const a = run({ application: '2027-03-01', trips: t, mode: 'away' }).years[0];
  const n = run({ application: '2027-03-01', trips: t, mode: 'nz' }).years[0];
  const s = run({ application: '2027-03-01', trips: t, mode: 'split' }).years[0];
  assert.deepEqual([a.away, n.away, s.away], [10, 8, 9]);
  // a same-day trip: away only when both travel days count as away
  const same = [['2026-05-01', '2026-05-01']];
  assert.deepEqual(MODE_KEYS.map(mode => run({ application: '2027-03-01', trips: same, mode }).years[0].away), [1, 0, 0]);
});

test('the earliest date passes when entered as the application date and the day before fails', () => {
  for (const mode of MODE_KEYS) {
    const base = ex(EXAMPLE_FAIL, { mode });
    const r = run(base);
    assert.ok(r.earliest > D(base.application));
    assert.equal(run({ ...base, application: F(r.earliest) }).primary, true);
    assert.equal(run({ ...base, application: F(r.earliest - 1) }).primary, false);
    const s = r.earliestStrict;
    assert.ok(s >= r.earliest);
    const at = run({ ...base, application: F(s) });
    assert.equal(at.primary && at.rolling.nz >= 240, true);
    const day = run({ ...base, application: F(s - 1) });
    assert.equal(day.primary && day.rolling.nz >= 240, false);
  }
});

test('future trips entered move the earliest date; with none the search assumes every later day is in NZ', () => {
  const base = { application: '2027-03-01', residence: '2020-06-01', trips: EXAMPLE_FAIL.trips };
  const none = run(base);
  const more = run({ ...base, trips: [...EXAMPLE_FAIL.trips, ['2027-04-01', '2027-08-01']] });
  assert.ok(more.earliest > none.earliest);
  assert.equal(more.warnings.futureTrips, 1);
  const never = run({ ...base, trips: [...EXAMPLE_FAIL.trips, ['2027-04-01', '']] });
  assert.equal(never.earliest, null);
});

test('rolling check: the lowest 365-day count and its dates', () => {
  const r = run({ application: '2027-03-01', trips: [['2026-01-01', '2026-05-02']] });
  assert.equal(r.rolling.nz, 243); // 122 days away (1 January to 2 May) leave 243 in any window that holds the whole trip
  assert.equal(r.rolling.last - r.rolling.first + 1, 365);
  assert.equal(r.rolling.nz, 365 - r.rolling.worstAway.away);
  assert.equal(r.rolling.worstAway.away, 122);
  assert.equal(r.warnings.fourMonths.away, 122);
});

test('plain-English limits: over 4 months in any 12 months, over 15 months in total', () => {
  const none = run({ application: '2027-03-01', trips: [['2026-06-01', '2026-06-20']] });
  assert.equal(none.warnings.fourMonths, null);
  assert.equal(none.warnings.fifteenMonths, null);
  const long = run({ application: '2027-03-01', trips: [['2022-04-01', '2022-12-01'], ['2024-04-01', '2025-01-01']] });
  assert.equal(long.warnings.fifteenMonths, 245 + 276);
});

test('CSV: NZ+other is a travel day, a missing date is a gap that is listed and never filled in', () => {
  const csv = parseCountryDaysCSV('country_code,local_date\nNZ,2027-02-26\nNZ,2027-02-27\nAU,2027-02-27\nAU,2027-02-28\n');
  const r = run({ application: '2027-03-01', mode: 'away', records: csv.records, today: '2027-03-01' });
  assert.equal(r.years[0].nz, 1); // 26 Feb only; 27 Feb is a travel day (away) and 28 Feb is away
  assert.equal(r.years[0].away, 2);
  assert.equal(r.years[0].gap, 362);
  assert.deepEqual(r.gaps.map(g => [F(g.first), F(g.last)]), [['2022-03-01', '2027-02-25']]);
  assert.equal(r.upper, r.total + r.totalGap);
  const n = run({ application: '2027-03-01', mode: 'nz', records: csv.records, today: '2027-03-01' });
  assert.equal(n.years[0].nz, 2);
  // typed trips take priority over the file
  const t = run({ application: '2027-03-01', records: csv.records, today: '2027-03-01', trips: [['2027-02-20', '2027-02-26']] });
  assert.equal(t.years[0].away, 9); // 20 to 26 February from the trip (7), plus 27 February (travel day) and 28 February from the file
  assert.equal(t.years[0].nz, 0);
});

test('CSV: days from today on with no row are projected as in NZ, so the earliest-date search is consistent', async () => {
  const csv = await sample('synthetic-nz-citizenship-one-year-short.csv');
  const base = { residence: '2020-06-01', mode: 'split', records: csv.records, today: '2027-03-01' };
  const r = run({ ...base, application: '2027-03-01' });
  assert.ok(r.earliest > D('2027-03-01'));
  assert.equal(run({ ...base, application: F(r.earliest) }).primary, true);
  assert.equal(run({ ...base, application: F(r.earliest - 1) }).primary, false);
  assert.equal(run({ ...base, application: F(r.earliest) }).gaps.length, 0);
});

test('malformed CSV rows are listed as rejected with their line numbers', () => {
  const p = parseCountryDaysCSV('country_code,local_date\nNZ,2027-02-26\nZZ,2027-02-27\nNZ,2027-02-30\nNZ,\n');
  assert.deepEqual(p.rejected.map(x => x.row), [3, 4, 5]);
  assert.equal(p.records.length, 1);
});

test('trip validation and overlaps', () => {
  assert.ok(makeTrip('2026-03-02', '2026-03-01').error);
  assert.ok(makeTrip('2026-02-30', '2026-03-01').error);
  assert.ok(makeTrip('2026-03-01', '2026-13-01').error);
  assert.equal(makeTrip('2026-03-01', '').trip.ret, null);
  assert.equal(overlaps([T('2026-01-01', '2026-01-10'), T('2026-01-05', '2026-01-20')]).length, 1);
  assert.equal(overlaps([T('2026-01-01', '2026-01-10'), T('2026-01-10', '2026-01-20')]).length, 0);
  assert.equal(analyse({ application: null }).error, 'Enter the application date.');
});
