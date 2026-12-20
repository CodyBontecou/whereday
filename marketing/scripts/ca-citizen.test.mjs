import assert from 'node:assert/strict';
import { test } from 'node:test';
import {
  parseDay as D, formatDay as F, addYears, windowFor, makeTrip, absenceDays, parseTripsCSV, overlaps, analyse, earliestSigning, EXAMPLE,
} from '../public/assets/ca-citizen-core.mjs';

const T = (a, b) => makeTrip(a, b).trip;
const run = ({ sign, pr, tr = null, trips = [] }) => analyse({ sign: D(sign), pr: D(pr), tr: tr ? D(tr) : null, trips: trips.map(t => T(...t)) });

test('the guide example (invented data) gives 599, 299.5, 1,178 and 1,477.5', () => {
  const r = run(EXAMPLE);
  assert.equal(F(r.window.start), '2021-07-01');
  assert.equal(F(r.window.end), '2026-06-30');
  assert.equal(r.window.days, 1826);
  assert.equal(r.preDays, 599);
  assert.equal(r.credit, 299.5);
  assert.equal(r.capped, false);
  assert.equal(r.prDays, 1178);
  assert.equal(r.total, 1477.5);
  assert.equal(r.ok, true);
  assert.deepEqual(r.rows.map(x => x.inWindow), [9, 20, 18, 2]);
  assert.deepEqual(r.rows.map(x => x.absence), [9, 20, 18, 2]);
});

test('a same-day trip is 0 absence days and adjacent trips do not overlap', () => {
  assert.equal(absenceDays(T('2024-05-01', '2024-05-01')), 0);
  assert.equal(absenceDays(T('2024-05-01', '2024-05-02')), 0);
  assert.equal(absenceDays(T('2024-05-01', '2024-05-03')), 1);
  assert.equal(overlaps([T('2024-05-01', '2024-05-10'), T('2024-05-10', '2024-05-20')]).length, 0);
  assert.equal(overlaps([T('2024-05-01', '2024-05-12'), T('2024-05-10', '2024-05-20')]).length, 1);
  const r = run({ sign: '2026-07-01', pr: '2023-03-01', trips: [['2025-01-01', '2025-01-01']] });
  assert.equal(r.absPr, 0);
});

test('a trip spanning the PR date splits into before-PR and as-PR absence days', () => {
  // Left 25 Feb 2023, back 6 Mar 2023: absence days 26 Feb..5 Mar = 8; before PR (1 Mar): 26,27,28 Feb = 3; as PR: 1..5 Mar = 5.
  const r = run({ sign: '2026-07-01', pr: '2023-03-01', tr: '2021-07-01', trips: [['2023-02-25', '2023-03-06']] });
  assert.deepEqual([r.rows[0].absence, r.rows[0].inWindowBeforePr, r.rows[0].inWindowAsPr], [8, 3, 5]);
  assert.equal(r.absPre, 3);
  assert.equal(r.absPr, 5);
  assert.equal(r.preDays, 608 - 3);
  assert.equal(r.prDays, 1218 - 5);
});

test('pre-PR credit is capped at 365 and the cap is reported', () => {
  const r = run({ sign: '2026-07-01', pr: '2025-01-01', tr: '2021-07-01' });
  // 1 Jul 2021 to 31 Dec 2024 = 1,280 days -> 640 raw credit, capped to 365.
  assert.equal(r.preDays, 1280);
  assert.equal(r.rawCredit, 640);
  assert.equal(r.credit, 365);
  assert.equal(r.capped, true);
  assert.equal(r.prDays, 546); // 1 Jan 2025 to 30 Jun 2026
  assert.equal(r.total, 911);
  assert.equal(r.prOk, false);
  assert.equal(r.totalOk, false);
});

test('no temporary start date means no credit; a start after the PR date is ignored', () => {
  const a = run({ sign: '2026-07-01', pr: '2023-03-01' });
  assert.equal(a.preDays, 0);
  assert.equal(a.total, 1218);
  const b = run({ sign: '2026-07-01', pr: '2023-03-01', tr: '2024-01-01' });
  assert.equal(b.preDays, 0);
  assert.ok(b.warnings.some(w => w.includes('ignored')));
});

