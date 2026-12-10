import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { test } from 'node:test';
import {
  LIMIT, WINDOW, makeTrip, dayset, usedOn, lastLegalDay, nextEntry, firstBreach, runs, analyse, summaryText, breachText,
  tripsFromRecords, parseCountryDaysCSV, parseDay, formatDay, EXAMPLE,
} from '../public/assets/schengen-core.mjs';
import { SCHENGEN_EXAMPLE, buildIndex, makeStay, schengenCheck } from '../public/assets/country-days-core.mjs';

const D = parseDay, F = formatDay;
const trip = (a, b, planned = false) => makeTrip(a, b, planned).trip;
const sample = await readFile(new URL('../public/samples/synthetic-country-days.csv', import.meta.url), 'utf8');
const page = await readFile(new URL('../content/schengen-calculator.html', import.meta.url), 'utf8');

test('the rule is 90 days in 180, as in the country-days calculator', () => {
  assert.equal(LIMIT, 90); assert.equal(WINDOW, 180);
});

test('entry and exit days count as full days; same-day entry and exit is one day', () => {
  assert.equal(dayset([trip('2026-03-10', '2026-03-10')]).size, 1);
  assert.equal(dayset([trip('2026-03-10', '2026-03-12')]).size, 3);
});

test('overlapping and adjacent trips count each date once', () => {
  const days = dayset([trip('2026-03-01', '2026-03-10'), trip('2026-03-08', '2026-03-15'), trip('2026-03-16', '2026-03-16')]);
  assert.equal(days.size, 16);
  assert.equal(usedOn(days, D('2026-03-31')), 16);
});

test('same totals as the country-days Schengen check on its worked example', () => {
  const stays = SCHENGEN_EXAMPLE.stays.map(s => makeStay(s.country, s.first, s.last).stay);
  const index = buildIndex([], stays);
  const days = dayset(SCHENGEN_EXAMPLE.stays.map(s => trip(s.first, s.last)));
  for (const ref of SCHENGEN_EXAMPLE.references) assert.equal(usedOn(days, D(ref)), schengenCheck(index, D(ref)).used);
});

test('a trip spanning the window boundary is only counted for the days inside it', () => {
  const t = trip('2026-01-01', '2026-01-31');
  const days = dayset([t]);
  // The window ending 2026-06-29 starts on 2026-01-01; ending 2026-06-30 starts on 2026-01-02.
  assert.equal(usedOn(days, D('2026-06-29')), 31);
  assert.equal(usedOn(days, D('2026-06-30')), 30);
  const r = analyse({ trips: [t], reference: D('2026-07-10'), want: 30 });
  assert.equal(F(r.windowStart), '2026-01-12');
  assert.equal(r.used, 20);
  assert.deepEqual(r.windowRuns.map(x => [F(x.first), F(x.last), x.days, F(x.dropsFrom), F(x.dropsUntil)]), [['2026-01-12', '2026-01-31', 20, '2026-07-11', '2026-07-30']]);
});

test('days left and the over-the-limit case', () => {
  const r = analyse({ trips: [trip('2026-01-01', '2026-02-28')], reference: D('2026-03-15') });
  assert.equal(r.used, 59); assert.equal(r.left, 31); assert.equal(r.over, 0);
  const full = analyse({ trips: [trip('2026-01-01', '2026-03-31')], reference: D('2026-03-31') });
  assert.equal(full.used, 90); assert.equal(full.left, 0);
  const over = analyse({ trips: [trip('2026-01-01', '2026-04-05')], reference: D('2026-04-05') });
  assert.equal(over.used, 95); assert.equal(over.over, 5); assert.equal(over.left, 0);
});

test('last legal day: a fresh 90-day stay ends on day 90; used days shorten it', () => {
  const none = dayset([]);
  const fresh = lastLegalDay(none, D('2026-06-01'));
  assert.equal(fresh.days, 90); assert.equal(F(fresh.last), '2026-08-29');
  assert.equal(none.size, 0, 'the lookup leaves the set unchanged');
  const days = dayset([trip('2026-01-01', '2026-01-30')]); // 30 days
  const r = lastLegalDay(days, D('2026-03-01'));
  assert.equal(r.days, 60); assert.equal(F(r.last), '2026-04-29');
});

test('last legal day: days that drop out of the window extend the stay', () => {
  // 90 days used, then the oldest drop out one a day while a new stay adds one a day.
  const days = dayset([trip('2026-01-01', '2026-03-31')]);
  const r = lastLegalDay(days, D('2026-06-29')); // 2026-01-01 is the 180th day back, so it is the last one in the window
  assert.equal(r.days, 0, 'the window still holds all 90 days, so the entry day is the 91st');
  const later = lastLegalDay(days, D('2026-06-30')); // window now starts 2026-01-02: 89 used + 1, and one drops out each day
  assert.equal(later.days, 90);
  assert.equal(lastLegalDay(days, D('2026-04-01')).days, 0, 'entering with 90 used and staying is over on the first day');
});

test('earliest recovery date: when N days are available again', () => {
  const days = dayset([trip('2026-01-01', '2026-03-31')]); // exactly 90 days, nothing left
  // Window ending 2026-06-29 starts 2026-01-01. One day is free on 2026-06-30 (the first day drops out).
  assert.equal(F(nextEntry(days, D('2026-04-15'), 1)), '2026-06-30');
  // 30 days: day k of a stay needs the first k days to have dropped out, so entry on 2026-06-30 gives 1 day, ... 
  const n30 = nextEntry(days, D('2026-04-15'), 30);
  assert.equal(F(n30), '2026-06-30');
  assert.equal(lastLegalDay(days, n30).days >= 30, true);
  assert.equal(lastLegalDay(days, n30 - 1).days < 30, true);
  assert.equal(F(nextEntry(dayset([]), D('2026-06-01'), 90)), '2026-06-01');
  assert.equal(F(nextEntry(days, D('2026-04-15'), 90)), '2026-06-30');
});

