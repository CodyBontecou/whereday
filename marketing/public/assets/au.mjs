import { parseDay, formatDay, makeTrip, analyse, parseCountryDaysCSV, MODES, MODE_KEYS, MAX_TRIPS, FOUR_YEAR_ABSENCE_LIMIT, FINAL_YEAR_ABSENCE_LIMIT, EXAMPLE_PASS, EXAMPLE_FAIL } from './au-core.mjs';
import { localDay, MAX_BYTES } from './country-days-core.mjs';

const $ = id => document.getElementById(id);
const plural = (n, word) => `${n.toLocaleString('en-US')} ${n === 1 ? word : word + 's'}`;
const state = { trips: [], records: null, csvName: '', rejected: [] };
const today = localDay(new Date());
const STATUS = { pass: 'Pass', fail: 'Fail', unresolved: 'Unresolved' };
const MODE_SHORT = { between: 'Full days between the dates', both: 'Both end dates counted' };

function node(tag, text, className) {
  const el = document.createElement(tag);
  if (text !== undefined) el.textContent = text;
  if (className) el.className = className;
  return el;
}
const setStatus = text => { $('au-status').textContent = text; };
const range = (a, b) => `${formatDay(a)} to ${formatDay(b)}`;
const margin = (n, unit = 'day') => n >= 0 ? `${plural(n, unit)} to spare` : `${plural(-n, unit)} over`;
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

function card(title, cite, status, lines) {
  const sec = node('section', undefined, 'cdc-check');
  sec.setAttribute('aria-label', title);
  const h = node('h4'); h.append(`${title} `, node('span', `(${cite})`, 'gpx-small'));
  const p = node('p'); p.append(node('strong', `${STATUS[status]}`));
  if (status !== 'pass') p.className = 'cdc-error';
  sec.append(h, p, listOf(lines));
  return sec;
}

