import {
  parseCountryDaysCSV, makeStay, buildIndex, resolveDays, evaluate, summaryText, formatDay, parseDay, taxYearOf, taxYearFirst, taxYearLast,
  taxYearLabel, NONE, UK, EXCEPTIONAL_CAP, LEAVER_EXAMPLE, ARRIVER_EXAMPLE, exampleCSV,
} from './srt-core.mjs';
import { localDay, MAX_BYTES, COUNTRY_CODES } from './country-days-core.mjs';

const $ = id => document.getElementById(id);
const plural = (n, word) => `${n.toLocaleString('en-US')} ${n === 1 ? word : word + 's'}`;
const state = { file: null, fileName: '', stays: [], picks: new Map(), marks: new Map(), typed: {}, year: null, resident: '', family: false, accommodation: false, work: false };
const today = () => localDay(new Date());
const RDR3 = 'https://www.gov.uk/government/publications/rdr3-statutory-residence-test-srt/guidance-note-for-statutory-residence-test-srt-rdr3';

function node(tag, text, className) {
  const el = document.createElement(tag);
  if (text !== undefined) el.textContent = text;
  if (className) el.className = className;
  return el;
}
const setStatus = text => { $('srt-status').textContent = text; };
const addCell = (row, text, header = false) => { const el = node(header ? 'th' : 'td', text); if (header) el.scope = 'row'; row.append(el); return el; };
const HOW = { single: 'One country on this date', inferred: 'Inferred: only one country also appears on the next date', manual: 'Picked by you', unresolved: 'Unresolved: pick below' };

function renderRejected() {
  const rejected = state.file?.rejected ?? [];
  $('srt-rejected').hidden = !rejected.length;
  const body = $('srt-rejected-rows');
  body.replaceChildren();
  $('srt-rejected-note').textContent = rejected.length
    ? `${plural(rejected.length, 'row')} in ${state.fileName} could not be counted. Fix them in the file and load it again; they are not included anywhere below.${rejected.length > 500 ? ' The first 500 are listed.' : ''}` : '';
  for (const item of rejected.slice(0, 500)) {
    const row = document.createElement('tr');
    addCell(row, String(item.row), true); addCell(row, item.reason); addCell(row, item.text);
    body.append(row);
  }
}

function renderStays() {
  const list = $('srt-stays');
  list.replaceChildren();
  $('srt-stays-empty').hidden = state.stays.length > 0;
  state.stays.forEach((stay, position) => {
    const item = node('li');
    item.append(node('span', `${stay.country}: ${formatDay(stay.first)} to ${formatDay(stay.last)} · ${plural(stay.last - stay.first + 1, 'day')}`));
    const remove = node('button', 'Delete'); remove.type = 'button';
    remove.setAttribute('aria-label', `Delete stay from ${formatDay(stay.first)}`);
    remove.addEventListener('click', () => { state.stays.splice(position, 1); setStatus('Stay deleted.'); render(); });
    item.append(' ', remove);
    list.append(item);
  });
}

function renderMarks(r) {
  const list = $('srt-marks');
  list.replaceChildren();
  $('srt-marks-empty').hidden = state.marks.size > 0;
  for (const [day, kind] of [...state.marks].sort((a, b) => a[0] - b[0])) {
    const item = node('li');
    item.append(node('span', `${formatDay(day)}: ${kind === 'transit' ? 'transit' : 'exceptional circumstances'}`));
    const remove = node('button', 'Remove'); remove.type = 'button';
    remove.setAttribute('aria-label', `Remove mark on ${formatDay(day)}`);
    remove.addEventListener('click', () => { state.marks.delete(day); render(); });
    item.append(' ', remove);
    list.append(item);
  }
}

function renderUnresolved(resolved, start) {
  const first = taxYearFirst(start - 2), last = taxYearLast(start);
  const rows = [...resolved.values()].filter(r => r.day >= first && r.day <= last && (r.how === 'unresolved' || r.how === 'manual'));
  const box = $('srt-unresolved');
  box.replaceChildren();
  $('srt-unresolved-section').hidden = rows.length === 0;
  for (const row of rows.slice(0, 300)) {
    const wrap = node('div', undefined, 'cdc-row');
    const id = `srt-pick-${row.day}`;
    const label = node('label', `${formatDay(row.day)} (${row.countries.join(', ')})`); label.htmlFor = id;
    const select = node('select'); select.id = id;
    select.append(new Option('Not picked', ''));
    for (const c of row.countries) select.append(new Option(`End of day in ${c}`, c));
    select.append(new Option('In transit / none', NONE));
    select.value = state.picks.get(row.day) ?? '';
    select.addEventListener('change', () => { if (select.value) state.picks.set(row.day, select.value); else state.picks.delete(row.day); render(); });
    const div = node('div'); div.append(label, node('br'), select);
    wrap.append(div);
    box.append(wrap);
  }
  $('srt-unresolved-note').textContent = rows.length > 300 ? `The first 300 of ${rows.length} dates are shown.` : '';
}

