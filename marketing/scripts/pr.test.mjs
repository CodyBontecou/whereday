import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { test } from 'node:test';
import {
  parseDay as D, formatDay as F, addYears, makeTrip, makeRange, windowFor, analyse, overlaps, parseCountryDaysCSV, EXAMPLE_UNDER, EXAMPLE_OVER,
} from '../public/assets/pr-core.mjs';

const T = (a, b = '') => makeTrip(a, b).trip;
const run = ({ landing, assessment, trips = [], ranges = [], records = null }) =>
  analyse({ landing: D(landing), assessment: D(assessment), trips: trips.map(t => T(...t)), ranges, records });
const exTrips = ex => ex.trips;
const sample = async name => parseCountryDaysCSV(await readFile(new URL(`../public/samples/${name}`, import.meta.url), 'utf8'));

test('worked example: PR under 5 years reproduces by hand, from typed trips and from the CSV', async () => {
  const csv = await sample('synthetic-pr-under-5-years.csv');
  assert.equal(csv.rejected.length, 0);
  for (const r of [run({ ...EXAMPLE_UNDER, trips: exTrips(EXAMPLE_UNDER) }), run({ ...EXAMPLE_UNDER, records: csv.records })]) {
    assert.equal(r.window.under, true);
    assert.equal(F(r.window.start), '2025-02-01');
    assert.equal(F(r.window.end), '2030-01-31');
    assert.equal(r.windowDays, 1826);
    assert.deepEqual(r.counts, { canada: 460, abroad: 208, norecord: 0, exception: 0 });
    assert.equal(r.under.need, 270);
    assert.equal(r.under.left, 1158);
    assert.equal(r.under.spare, 888);
    assert.equal(r.under.canStillMeet, true);
    assert.equal(F(r.under.mustBeBackBy), '2029-05-07');
  }
});

test('worked example: PR over 5 years reproduces by hand, from typed trips and from the CSV', async () => {
  const csv = await sample('synthetic-pr-over-5-years.csv');
  assert.equal(csv.rejected.length, 0);
  for (const r of [run({ ...EXAMPLE_OVER, trips: exTrips(EXAMPLE_OVER) }), run({ ...EXAMPLE_OVER, records: csv.records })]) {
    assert.equal(r.window.under, false);
    assert.equal(F(r.window.start), '2021-12-01');
    assert.equal(F(r.window.end), '2026-11-30');
    assert.equal(r.windowDays, 1826); // includes 29 February 2024
    assert.deepEqual(r.counts, { canada: 1047, abroad: 779, norecord: 0, exception: 0 });
    assert.equal(r.shortfall, -317);
    assert.equal(r.forward.available, true);
    assert.equal(F(r.forward.lastDate), '2028-10-23');
    assert.equal(r.forward.daysAfter, 692);
    assert.equal(r.forward.atLast, 730);
    assert.deepEqual(r.years.slice(0, 2).map(y => [y.year, y.days, y.canada]), [[2021, 31, 22], [2022, 365, 60]]);
    assert.equal(r.years.reduce((s, y) => s + y.canada, 0), 1047);
  }
});

test('the forward look is exact: 730 on the last date, 729 the day after', () => {
  const r = run({ ...EXAMPLE_OVER, trips: exTrips(EXAMPLE_OVER) });
  const again = D2 => run({ ...EXAMPLE_OVER, assessment: F(D2), trips: exTrips(EXAMPLE_OVER).concat([[EXAMPLE_OVER.assessment, '']]) });
  assert.equal(again(r.forward.lastDate).total, 730);
  assert.equal(again(r.forward.lastDate + 1).total, 729);
});

test('a same-day trip is not an absence; departure and return days are days in Canada', () => {
  const r = run({ landing: '2025-01-01', assessment: '2025-02-01', trips: [['2025-01-10', '2025-01-10'], ['2025-01-15', '2025-01-18']] });
  assert.equal(r.counts.abroad, 2); // 16 and 17 January only
  assert.equal(r.counts.canada, 31 - 2);
  assert.equal(r.warnings.sameDay, 1);
});

test('landing exactly 5 years before the assessment date uses the 5 years before it', () => {
  const w = windowFor(D('2021-12-01'), D('2026-12-01'));
  assert.equal(w.under, false);
  assert.equal(F(w.start), '2021-12-01');
  assert.equal(F(w.end), '2026-11-30');
  const day = windowFor(D('2021-12-01'), D('2026-11-30'));
  assert.equal(day.under, true);
  assert.equal(F(day.end), '2026-11-30');
});

test('the window follows the leap day', () => {
  const w = windowFor(D('2023-03-01'), D('2028-03-01'));
  assert.equal(w.end - w.start + 1, 1827); // two leap days, 29 February 2024 and 29 February 2028
  assert.equal(F(addYears(D('2024-02-29'), 5)), '2029-03-01');
  const r = run({ landing: '2020-01-01', assessment: '2028-03-01' });
  assert.equal(r.windowDays, 1827); // 2023-03-01 to 2028-02-29
  assert.equal(F(r.window.end), '2028-02-29');
});

