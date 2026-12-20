import { parseDay, formatDay, makeTrip, makeRange, analyse, parseCountryDaysCSV, tripAbroadDays, REQUIRED, MAX_TRIPS, MAX_RANGES, EXAMPLE_UNDER, EXAMPLE_OVER } from './pr-core.mjs';
import { localDay, MAX_BYTES } from './country-days-core.mjs';

const $ = id => document.getElementById(id);
const plural = (n, word) => `${n.toLocaleString('en-US')} ${n === 1 ? word : word + 's'}`;
const state = { trips: [], ranges: [], records: null, csvName: '', rejected: [] };

function node(tag, text, className) {
  const el = document.createElement(tag);
  if (text !== undefined) el.textContent = text;
  if (className) el.className = className;
  return el;
}
const setStatus = text => { $('pr-status').textContent = text; };
const range = (a, b) => `${formatDay(a)} to ${formatDay(b)}`;
const fig = (list, title, value) => { const d = node('div'); d.append(node('dt', title), node('dd', value)); list.append(d); };
function table(caption, heads, rows) {
  const wrap = node('div', undefined, 'table-scroll'); wrap.tabIndex = 0; wrap.setAttribute('role', 'region'); wrap.setAttribute('aria-label', caption);
  const t = node('table'), hr = node('tr');
  for (const h of heads) { const th = node('th', h); th.scope = 'col'; hr.append(th); }
  const head = node('thead'); head.append(hr); t.append(head);
  const body = node('tbody');
  for (const r of rows) {
    const tr = node('tr');
    r.forEach((v, i) => { const c = node(i === 0 ? 'th' : 'td', v); if (i === 0) c.scope = 'row'; tr.append(c); });
    body.append(tr);
  }
  t.append(body); wrap.append(t);
  return wrap;
}
const listOf = items => { const ul = node('ul'); for (const i of items) ul.append(node('li', i)); return ul; };

function renderLists() {
  const trips = $('pr-trips');
  trips.replaceChildren();
  $('pr-trips-empty').hidden = state.trips.length > 0;
  [...state.trips].sort((a, b) => a.dep - b.dep).forEach(trip => {
    const item = node('li');
    const days = tripAbroadDays(trip);
    const label = trip.ret === null ? `${formatDay(trip.dep)}, still abroad` : trip.ret === trip.dep ? `${formatDay(trip.dep)}, same-day trip (not an absence)` : `${range(trip.dep, trip.ret)} · ${plural(days, 'day')} abroad`;
    item.append(`${label}${trip.note ? ` · ${trip.note}` : ''} `);
    const remove = node('button', 'Delete'); remove.type = 'button';
    remove.setAttribute('aria-label', `Delete trip from ${formatDay(trip.dep)}`);
    remove.addEventListener('click', () => { state.trips.splice(state.trips.indexOf(trip), 1); setStatus('Trip deleted.'); render(); });
    item.append(remove); trips.append(item);
  });
  const rs = $('pr-ranges');
  rs.replaceChildren();
  $('pr-ranges-empty').hidden = state.ranges.length > 0;
  [...state.ranges].sort((a, b) => a.first - b.first).forEach(r => {
    const item = node('li', `${range(r.first, r.last)}${r.note ? ` · ${r.note}` : ''} · evidence confirmed `);
    const remove = node('button', 'Delete'); remove.type = 'button';
    remove.setAttribute('aria-label', `Delete counted days from ${formatDay(r.first)}`);
    remove.addEventListener('click', () => { state.ranges.splice(state.ranges.indexOf(r), 1); setStatus('Range deleted.'); render(); });
    item.append(remove); rs.append(item);
  });
  $('pr-clear').disabled = !state.trips.length && !state.ranges.length && !state.records && !state.rejected.length;
  $('pr-rejected').hidden = !state.rejected.length;
  const body = $('pr-rejected-rows');
  body.replaceChildren();
  for (const item of state.rejected.slice(0, 500)) {
    const row = document.createElement('tr');
    const th = node('th', String(item.row)); th.scope = 'row';
    row.append(th, node('td', item.reason), node('td', item.text));
    body.append(row);
  }
}

