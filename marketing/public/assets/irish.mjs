import { parseDay, formatDay, makeTrip, makePeriod, analyse, parseTripText, MODES, MODE_KEYS, MAX_TRIPS, MAX_PERIODS, ABSENCE_LIMIT, EXTRA_LIMIT, EXAMPLE } from './irish-core.mjs';
import { localDay } from './country-days-core.mjs';

const $ = id => document.getElementById(id);
const plural = (n, word) => `${n.toLocaleString('en-US')} ${n === 1 ? word : word + 's'}`;
const state = { trips: [], periods: [], rejected: [] };
const today = localDay(new Date());
const STATUS = { pass: 'Pass', fail: 'Not met', discretion: 'Over 70: needs the exceptional-circumstances discretion' };
const MODE_SHORT = { between: 'Full days between the dates', both: 'Both end dates counted' };

function node(tag, text, className) {
  const el = document.createElement(tag);
  if (text !== undefined) el.textContent = text;
  if (className) el.className = className;
  return el;
}
const setStatus = text => { $('ie-status').textContent = text; };
const range = (a, b) => `${formatDay(a)} to ${formatDay(b)}`;
const margin = n => n >= 0 ? `${plural(n, 'day')} to spare` : `${plural(-n, 'day')} over`;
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
  const p = node('p'); p.append(node('strong', STATUS[status]));
  if (status !== 'pass') p.className = 'cdc-error';
  sec.append(h, p, listOf(lines));
  return sec;
}
function removable(ul, label, ariaLabel, onRemove) {
  const item = node('li');
  item.append(`${label} `);
  const b = node('button', 'Delete'); b.type = 'button'; b.setAttribute('aria-label', ariaLabel);
  b.addEventListener('click', onRemove);
  item.append(b); ul.append(item);
}
const tripLabel = t => (t.ret === null ? `${formatDay(t.dep)}, no return date` : t.ret === t.dep ? `${formatDay(t.dep)}, same-day trip` : range(t.dep, t.ret)) + (t.note ? ` · ${t.note.replace(/^\(check\) /, '')}` : '');