test('a trip with no return date is abroad from the day after departure on', () => {
  const r = run({ landing: '2025-01-01', assessment: '2025-03-01', trips: [['2025-02-01', '']] });
  assert.equal(r.counts.canada, 32); // 1 Jan to 1 Feb
  assert.equal(r.counts.abroad, 27); // 2 to 28 February: the window ends the day before the assessment date
  assert.equal(r.warnings.openTrips, 1);
});

test('dates before the landing date and outside the window never count', () => {
  const r = run({ landing: '2025-06-01', assessment: '2025-07-01', trips: [['2025-01-01', '2025-05-01'], ['2025-06-10', '2025-06-12']] });
  assert.equal(r.windowDays, 1826);
  assert.equal(r.counts.canada + r.counts.abroad, 30);
  assert.equal(r.counts.abroad, 1);
  const over = run({ landing: '2015-01-01', assessment: '2026-01-01', trips: [['2019-01-01', '2019-12-31']] });
  assert.equal(over.counts.abroad, 0); // the trip is before the 5-year window
  assert.equal(over.counts.canada, 1826);
});

test('CSV gaps are uncertain, not zero, and are never counted as days in Canada', () => {
  const csv = parseCountryDaysCSV('country_code,local_date\nCA,2025-01-01\nCA,2025-01-02\nCA,2025-01-05\n');
  const r = run({ landing: '2025-01-01', assessment: '2025-01-08', records: csv.records });
  assert.equal(r.counts.canada, 3);
  assert.equal(r.counts.norecord, 4); // 3, 4, 6 and 7 January
  assert.equal(r.upper, 7);
  assert.equal(r.warnings.noRecord, 4);
});

test('days abroad that count are a separate line and never counted twice', () => {
  const r = run({ landing: '2025-01-01', assessment: '2025-03-01', trips: [['2025-01-10', '2025-01-20']], ranges: [{ first: D('2025-01-05'), last: D('2025-01-25') }] });
  assert.equal(r.counts.exception, 9); // 11 to 19 January, which are otherwise abroad
  assert.equal(r.counts.abroad, 0);
  assert.equal(r.total, r.counts.canada + 9);
  assert.equal(r.counts.canada, 59 - 9);
  assert.ok(makeRange('2025-01-01', '2025-01-05', false).error);
  assert.ok(makeRange('2025-01-05', '2025-01-01', true).error);
  assert.ok(makeRange('2025-01-01', '2025-01-05', true).range);
});

test('a PR who can no longer reach 730 is told so', () => {
  const r = run({ landing: '2025-01-01', assessment: '2029-06-01', trips: [['2025-01-02', '2028-12-30']] });
  assert.equal(r.under.canStillMeet, false);
  assert.equal(r.under.mustBeBackBy, null);
  const met = run({ landing: '2020-01-01', assessment: '2022-01-10' });
  assert.equal(met.under.alreadyMet, true);
});

test('trip validation: return before departure, bad dates, overlaps', () => {
  assert.ok(makeTrip('2025-03-02', '2025-03-01').error);
  assert.ok(makeTrip('2025-02-30', '2025-03-01').error);
  assert.ok(makeTrip('2025-03-01', '2025-13-01').error);
  assert.equal(makeTrip('2025-03-01', '').trip.ret, null);
  assert.equal(overlaps([T('2025-01-01', '2025-01-10'), T('2025-01-05', '2025-01-20')]).length, 1);
  assert.equal(overlaps([T('2025-01-01', '2025-01-10'), T('2025-01-10', '2025-01-20')]).length, 0);
  assert.equal(overlaps([T('2025-01-01', ''), T('2025-02-01', '2025-02-05')]).length, 1);
});

test('CSV rows with bad dates or codes are listed with their line numbers', () => {
  const p = parseCountryDaysCSV('country_code,local_date\nCA,2025-01-01\nZZ,2025-01-02\nCA,2025-02-30\n');
  assert.deepEqual(p.rejected.map(r => r.row), [3, 4]);
});

test('a CSV CA row inside a typed trip is a conflict and the typed trip wins', () => {
  const csv = parseCountryDaysCSV('country_code,local_date\nCA,2025-01-01\nCA,2025-01-02\nCA,2025-01-03\nCA,2025-01-04\n');
  const r = run({ landing: '2025-01-01', assessment: '2025-01-05', trips: [['2025-01-01', '2025-01-04']], records: csv.records });
  assert.equal(r.counts.abroad, 2);
  assert.equal(r.warnings.conflicts.length, 2);
});

test('forward look is unavailable when already under 730', () => {
  const r = run({ landing: '2015-01-01', assessment: '2026-01-01', trips: [['2021-02-01', '2025-12-01']] });
  assert.equal(r.forward.available, false);
});
