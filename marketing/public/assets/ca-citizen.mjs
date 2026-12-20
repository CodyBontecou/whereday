import { parseDay, formatDay, makeTrip, parseTripsCSV, analyse, absenceDays, MAX_TRIPS, TOTAL_REQUIRED, PR_REQUIRED, EXAMPLE } from './ca-citizen-core.mjs';
import { localDay, MAX_BYTES } from './country-days-core.mjs';

const $ = id => document.getElementById(id);
const num = n => n.toLocaleString('en-US', { maximumFractionDigits: 1 });
const plural = (n, word) => `${num(n)} ${n === 1 ? word : word + 's'}`;
const state = { trips: [], rejected: [] };

function node(tag, text, className) {
  const el = document.createElement(tag);
  if (text !== undefined) el.textContent = text;
  if (className) el.className = className;
  return el;
}
const setStatus = text => { $('cc-status').textContent = text; };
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

function renderLists() {
  const list = $('cc-trips');
  list.replaceChildren();
  $('cc-trips-empty').hidden = state.trips.length > 0;
  [...state.trips].sort((a, b) => a.dep - b.dep).forEach(trip => {
    const item = node('li', `${formatDay(trip.dep)} to ${formatDay(trip.ret)} · ${plural(absenceDays(trip), 'absence day')} `);
    const remove = node('button', 'Delete'); remove.type = 'button';
    remove.setAttribute('aria-label', `Delete trip from ${formatDay(trip.dep)}`);
    remove.addEventListener('click', () => { state.trips.splice(state.trips.indexOf(trip), 1); setStatus('Trip deleted.'); render(); });
    item.append(remove); list.append(item);
  });
  $('cc-clear').disabled = !state.trips.length && !state.rejected.length;
  $('cc-rejected').hidden = !state.rejected.length;
  const body = $('cc-rejected-rows');
  body.replaceChildren();
  for (const item of state.rejected.slice(0, 200)) {
    const row = document.createElement('tr');
    const th = node('th', String(item.line)); th.scope = 'row';
    row.append(th, node('td', item.reason), node('td', item.text));
    body.append(row);
  }
}

function render() {
  renderLists();
  const out = $('cc-result');
  out.replaceChildren();
  const sign = parseDay($('cc-sign').value), pr = parseDay($('cc-pr').value);
  const trText = $('cc-tr').value, tr = trText ? parseDay(trText) : null;
  if (trText && tr === null) { out.textContent = 'The temporary-resident start date is not a valid date.'; return; }
  const r = analyse({ sign, pr, tr, trips: state.trips });
  if (r.error) { out.textContent = r.error; return; }
  const w = r.window;

  const hp = node('p', undefined, r.ok ? undefined : 'cdc-error');
  hp.append(node('strong', r.ok
    ? `Both tests are met on ${formatDay(r.sign)}: ${num(r.total)} days against ${num(TOTAL_REQUIRED)}, and ${num(r.prDays)} PR days against ${PR_REQUIRED}.`
    : `Not yet on ${formatDay(r.sign)}: ${!r.totalOk ? `${num(r.totalShort)} days short of ${num(TOTAL_REQUIRED)}` : ''}${!r.totalOk && !r.prOk ? ' and ' : ''}${!r.prOk ? `${num(r.prShort)} PR days short of ${PR_REQUIRED}` : ''}.`));
  out.append(hp);
  if (r.ok && r.total <= TOTAL_REQUIRED + 30) out.append(node('p', `That is a thin margin. IRCC suggests applying with more than ${num(TOTAL_REQUIRED)} days in case of calculation problems.`, 'cdc-error'));

  out.append(node('h4', '1. The window'));
  const dl = node('dl', undefined, 'cdc-figures');
  fig(dl, 'Window', `${formatDay(w.start)} to ${formatDay(w.end)} (${plural(w.days, 'day')})`);
  fig(dl, 'Rule', 'Same calendar date 5 years before the signing date, up to the day before it');
  out.append(dl);

  out.append(node('h4', '2. The working'));
  out.append(table('Working', ['Step', 'Days'], [
    ['Days in Canada before PR, on or after the temporary start date', num(r.preDays)],
    [`Half-day credit (${num(r.preDays)} × 0.5${r.capped ? `, capped at 365` : ''})`, num(r.credit)],
    ['Days in Canada as a PR', num(r.prDays)],
    ['Total (PR days + credit)', num(r.total)],
    [`Against ${num(TOTAL_REQUIRED)}`, r.totalOk ? `${num(r.total - TOTAL_REQUIRED)} to spare` : `${num(r.totalShort)} short`],
    [`PR days against ${PR_REQUIRED}`, r.prOk ? `${num(r.prDays - PR_REQUIRED)} to spare` : `${num(r.prShort)} short`],
  ]));
  if (r.capped) out.append(node('p', `The credit cap was hit: ${num(r.rawCredit)} days of credit would be ${num(r.rawCredit - 365)} over the 365 maximum.`, 'gpx-small'));
  out.append(node('p', `Absence days inside the window: ${num(r.absPre)} before PR, ${num(r.absPr)} as a PR.`, 'gpx-small'));

  out.append(node('h4', '3. Earliest date to sign'));
  if (r.earliest === null) out.append(node('p', 'No date in the next 6 years meets both tests with the trips you entered. Check the PR date.'));
  else if (r.earliestAfterToday) out.append(node('p', `With the trips you entered and no more, the earliest signing date that meets both tests is ${formatDay(r.earliest)}, ${plural(r.earliest - r.sign, 'day')} after the date you entered. Aim later than that for a margin.`));
  else out.append(node('p', `With the trips you entered, both tests were first met on ${formatDay(r.earliest)}, which is on or before the date you entered. Later trips can change this, so check the date you will actually sign.`));
  if (r.earliest !== null) out.append(node('p', 'The search steps the signing date forward a day at a time, moves the 5-year window with it and assumes you are in Canada on every day with no trip.', 'gpx-small'));

  out.append(node('h4', '4. Trips and absence days inside the window'));
  if (!r.rows.length) out.append(node('p', 'No trips entered, so every day is counted as a day in Canada.'));
  else out.append(table('Trips', ['Left', 'Returned', 'Absence days', 'Inside the window', 'Before PR', 'As PR', 'Outside window'],
    r.rows.map(x => [formatDay(x.trip.dep), formatDay(x.trip.ret), num(x.absence), num(x.inWindow), num(x.inWindowBeforePr), num(x.inWindowAsPr), num(x.outside)])));
  if (r.warnings.length) {
    out.append(node('h4', 'Warnings about your data'));
    const ul = node('ul'); for (const x of r.warnings) ul.append(node('li', x)); out.append(ul);
  }
}


