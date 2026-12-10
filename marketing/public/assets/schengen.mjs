import {
  makeTrip, analyse, summaryText, breachText, parseCountryDaysCSV, tripsFromRecords, dayset, usedOn, parseDay, formatDay, EXAMPLE, MAX_TRIPS, WINDOW,
} from './schengen-core.mjs';
import { localDay, MAX_BYTES } from './country-days-core.mjs';

const $ = id => document.getElementById(id);
const plural = (n, word) => `${n.toLocaleString('en-US')} ${n === 1 ? word : word + 's'}`;
const state = { trips: [], rejected: [], ignored: 0 };

function node(tag, text, className) {
  const el = document.createElement(tag);
  if (text !== undefined) el.textContent = text;
  if (className) el.className = className;
  return el;
}
const setStatus = text => { $('sch-status').textContent = text; };
function table(caption, heads, rows) {
  const wrap = node('div', undefined, 'table-scroll'); wrap.tabIndex = 0; wrap.setAttribute('role', 'region'); wrap.setAttribute('aria-label', caption);
  const t = node('table'), hr = node('tr');
  for (const h of heads) { const th = node('th', h); th.scope = 'col'; hr.append(th); }
  const head = node('thead'); head.append(hr); t.append(head);
  const body = node('tbody');
  for (const r of rows) { const tr = node('tr'); r.forEach((v, i) => { const c = node(i === 0 ? 'th' : 'td', v); if (i === 0) c.scope = 'row'; tr.append(c); }); body.append(tr); }
  t.append(body); wrap.append(t);
  return wrap;
}

function renderTrips() {
  const list = $('sch-trips');
  list.replaceChildren();
  $('sch-trips-empty').hidden = state.trips.length > 0;
  [...state.trips].sort((a, b) => a.entry - b.entry).forEach(trip => {
    const item = node('li');
    item.append(`${formatDay(trip.entry)} to ${formatDay(trip.exit)} · ${plural(trip.exit - trip.entry + 1, 'day')} `);
    const label = node('label'); const box = node('input'); box.type = 'checkbox'; box.checked = trip.planned;
    box.addEventListener('change', () => { trip.planned = box.checked; render(); });
    label.append(box, ' Planned ');
    const remove = node('button', 'Delete'); remove.type = 'button';
    remove.setAttribute('aria-label', `Delete trip from ${formatDay(trip.entry)}`);
    remove.addEventListener('click', () => { state.trips.splice(state.trips.indexOf(trip), 1); setStatus('Trip deleted.'); render(); });
    item.append(label, remove);
    list.append(item);
  });
  $('sch-clear').disabled = !state.trips.length && !state.rejected.length;
}

function renderRejected() {
  $('sch-rejected').hidden = !state.rejected.length;
  const body = $('sch-rejected-rows');
  body.replaceChildren();
  for (const item of state.rejected.slice(0, 500)) {
    const row = document.createElement('tr');
    const th = node('th', String(item.row)); th.scope = 'row';
    row.append(th, node('td', item.reason), node('td', item.text));
    body.append(row);
  }
}