test('earliest recovery date counts a later planned trip too', () => {
  const days = dayset([trip('2026-01-01', '2026-03-31'), trip('2026-07-15', '2026-07-31', true)]);
  const next = nextEntry(days, D('2026-06-30'), 20);
  assert.equal(lastLegalDay(days, next).days >= 20, true);
  assert.equal(lastLegalDay(days, next - 1).days < 20 || next === D('2026-06-30'), true);
});

test('planned trip breach: the first day over 90, on and after a boundary', () => {
  const past = trip('2026-01-01', '2026-03-01'); // 60 days
  const planned = trip('2026-03-20', '2026-05-20', true); // 62 days
  const r = analyse({ trips: [past, planned], reference: D('2026-03-10') });
  // 60 past days + 31st planned day: 2026-03-20 + 30 = 2026-04-19
  assert.equal(F(r.plannedBreach.day), '2026-04-19'); assert.equal(r.plannedBreach.used, 91); assert.equal(r.plannedBreach.over, 1);
  assert.match(breachText(r), /2026-04-19/);
  const ok = analyse({ trips: [past, trip('2026-03-20', '2026-04-18', true)], reference: D('2026-03-10') });
  assert.equal(ok.plannedBreach, null);
  assert.match(breachText(ok), /No day in your planned trips/);
});

test('breach line says when the past trips alone already exceed 90', () => {
  const r = analyse({ trips: [trip('2026-01-01', '2026-04-05'), trip('2026-09-01', '2026-09-02', true)], reference: D('2026-05-01') });
  assert.equal(F(r.pastBreach.day), '2026-04-01');
  assert.match(breachText(r), /already exceed 90 on 2026-04-01/);
});

test('leap year: 29 February drops out of the window 180 days later', () => {
  const days = dayset([trip('2028-02-29', '2028-02-29')]);
  assert.equal(usedOn(days, D('2028-08-26')), 1);
  assert.equal(usedOn(days, D('2028-08-27')), 0);
  const [run] = runs(days, D('2028-01-01'), D('2028-12-31'));
  assert.equal(F(run.dropsFrom), '2028-08-27');
  const nonLeap = dayset([trip('2027-02-28', '2027-02-28')]);
  assert.equal(F(runs(nonLeap, D('2027-01-01'), D('2027-12-31'))[0].dropsFrom), '2027-08-27');
  assert.equal(firstBreach(days), null);
});

test('trips are validated', () => {
  assert.ok(makeTrip('2026-03-10', '2026-03-09').error);
  assert.ok(makeTrip('2026-02-30', '2026-03-09').error);
  assert.ok(makeTrip('', '2026-03-09').error);
  assert.ok(makeTrip('2026-01-01', '2040-01-02').error);
  assert.equal(makeTrip('2026-03-10', '2026-03-10').trip.planned, false);
});

test('a Country Days CSV keeps only Schengen countries and joins consecutive dates', () => {
  const parsed = parseCountryDaysCSV('country_code,local_date\nPT,2026-10-01\nES,2026-10-01\nFR,2026-10-02\nGB,2026-10-03\nIE,2026-10-04\nFR,2026-10-06\nUS,2026-10-07\n');
  assert.deepEqual(tripsFromRecords(parsed.records).map(t => [F(t.entry), F(t.exit), t.planned]), [['2026-10-01', '2026-10-02', false], ['2026-10-06', '2026-10-06', false]]);
  const synthetic = tripsFromRecords(parseCountryDaysCSV(sample).records);
  assert.deepEqual(synthetic.map(t => [F(t.entry), F(t.exit)]), [['2026-10-01', '2026-10-03']]);
});

test('the worked example matches the numbers printed on the page', () => {
  const trips = EXAMPLE.trips.map(t => makeTrip(...t).trip);
  const r = analyse({ trips, reference: D(EXAMPLE.reference), entry: D(EXAMPLE.entry), want: EXAMPLE.want });
  assert.equal(r.used, 70); assert.equal(r.left, 20);
  assert.equal(F(r.windowStart), '2026-01-03');
  assert.equal(F(r.stay.last), '2026-10-20'); assert.equal(r.stay.days, 50);
  assert.equal(F(r.next), '2026-07-11');
  assert.equal(F(r.plannedBreach.day), '2026-10-21'); assert.equal(r.plannedBreach.used, 91);
  assert.equal(summaryText(r), 'On 2026-07-01 you have used 70 days of 90 in the 180 days from 2026-01-03 to 2026-07-01, so 20 days are left. If you enter on 2026-09-01 and stay continuously, your last legal day is 2026-10-20 (50 days). You can enter for 30 days from 2026-07-11.');
  const example = page.slice(page.indexOf('id="example-output"'));
  for (const text of [summaryText(r), breachText(r)]) assert.ok(example.includes(text), `page is missing: ${text}`);
  for (const run of r.windowRuns) assert.ok(example.includes(`<td>${F(run.first)} to ${F(run.last)}</td><td>${run.days}</td><td>${F(run.dropsFrom)} to ${F(run.dropsUntil)}</td>`), F(run.first));
});

test('the page cites the official sources, has a noscript note and makes no third-party requests', () => {
  for (const url of ['https://eur-lex.europa.eu/eli/reg/2016/399/oj', 'https://travel-europe.europa.eu/ees_en', 'https://home-affairs.ec.europa.eu/policies/schengen/schengen-area_en']) assert.ok(page.includes(url), url);
  assert.match(page, /<noscript>/);
  assert.match(page, /id="limits"/);
  assert.ok(!/<script[^>]+src="https?:/.test(page));
});