function addTrips(trips, rejected) {
  let added = 0;
  for (const t of trips) { if (state.trips.length >= MAX_TRIPS) break; state.trips.push(t); added++; }
  state.rejected = rejected;
  return added;
}

function init() {
  $('cc-tool').hidden = false;
  $('cc-sign').value = formatDay(localDay(new Date()));
  for (const id of ['cc-sign', 'cc-pr', 'cc-tr']) $(id).addEventListener('input', render);
  $('cc-trip-form').addEventListener('submit', event => {
    event.preventDefault();
    const r = makeTrip($('cc-dep').value, $('cc-ret').value);
    if (r.error) { $('cc-trip-error').textContent = r.error; return; }
    if (state.trips.length >= MAX_TRIPS) { $('cc-trip-error').textContent = `At most ${MAX_TRIPS} trips.`; return; }
    $('cc-trip-error').textContent = '';
    state.trips.push(r.trip);
    setStatus('Trip added.');
    $('cc-trip-form').reset();
    render();
  });
  $('cc-paste-add').addEventListener('click', () => {
    const p = parseTripsCSV($('cc-paste').value);
    const n = addTrips(p.trips, p.rejected);
    setStatus(`Added ${plural(n, 'trip')} from the pasted text, ${plural(p.rejected.length, 'line')} not used.`);
    if (n) $('cc-paste').value = '';
    render();
  });
  $('cc-file').addEventListener('change', event => {
    const file = event.target.files?.[0];
    if (!file) return;
    if (file.size > MAX_BYTES) { setStatus(`${file.name} is larger than 10 MiB.`); return; }
    const reader = new FileReader();
    reader.onload = () => {
      const p = parseTripsCSV(String(reader.result));
      const n = addTrips(p.trips, p.rejected);
      setStatus(`Read ${file.name}: added ${plural(n, 'trip')}, ${plural(p.rejected.length, 'line')} not used.`);
      render();
    };
    reader.onerror = () => setStatus(`${file.name} could not be read.`);
    reader.readAsText(file);
    event.target.value = '';
  });
  $('cc-example').addEventListener('click', () => {
    state.trips = EXAMPLE.trips.map(([a, b]) => makeTrip(a, b).trip); state.rejected = [];
    $('cc-sign').value = EXAMPLE.sign; $('cc-pr').value = EXAMPLE.pr; $('cc-tr').value = EXAMPLE.tr;
    setStatus('Loaded the invented example (synthetic data, not a real person): 4 trips, signing date 2026-07-01.');
    render();
  });
  $('cc-clear').addEventListener('click', () => { state.trips = []; state.rejected = []; setStatus('Cleared the trips. Nothing was saved.'); render(); });
  render();
}

init();
