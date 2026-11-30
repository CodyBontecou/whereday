import {
  parseDay, formatDay, makeTrip, tripDays, parseCountryDaysCSV, tripsFromRecords, checkWithExceptions, anchorOptions, naturalisation,
  windowRuns, summaryText, SAMPLE_CSV, EXAMPLE, MAX_TRIPS, MAX_ANCHOR_SHIFT, LIMIT_12, LIMIT_5Y, LIMIT_NAT_12,
} from './ilr-core.mjs';
import { localDay, MAX_BYTES } from './country-days-core.mjs';

const $ = id => document.getElementById(id);
const plural = (n, word) => `${n.toLocaleString('en-US')} ${n === 1 ? word : word + 's'}`;
const state = { trips: [], rejected: [], url: null };
const SRC = {
  cr: 'https://www.gov.uk/guidance/immigration-rules/immigration-rules-appendix-continuous-residence',
  ho: 'https://www.gov.uk/government/publications/indefinite-leave-to-remain-calculating-continuous-period-in-uk/indefinite-leave-to-remain-calculating-continuous-period-in-uk-accessible',
  an: 'https://www.gov.uk/government/publications/form-an-guidance/form-an-guidance-accessible',
};

function node(tag, text, className) {
  const el = document.createElement(tag);
  if (text !== undefined) el.textContent = text;
  if (className) el.className = className;
  return el;
}
const cell = (row, text, header = false) => { const el = node(header ? 'th' : 'td', text); if (header) el.scope = 'row'; row.append(el); return el; };
const link = (text, href) => { const a = node('a', text); a.href = href; return a; };
const fig = (list, title, value) => { const d = node('div'); d.append(node('dt', title), node('dd', value)); list.append(d); };
const setStatus = text => { $('ilr-status').textContent = text; };
const range = (a, b) => `${formatDay(a)} to ${formatDay(b)}`;
function table(caption, heads, rows) {
  const wrap = node('div', undefined, 'table-scroll'); wrap.tabIndex = 0; wrap.setAttribute('role', 'region'); wrap.setAttribute('aria-label', caption);
  const t = node('table'), hr = node('tr');
  for (const h of heads) { const th = node('th', h); th.scope = 'col'; hr.append(th); }
  const head = node('thead'); head.append(hr); t.append(head);
  const body = node('tbody');
  for (const r of rows) { const tr = node('tr'); r.forEach((v, i) => cell(tr, v, i === 0)); body.append(tr); }
  t.append(body); wrap.append(t);
  return wrap;
}

function inputs() {
  return {
    application: parseDay($('ilr-application').value),
    decision: parseDay($('ilr-decision').value),
    years: Number($('ilr-years').value),
    consecutive: $('ilr-consecutive').checked,
    inclusive: $('ilr-inclusive').checked,
    anchorKind: $('ilr-anchor').value,
    shift: Math.min(MAX_ANCHOR_SHIFT, Math.max(0, Math.floor(Number($('ilr-shift').value) || 0))),
  };
}

function download(contents, filename) {
  if (state.url) URL.revokeObjectURL(state.url);
  state.url = URL.createObjectURL(new Blob([contents], { type: 'text/csv;charset=utf-8' }));
  const a = node('a'); a.href = state.url; a.download = filename; a.hidden = true;
  document.body.append(a); a.click(); a.remove();
}

