// Личный кабинет: записи-билеты (перенос, отмена, история) и профиль.
import { api, auth, initPage, requireAuth, esc, money, fmtDate, fmtDateShort, fmtDateTime, skeletonCards, emptyState,
  errorState, toast, confirmDialog, openModal, withLoading, validate, rules, showError, parseDate } from './core.js';
import { createPicker } from './picker.js';

if (requireAuth()) {
  initPage('account');
  start();
}

const ACTION = { CREATED: 'Created', RESCHEDULED: 'Rescheduled', CANCELLED: 'Cancelled' };
let all = [];
let tab = new URLSearchParams(location.search).get('tab') || 'upcoming';
const openHistory = new Set();

function start() {
  document.getElementById('hello').textContent = `My account · ${auth.user?.fullName || auth.user?.username || ''}`;
  document.querySelectorAll('[data-tab]').forEach(b => b.addEventListener('click', () => selectTab(b.dataset.tab)));
  setupProfile();
  selectTab(tab);
  loadAppointments();
}

function selectTab(name) {
  tab = name;
  document.querySelectorAll('[data-tab]').forEach(b => b.setAttribute('aria-selected', String(b.dataset.tab === name)));
  document.getElementById('panel-list').hidden = name === 'profile';
  document.getElementById('panel-profile').hidden = name !== 'profile';
  history.replaceState(null, '', `?tab=${name}`);
  if (name === 'profile') loadProfile(); else renderList();
}

// ---------------- Записи ----------------
async function loadAppointments() {
  const panel = document.getElementById('panel-list');
  if (tab !== 'profile') panel.innerHTML = skeletonCards(3, 150);
  try {
    all = await api('/api/appointments/my', { query: { scope: 'all' } });
    updateCounters();
    if (tab !== 'profile') renderList();
  } catch (e) {
    panel.innerHTML = errorState(e.message, loadAppointments);
  }
}

const groups = {
  upcoming: a => a.upcoming,
  history: a => a.visited,
  cancelled: a => a.status === 'CANCELLED',
  all: () => true,
};

function updateCounters() {
  const n = k => all.filter(groups[k]).length;
  document.getElementById('c-upcoming').textContent = n('upcoming');
  document.getElementById('c-history').textContent = n('history');
  document.getElementById('c-cancelled').textContent = n('cancelled');
  Object.keys(groups).forEach(k => { document.querySelector(`[data-count="${k}"]`).textContent = n(k); });
}

function renderList() {
  const panel = document.getElementById('panel-list');
  let items = all.filter(groups[tab] || groups.all);
  if (tab === 'upcoming') items = [...items].sort((a, b) => (a.date + a.startTime).localeCompare(b.date + b.startTime));
  if (!items.length) {
    const texts = {
      upcoming: ['Nothing here yet', 'You have no upcoming appointments. It’s a lovely time to book one.', { href: '/booking.html', label: 'Book now' }],
      history: ['No visits yet', 'Past appointments will appear here.'],
      cancelled: ['No cancellations', 'Cancelled appointments will be kept here.'],
      all: ['No appointments', 'Make your first booking — it takes a minute.', { href: '/booking.html', label: 'Book now' }],
    }[tab];
    panel.innerHTML = emptyState({ mark: '0', title: texts[0], text: texts[1], action: texts[2] });
    return;
  }
  panel.innerHTML = items.map(ticket).join('');
  panel.querySelectorAll('[data-cancel]').forEach(b => b.addEventListener('click', () => cancel(Number(b.dataset.cancel), b)));
  panel.querySelectorAll('[data-reschedule]').forEach(b => b.addEventListener('click', () => reschedule(Number(b.dataset.reschedule))));
  panel.querySelectorAll('[data-history]').forEach(b => b.addEventListener('click', () => toggleHistory(Number(b.dataset.history))));
  openHistory.forEach(id => loadHistory(id));
}