function renderLists() {
  const trips = $('au-trips');
  trips.replaceChildren();
  $('au-trips-empty').hidden = state.trips.length > 0;
  [...state.trips].sort((a, b) => a.dep - b.dep).forEach(trip => {
    const item = node('li');
    const label = trip.ret === null ? `${formatDay(trip.dep)}, still away` : trip.ret === trip.dep ? `${formatDay(trip.dep)}, same-day trip` : `${range(trip.dep, trip.ret)} `;
    item.append(`${label}${trip.note ? ` · ${trip.note}` : ''} `);
    const remove = node('button', 'Delete'); remove.type = 'button';
    remove.setAttribute('aria-label', `Delete trip from ${formatDay(trip.dep)}`);
    remove.addEventListener('click', () => { state.trips.splice(state.trips.indexOf(trip), 1); setStatus('Trip deleted.'); render(); });
    item.append(remove); trips.append(item);
  });
  $('au-clear').disabled = !state.trips.length && !state.records && !state.rejected.length;
  $('au-rejected').hidden = !state.rejected.length;
  const body = $('au-rejected-rows');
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
  const out = $('au-result');
  out.replaceChildren();
  const application = parseDay($('au-application').value);
  const lawful = parseDay($('au-lawful').value);
  const pr = parseDay($('au-pr').value);
  const mode = $('au-mode').value;
  if (application === null) { out.textContent = 'Enter the application date to see the result.'; return; }
  if (lawful === null) { out.textContent = 'Enter the date your lawful residence started (your first arrival on a visa) to see the result.'; return; }
  if (pr === null) { out.textContent = 'Enter your permanent residence grant date to see the result.'; return; }
  const r = analyse({ application, lawful, pr, mode, trips: state.trips, records: state.records });
  if (r.error) { out.textContent = r.error; return; }
  const c = r.checks, w = r.windows;

  const headline = r.overall === 'pass' ? `All three checks pass for an application on ${formatDay(application)} (${MODE_SHORT[mode].toLowerCase()}).`
    : r.overall === 'fail' ? `Not met on ${formatDay(application)}: ${[c.absences4.status === 'fail' && 'absences over 12 months in the 4 years', c.pr.status === 'fail' && 'under 12 months as a permanent resident', c.absences90.status === 'fail' && 'over 90 days away in the final 12 months', c.lawful.status !== 'pass' && 'lawful residence starts inside the 4 years'].filter(Boolean).join('; ')}.`
    : `Cannot confirm for ${formatDay(application)}: ${[c.lawful.status !== 'pass' && 'your lawful residence starts inside the 4-year window', (c.absences4.status === 'unresolved' || c.absences90.status === 'unresolved') && 'gaps in the CSV could change the absence counts'].filter(Boolean).join('; ')}.`;
  const hp = node('p', undefined, r.overall === 'pass' ? undefined : 'cdc-error'); hp.append(node('strong', headline)); out.append(hp);
  if (r.warnings.lawfulInside) out.append(node('p', 'Your lawful residence starts inside the 4-year window. Check how the official calculator treats this. This tool does not invent a rule for the days before your first arrival, so check 1 is left unresolved.', 'cdc-error'));

  out.append(node('p', `The 4-year window is ${range(w.four.first, w.four.last)} (${plural(r.fourDays, 'day')}). The final 12 months are ${range(w.final.first, w.final.last)} (${plural(r.finalDays, 'day')}). Both end on the day before the application day.`, 'gpx-small'));

  const cards = node('div', undefined, 'cdc-checks');
  cards.append(
    card('Check 1: lawful presence across the 4 years', 's.22(1)', c.lawful.status, [
      c.lawful.status === 'pass' ? `Your lawful residence started ${plural(c.lawful.margin, 'day')} before the window began (${formatDay(parseDay($('au-lawful').value))}).` : `Your lawful residence started ${formatDay(parseDay($('au-lawful').value))}, ${plural(-c.lawful.margin, 'day')} after the window began.`,
      'The tool cannot see whether you were ever an unlawful non-citizen. It assumes you were not.',
    ]),
    card(`Check 2: absences across the 4 years, at most 12 months (${FOUR_YEAR_ABSENCE_LIMIT} days used)`, 's.22(1A)', c.absences4.status, [
      `${plural(c.absences4.days, 'day')} away of ${FOUR_YEAR_ABSENCE_LIMIT} allowed: ${margin(c.absences4.margin)}.`,
      ...(c.absences4.gap ? [`${plural(c.absences4.gap, 'day')} in the window have no CSV record and are not counted.`] : []),
      ...(c.absences4.before ? [`${plural(c.absences4.before, 'day')} before your lawful residence started are not counted.`] : []),
    ]),
    card('Check 3: permanent resident for 12 months, absences at most 90 days', 's.22(1), s.22(1B)', c.pr.status === 'pass' ? c.absences90.status : c.pr.status === 'fail' ? 'fail' : c.absences90.status, [
      c.pr.status === 'pass' ? `Permanent resident for the whole final 12 months: your grant (${formatDay(parseDay($('au-pr').value))}) was ${plural(c.pr.margin, 'day')} before the window began.` : `Not a permanent resident for the whole final 12 months: your grant (${formatDay(parseDay($('au-pr').value))}) is ${plural(-c.pr.margin, 'day')} after the window began.`,
      `${plural(c.absences90.days, 'day')} away as a permanent resident in the final 12 months, of ${FINAL_YEAR_ABSENCE_LIMIT} allowed: ${margin(c.absences90.margin)}. Exactly ${FINAL_YEAR_ABSENCE_LIMIT} passes and ${FINAL_YEAR_ABSENCE_LIMIT + 1} fails.`,
      ...(c.absences90.preGrant ? [`${plural(c.absences90.preGrant, 'day')} away before your grant date in that year are not counted toward 90 (s.22(1B)); they are in check 2.`] : []),
      ...(c.absences90.gap ? [`${plural(c.absences90.gap, 'day')} in the final 12 months have no CSV record and are not counted.`] : []),
    ]),
  );
  out.append(cards);

  out.append(node('h4', 'Earliest application date'));
  const ep = node('p');
  if (r.overall === 'pass') ep.append(node('strong', `${formatDay(r.earliest)}: the date you entered.`), ' Lodging later would also pass if you take no further trips.');
  else if (r.earliest === null) ep.append(node('strong', `None by ${formatDay(r.searchedTo)}.`), ' Check for trips with no return date, or a lawful residence start or grant date that is later than expected.');
  else ep.append(node('strong', `${formatDay(r.earliest)}: ${plural(r.earliest - application, 'day')} after the date you entered.`));
  out.append(ep);
  out.append(node('p', `The search moves the application day forward one day at a time, up to 5 years (to ${formatDay(r.searchedTo)}), and reports the first day all three checks pass. Each window ends the day before the application day and slides with it. It assumes no further trips beyond those you entered${state.records ? ', and that a date from the application day on with no CSV row is spent in Australia' : ''}. It also needs your lawful residence to start on or before the first day of the 4-year window. Enter that date as the application date to see its working.`, 'gpx-small'));

  out.append(node('h4', 'The two travel-day conventions'));
  const rows = MODE_KEYS.map(m => {
    const x = r.byMode[m];
    return [MODE_SHORT[m], `${x.checks.absences4.days} (${x.checks.absences4.status})`, `${x.checks.absences90.days} (${x.checks.absences90.status})`, STATUS[x.overall], x.earliest === null ? 'None' : formatDay(x.earliest)];
  });
  out.append(table('Results under each convention', ['Convention', 'Days away, 4 years (limit 365)', 'Days away, final 12 months (limit 90)', 'Overall', 'Earliest date'], rows, n => MODE_KEYS[n] === mode));
  if (r.disagree) out.append(node('p', `The two conventions disagree on this result. Check ${MODE_SHORT[r.other.mode].toLowerCase()} against the official Residence Calculator before you rely on it.`, 'cdc-error'));
  else out.append(node('p', 'The two conventions give the same verdicts and the same earliest date here.', 'gpx-small'));
  out.append(node('p', 'The Act does not define how the day you leave and the day you return count, and this page does not say how the official calculator counts them. Enter the same dates there.', 'gpx-small'));

  const wr = r.warnings, notes = [];
  if (!state.trips.length && !state.records) notes.push('No trips or CSV are loaded, so every day since your lawful residence start is counted as a day in Australia.');
  if (wr.overlaps.length) notes.push(`${plural(wr.overlaps.length, 'pair')} of trips overlap (first: ${formatDay(wr.overlaps[0][0].dep)} and ${formatDay(wr.overlaps[0][1].dep)}). Each day is counted once, but check the dates.`);
  if (wr.openTrips) notes.push(`${plural(wr.openTrips, 'trip')} with no return date: counted as away from departure on, including after the application day.`);
  if (wr.straddlePr) notes.push(`${plural(wr.straddlePr, 'trip')} began before your grant date and ended after it. Only the days from the grant date count toward the 90 days.`);
  if (wr.beforeLawful) notes.push(`${plural(wr.beforeLawful, 'trip')} ended before your lawful residence started and changed nothing.`);
  if (wr.futureTrips) notes.push(`${plural(wr.futureTrips, 'trip')} start on or after the application day. They affect the earliest-date search only.`);
  if (state.records && r.gaps.length) notes.push(`${plural(r.gaps.length, 'gap')} in the CSV. Gaps are not filled in: a result close to a limit is marked unresolved.`);
  if (notes.length) { out.append(node('h4', 'Notes on your data')); out.append(listOf(notes)); }
  if (r.gaps.length) {
    const det = node('details'); det.append(node('summary', `Gaps in the 4 years (${plural(r.gaps.length, 'range')})`));
    const ul = node('ul', undefined, 'cdc-dates');
    for (const g of r.gaps.slice(0, 200)) ul.append(node('li', g.first === g.last ? formatDay(g.first) : range(g.first, g.last)));
    if (r.gaps.length > 200) ul.append(node('li', `…and ${r.gaps.length - 200} more`));
    det.append(ul); out.append(det);
  }
}

