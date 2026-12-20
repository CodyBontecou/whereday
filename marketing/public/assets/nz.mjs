import { parseDay, formatDay, makeTrip, analyse, parseCountryDaysCSV, MODES, MODE_KEYS, MAX_TRIPS, TOTAL_REQUIRED, YEAR_REQUIRED, FOUR_MONTHS_DAYS, FIFTEEN_MONTHS_DAYS, EXAMPLE_PASS, EXAMPLE_FAIL } from './nz-core.mjs';
import { localDay, MAX_BYTES } from './country-days-core.mjs';

const $ = id => document.getElementById(id);
const plural = (n, word) => `${n.toLocaleString('en-US')} ${n === 1 ? word : word + 's'}`;
const state = { trips: [], records: null, csvName: '', rejected: [] };
const today = localDay(new Date());

function node(tag, text, className) {
  const el = document.createElement(tag);
  if (text !== undefined) el.textContent = text;
  if (className) el.className = className;
  return el;
}
const setStatus = text => { $('nz-status').textContent = text; };
const range = (a, b) => `${formatDay(a)} to ${formatDay(b)}`;
const fig = (list, title, value) => { const d = node('div'); d.append(node('dt', title), node('dd', value)); list.append(d); };
function table(caption, heads, rows, flagRow) {
  const wrap = node('div', undefined, 'table-scroll'); wrap.tabIndex = 0; wrap.setAttribute('role', 'region'); wrap.setAttribute('aria-label', caption);
  const t = node('table'), hr = node('tr');
  for (const h of heads) { const th = node('th', h); th.scope = 'col'; hr.append(th); }
  const head = node('thead'); head.append(hr); t.append(head);
  const body = node('tbody');
  rows.forEach((r, n) => {
    const tr = node('tr');
    if (flagRow?.(n)) tr.className = 'cdc-highlight';
    r.forEach((v, i) => { const c = node(i === 0 ? 'th' : 'td', v); if (i === 0) c.scope = 'row'; tr.append(c); });
    body.append(tr);
  });
  t.append(body); wrap.append(t);
  return wrap;
}
const listOf = items => { const ul = node('ul'); for (const i of items) ul.append(node('li', i)); return ul; };