function line(dl, term, value) { const d = node('div'); d.append(node('dt', term), node('dd', value)); dl.append(d); }

function render() {
  const index = buildIndex(state.file?.records ?? [], state.stays);
  const resolved = resolveDays(index, state.picks);
  const now = today();
  if (state.year === null) state.year = taxYearOf(now);
  const startNow = taxYearOf(now);
  const years = new Set([startNow, startNow - 1, state.year]);
  for (const d of resolved.keys()) years.add(taxYearOf(d));
  const select = $('srt-year');
  const list = [...years].sort((a, b) => b - a);
  select.replaceChildren(...list.map(y => new Option(`${taxYearLabel(y)} (6 April ${y} to 5 April ${y + 1})`, String(y))));
  select.value = String(state.year);
  renderRejected(); renderStays();
  $('srt-clear').disabled = !state.file && !state.stays.length && !state.picks.size && !state.marks.size;
  const typed = {};
  let invalid = false;
  for (const off of [1, 2]) {
    const y = state.year - off;
    const input = $(`srt-typed-${off}`);
    input.setAttribute('aria-label', `Typed UK midnight days for tax year ${taxYearLabel(y)}`);
    $(`srt-typed-label-${off}`).textContent = taxYearLabel(y);
    const text = String(state.typed[off] ?? '').trim();
    const err = $(`srt-typed-${off}-error`);
    err.textContent = '';
    if (text !== '') {
      if (!/^\d{1,3}$/.test(text) || Number(text) > 366) { err.textContent = 'Enter a whole number from 0 to 366.'; invalid = true; } else typed[y] = Number(text);
    }
  }
  const r = evaluate({ resolved, year: state.year, marks: state.marks, residentPrev: state.resident === 'yes', family: state.family, accommodation: state.accommodation, work: state.work, typedPrev: typed, today: now });
  renderMarks(r);
  renderUnresolved(resolved, state.year);
  const out = $('srt-result');
  out.replaceChildren();
  const detail = $('srt-detail');
  if (invalid) { out.textContent = 'Fix the highlighted fields to see the result.'; detail.hidden = true; return; }
  const answered = state.resident !== '';
  const c = r.cur;
  // Counts
  const dl = node('dl', undefined, 'cdc-figures');
  line(dl, `UK midnight days, ${r.label}`, `${r.midnight}`);
  line(dl, 'How the dates were decided', `${c.fromSingle} with one country, ${c.fromInferred} inferred, ${c.fromManual} picked by hand`);
  line(dl, 'Unresolved UK dates (not counted)', `${c.unresolvedUK}`);
  line(dl, 'Left out', `${c.transit} transit, ${c.exceptionalExcluded} exceptional circumstances (cap ${EXCEPTIONAL_CAP})${c.exceptionalCounted ? `, ${c.exceptionalCounted} marked exceptional days counted again after the cap` : ''}`);
  line(dl, 'Qualifying days (in the UK, not at the end of the day)', `${c.qualifying}`);
  line(dl, 'Deeming rule', answered ? (r.deeming.applies ? `applies: ${r.deeming.added} added (qualifying days after the 30th)` : `not applied: ${r.deeming.reasonNot}`) : 'answer the residence question first');
  line(dl, 'Days used for the tests', answered ? `${r.total}${r.deeming.applies ? ` (${r.midnight} midnight + ${r.deeming.added} deemed)` : ''}` : `${r.midnight} midnight days`);
  out.append(dl);
  if (c.ignoredMarks) out.append(node('p', `${plural(c.ignoredMarks, 'mark')} in this tax year did not match a UK end-of-day date and was ignored.`, 'gpx-small'));
  if (c.stats.unresolved) out.append(node('p', `${plural(c.stats.unresolved, 'date')} in this tax year ${c.stats.unresolved === 1 ? 'is' : 'are'} unresolved. Pick an end-of-day country for each in the list above; until then they are not counted anywhere.`, 'cdc-error'));
  // Previous years
  const prevBody = $('srt-prev-rows');
  prevBody.replaceChildren();
  for (const p of r.prev) {
    const tr = document.createElement('tr');
    addCell(tr, taxYearLabel(p.year), true);
    addCell(tr, String(p.fromData));
    addCell(tr, p.covered ? 'Yes' : 'No: the file does not cover all of this tax year');
    addCell(tr, p.source === 'typed' ? `${p.count} (typed)` : String(p.count));
    prevBody.append(tr);
  }
  // Tests
  if (!answered) { out.append(node('p', 'Answer “Were you UK resident in any of the previous 3 tax years?” to see the tests and the result.')); detail.hidden = false; renderDetail(resolved, r); return; }
  const tests = node('ul');
  const t = (text) => tests.append(node('li', text));
  t(`Automatic overseas test ${r.overseas1.applies ? '1' : '2'}: ${r.total} days against fewer than ${r.overseas1.applies ? 16 : 46}: ${(r.overseas1.met || r.overseas2.met) ? 'met' : 'not met'}.`);
  t(`Automatic UK test 1: ${r.total} days against 183 or more: ${r.uk1 ? 'met' : 'not met'}.`);
  out.append(node('h3', 'Day tests'), tests);
  const nc = node('ul');
  nc.append(node('li', 'Automatic overseas test 3 (full-time work overseas): not calculated.'), node('li', 'Automatic UK test 2 (only home): not calculated.'), node('li', 'Automatic UK test 3 (full-time work in the UK): not calculated.'));
  const ncp = node('p', 'These need facts about work and homes, not days. They can change the answer; read '); const a = node('a', 'RDR3 sections 2 and 3'); a.href = RDR3 + '#automatic-overseas-tests'; ncp.append(a, '.');
  out.append(nc, ncp);
  const ties = node('ul');
  for (const tie of r.tieList) if (tie.applies) ties.append(node('li', `${tie.label}: ${tie.have ? 'yes' : 'no'}${tie.computed ? tie.key === 'ninety' ? ` (${r.prev.map(p => `${taxYearLabel(p.year)}: ${p.count}`).join('; ')}; needs more than 90 in either)` : ` (UK ${r.countryTie.uk} end-of-day dates; most in any other country ${r.countryTie.top})` : ' (ticked by you)'}`));
  out.append(node('h3', 'Ties'), ties);
  if (r.outcome === 'ties-met' || r.outcome === 'ties-not-met') {
    out.append(node('p', `Table ${r.table}: ties needed ${r.needed}, ties you have ${r.ties}.`));
  }
  if (r.band) out.append(node('p', `Days left before the next band (it starts at ${r.band.next} days): ${r.band.left}.${r.inProgress ? '' : ` This tax year is over, so this only shows how close the count is to the next band.`}`));
  out.append(node('p', `On these inputs the day tests point to this: ${r.text}.`, 'cdc-result-text'));
  if (c.stats.unresolved) out.append(node('p', 'Unresolved dates are not counted, so this result may change when you pick them.'));
  out.append(node('p', 'This is a count, not tax advice. Overseas test 3, UK tests 2 and 3, split year, temporary non-residence and treaties are not covered.', 'gpx-small'));
  $('srt-summary').value = summaryText(r, { residentPrev: state.resident === 'yes' });
  renderDetail(resolved, r);
}