function init() {
  $('au-tool').hidden = false;
  $('au-application').value = formatDay(today);
  $('au-mode').replaceChildren(...MODE_KEYS.map(k => { const o = node('option', MODES[k]); o.value = k; return o; }));
  for (const id of ['au-application', 'au-lawful', 'au-pr', 'au-mode']) $(id).addEventListener('input', render);
  $('au-file').addEventListener('change', event => {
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
  $('au-trip-form').addEventListener('submit', event => {
    event.preventDefault();
    const r = makeTrip($('au-dep').value, $('au-ret').value, $('au-note').value);
    if (r.error) { $('au-trip-error').textContent = r.error; return; }
    if (state.trips.length >= MAX_TRIPS) { $('au-trip-error').textContent = `At most ${MAX_TRIPS} trips.`; return; }
    $('au-trip-error').textContent = '';
    state.trips.push(r.trip);
    setStatus('Trip added.');
    $('au-trip-form').reset();
    render();
  });
  const load = (ex, label) => {
    state.trips = ex.trips.map(([a, b]) => makeTrip(a, b, 'invented example').trip);
    state.records = null; state.rejected = [];
    $('au-application').value = ex.application; $('au-lawful').value = ex.lawful; $('au-pr').value = ex.pr;
    setStatus(`Loaded the invented ${label} example: ${plural(state.trips.length, 'trip')}, application date ${ex.application}.`);
    render();
  };
  $('au-example-pass').addEventListener('click', () => load(EXAMPLE_PASS, 'passing'));
  $('au-example-fail').addEventListener('click', () => load(EXAMPLE_FAIL, '90-day-fail'));
  $('au-clear').addEventListener('click', () => { state.trips = []; state.records = null; state.rejected = []; setStatus('Cleared. Nothing was saved.'); render(); });
  render();
}

init();