function renderLists() {
  const trips = $('ie-trips'), periods = $('ie-periods');
  trips.replaceChildren(); periods.replaceChildren();
  $('ie-trips-empty').hidden = state.trips.length > 0;
  $('ie-periods-empty').hidden = state.periods.length > 0;
  [...state.trips].sort((a, b) => a.dep - b.dep).forEach(t => removable(trips, tripLabel(t), `Delete trip from ${formatDay(t.dep)}`, () => { state.trips.splice(state.trips.indexOf(t), 1); setStatus('Trip deleted.'); render(); }));
  [...state.periods].sort((a, b) => a.first - b.first).forEach(p => removable(periods, `${range(p.first, p.last)}${p.label ? ` · ${p.label}` : ''}`, `Delete excluded period from ${formatDay(p.first)}`, () => { state.periods.splice(state.periods.indexOf(p), 1); setStatus('Excluded period deleted.'); render(); }));
  $('ie-clear').disabled = !state.trips.length && !state.periods.length && !state.rejected.length;
  $('ie-rejected').hidden = !state.rejected.length;
  const body = $('ie-rejected-rows');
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
  const out = $('ie-result');
  out.replaceChildren();
  const application = parseDay($('ie-application').value);
  const start = parseDay($('ie-start').value);
  const mode = $('ie-mode').value;
  if (application === null) { out.textContent = 'Enter the application date to see the result.'; return; }
  if (start === null) { out.textContent = 'Enter the date your reckonable residence began to see the result.'; return; }
  const r = analyse({ application, start, excluded: state.periods, trips: state.trips, mode });
  if (r.error) { out.textContent = r.error; return; }
  const c = r.checks, w = r.windows;
  const problems = [c.year.status === 'fail' && 'the continuous year is not wholly reckonable', c.absence.status === 'fail' && 'over 100 days abroad in the final year', c.absence.status === 'discretion' && 'over 70 days abroad in the final year', c.earlier.status === 'fail' && 'under 1,460 reckonable days in the 4-in-8 part', c.total.status === 'fail' && 'total under the required days'].filter(Boolean);
  const headline = r.overall === 'pass' ? `Both counts pass for an application on ${formatDay(application)} (${MODE_SHORT[mode].toLowerCase()}).`
    : r.overall === 'discretion' ? `Over the 70-day limit on ${formatDay(application)}; the other counts pass. Up to 30 more days can count only in exceptional circumstances.`
    : `Not met on ${formatDay(application)}: ${problems.join('; ')}.`;
  const hp = node('p', undefined, r.overall === 'pass' ? undefined : 'cdc-error'); hp.append(node('strong', headline)); out.append(hp);
  out.append(node('p', 'This is a count from the dates you entered, not legal advice. Confirm in the official residency calculator before you apply.', 'gpx-small'));
  out.append(node('p', `The continuous year is ${range(w.final.first, w.final.last)} (${plural(c.year.length, 'day')}). The 8 years before it are ${range(w.earlier.first, w.earlier.last)} (${plural(c.earlier.length, 'day')}).`, 'gpx-small'));

  const cards = node('div', undefined, 'cdc-checks');
  cards.append(
    card('Final year: full days abroad', 's.15C', c.absence.status, [
      `${plural(c.absence.days, 'day')} abroad (${MODE_SHORT[mode].toLowerCase()}). Limit ${ABSENCE_LIMIT}: ${margin(c.absence.margin)}.`,
      `Limit ${ABSENCE_LIMIT + EXTRA_LIMIT} (${ABSENCE_LIMIT} + ${EXTRA_LIMIT}, the extra ${EXTRA_LIMIT} only in exceptional circumstances): ${margin(c.absence.marginExtra)}.`,
      `Under the stricter convention: ${plural(r.byMode[mode === 'both' ? 'between' : 'both'].checks.absence.days, 'day')} (${MODE_SHORT[mode === 'both' ? 'between' : 'both'].toLowerCase()}).`,
    ]),
    card('Final year: continuous reckonable residence', 's.15, s.16A', c.year.status, c.year.status === 'pass' ? ['Your residence began before the continuous year and no excluded period falls in it.'] : [
      ...(c.year.before ? [`${plural(c.year.before, 'day')} of the continuous year are before your reckonable residence began.`] : []),
      ...(c.year.excluded ? [`${plural(c.year.excluded, 'day')} of the continuous year are in an excluded period.`] : []),
    ]),
    card('Reckonable days in the 4-in-8 part', 's.15', c.earlier.status, [
      `${c.earlier.days.toLocaleString('en-US')} reckonable days against ${c.earlier.required.toLocaleString('en-US')}: ${margin(c.earlier.margin)}.`,
      `Removed: ${plural(c.earlier.before, 'day')} before your residence began, ${plural(c.earlier.excluded, 'day')} in excluded periods and ${plural(c.earlier.abroad, 'day')} abroad on the trips you entered.`,
    ]),
    card('Total reckonable residence', 'official guide', c.total.status, [
      `${c.total.days.toLocaleString('en-US')} days against ${c.total.required.toLocaleString('en-US')} needed for this application date (the guide gives 1,825 or 1,826): ${margin(c.total.margin)}.`,
      'Absences within the final-year limit count as residence, so the continuous year counts in full.',
    ]),
  );
  out.append(cards);

  out.append(node('h4', 'Earliest application date'));
  const ep = node('p');
  if (r.overall === 'pass') ep.append(node('strong', `${formatDay(r.earliest)}: the date you entered.`), ' Applying later would also pass if you take no further trips.');
  else if (r.earliest === null) ep.append(node('strong', `None by ${formatDay(r.searchedTo)}.`), ' Check for a trip with no return date, or a residence start date that is later than expected.');
  else ep.append(node('strong', `${formatDay(r.earliest)}: ${plural(r.earliest - application, 'day')} after the date you entered.`));
  out.append(ep);
  out.append(node('p', `The search moves the application date forward one day at a time, up to 5 years (to ${formatDay(r.searchedTo)}). It reports the first date with ${ABSENCE_LIMIT} days or fewer abroad in the final year, ${(1460).toLocaleString('en-US')} or more reckonable days in the 4-in-8 part and a wholly reckonable continuous year. It assumes no further trips beyond those you entered and never counts the extra ${EXTRA_LIMIT} days.`, 'gpx-small'));

  out.append(node('h4', 'Both day conventions'));
  const rows = MODE_KEYS.map(m => { const x = r.byMode[m]; return [MODE_SHORT[m], String(x.checks.absence.days), x.checks.earlier.days.toLocaleString('en-US'), STATUS[x.overall].split(':')[0], x.earliest === null ? 'None' : formatDay(x.earliest)]; });
  out.append(table('Results under each convention', ['Convention', 'Days abroad, final year (limit 70)', 'Reckonable days, 4-in-8 (need 1,460)', 'Overall', 'Earliest date'], rows, n => MODE_KEYS[n] === mode));
  if (r.disagree) out.append(node('p', 'The two conventions disagree here. Check the stricter one against the official calculator before you rely on this.', 'cdc-error'));

  out.append(node('h4', 'Trip by trip'));
  if (!r.rows.length) out.append(node('p', 'No trips entered. Every day counts as a day in Ireland.', 'gpx-small'));
  else {
    const sorted = [...r.rows].sort((a, b) => a.trip.dep - b.trip.dep);
    out.append(table('Days abroad per trip', ['Trip', 'Final year (full days)', 'Final year (both ends)', 'Earlier 8 years (full days)', 'Notes'],
      sorted.map(x => [tripLabel(x.trip), String(x.between.final), String(x.both.final), String(x.between.earlier), x.flags.join('; ') || '']), n => sorted[n].between.final > 0));
    out.append(node('p', 'Highlighted rows fall in the final year. Each trip is shown on its own; the totals above count each day once.', 'gpx-small'));
  }

  const wr = r.warnings, notes = [];
  if (wr.overlaps.length) notes.push(`${plural(wr.overlaps.length, 'pair')} of trips overlap (first: ${formatDay(wr.overlaps[0][0].dep)} and ${formatDay(wr.overlaps[0][1].dep)}). Each day is counted once; check the dates.`);
  if (wr.openTrips) notes.push(`${plural(wr.openTrips, 'trip')} with no return date: counted as away from the departure on, including after the application date.`);
  if (wr.periodOverlaps.length) notes.push(`${plural(wr.periodOverlaps.length, 'pair')} of excluded periods overlap. Days are removed once.`);
  if (wr.startAfterApplication) notes.push('Your residence start is on or after the application date.');
  if (notes.length) { out.append(node('h4', 'Notes on your data')); out.append(listOf(notes)); }
}