function render() {
  renderLists();
  const out = $('pr-result');
  out.replaceChildren();
  const landing = parseDay($('pr-landing').value), assessment = parseDay($('pr-assessment').value);
  if (landing === null) { out.textContent = 'Enter the date you became a permanent resident to see the result.'; return; }
  if (assessment === null) { out.textContent = 'Enter the assessment date to see the result.'; return; }
  const r = analyse({ landing, assessment, trips: state.trips, records: state.records, ranges: state.ranges });
  if (r.error) { out.textContent = r.error; return; }
  const c = r.counts, w = r.window;

  const meets = r.total >= REQUIRED;
  const uncertain = c.norecord > 0;
  let headline;
  if (w.under) {
    headline = r.under.alreadyMet ? `You already have ${r.total} of the ${REQUIRED} days: you can meet it.`
      : r.under.canStillMeet ? `You have ${r.total} of ${REQUIRED} days so far, and you can still meet it.`
      : `You have ${r.total} of ${REQUIRED} days so far, and you can no longer meet it before the 5th anniversary.`;
  } else headline = meets ? `You have ${r.total} days in the window: ${r.total - REQUIRED} more than ${REQUIRED}.` : `You have ${r.total} days in the window: ${REQUIRED - r.total} short of ${REQUIRED}.`;
  const good = meets || (w.under && r.under.canStillMeet);
  const hp = node('p', undefined, good ? undefined : 'cdc-error'); hp.append(node('strong', headline)); out.append(hp);
  if (uncertain) out.append(node('p', `Uncertain: ${plural(c.norecord, 'day')} in the window have no record. They are not counted, so the true count is between ${r.total} and ${r.upper}.`, 'cdc-error'));

  out.append(node('h4', '1. The window'));
  const dl = node('dl', undefined, 'cdc-figures');
  fig(dl, 'Window', `${range(w.start, w.end)} (${plural(r.windowDays, 'day')})`);
  fig(dl, 'Case', w.under ? `PR for less than 5 years: landing date to the day before the 5th anniversary (${formatDay(w.anniversary)})` : 'PR for 5 years or more: the 5 years immediately before the assessment date');
  out.append(dl);

  out.append(node('h4', '2. The working'));
  const rows = [
    ['Days in the window up to the day before the assessment date', plural(c.canada + c.abroad + c.norecord + c.exception, 'day')],
    ['Days outside Canada, not counted', plural(c.abroad, 'day')],
    ['Days with no record, not counted', plural(c.norecord, 'day')],
    ['Days in Canada', plural(c.canada, 'day')],
    ['Days abroad that count (s.28(2)(a)), shown separately', plural(c.exception, 'day')],
    ['Total counted', plural(r.total, 'day')],
    [`Against ${REQUIRED}`, r.shortfall > 0 ? `${r.shortfall} short` : `${-r.shortfall} to spare`],
  ];
  out.append(table('Working', ['Step', 'Days'], rows));

  if (w.under) {
    const u = r.under;
    out.append(node('h4', '3. Can you still reach 730 by the 5th anniversary?'));
    const ul = node('dl', undefined, 'cdc-figures');
    fig(ul, 'Days left in the window', `${plural(u.left, 'day')} (${formatDay(assessment)} to ${formatDay(w.end)})`);
    fig(ul, 'Still needed', plural(u.need, 'day'));
    fig(ul, 'Result', u.alreadyMet ? 'Already reached' : u.canStillMeet ? 'You can still meet it' : 'You can no longer meet it');
    if (u.canStillMeet && !u.alreadyMet) {
      fig(ul, 'Latest date to be back in Canada and stay', formatDay(u.mustBeBackBy));
      fig(ul, 'Days you could still spend abroad', plural(u.spare, 'day'));
    }
    out.append(ul);
    if (u.canStillMeet && !u.alreadyMet) out.append(node('p', `Being in Canada on every day from ${formatDay(u.mustBeBackBy)} to ${formatDay(w.end)} adds ${plural(u.need, 'day')}. The day you return counts. This assumes you are in Canada on the assessment date and make no other trips you have not entered.`, 'gpx-small'));
  } else {
    out.append(node('h4', '3. How long could you stay away?'));
    const f = r.forward;
    if (!f.available) out.append(node('p', `The count on the assessment date is ${f.now}, below ${REQUIRED}, so there is no time to spare: the 730 days would not be met on that date.`));
    else {
      const ul = node('dl', undefined, 'cdc-figures');
      fig(ul, 'If you left on the assessment date and stayed away', `You would still have ${REQUIRED} days if assessed on or before ${formatDay(f.lastDate)}`);
      fig(ul, 'That is', `${plural(f.daysAfter, 'day')} after ${formatDay(assessment)}`);
      out.append(ul);
      out.append(node('p', 'The departure day counts as a day in Canada and the days after it are abroad. As the window rolls forward, old days drop out: this is the last assessment date, such as a border examination on your return, with 730 days in the 5 years before it. It uses only the trips you entered.', 'gpx-small'));
    }
  }

  out.append(node('h4', '4. Days in Canada by calendar year'));
  out.append(table('Days by calendar year', ['Year', 'Days in window', 'In Canada', 'Abroad', 'No record', 'Counted abroad'],
    r.years.map(y => [String(y.year), String(y.days), String(y.canada), String(y.abroad), String(y.norecord), String(y.exception)])));

  const wr = r.warnings, notes = [];
  if (!state.trips.length && !state.records) notes.push('No trips or CSV are loaded, so every day since landing is counted as a day in Canada.');
  if (wr.overlaps.length) notes.push(`${plural(wr.overlaps.length, 'pair')} of trips overlap (first: ${formatDay(wr.overlaps[0][0].dep)} and ${formatDay(wr.overlaps[0][1].dep)}). Each day is counted once, but check the dates.`);
  if (wr.conflicts.length) notes.push(`${plural(wr.conflicts.length, 'date')} have a CA row in the CSV but fall inside a trip you typed (first: ${formatDay(wr.conflicts[0])}). The typed trip was used.`);
  if (wr.csvLoaded && wr.noRecord) notes.push(`${plural(wr.noRecord, 'day')} in the window have no CSV row${wr.csvFirst !== null ? ` (the file covers ${range(wr.csvFirst, wr.csvLast)})` : ''}. Gaps make the count uncertain, not zero: they are left out of the count above.`);
  if (wr.openTrips) notes.push(`${plural(wr.openTrips, 'trip')} with no return date: counted as abroad from the day after departure on.`);
  if (wr.sameDay) notes.push(`${plural(wr.sameDay, 'same-day trip')} out and back: not an absence.`);
  if (wr.beforeLanding) notes.push(`${plural(wr.beforeLanding, 'trip')} ended before the landing date and were ignored.`);
  if (wr.rangesOutside) notes.push(`${plural(wr.rangesOutside, 'counted-days range')} fall outside the days counted so far and add nothing.`);
  if (notes.length) { out.append(node('h4', 'Warnings about your data')); out.append(listOf(notes)); }
}