function renderDetail(resolved, r) {
  $('srt-detail').hidden = false;
  if (state.resident === '') $('srt-summary').value = '';
  const body = $('srt-date-rows');
  body.replaceChildren();
  const rows = [...resolved.values()].filter(x => x.day >= r.cur.first && x.day <= r.cur.last);
  $('srt-date-count').textContent = `${plural(rows.length, 'date')} with records in ${r.label}`;
  for (const row of rows) {
    const tr = document.createElement('tr');
    addCell(tr, formatDay(row.day), true);
    addCell(tr, row.countries.join(', '));
    const mark = row.eod === UK ? state.marks.get(row.day) : undefined;
    addCell(tr, row.how === 'unresolved' ? 'unresolved' : (row.eod ?? 'in transit / none') + (mark ? ` (${mark})` : ''));
    addCell(tr, HOW[row.how]);
    body.append(tr);
  }
}

function loadCSV(text, name) {
  try {
    const parsed = parseCountryDaysCSV(text);
    state.file = parsed; state.fileName = name;
    setStatus(`Read ${name}: ${plural(parsed.records.length, 'row')} accepted, ${plural(parsed.rejected.length, 'row')} rejected.`);
  } catch (error) {
    state.file = null; state.fileName = '';
    setStatus(`${name} could not be used: ${error.message}`);
  }
  state.year = null; state.picks = new Map(); state.marks = new Map();
  render();
}