function ticket(a) {
  const cancelled = a.status === 'CANCELLED';
  const cls = cancelled ? 'ticket--muted' : a.visited ? 'ticket--past' : '';
  const status = cancelled ? '<span class="chip chip--grey">Cancelled</span>'
    : a.visited ? '<span class="chip">Visit completed</span>' : '<span class="chip chip--solid">Confirmed</span>';
  return `
    <article class="ticket ${cls}" aria-label="Booking ${esc(a.bookingCode)}">
      <div class="ticket__stub">
        <div class="ticket__date">${esc(fmtDateShort(a.date))} · ${esc(parseDate(a.date).toLocaleDateString('en-US', { weekday: 'short' }))}</div>
        <div><div class="ticket__time">${a.startTime}</div><div style="font-size:13px;font-weight:600">until ${a.endTime}</div></div>
        <div class="ticket__code">${esc(a.bookingCode)}</div>
      </div>
      <div class="ticket__body">
        <div style="display:flex;flex-direction:column;gap:6px;min-width:0">
          <h3 class="ticket__title">${esc(a.serviceName)}</h3>
          <div class="muted" style="font-size:14px">Master: <b style="color:var(--ink)">${esc(a.masterName)}</b> · ${a.durationMinutes} min · ${money(a.price)}</div>
          <div>${status}</div>
        </div>
        <div class="ticket__actions">
          ${a.upcoming ? `
            <button class="btn btn--sm" type="button" data-reschedule="${a.id}">Reschedule</button>
            <button class="btn btn--ghost-red btn--sm" type="button" data-cancel="${a.id}">Cancel</button>` : ''}
          <button class="link-btn" type="button" data-history="${a.id}" aria-expanded="${openHistory.has(a.id)}">History</button>
        </div>
      </div>
      <div class="ticket__history" id="history-${a.id}" ${openHistory.has(a.id) ? '' : 'hidden'}></div>
    </article>`;
}

async function cancel(id, button) {
  const a = all.find(x => x.id === id);
  const ok = await confirmDialog({
    title: 'Cancel this appointment?',
    text: `${a.serviceName}, ${fmtDate(a.date)} at ${a.startTime}. The time will be released to other clients. This cannot be undone.`,
    confirmText: 'Yes, cancel',
  });
  if (!ok) return;
  await withLoading(button, async () => {
    try {
      await api(`/api/appointments/${id}/cancel`, { method: 'PATCH' });
      toast('Appointment cancelled');
      await loadAppointments();
    } catch (e) {
      toast(e.message, 'error');
    }
  });
}

function reschedule(id) {
  const a = all.find(x => x.id === id);
  const sel = { date: null, time: null };
  const modal = openModal({
    title: 'Reschedule appointment',
    wide: true,
    html: `
      <p class="muted" style="margin:0 0 16px">${esc(a.serviceName)} with <b style="color:var(--ink)">${esc(a.masterName)}</b>.
        Current: <b style="color:var(--ink)">${esc(fmtDate(a.date))}, ${a.startTime}</b>. Choose a new free time.</p>
      <div class="pick-grid" style="display:grid;grid-template-columns:repeat(auto-fit,minmax(280px,1fr));gap:18px">
        <div data-cal></div><div data-slots></div>
      </div>
      <div class="modal__actions" style="margin-top:18px">
        <span class="muted" data-new style="margin-right:auto;align-self:center"></span>
        <button class="btn btn--ghost" type="button" data-close>Back</button>
        <button class="btn btn--red" type="button" data-save disabled>Reschedule</button>
      </div>`,
  });
  const saveBtn = modal.body.querySelector('[data-save]');
  modal.body.querySelector('[data-close]').addEventListener('click', modal.close);
  const picker = createPicker({
    calendarEl: modal.body.querySelector('[data-cal]'),
    slotsEl: modal.body.querySelector('[data-slots]'),
    masterId: a.masterId,
    serviceId: a.serviceId,
    initialDate: a.date,
    current: { date: a.date, start: a.startTime },
    onChange: s => {
      sel.date = s.date;
      sel.time = s.time;
      saveBtn.disabled = !s.time;
      modal.body.querySelector('[data-new]').textContent = s.time ? `New time: ${fmtDate(s.date)}, ${s.time}–${s.end}` : '';
    },
  });
  saveBtn.addEventListener('click', () => withLoading(saveBtn, async () => {
    try {
      await api(`/api/appointments/${id}/reschedule`, { method: 'PATCH', body: { date: sel.date, startTime: sel.time } });
      modal.close();
      toast('Appointment rescheduled');
      openHistory.add(id);
      await loadAppointments();
    } catch (e) {
      toast(e.message, 'error');
      if (e.status === 409 || e.status === 400) picker.refresh();
    }
  }));
}