function renderTrips() {
  const list = $('ilr-trips');
  list.replaceChildren();
  $('ilr-trips-empty').hidden = state.trips.length > 0;
  [...state.trips].sort((a, b) => a.dep - b.dep).forEach(trip => {
    const item = node('li');
    item.append(`${range(trip.dep, trip.ret)} · ${plural(tripDays(trip, $('ilr-inclusive').checked), 'day')}${trip.note ? ` · ${trip.note}` : ''} `);
    const label = node('label'); const box = node('input'); box.type = 'checkbox'; box.checked = trip.exception;
    box.addEventListener('change', () => { trip.exception = box.checked; render(); });
    label.append(box, ' Exception (CR 3.4) ');
    const remove = node('button', 'Delete'); remove.type = 'button';
    remove.setAttribute('aria-label', `Delete trip from ${formatDay(trip.dep)}`);
    remove.addEventListener('click', () => { state.trips.splice(state.trips.indexOf(trip), 1); setStatus('Trip deleted.'); render(); });
    item.append(label, remove);
    list.append(item);
  });
  $('ilr-clear').disabled = !state.trips.length && !state.rejected.length;
}

function renderRejected() {
  $('ilr-rejected').hidden = !state.rejected.length;
  const body = $('ilr-rejected-rows');
  body.replaceChildren();
  for (const item of state.rejected.slice(0, 500)) {
    const row = document.createElement('tr');
    cell(row, String(item.row), true); cell(row, item.reason); cell(row, item.text);
    body.append(row);
  }
}

function verdict(r) {
  return r.over ? `Over the limit: ${r.worst.count} days against ${LIMIT_12}, ${r.worst.count - LIMIT_12} over` : `Within the limit: ${r.worst.count} days against ${LIMIT_12}, ${LIMIT_12 - r.worst.count} to spare`;
}