function addParsed(p, label) {
  state.rejected = p.rejected;
  const room = MAX_TRIPS - state.trips.length;
  state.trips.push(...p.trips.slice(0, room));
  const extra = [...p.notes.slice(0, 5)];
  setStatus(`Read ${label}: ${plural(Math.min(p.trips.length, room), 'trip')} added, ${plural(p.rejected.length, 'row')} not used.${p.trips.length > room ? ` At most ${MAX_TRIPS} trips.` : ''}${extra.length ? ' ' + extra.join(' ') : ''}`);
}

function init() {
  $('ie-tool').hidden = false;
  $('ie-application').value = formatDay(today);
  $('ie-mode').replaceChildren(...MODE_KEYS.map(k => { const o = node('option', MODES[k]); o.value = k; return o; }));
  for (const id of ['ie-application', 'ie-start', 'ie-mode']) $(id).addEventListener('input', render);
  $('ie-trip-form').addEventListener('submit', event => {
    event.preventDefault();
    const r = makeTrip($('ie-dep').value, $('ie-ret').value, $('ie-note').value);
    if (r.error) { $('ie-trip-error').textContent = r.error; return; }
    if (state.trips.length >= MAX_TRIPS) { $('ie-trip-error').textContent = `At most ${MAX_TRIPS} trips.`; return; }
    $('ie-trip-error').textContent = '';
    state.trips.push(r.trip);
    setStatus(r.trip.ret === null ? 'Trip added with no return date: it is flagged and counted as still away.' : 'Trip added.');
    $('ie-trip-form').reset(); render();
  });
  $('ie-period-form').addEventListener('submit', event => {
    event.preventDefault();
    const r = makePeriod($('ie-pfirst').value, $('ie-plast').value, $('ie-plabel').value);
    if (r.error) { $('ie-period-error').textContent = r.error; return; }
    if (state.periods.length >= MAX_PERIODS) { $('ie-period-error').textContent = `At most ${MAX_PERIODS} periods.`; return; }
    $('ie-period-error').textContent = '';
    state.periods.push(r.period);
    setStatus('Excluded period added.');
    $('ie-period-form').reset(); render();
  });
  $('ie-paste-add').addEventListener('click', () => {
    try {
      const text = $('ie-paste').value;
      if (!text.trim()) { setStatus('Paste some text first.'); return; }
      const p = parseTripText(text);
      addParsed(p, p.kind === 'country-days' ? 'the Country Days CSV' : 'the pasted trips');
      $('ie-paste').value = '';
    } catch (error) { setStatus(`The text could not be used: ${error.message}`); }
    render();
  });
  $('ie-example').addEventListener('click', () => {
    state.trips = EXAMPLE.trips.map(([a, b, n]) => makeTrip(a, b, n).trip);
    state.periods = EXAMPLE.excluded.map(([a, b, n]) => makePeriod(a, b, n).period);
    state.rejected = [];
    $('ie-application').value = EXAMPLE.application; $('ie-start').value = EXAMPLE.start;
    setStatus(`Loaded the invented example: ${plural(state.trips.length, 'trip')}, one excluded period, application date ${EXAMPLE.application}.`);
    render();
  });
  $('ie-clear').addEventListener('click', () => { state.trips = []; state.periods = []; state.rejected = []; setStatus('Cleared. Nothing was saved.'); render(); });
  render();
}

init();