function toggleHistory(id) {
  const box = document.getElementById(`history-${id}`);
  const btn = document.querySelector(`[data-history="${id}"]`);
  if (openHistory.has(id)) {
    openHistory.delete(id);
    box.hidden = true;
    btn.setAttribute('aria-expanded', 'false');
  } else {
    openHistory.add(id);
    btn.setAttribute('aria-expanded', 'true');
    loadHistory(id);
  }
}

async function loadHistory(id) {
  const box = document.getElementById(`history-${id}`);
  if (!box) return;
  box.hidden = false;
  box.innerHTML = '<div class="skeleton" style="height:60px"></div>';
  try {
    const items = await api(`/api/appointments/${id}/history`);
    const range = (s, e) => s ? `${fmtDateTime(s)}–${new Date(e).toLocaleTimeString('en-US', { hour: '2-digit', minute: '2-digit' })}` : '';
    box.innerHTML = `<ul class="timeline">${items.map(h => `
      <li><div><b>${ACTION[h.action] || h.action}</b> · <span class="muted">${esc(fmtDateTime(h.changedAt))}${h.changedBy ? ` · ${esc(h.changedBy)}` : ''}</span>
        <div>${h.action === 'RESCHEDULED' ? `${range(h.oldStart, h.oldEnd)} → <b>${range(h.newStart, h.newEnd)}</b>`
          : h.action === 'CREATED' ? range(h.newStart, h.newEnd) : range(h.oldStart, h.oldEnd)}
        ${h.comment ? ` · ${esc(h.comment)}` : ''}</div></div></li>`).join('')}</ul>`;
  } catch (e) {
    box.innerHTML = `<p class="muted">${esc(e.message)}</p>`;
  }
}

// ---------------- Профиль ----------------
async function loadProfile() {
  try {
    const u = await api('/api/users/me');
    fillProfile(u);
  } catch (e) {
    toast(e.message, 'error');
  }
}

function fillProfile(u) {
  document.getElementById('p-username').value = u.username;
  document.getElementById('p-fullName').value = u.fullName || '';
  document.getElementById('p-email').value = u.email;
  document.getElementById('p-phone').value = u.phone || '';
  document.getElementById('p-since').textContent = `Account created ${new Date(u.createdAt).toLocaleDateString('en-US', { day: 'numeric', month: 'long', year: 'numeric' })} · role ${u.role}`;
}

function setupProfile() {
  const form = document.getElementById('profile-form');
  form.addEventListener('submit', e => {
    e.preventDefault();
    const data = validate(form, {
      email: [rules.required('Enter your email'), rules.email],
      phone: [rules.phone],
      fullName: [rules.max(120, 'Max 120 characters')],
    });
    if (!data) return;
    withLoading(e.submitter || form.querySelector('[type=submit]'), async () => {
      try {
        const u = await api('/api/users/me', { method: 'PUT', body: data });
        auth.updateUser(u);
        fillProfile(u);
        toast('Details saved');
      } catch (err) {
        showError(err, form);
      }
    });
  });

  const pw = document.getElementById('password-form');
  pw.addEventListener('submit', e => {
    e.preventDefault();
    const data = validate(pw, {
      currentPassword: [rules.required('Enter your current password')],
      newPassword: [rules.required('Enter a new password'), rules.min(8, 'At least 8 characters'), rules.max(72, 'Max 72 characters')],
      repeat: [[(v, d) => v === d.newPassword, 'Passwords don’t match']],
    });
    if (!data) return;
    withLoading(e.submitter || pw.querySelector('[type=submit]'), async () => {
      try {
        await api('/api/users/me/password', { method: 'PUT', body: { currentPassword: data.currentPassword, newPassword: data.newPassword } });
        pw.reset();
        toast('Password changed');
      } catch (err) {
        showError(err, pw);
      }
    });
  });
}