function render() {
  renderTrips(); renderRejected();
  const out = $('ilr-result');
  out.replaceChildren();
  $('ilr-copy').disabled = true;
  $('ilr-summary').value = '';
  const inp = inputs();
  $('ilr-shift-row').hidden = inp.anchorKind !== 'later';
  $('ilr-decision-row').hidden = inp.anchorKind !== 'decision' && !$('ilr-decision').value;
  if (inp.application === null) { out.textContent = 'Enter the application date to see the result.'; return; }
  if (inp.anchorKind === 'decision' && inp.decision === null) { out.textContent = 'Enter the decision date, or choose another anchor.'; return; }
  const anchor = inp.anchorKind === 'decision' ? inp.decision : inp.anchorKind === 'later' ? inp.application + inp.shift : inp.application;
  const args = { trips: state.trips, inclusive: inp.inclusive, anchor, years: inp.years, consecutive: inp.consecutive };
  const check = checkWithExceptions(args);
  const a = check.all;
  const anchors = anchorOptions({ trips: state.trips, inclusive: inp.inclusive, application: inp.application, decision: inp.decision, years: inp.years, consecutive: inp.consecutive });
  const nat = naturalisation({ trips: state.trips, inclusive: inp.inclusive, application: inp.application });

  out.append(node('h4', '1. ILR: 180 days in any 12 months'));
  out.append(node('p', verdict(a), a.over ? 'cdc-error' : undefined));
  const dl = node('dl', undefined, 'cdc-figures');
  fig(dl, 'Counted back from', `${formatDay(anchor)} (${inp.anchorKind === 'application' ? 'the application date' : inp.anchorKind === 'later' ? `${plural(inp.shift, 'day')} after the application date` : 'the decision date'})`);
  fig(dl, 'Qualifying period', `${plural(inp.years, 'year')}: ${range(a.first, a.last)}`);
  fig(dl, 'Method', a.mode === 'rolling' ? `Rolling: ${plural(a.windows.length, 'window')} tested, one ending on each day from ${formatDay(a.windows[0].end)} to ${formatDay(a.last)}` : `Consecutive: ${plural(a.windows.length, 'block')} of 12 months, each ending on an anniversary of the anchor date`);
  fig(dl, 'Day counting', inp.inclusive ? 'Departure and return days counted as absent (conservative)' : 'Whole days only: absence = return − departure − 1');
  fig(dl, a.mode === 'rolling' ? 'Worst window' : 'Worst block', `${range(a.worst.start, a.worst.end)}: ${plural(a.worst.count, 'day')} outside the UK`);
  out.append(dl);
  if (a.trips.length) {
    out.append(table('Trips in the worst window', ['Departure', 'Return', 'Days in this window', 'Exception'],
      a.trips.map(t => [formatDay(t.trip.dep), formatDay(t.trip.ret), String(t.days), t.trip.exception ? 'Flagged' : ''])));
  } else out.append(node('p', 'No trips fall in the worst window.', 'gpx-small'));
  const src = node('p', 'Limit and method: ', 'gpx-small');
  src.append(link('Appendix Continuous Residence, CR 3.1 and 3.2', SRC.cr), '; whole days: ', link('Home Office guidance', SRC.ho), '.');
  out.append(src);

  if (check.flagged.length) {
    out.append(node('h4', 'Trips flagged as an exception'));
    const ul = node('ul');
    for (const t of check.flagged) ul.append(node('li', `${range(t.dep, t.ret)} · ${plural(tripDays(t, inp.inclusive), 'day')}${t.note ? ` · ${t.note}` : ''}`));
    out.append(ul);
    out.append(table('With and without flagged trips', ['Version', 'Worst count', 'Result'], [
      ['All trips counted', String(a.worst.count), a.over ? 'Over' : 'Within'],
      ['Flagged trips left out (comparison only)', String(check.without.worst.count), check.without.over ? 'Over' : 'Within'],
    ]));
    out.append(node('p', 'The main result above counts every trip. Whether an exception applies is for the caseworker to decide under CR 3.4; this tool never leaves a trip out by itself.', 'gpx-small'));
  }

  out.append(node('h4', 'Which date to count back from'));
  const rows = anchors.options.map(o => [`${o.label} (${formatDay(o.anchor)})`, String(o.result.worst.count), o.result.over ? 'Over' : 'Within']);
  rows.push([`Best of every date up to ${MAX_ANCHOR_SHIFT} days after (${formatDay(anchors.best.anchor)})`, String(anchors.best.result.worst.count), anchors.best.result.over ? 'Over' : 'Within']);
  out.append(table('Result for each anchor date', ['Anchor date', 'Worst count', `${LIMIT_12}-day limit`], rows));
  const cr = node('p', 'CR 1.1 counts back from whichever allowed date is most beneficial to the applicant. Dates after today count only the trips you have entered. ', 'gpx-small');
  cr.append(link('CR 1.1', SRC.cr), '.');
  out.append(cr);

  const det = node('details'); det.append(node('summary', a.mode === 'rolling' ? 'Every rolling window with at least one day away (first 400 rows)' : 'Every 12-month block'));
  det.append(table('Windows', a.mode === 'rolling' ? ['Windows ending', 'Days outside the UK'] : ['Block', 'Days outside the UK'],
    a.mode === 'rolling'
      ? windowRuns(a.windows).filter(r => r.count > 0).slice(0, 400).map(r => [r.from === r.to ? formatDay(r.from) : range(r.from, r.to), String(r.count)])
      : a.windows.map(w => [`${w.label}: ${range(w.start, w.end)}`, String(w.count)])));
  out.append(det);

  out.append(node('h4', '2. British citizenship: 450 days and 90 days'));
  const nd = node('dl', undefined, 'cdc-figures');
  fig(nd, `5 years (${range(nat.fiveFirst, nat.last)})`, `${nat.five} days; limit ${LIMIT_5Y}; ${nat.fiveOver ? `over by ${-nat.fiveHeadroom}` : `${nat.fiveHeadroom} to spare`}`);
  fig(nd, `12 months (${range(nat.twelveFirst, nat.last)})`, `${nat.twelve} days; limit ${LIMIT_NAT_12}; ${nat.twelveOver ? `over by ${-nat.twelveHeadroom}` : `${nat.twelveHeadroom} to spare`}`);
  if (nat.twelveOver) fig(nd, 'First application date at or under 90 in the last 12 months', nat.earliestTwelve === null ? 'None found in the next 10 years' : formatDay(nat.earliestTwelve));
  if (nat.fiveOver) fig(nd, 'First application date at or under 450 in 5 years', nat.earliestFive === null ? 'None found in the next 10 years' : formatDay(nat.earliestFive));
  out.append(nd);
  const ns = node('p', 'Counted back from the application date, with the same day-counting choice as above. ', 'gpx-small');
  ns.append(link('Form AN guidance', SRC.an), '. The Home Office can use discretion above the limits; this tool does not.');
  out.append(ns);

  const summary = summaryText({ input: { ...inp, trips: state.trips, application: inp.application }, check, anchors, nat });
  $('ilr-summary').value = summary;
  $('ilr-copy').disabled = false;
}