function init() {
  $('pr-tool').hidden = false;
  $('pr-assessment').value = formatDay(localDay(new Date()));
  for (const id of ['pr-landing', 'pr-assessment']) $(id).addEventListener('input', render);
  $('pr-file').addEventListener('change', event => {
    const file = event.target.files?.[0];
    if (!file) return;
    if (file.size > MAX_BYTES) { setStatus(`${file.name} is larger than 10 MiB.`); return; }
    const reader = new FileReader();
    reader.onload = () => {
      try {
        const p = parseCountryDaysCSV(String(reader.result));
        state.records = p.records; state.rejected = p.rejected; state.csvName = file.name;
        setStatus(`Read ${file.name}: ${plural(p.records.length, 'dated row')} used, ${plural(p.rejected.length, 'row')} not used.`);
      } catch (error) { setStatus(`${file.name} could not be used: ${error.message}`); }
      render();
    };
    reader.onerror = () => setStatus(`${file.name} could not be read.`);
    reader.readAsText(file);
    event.target.value = '';
  });
  $('pr-trip-form').addEventListener('submit', event => {
    event.preventDefault();
    const r = makeTrip($('pr-dep').value, $('pr-ret').value, $('pr-note').value);
    if (r.error) { $('pr-trip-error').textContent = r.error; return; }
    if (state.trips.length >= MAX_TRIPS) { $('pr-trip-error').textContent = `At most ${MAX_TRIPS} trips.`; return; }
    $('pr-trip-error').textContent = '';
    state.trips.push(r.trip);
    setStatus('Trip added.');
    $('pr-trip-form').reset();
    render();
  });
  $('pr-range-form').addEventListener('submit', event => {
    event.preventDefault();
    const r = makeRange($('pr-rfirst').value, $('pr-rlast').value, $('pr-evidence').checked, $('pr-rnote').value);
    if (r.error) { $('pr-range-error').textContent = r.error; return; }
    if (state.ranges.length >= MAX_RANGES) { $('pr-range-error').textContent = `At most ${MAX_RANGES} ranges.`; return; }
    $('pr-range-error').textContent = '';
    state.ranges.push(r.range);
    setStatus('Counted days added as a separate line.');
    $('pr-range-form').reset();
    render();
  });
  const load = (ex, label) => {
    state.trips = ex.trips.map(([a, b]) => makeTrip(a, b, 'invented example').trip);
    state.ranges = []; state.records = null; state.rejected = [];
    $('pr-landing').value = ex.landing; $('pr-assessment').value = ex.assessment;
    setStatus(`Loaded the invented ${label} example: ${plural(state.trips.length, 'trip')}, assessment date ${ex.assessment}.`);
    render();
  };
  $('pr-example-under').addEventListener('click', () => load(EXAMPLE_UNDER, 'PR for less than 5 years'));
  $('pr-example-over').addEventListener('click', () => load(EXAMPLE_OVER, 'PR for 5 years or more'));
  $('pr-clear').addEventListener('click', () => { state.trips = []; state.ranges = []; state.records = null; state.rejected = []; setStatus('Cleared. Nothing was saved.'); render(); });
  render();
}

init();