test('the window includes 29 February and is 1,827 days when the start is on or before it', () => {
  const w = windowFor(D('2028-03-01')); // 1 Mar 2023 .. 29 Feb 2028
  assert.equal(F(w.start), '2023-03-01');
  assert.equal(F(w.end), '2028-02-29');
  assert.equal(w.days, 1827);
  assert.equal(windowFor(D('2026-07-01')).days, 1826);
  assert.equal(F(addYears(D('2024-02-29'), -5)), '2019-03-01');
  assert.equal(F(windowFor(D('2024-02-29')).start), '2019-03-01');
  const r = run({ sign: '2028-03-01', pr: '2020-01-01' });
  assert.equal(r.prDays, 1827);
});

test('trips outside the window are ignored in the counts and flagged', () => {
  const r = run({ sign: '2026-07-01', pr: '2023-03-01', tr: '2021-07-01', trips: [['2021-06-20', '2021-07-05'], ['2018-01-01', '2018-02-01']] });
  assert.deepEqual(r.rows.map(x => [x.absence, x.inWindow, x.outside]), [[30, 0, 30], [14, 4, 10]]);
  assert.equal(r.absPre, 4);
  assert.ok(r.warnings.some(w => w.includes('outside')));
});

test('earliest signing date: steps forward with the moving window and meets both tests there but not the day before', () => {
  // PR on 1 Jan 2024, no temporary time, no trips: 730 PR days reached for a window ending 31 Dec 2025, but 1,095 needs 1,095 days.
  const trips = [];
  const e = earliestSigning({ pr: D('2024-01-01'), tr: null, trips, to: D('2032-01-01') });
  // 1,095 days from 1 Jan 2024 = 1 Jan 2027 is day 1,096 (2024 is a leap year), so window ending 31 Dec 2026 holds 1,096 days; day before: 1,095.
  assert.equal(F(e), '2026-12-31');
  const r = run({ sign: '2026-12-31', pr: '2024-01-01' });
  assert.equal(r.total, 1095);
  assert.equal(run({ sign: '2026-12-30', pr: '2024-01-01' }).total, 1094);
  assert.equal(r.earliest, e);
  // With temporary time the PR test can bind instead: 730 PR days.
  const t = run({ sign: '2026-07-01', pr: '2025-01-01', tr: '2021-07-01' });
  assert.equal(t.earliestAfterToday, true);
  assert.equal(F(t.earliest), '2027-01-01'); // 730 PR days from 1 Jan 2025 end 31 Dec 2026 (730 days: 2025 + 2026 = 730); 365 + 730 = 1,095
  assert.equal(run({ sign: F(t.earliest), pr: '2025-01-01', tr: '2021-07-01' }).ok, true);
  assert.equal(run({ sign: '2026-12-31', pr: '2025-01-01', tr: '2021-07-01' }).ok, false);
});

test('a trip pushes the earliest date back day for day', () => {
  const a = run({ sign: '2026-07-01', pr: '2025-01-01', tr: '2021-07-01' });
  const b = run({ sign: '2026-07-01', pr: '2025-01-01', tr: '2021-07-01', trips: [['2026-08-01', '2026-08-11']] });
  assert.equal(b.earliest - a.earliest, 9); // 9 absence days between 1 and 11 Aug
});

test('validation: PR date after signing date, return before departure, bad CSV lines', () => {
  assert.match(run({ sign: '2026-01-01', pr: '2026-02-01' }).error, /after the signing date/);
  assert.match(makeTrip('2024-05-10', '2024-05-01').error, /before the departure/);
  const p = parseTripsCSV('left,returned\n2024-01-01,2024-01-10\n2024-02-10,2024-02-01\nnonsense\n\n2024-03-01;2024-03-05\n');
  assert.equal(p.trips.length, 2);
  assert.equal(p.rejected.length, 2);
  assert.deepEqual(p.rejected.map(x => x.line), [3, 4]);
});