function reset() {
  state.file = null; state.fileName = ''; state.stays = []; state.picks = new Map(); state.marks = new Map(); state.typed = {}; state.year = null;
  state.resident = ''; state.family = state.accommodation = state.work = false;
  $('srt-file').value = ''; syncControls();
}
function syncControls() {
  $('srt-resident').value = state.resident;
  $('srt-family').checked = state.family; $('srt-accommodation').checked = state.accommodation; $('srt-work').checked = state.work;
  $('srt-typed-1').value = state.typed[1] ?? ''; $('srt-typed-2').value = state.typed[2] ?? '';
}
function loadExample(example, label) {
  reset();
  loadCSV(exampleCSV(example), `the synthetic ${label} example`);
  state.picks = new Map(Object.entries(example.picks).map(([d, c]) => [parseDay(d), c]));
  state.year = example.year; state.resident = example.residentPrev ? 'yes' : 'no';
  state.family = example.family; state.accommodation = example.accommodation; state.work = example.work;
  syncControls();
  setStatus(`Loaded the synthetic ${label} example: invented dates, not a real person.${state.picks.size ? ' One unresolved date has been picked for you; you can change it below.' : ''}`);
  render();
}

function init() {
  $('srt-tool').hidden = false;
  const countrySelect = $('srt-country');
  countrySelect.append(...COUNTRY_CODES.map(c => new Option(c, c)));
  countrySelect.value = UK;
  $('srt-file').addEventListener('change', event => {
    const file = event.target.files?.[0];
    if (!file) return;
    if (file.size > MAX_BYTES) { setStatus(`${file.name} is larger than 10 MiB.`); return; }
    const reader = new FileReader();
    reader.onload = () => loadCSV(String(reader.result), file.name);
    reader.onerror = () => setStatus(`${file.name} could not be read.`);
    reader.readAsText(file);
  });
  $('srt-stay-form').addEventListener('submit', event => {
    event.preventDefault();
    const result = makeStay($('srt-country').value, $('srt-first').value, $('srt-last').value);
    if (result.error) { $('srt-stay-error').textContent = result.error; return; }
    $('srt-stay-error').textContent = '';
    state.stays.push(result.stay);
    setStatus(`Added ${plural(result.stay.last - result.stay.first + 1, 'day')} in ${result.stay.country}.`);
    $('srt-stay-form').reset(); countrySelect.value = UK;
    render();
  });
  $('srt-mark-form').addEventListener('submit', event => {
    event.preventDefault();
    const day = parseDay($('srt-mark-date').value);
    if (day === null) { $('srt-mark-error').textContent = 'Enter a valid date.'; return; }
    $('srt-mark-error').textContent = '';
    state.marks.set(day, $('srt-mark-kind').value);
    $('srt-mark-form').reset();
    render();
  });
  $('srt-year').addEventListener('change', () => { state.year = Number($('srt-year').value); render(); });
  $('srt-resident').addEventListener('change', () => { state.resident = $('srt-resident').value; render(); });
  for (const key of ['family', 'accommodation', 'work']) $(`srt-${key}`).addEventListener('change', () => { state[key] = $(`srt-${key}`).checked; render(); });
  for (const off of [1, 2]) $(`srt-typed-${off}`).addEventListener('input', () => { state.typed[off] = $(`srt-typed-${off}`).value; render(); });
  $('srt-leaver').addEventListener('click', () => loadExample(LEAVER_EXAMPLE, 'leaver'));
  $('srt-arriver').addEventListener('click', () => loadExample(ARRIVER_EXAMPLE, 'arriver'));
  $('srt-clear').addEventListener('click', () => { reset(); setStatus('Cleared. Nothing was saved; your original file is unchanged.'); render(); });
  $('srt-copy').addEventListener('click', async () => {
    const box = $('srt-summary');
    if (!box.value) return;
    try { await navigator.clipboard.writeText(box.value); setStatus('Summary copied.'); } catch { box.select(); setStatus('Select the summary text and copy it.'); }
  });
  render();
}

init();