function renderLists() {
  const trips = $('nz-trips');
  trips.replaceChildren();
  $('nz-trips-empty').hidden = state.trips.length > 0;
  [...state.trips].sort((a, b) => a.dep - b.dep).forEach(trip => {
    const item = node('li');
    const label = trip.ret === null ? `${formatDay(trip.dep)}, still away` : trip.ret === trip.dep ? `${formatDay(trip.dep)}, same-day trip` : `${range(trip.dep, trip.ret)} `;
    item.append(`${label}${trip.crown ? ' · Crown service (counts as in NZ)' : ''}${trip.note ? ` · ${trip.note}` : ''} `);
    const remove = node('button', 'Delete'); remove.type = 'button';
    remove.setAttribute('aria-label', `Delete trip from ${formatDay(trip.dep)}`);
    remove.addEventListener('click', () => { state.trips.splice(state.trips.indexOf(trip), 1); setStatus('Trip deleted.'); render(); });
    item.append(remove); trips.append(item);
  });
  $('nz-clear').disabled = !state.trips.length && !state.records && !state.rejected.length;
  $('nz-rejected').hidden = !state.rejected.length;
  const body = $('nz-rejected-rows');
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
  const out = $('nz-result');
  out.replaceChildren();
  const application = parseDay($('nz-application').value);
  const residenceText = $('nz-residence').value.trim();
  const residence = residenceText === '' ? null : parseDay(residenceText);
  const mode = $('nz-mode').value;
  if (application === null) { out.textContent = 'Enter the application date to see the result.'; return; }
  if (residenceText !== '' && residence === null) { out.textContent = 'The residence start date is not a valid date. Clear it or enter a full date.'; return; }
  const r = analyse({ application, residence, mode, trips: state.trips, records: state.records, today });
  if (r.error) { out.textContent = r.error; return; }

  const gapsMatter = r.totalGap > 0;
  const headline = r.primary ? `On the 5 fixed years you meet both counts: ${r.total.toLocaleString('en-US')} days against ${TOTAL_REQUIRED.toLocaleString('en-US')}, and at least ${YEAR_REQUIRED} in every year.`
    : r.notYetFiveYears ? 'Not yet: your 5-year window starts before your residence start date.'
    : `Not met on this date: ${[r.total < TOTAL_REQUIRED ? `${(TOTAL_REQUIRED - r.total).toLocaleString('en-US')} days short of ${TOTAL_REQUIRED.toLocaleString('en-US')} in total` : '', r.failingYears.length ? `${r.failingYears.length === 1 ? 'year' : 'years'} ${r.failingYears.join(', ')} under ${YEAR_REQUIRED}` : ''].filter(Boolean).join('; ')}.`;
  const hp = node('p', undefined, r.primary ? undefined : 'cdc-error'); hp.append(node('strong', headline)); out.append(hp);
  if (gapsMatter) out.append(node('p', `Uncertain: ${plural(r.totalGap, 'day')} in the 5 years have no record. They are not counted. The total could be anywhere from ${r.total.toLocaleString('en-US')} to ${r.upper.toLocaleString('en-US')}.`, 'cdc-error'));

  out.append(node('h4', '1. The 5 fixed years, counted back from the application date'));
  const dl = node('dl', undefined, 'cdc-figures');
  fig(dl, 'Days in NZ, 5 years', `${r.total.toLocaleString('en-US')} of ${TOTAL_REQUIRED.toLocaleString('en-US')}`);
  fig(dl, r.headroom >= 0 ? 'Headroom' : 'Short by', plural(Math.abs(r.headroom), 'day'));
  fig(dl, 'Days away', plural(r.totalAway, 'day'));
  fig(dl, 'The 5 years', `${range(r.window.first, r.window.last)} (${plural(r.window.days, 'day')})`);
  out.append(dl);
  out.append(table('The 5 fixed years', ['Year', 'Dates', 'Days in year', 'Days away', 'Days in NZ', 'No record', 'Before residence', `${YEAR_REQUIRED}?`],
    r.years.map(y => [`Year ${y.n}`, range(y.first, y.last), String(y.days), String(y.away), String(y.nz), String(y.gap), String(y.before), y.pass ? 'Pass' : y.maybe ? 'Fail (gaps could change this)' : 'Fail']),
    n => !r.years[n].pass));
  out.append(node('p', 'Year 1 ends the day before the application date. The 12-month periods are fixed blocks counted back from the application date, the reading in the Department of Internal Affairs reply described below. The application date itself is not counted.', 'gpx-small'));
  if (r.notYetFiveYears) out.append(node('p', `Not yet 5 years as a resident: you started on ${formatDay(residence)}, so your 5 years as a resident are complete on ${formatDay(r.fiveYearsOn)}. Days before the residence start date are never counted.`, 'cdc-error'));

  out.append(node('h4', '2. Stricter check, not the DIA reading'));
  const roll = r.rolling;
  const sp = node('p'); sp.append(node('strong', `Lowest in any 365 days: ${roll.nz} days in NZ`), ` (${range(roll.first, roll.last)}), ${roll.nz >= YEAR_REQUIRED ? `${roll.nz - YEAR_REQUIRED} above` : `${YEAR_REQUIRED - roll.nz} below`} ${YEAR_REQUIRED}. This looks at every 365-day stretch inside the 5 years, not only the 5 fixed ones. It is stricter than the fixed years and is shown so you can see your margin; it is not the DIA reading.`);
  out.append(sp);

  out.append(node('h4', '3. govt.nz plain-English limits'));
  const lim = [];
  const w4 = r.warnings.fourMonths, w15 = r.warnings.fifteenMonths;
  lim.push(w4 ? `Warning: ${w4.away} days away in the 12 months of ${range(w4.first, w4.last)}. govt.nz says being away longer than 4 months in any 12-month period may mean you do not meet the requirement (this tool flags more than ${FOUR_MONTHS_DAYS} days).` : `No 365-day stretch has more than ${FOUR_MONTHS_DAYS} days away (govt.nz: longer than 4 months in any 12 months).`);
  lim.push(w15 ? `Warning: ${plural(w15, 'day')} away in total in the 5 years. govt.nz says more than 15 months in total may mean you do not meet it (this tool flags more than ${FIFTEEN_MONTHS_DAYS} days).` : `Days away in the 5 years: ${r.totalAway} (govt.nz: more than 15 months in total; this tool flags more than ${FIFTEEN_MONTHS_DAYS} days).`);
  out.append(listOf(lim));
  out.append(node('p', 'govt.nz gives these limits in months, not days. The day figures here are the tool’s approximation.', 'gpx-small'));

  out.append(node('h4', '4. Earliest date to apply'));
  const ed = node('dl', undefined, 'cdc-figures');
  const after = d => d === application ? 'the date you entered' : `${plural(d - application, 'day')} after the date you entered`;
  fig(ed, 'Fixed years and total', r.earliest === null ? `None by ${formatDay(r.searchedTo)}` : formatDay(r.earliest));
  if (r.earliest !== null) fig(ed, 'That is', after(r.earliest));
  fig(ed, 'Also passing the stricter check', r.earliestStrict === null ? `None by ${formatDay(r.searchedTo)}` : formatDay(r.earliestStrict));
  out.append(ed);
  out.append(node('p', `The search steps the application date forward one day at a time from the date you entered, up to 6 years (to ${formatDay(r.searchedTo)}), with the travel-day reading you chose. It assumes no future trips unless you entered some${state.records ? ', and that a date from today on with no CSV row is a day in NZ' : ''}. It also needs your 5 years to start on or after your residence start date. Enter the date it gives as the application date to see the working.`, 'gpx-small'));

  out.append(node('h4', '5. How the travel-day choice changes each year'));
  const labels = { away: 'Both away', nz: 'Both in NZ', split: 'Leave away, arrive in NZ' };
  out.append(table('Days in NZ under each travel-day reading', ['Reading', ...r.years.map(y => `Year ${y.n}`), 'Total'],
    r.alternatives.map(a => [labels[a.mode], ...a.years.map(String), a.total.toLocaleString('en-US')]), n => r.alternatives[n].mode === mode));
  out.append(node('p', 'Neither govt.nz nor the DIA reply says how the day you leave and the day you arrive back count, so the official pages do not settle this. If your answer changes between rows, ask the Citizenship Office.', 'gpx-small'));

  const wr = r.warnings, notes = [];
  if (!state.trips.length && !state.records) notes.push('No trips or CSV are loaded, so every day since your residence start date is counted as a day in NZ.');
  if (wr.overlaps.length) notes.push(`${plural(wr.overlaps.length, 'pair')} of trips overlap (first: ${formatDay(wr.overlaps[0][0].dep)} and ${formatDay(wr.overlaps[0][1].dep)}). Each day is counted once, but check the dates.`);
  if (wr.openTrips) notes.push(`${plural(wr.openTrips, 'trip')} with no return date: counted as away from departure on, including after the application date.`);
  if (wr.crownTrips) notes.push(`${plural(wr.crownTrips, 'Crown service trip')} counted as time in NZ, as govt.nz says. Tick the box only for service for the New Zealand Government.`);
  if (wr.beforeResidence) notes.push(`${plural(wr.beforeResidence, 'trip')} ended before your residence start date and changed nothing.`);
  if (wr.futureTrips) notes.push(`${plural(wr.futureTrips, 'trip')} start on or after the application date. They affect the earliest-date search only.`);
  if (state.records && r.gaps.length) notes.push(`${plural(r.gaps.length, 'gap')} in the CSV, ${plural(r.totalGap, 'day')} in all. Gaps are not filled in: they are left out of the days in NZ.`);
  if (notes.length) { out.append(node('h4', '6. Notes on your data')); out.append(listOf(notes)); }
  if (r.gaps.length) {
    const det = node('details'); det.append(node('summary', `Gaps in the 5 years (${plural(r.gaps.length, 'range')})`));
    const ul = node('ul', undefined, 'cdc-dates');
    for (const g of r.gaps.slice(0, 200)) ul.append(node('li', g.first === g.last ? formatDay(g.first) : range(g.first, g.last)));
    if (r.gaps.length > 200) ul.append(node('li', `…and ${r.gaps.length - 200} more`));
    det.append(ul); out.append(det);
  }
}