function render() {
  renderTrips(); renderRejected();
  const out = $('sch-result');
  out.replaceChildren();
  $('sch-copy').disabled = true;
  const reference = parseDay($('sch-reference').value);
  if (reference === null) { out.textContent = 'Enter the reference date to see the result.'; return; }
  const entryText = $('sch-entry').value;
  const entry = parseDay(entryText);
  const want = Number($('sch-want').value);
  const r = analyse({ trips: state.trips, reference, entry, want });
  const text = summaryText(r);
  out.append(node('h4', 'Your answer'));
  out.append(node('p', text, r.over ? 'cdc-error' : undefined));
  out.append(node('h4', 'Which day breaks the rule?'));
  out.append(node('p', breachText(r), r.plannedBreach ? 'cdc-error' : undefined));
  out.append(node('h4', `Dates in the 180-day window (${formatDay(r.windowStart)} to ${formatDay(reference)})`));
  if (r.windowRuns.length) {
    out.append(table('Dates in the window and when they drop out', ['Dates in the window', 'Days', 'Status', 'Drop out of the count'],
      r.windowRuns.map(run => [`${formatDay(run.first)} to ${formatDay(run.last)}`, String(run.days), run.planned ? 'Includes a planned trip' : 'Past trip', `${formatDay(run.dropsFrom)} to ${formatDay(run.dropsUntil)}`])));
    out.append(node('p', `Each date counts for ${WINDOW} days: a day stops counting on the date shown, so the first date in a run is the first to drop out. Entry and exit days count as full days.`, 'gpx-small'));
    const det = node('details'); det.append(node('summary', 'Day by day: the 180-day count on each date in the window'));
    const days = dayset(state.trips);
    const rows = [];
    for (let d = r.windowStart; d <= reference; d++) if (days.has(d)) rows.push([formatDay(d), String(usedOn(days, d)), formatDay(d + WINDOW)]);
    det.append(table('Day by day', ['Date', `Days in the ${WINDOW} days ending on it`, 'Stops counting on'], rows));
    out.append(det);
  } else out.append(node('p', 'No trip dates fall in this window.', 'gpx-small'));
  $('sch-summary').value = `${text}\n${breachText(r)}`;
  $('sch-copy').disabled = false;
}

function loadCSV(text, name) {
  try {
    const parsed = parseCountryDaysCSV(text);
    const trips = tripsFromRecords(parsed.records);
    const room = MAX_TRIPS - state.trips.length;
    state.trips.push(...trips.slice(0, room));
    state.rejected = parsed.rejected;
    setStatus(`Read ${name}: ${plural(trips.length, 'Schengen trip')} from ${plural(parsed.records.length, 'dated row')}, ${plural(parsed.rejected.length, 'row')} not used.${trips.length > room ? ` Only the first ${MAX_TRIPS} trips were kept.` : ''}`);
  } catch (error) { setStatus(`${name} could not be used: ${error.message}`); }
  render();
}

function init() {
  $('sch-tool').hidden = false;
  $('sch-reference').value = formatDay(localDay(new Date()));
  for (const id of ['sch-reference', 'sch-entry', 'sch-want']) $(id).addEventListener('input', render);
  $('sch-file').addEventListener('change', event => {
    const file = event.target.files?.[0];
    if (!file) return;
    if (file.size > MAX_BYTES) { setStatus(`${file.name} is larger than 10 MiB.`); return; }
    const reader = new FileReader();
    reader.onload = () => loadCSV(String(reader.result), file.name);
    reader.onerror = () => setStatus(`${file.name} could not be read.`);
    reader.readAsText(file);
    event.target.value = '';
  });
  $('sch-trip-form').addEventListener('submit', event => {
    event.preventDefault();
    const r = makeTrip($('sch-in').value, $('sch-out').value, $('sch-planned').checked);
    if (r.error) { $('sch-trip-error').textContent = r.error; return; }
    if (state.trips.length >= MAX_TRIPS) { $('sch-trip-error').textContent = `At most ${MAX_TRIPS} trips.`; return; }
    $('sch-trip-error').textContent = '';
    state.trips.push(r.trip);
    setStatus('Trip added.');
    $('sch-trip-form').reset();
    render();
  });
  $('sch-example').addEventListener('click', () => {
    state.trips = EXAMPLE.trips.map(([a, b, p]) => makeTrip(a, b, p).trip); state.rejected = [];
    $('sch-reference').value = EXAMPLE.reference; $('sch-entry').value = EXAMPLE.entry; $('sch-want').value = String(EXAMPLE.want);
    setStatus('Loaded three invented trips, one of them planned, with a reference date of 2026-07-01.');
    render();
  });
  $('sch-clear').addEventListener('click', () => { state.trips = []; state.rejected = []; $('sch-entry').value = ''; setStatus('Cleared. Nothing was saved.'); render(); });
  $('sch-copy').addEventListener('click', async () => {
    const box = $('sch-summary');
    try { await navigator.clipboard.writeText(box.value); setStatus('Summary copied.'); }
    catch { box.select(); setStatus('Select the text and copy it.'); }
  });
  render();
}

init();