function addTrips(trips) {
  const room = MAX_TRIPS - state.trips.length;
  state.trips.push(...trips.slice(0, room));
  return trips.length > room;
}

function loadCSV(text, name) {
  try {
    const parsed = parseCountryDaysCSV(text);
    const trips = tripsFromRecords(parsed.records);
    const clipped = addTrips(trips);
    state.rejected = parsed.rejected;
    setStatus(`Read ${name}: ${plural(parsed.records.length, 'dated row')} gave ${plural(trips.length, 'trip')} outside the UK, ${plural(parsed.rejected.length, 'row')} not used.${clipped ? ` Only the first ${MAX_TRIPS} trips were kept.` : ''} Check the list: a trip’s departure and return are the UK days either side of each run of non-UK dates.`);
  } catch (error) { setStatus(`${name} could not be used: ${error.message}`); }
  render();
}

function init() {
  $('ilr-tool').hidden = false;
  $('ilr-application').value = formatDay(localDay(new Date()));
  for (const id of ['ilr-application', 'ilr-decision', 'ilr-years', 'ilr-consecutive', 'ilr-inclusive', 'ilr-anchor', 'ilr-shift']) $(id).addEventListener('input', render);
  $('ilr-file').addEventListener('change', event => {
    const file = event.target.files?.[0];
    if (!file) return;
    if (file.size > MAX_BYTES) { setStatus(`${file.name} is larger than 10 MiB.`); return; }
    const reader = new FileReader();
    reader.onload = () => loadCSV(String(reader.result), file.name);
    reader.onerror = () => setStatus(`${file.name} could not be read.`);
    reader.readAsText(file);
    event.target.value = '';
  });
  $('ilr-trip-form').addEventListener('submit', event => {
    event.preventDefault();
    const r = makeTrip($('ilr-dep').value, $('ilr-ret').value, $('ilr-exc').checked, $('ilr-note').value);
    if (r.error) { $('ilr-trip-error').textContent = r.error; return; }
    if (state.trips.length >= MAX_TRIPS) { $('ilr-trip-error').textContent = `At most ${MAX_TRIPS} trips.`; return; }
    $('ilr-trip-error').textContent = '';
    state.trips.push(r.trip);
    setStatus('Trip added.');
    $('ilr-trip-form').reset();
    render();
  });
  $('ilr-example').addEventListener('click', () => {
    state.trips = EXAMPLE.map(([a, b, e]) => makeTrip(a, b, e, 'invented example').trip); state.rejected = [];
    $('ilr-application').value = '2026-06-01';
    setStatus('Loaded three invented trips and an application date of 2026-06-01.');
    render();
  });
  $('ilr-sample').addEventListener('click', () => download(SAMPLE_CSV, 'synthetic-ilr-country-days.csv'));
  $('ilr-clear').addEventListener('click', () => { state.trips = []; state.rejected = []; setStatus('Cleared. Nothing was saved.'); render(); });
  $('ilr-copy').addEventListener('click', async () => {
    const box = $('ilr-summary');
    try { await navigator.clipboard.writeText(box.value); setStatus('Summary copied.'); }
    catch { box.select(); setStatus('Select the text and copy it.'); }
  });
  render();
}

init();
