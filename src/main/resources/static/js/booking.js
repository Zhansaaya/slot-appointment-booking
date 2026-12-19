// Запись в 5 шагов: мастер -> услуга -> дата -> время -> подтверждение.
import { api, auth, initPage, esc, money, avatar, STAR, DAY_NAMES, DAY_ORDER, fmtDate, skeletonCards, emptyState,
  errorState, toast, withLoading, goToLogin } from './core.js';
import { createPicker } from './picker.js';

initPage('booking');

const PENDING_KEY = 'slot.pendingBooking';
const params = new URLSearchParams(location.search);
const pending = (() => { try { return JSON.parse(sessionStorage.getItem(PENDING_KEY)); } catch { return null; } })();

const state = {
  masters: [],
  master: null,
  service: null,
  date: null,
  time: null,
  end: null,
  serviceFilter: params.get('service') ? Number(params.get('service')) : (pending?.serviceId ?? null),
  wantMaster: params.get('master') ? Number(params.get('master')) : (pending?.masterId ?? null),
  wantDate: pending?.date ?? null,
};
let picker = null;
const $ = id => document.getElementById(id);

function lock(stepId, locked) { $(stepId).classList.toggle('is-locked', locked); }

function updateSide() {
  $('s-master').textContent = state.master?.name ?? '—';
  $('s-service').textContent = state.service ? `${state.service.name} · ${state.service.durationMinutes} min` : '—';
  $('s-date').textContent = state.date ? fmtDate(state.date) : '—';
  $('s-time').textContent = state.time ? `${state.time}–${state.end}` : '—';
  $('s-price').textContent = state.service ? money(state.service.price) : '—';
  const step = !state.master ? 1 : !state.service ? 2 : !state.date ? 3 : !state.time ? 4 : 5;
  $('side-big').textContent = String(step).padStart(2, '0');
  document.querySelectorAll('#progress li').forEach(li => {
    const n = Number(li.dataset.p);
    li.classList.toggle('is-done', n < step);
    li.classList.toggle('is-current', n === step);
    if (n === step) li.setAttribute('aria-current', 'step'); else li.removeAttribute('aria-current');
  });
  const ready = Boolean(state.time);
  lock('step5', !ready);
  $('confirm-btn').disabled = !ready;
  $('confirm-text').innerHTML = ready
    ? `<b style="color:var(--ink);font-size:17px;font-weight:600">${esc(state.service.name)}</b> with <b style="color:var(--ink)">${esc(state.master.name)}</b><br>
       ${esc(fmtDate(state.date))}, ${state.time}–${state.end} · ${money(state.service.price)}`
    : 'Choose a time to confirm your booking.';
  $('login-note').textContent = ready && !auth.isLoggedIn ? 'You’ll be asked to sign in — your choice is saved.' : '';
}

// ---------------- Шаг 01: мастер ----------------
async function loadMasters() {
  const box = $('masters');
  box.innerHTML = skeletonCards(3, 250);
  try {
    state.masters = await api('/api/masters', { query: { serviceId: state.serviceFilter } });
    $('filter-note').textContent = state.serviceFilter ? 'Showing masters who offer this service.' : '';
    if (!state.masters.length) {
      box.innerHTML = emptyState({ mark: '∅', title: 'No masters available', text: 'Try another service.', action: { href: '/booking.html', label: 'All masters' } });
      return;
    }
    renderMasters();
    const preselect = state.masters.find(m => m.id === state.wantMaster);
    if (preselect) selectMaster(preselect, false);
  } catch (e) {
    box.innerHTML = errorState(e.message, loadMasters);
  }
}

function renderMasters() {
  $('masters').innerHTML = state.masters.map(m => `
    <button type="button" class="card card--selectable card--hover ${state.master?.id === m.id ? 'is-selected' : ''}" data-master="${m.id}" aria-pressed="${state.master?.id === m.id}">
      <div style="display:flex;gap:14px;align-items:center">${avatar(m)}
        <div><div style="font-weight:600;font-size:16px">${esc(m.name)}</div>
        <div class="muted" style="font-size:14px">${esc(m.specialization)}</div></div></div>
      <p class="muted" style="margin:12px 0;font-size:14px">${esc(m.description || '')}</p>
      <div style="display:flex;justify-content:space-between;align-items:center;gap:8px;flex-wrap:wrap">
        <span class="rating">${STAR}${Number(m.rating).toFixed(1)}</span>
        <span class="chips" aria-label="Working days">${DAY_ORDER.filter(d => m.workDays.includes(d)).map(d => `<span class="chip">${DAY_NAMES[d]}</span>`).join('') || '<span class="chip">no schedule</span>'}</span>
      </div>
    </button>`).join('');
  $('masters').querySelectorAll('[data-master]').forEach(b =>
    b.addEventListener('click', () => selectMaster(state.masters.find(m => m.id === Number(b.dataset.master)), true)));
}

function selectMaster(master, scroll) {
  state.master = master;
  state.service = null;
  resetTime();
  renderMasters();
  renderServices();
  lock('step2', false);
  lock('step3', true);
  updateSide();
  const auto = master.services.filter(s => s.active).find(s => s.id === (state.serviceFilter ?? pending?.serviceId));
  if (auto) selectService(auto, scroll);
  else if (scroll) $('step2').scrollIntoView({ behavior: 'smooth', block: 'start' });
}