function init() {
  $('nz-tool').hidden = false;
  $('nz-application').value = formatDay(today);
  $('nz-mode').replaceChildren(...MODE_KEYS.map(k => { const o = node('option', MODES[k]); o.value = k; return o; }));
  for (const id of ['nz-application', 'nz-residence', 'nz-mode']) $(id).addEventListener('input', render);
  $('nz-file').addEventListener('change', event => {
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
  $('nz-trip-form').addEventListener('submit', event => {
    event.preventDefault();
    const r = makeTrip($('nz-dep').value, $('nz-ret').value, $('nz-note').value, $('nz-crown').checked);
    if (r.error) { $('nz-trip-error').textContent = r.error; return; }
    if (state.trips.length >= MAX_TRIPS) { $('nz-trip-error').textContent = `At most ${MAX_TRIPS} trips.`; return; }
    $('nz-trip-error').textContent = '';
    state.trips.push(r.trip);
    setStatus('Trip added.');
    $('nz-trip-form').reset();
    render();
  });
  const load = (ex, label) => {
    state.trips = ex.trips.map(([a, b]) => makeTrip(a, b, 'invented example').trip);
    state.records = null; state.rejected = [];
    $('nz-application').value = ex.application; $('nz-residence').value = ex.residence;
    setStatus(`Loaded the invented ${label} example: ${plural(state.trips.length, 'trip')}, application date ${ex.application}.`);
    render();
  };
  $('nz-example-pass').addEventListener('click', () => load(EXAMPLE_PASS, 'passing'));
  $('nz-example-fail').addEventListener('click', () => load(EXAMPLE_FAIL, 'one-year-short'));
  $('nz-clear').addEventListener('click', () => { state.trips = []; state.records = null; state.rejected = []; setStatus('Cleared. Nothing was saved.'); render(); });
  render();
}

init();