// ---------------- Шаг 02: услуга ----------------
function renderServices() {
  const services = state.master.services.filter(s => s.active);
  if (!services.length) {
    $('services').innerHTML = emptyState({ mark: '∅', title: 'No services', text: 'This master has no services yet.' });
    return;
  }
  $('services').innerHTML = `<div role="list">${services.map(s => `
    <button type="button" role="listitem" class="svc-row ${state.service?.id === s.id ? 'is-selected' : ''}" data-service="${s.id}" aria-pressed="${state.service?.id === s.id}">
      <span class="radio" aria-hidden="true"></span>
      <span><b style="font-size:16px;font-weight:600">${esc(s.name)}</b> <span class="chip" style="margin-left:6px">${esc(s.category)}</span>
        <span class="muted" style="display:block;font-size:14px;margin-top:4px">${esc(s.description || '')}</span></span>
      <span class="chip chip--solid">${s.durationMinutes} min</span>
      <span class="svc-row__price">${money(s.price)}</span>
    </button>`).join('')}</div>`;
  $('services').querySelectorAll('[data-service]').forEach(b =>
    b.addEventListener('click', () => selectService(services.find(s => s.id === Number(b.dataset.service)), true)));
}

function selectService(service, scroll) {
  state.service = service;
  resetTime();
  renderServices();
  lock('step3', false);
  updateSide();
  // Шаги 03-04: календарь и слоты обновляются при смене мастера или услуги
  picker = createPicker({
    calendarEl: $('calendar'),
    slotsEl: $('slots'),
    masterId: state.master.id,
    serviceId: service.id,
    initialDate: state.wantDate,
    onChange: sel => {
      state.date = sel.date;
      state.time = sel.time;
      state.end = sel.end;
      updateSide();
      if (sel.time) restoreTime = null;
    },
  });
  if (scroll) $('step3').scrollIntoView({ behavior: 'smooth', block: 'start' });
}
let restoreTime = pending?.time ?? null;

function resetTime() {
  state.date = null;
  state.time = null;
  state.end = null;
}

// ---------------- Шаг 05: подтверждение ----------------
$('confirm-btn').addEventListener('click', e => withLoading(e.currentTarget, async () => {
  if (!auth.isLoggedIn) {
    sessionStorage.setItem(PENDING_KEY, JSON.stringify({
      masterId: state.master.id, serviceId: state.service.id, date: state.date, time: state.time }));
    toast('Sign in or register — your choice is saved', 'info');
    setTimeout(goToLogin, 500);
    return;
  }
  try {
    const result = await api('/api/appointments', {
      method: 'POST',
      body: { masterId: state.master.id, serviceId: state.service.id, date: state.date, startTime: state.time },
    });
    sessionStorage.removeItem(PENDING_KEY);
    showDone(result);
  } catch (err) {
    toast(err.message, 'error');
    if (err.status === 409 || err.status === 400) {
      state.time = null;
      updateSide();
      picker?.refresh(); // время могли занять — обновляем слоты
    }
  }
}));

function showDone(a) {
  $('book').hidden = true;
  const done = $('done');
  done.hidden = false;
  done.innerHTML = `
    <section class="done" aria-labelledby="done-title">
      <div class="done__card">
        <div class="done__top">
          <div class="done__check" aria-hidden="true">✓</div>
          <div class="eyebrow" style="color:var(--gold-light)">Booking code</div>
          <div class="done__code" id="done-title">${esc(a.bookingCode)}</div>
          <p style="margin:0;font-size:14px;opacity:.9">Your booking is confirmed. Keep this code — you’ll need it at the salon.</p>
        </div>
        <div class="done__body">
          <h2 class="script gold-shine-dark" style="font-size:52px;text-align:center;justify-self:center">See you soon</h2>
          <div class="ornament" aria-hidden="true"><i></i></div>
          <dl>
            <dt>Master</dt><dd>${esc(a.masterName)}</dd>
            <dt>Service</dt><dd>${esc(a.serviceName)} · ${a.durationMinutes} min</dd>
            <dt>Date</dt><dd>${esc(fmtDate(a.date))}</dd>
            <dt>Time</dt><dd>${a.startTime}–${a.endTime}</dd>
            <dt>Total</dt><dd style="color:var(--red);font-family:var(--font-display);font-size:20px;font-weight:600">${money(a.price)}</dd>
          </dl>
          <div style="display:flex;flex-wrap:wrap;gap:10px;justify-content:center">
            <a class="btn btn--red" href="/account.html">My appointments</a>
            <a class="btn btn--ghost" href="/booking.html">Book another</a>
          </div>
        </div>
      </div>
    </section>`;
  window.scrollTo({ top: 0, behavior: 'smooth' });
  toast(`Booking ${a.bookingCode} created`);
}

// После входа восстанавливаем выбранное время (если оно всё ещё свободно)
const slotObserver = new MutationObserver(() => {
  if (!restoreTime) return;
  const btn = document.querySelector(`#slots .slot[data-start="${restoreTime}"]:not([disabled])`);
  if (btn) {
    restoreTime = null;
    sessionStorage.removeItem(PENDING_KEY);
    btn.click();
    $('step5').scrollIntoView({ behavior: 'smooth', block: 'center' });
  }
});
slotObserver.observe($('slots'), { childList: true, subtree: true });

updateSide();
loadMasters();
