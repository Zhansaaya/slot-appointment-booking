// Admin panel: dashboard, записи, мастера, расписание, услуги, пользователи.
// Все списки — с поиском, фильтрами, сортировкой по клику на заголовок и пагинацией (на сервере).
import { api, auth, renderNav, requireAuth, esc, money, fmtDate, fmtDateTime, avatar, initials, DAY_FULL, DAY_ORDER, hhmm,
  skeletonCards, emptyState, errorState, toast, confirmDialog, openModal, withLoading, validate, rules, showError } from './core.js';

const main = document.getElementById('main');
let section = new URLSearchParams(location.search).get('s') || 'dashboard';

if (requireAuth({ admin: true })) {
  renderNav('admin');
  document.querySelectorAll('[data-section]').forEach(b => b.addEventListener('click', () => open(b.dataset.section)));
  open(section);
}

function open(name, arg) {
  section = name;
  document.querySelectorAll('[data-section]').forEach(b => b.setAttribute('aria-selected', String(b.dataset.section === name)));
  history.replaceState(null, '', `?s=${name}`);
  ({ dashboard, appointments, masters, schedule, services, users }[name] || dashboard)(arg);
}

const title = (text, extra = '') => `<h1 class="adm__title"><span>${text}<span class="red">.</span></span>${extra}</h1>`;
const debounce = (fn, ms = 350) => { let t; return (...a) => { clearTimeout(t); t = setTimeout(() => fn(...a), ms); }; };

// =====================================================================
// Универсальная таблица: поиск/фильтры -> запрос к API -> строки -> пагинация
// =====================================================================
function dataTable({ el, endpoint, columns, filters = '', defaultSort, defaultDir = 'desc', rowActions, onRendered, emptyText }) {
  const st = { page: 0, size: 10, sort: defaultSort, dir: defaultDir, query: {} };
  el.innerHTML = `
    <form class="toolbar" data-filters role="search">${filters}</form>
    <div data-table></div>
    <div class="pager" data-pager></div>`;
  const form = el.querySelector('[data-filters]');
  const readFilters = () => {
    st.query = Object.fromEntries([...new FormData(form).entries()].filter(([, v]) => v !== ''));
    st.page = 0;
    load();
  };
  form.addEventListener('input', debounce(readFilters));
  form.addEventListener('change', readFilters);
  form.addEventListener('submit', e => { e.preventDefault(); readFilters(); });

  async function load() {
    const table = el.querySelector('[data-table]');
    table.innerHTML = `<div class="skeleton" style="height:${56 + st.size * 20}px;border-radius: 0"></div>`;
    try {
      const page = await api(endpoint, { query: { ...st.query, page: st.page, size: st.size, sort: st.sort, dir: st.dir } });
      if (!page.content.length) {
        table.innerHTML = emptyState({ mark: '∅', title: 'Nothing found', text: emptyText || 'Try a different search or filters.' });
      } else {
        table.innerHTML = `<div class="table-wrap"><table class="table">
          <thead><tr>${columns.map(c => `<th scope="col">${c.sort
            ? `<button class="th-sort" type="button" data-sort="${c.sort}" ${st.sort === c.sort ? `data-dir="${st.dir}"` : ''}>${c.label}</button>`
            : c.label}</th>`).join('')}${rowActions ? '<th scope="col">Actions</th>' : ''}</tr></thead>
          <tbody>${page.content.map(row => `<tr>${columns.map(c => `<td>${c.render(row)}</td>`).join('')}
            ${rowActions ? `<td><div style="display:flex;gap:6px;flex-wrap:wrap">${rowActions(row)}</div></td>` : ''}</tr>`).join('')}</tbody>
        </table></div>`;
        table.querySelectorAll('[data-sort]').forEach(b => b.addEventListener('click', () => {
          st.dir = st.sort === b.dataset.sort && st.dir === 'asc' ? 'desc' : 'asc';
          st.sort = b.dataset.sort;
          load();
        }));
        onRendered?.(table, page.content, load);
      }
      const from = page.totalElements ? page.page * page.size + 1 : 0;
      const to = Math.min(page.totalElements, (page.page + 1) * page.size);
      el.querySelector('[data-pager]').innerHTML = `
        <span class="muted">${from}–${to} of ${page.totalElements}</span>
        <div class="pager__btns">
          <select class="select" data-size aria-label="Rows per page" style="min-height:44px;width:auto">
            ${[10, 20, 50].map(n => `<option value="${n}" ${n === st.size ? 'selected' : ''}>${n} rows</option>`).join('')}</select>
          <button class="btn btn--ghost btn--sm" type="button" data-prev ${page.page <= 0 ? 'disabled' : ''}>← Back</button>
          <span class="chip" style="align-self:center">${page.page + 1} / ${Math.max(page.totalPages, 1)}</span>
          <button class="btn btn--ghost btn--sm" type="button" data-next ${page.page + 1 >= page.totalPages ? 'disabled' : ''}>Next →</button>
        </div>`;
      el.querySelector('[data-prev]').addEventListener('click', () => { st.page--; load(); });
      el.querySelector('[data-next]').addEventListener('click', () => { st.page++; load(); });
      el.querySelector('[data-size]').addEventListener('change', e => { st.size = Number(e.target.value); st.page = 0; load(); });
    } catch (e) {
      table.innerHTML = errorState(e.message, load);
    }
  }
  load();
  return { reload: load };
}

const statusChip = a => a.status === 'CANCELLED' ? '<span class="chip chip--grey">Cancelled</span>'
  : a.visited ? '<span class="chip">Completed</span>' : '<span class="chip chip--red">Confirmed</span>';
const activeChip = v => v ? '<span class="chip chip--solid">active</span>' : '<span class="chip chip--grey">disabled</span>';

// =====================================================================
// 01 Dashboard
// =====================================================================
async function dashboard() {
  main.innerHTML = title('Dashboard') + `<div class="kpis">${skeletonCards(5, 100)}</div>`;
  try {
    const d = await api('/api/admin/dashboard');
    const maxPop = Math.max(1, ...d.popularServices.map(p => p.count));
    main.innerHTML = title('Dashboard', `<button class="btn btn--ghost btn--sm" type="button" data-refresh>Refresh</button>`) + `
      <div class="kpis">
        <div class="kpi"><span>Users</span><b>${d.totalUsers}</b></div>
        <div class="kpi"><span>All bookings</span><b>${d.totalAppointments}</b></div>
        <div class="kpi kpi--red"><span>Upcoming</span><b>${d.activeAppointments}</b></div>
        <div class="kpi"><span>Cancelled</span><b>${d.cancelledAppointments}</b></div>
        <div class="kpi kpi--ink"><span>Completed visits</span><b>${d.completedVisits}</b></div>
      </div>
      <div class="panels">
        <section class="card"><h2 style="font-size:20px;margin-bottom:18px">Popular services</h2>
          ${d.popularServices.length ? d.popularServices.map(p => `
            <div class="rowbar"><span>${esc(p.name)}</span><b>${p.count}</b><div class="bar"><i data-w="${p.count / maxPop * 100}"></i></div></div>`).join('')
            : '<p class="muted">No bookings yet.</p>'}</section>
        <section class="card card--corner"><h2 style="font-size:20px;margin-bottom:6px">Master workload</h2>
          <p class="muted" style="margin:0 0 16px;font-size:13px">Next 7 days: booked minutes / working minutes</p>
          ${d.masterLoad.length ? d.masterLoad.map(m => `
            <div class="rowbar"><span>${esc(m.name)} <span class="muted">· ${Math.round(m.bookedMinutes / 60 * 10) / 10} of ${Math.round(m.workingMinutes / 60)} h</span></span><b>${m.percent}%</b>
              <div class="bar"><i data-w="${m.percent}"></i></div></div>`).join('')
            : '<p class="muted">No active masters.</p>'}</section>
      </div>
      <section><h2 style="font-size:20px;margin:8px 0 14px">Latest bookings</h2>
        ${d.latestAppointments.length ? `<div class="table-wrap"><table class="table"><thead><tr>
          <th scope="col">Code</th><th scope="col">Client</th><th scope="col">Master / service</th><th scope="col">When</th><th scope="col">Status</th><th scope="col">Created</th></tr></thead>
          <tbody>${d.latestAppointments.map(a => `<tr><td><b>${esc(a.bookingCode)}</b></td><td>${esc(a.username)}</td>
            <td>${esc(a.masterName)}<div class="muted">${esc(a.serviceName)}</div></td><td>${esc(fmtDate(a.date))}, ${a.startTime}</td>
            <td>${statusChip(a)}</td><td class="muted">${esc(fmtDateTime(a.createdAt))}</td></tr>`).join('')}</tbody></table></div>`
          : emptyState({ mark: '0', title: 'No bookings yet', text: 'They’ll appear here as soon as clients start booking.' })}
      </section>`;
    requestAnimationFrame(() => main.querySelectorAll('[data-w]').forEach(i => { i.style.width = `${i.dataset.w}%`; }));
    main.querySelector('[data-refresh]').addEventListener('click', dashboard);
  } catch (e) {
    main.innerHTML = title('Dashboard') + errorState(e.message, dashboard);
  }
}

// =====================================================================
// 02 Записи
// =====================================================================
async function appointments() {
  main.innerHTML = title('Bookings') + '<div data-view></div>';
  let masterOptions = '';
  try {
    const page = await api('/api/admin/masters', { query: { size: 100, sort: 'name', dir: 'asc' } });
    masterOptions = page.content.map(m => `<option value="${m.id}">${esc(m.name)}</option>`).join('');
  } catch { /* the master filter will simply stay empty */ }
  dataTable({
    el: main.querySelector('[data-view]'),
    endpoint: '/api/admin/appointments',
    defaultSort: 'startTime',
    filters: `
      <input class="input" type="search" name="q" placeholder="Booking code, client or email" aria-label="Search">
      <select class="select" name="status" aria-label="Status"><option value="">All statuses</option><option value="CONFIRMED">Confirmed</option><option value="CANCELLED">Cancelled</option></select>
      <select class="select" name="masterId" aria-label="Master"><option value="">All masters</option>${masterOptions}</select>
      <input class="input" type="date" name="from" aria-label="From date">
      <input class="input" type="date" name="to" aria-label="To date">`,
    columns: [
      { label: 'Code', sort: 'bookingCode', render: a => `<b>${esc(a.bookingCode)}</b>` },
      { label: 'Client', render: a => `${esc(a.username)}<div class="muted">${esc(a.userEmail)}</div>` },
      { label: 'Master / service', render: a => `${esc(a.masterName)}<div class="muted">${esc(a.serviceName)}</div>` },
      { label: 'Date & time', sort: 'startTime', render: a => `${esc(fmtDate(a.date))}<div class="muted">${a.startTime}–${a.endTime}</div>` },
      { label: 'Price', sort: 'price', render: a => money(a.price) },
      { label: 'Status', sort: 'status', render: statusChip },
    ],
    rowActions: a => `
      <button class="btn btn--ghost btn--sm" type="button" data-hist="${a.id}">History</button>
      ${a.upcoming ? `<button class="btn btn--ghost-red btn--sm" type="button" data-cancel="${a.id}" data-code="${esc(a.bookingCode)}">Cancel</button>` : ''}`,
    onRendered: (table, rows, reload) => {
      table.querySelectorAll('[data-cancel]').forEach(b => b.addEventListener('click', async () => {
        const ok = await confirmDialog({ title: `Cancel ${b.dataset.code}?`, text: 'The client will see the booking as cancelled; the time will be released.', confirmText: 'Cancel booking' });
        if (!ok) return;
        withLoading(b, async () => {
          try { await api(`/api/admin/appointments/${b.dataset.cancel}/cancel`, { method: 'PATCH' }); toast('Appointment cancelled'); reload(); }
          catch (e) { toast(e.message, 'error'); }
        });
      }));
      table.querySelectorAll('[data-hist]').forEach(b => b.addEventListener('click', () => showHistory(Number(b.dataset.hist))));
    },
  });
}

async function showHistory(id) {
  const m = openModal({ title: 'Booking history', html: '<div class="skeleton" style="height:120px"></div>' });
  try {
    const items = await api(`/api/appointments/${id}/history`);
    const names = { CREATED: 'Created', RESCHEDULED: 'Rescheduled', CANCELLED: 'Cancelled' };
    m.body.innerHTML = `<ul class="timeline">${items.map(h => `<li><div><b>${names[h.action]}</b> · <span class="muted">${esc(fmtDateTime(h.changedAt))} · ${esc(h.changedBy || '—')}</span>
      <div>${h.oldStart ? `was: ${esc(fmtDateTime(h.oldStart))}` : ''}${h.newStart ? ` → now: <b>${esc(fmtDateTime(h.newStart))}</b>` : ''}${h.comment ? ` · ${esc(h.comment)}` : ''}</div></div></li>`).join('')}</ul>`;
  } catch (e) {
    m.body.innerHTML = `<p>${esc(e.message)}</p>`;
  }
}

// =====================================================================
// 03 Мастера
// =====================================================================
function masters() {
  main.innerHTML = title('Masters', '<button class="btn btn--red" type="button" data-new>+ Add master</button>') + '<div data-view></div>';
  const view = dataTable({
    el: main.querySelector('[data-view]'),
    endpoint: '/api/admin/masters',
    defaultSort: 'name', defaultDir: 'asc',
    filters: `
      <input class="input" type="search" name="q" placeholder="Name or specialty" aria-label="Search">
      <select class="select" name="active" aria-label="Status"><option value="">All</option><option value="true">Active</option><option value="false">Disabled</option></select>`,
    columns: [
      { label: 'Master', sort: 'name', render: m => `<div style="display:flex;gap:12px;align-items:center">${avatar(m)}<div><b>${esc(m.name)}</b><div class="muted">${esc(m.specialization)}</div></div></div>` },
      { label: 'Rating', sort: 'rating', render: m => `<b>${Number(m.rating).toFixed(1)}</b>` },
      { label: 'Services', render: m => m.services.map(s => esc(s.name)).join(', ') || '—' },
      { label: 'Working days', render: m => m.workDays.length ? m.workDays.map(d => DAY_FULL[d].slice(0, 2)).join(' ') : '<span class="muted">no schedule</span>' },
      { label: 'Status', render: m => activeChip(m.active) },
    ],
    rowActions: m => `
      <button class="btn btn--ghost btn--sm" type="button" data-edit="${m.id}">Edit</button>
      <button class="btn btn--ghost btn--sm" type="button" data-sched="${m.id}">Schedule</button>
      <button class="btn ${m.active ? 'btn--ghost-red' : ''} btn--sm" type="button" data-toggle="${m.id}" data-active="${m.active}" data-name="${esc(m.name)}">${m.active ? 'Deactivate' : 'Activate'}</button>`,
    onRendered: (table, rows, reload) => {
      table.querySelectorAll('[data-edit]').forEach(b => b.addEventListener('click', () => masterForm(rows.find(r => r.id === Number(b.dataset.edit)), reload)));
      table.querySelectorAll('[data-sched]').forEach(b => b.addEventListener('click', () => open('schedule', Number(b.dataset.sched))));
      table.querySelectorAll('[data-toggle]').forEach(b => b.addEventListener('click', async () => {
        const turnOn = b.dataset.active !== 'true';
        if (!turnOn) {
          const ok = await confirmDialog({ title: `Deactivate ${b.dataset.name}?`, text: 'The master will disappear from booking. Existing appointments are kept.', confirmText: 'Deactivate' });
          if (!ok) return;
        }
        withLoading(b, async () => {
          try { await api(`/api/admin/masters/${b.dataset.toggle}/active`, { method: 'PATCH', body: { active: turnOn } }); toast(turnOn ? 'Master activated' : 'Master deactivated'); reload(); }
          catch (e) { toast(e.message, 'error'); }
        });
      }));
    },
  });
  main.querySelector('[data-new]').addEventListener('click', () => masterForm(null, view.reload));
}

async function masterForm(master, reload) {
  let allServices = [];
  try {
    allServices = (await api('/api/admin/services', { query: { size: 100, sort: 'name', dir: 'asc' } })).content;
  } catch (e) { toast(e.message, 'error'); return; }
  const selected = new Set(master?.services.map(s => s.id) || []);
  const m = openModal({
    title: master ? 'Edit master' : 'New master',
    wide: true,
    html: `
      <form class="form" novalidate>
        <div class="form-row">
          <div class="field"><label for="m-name">Name *</label><input class="input" id="m-name" name="name" value="${esc(master?.name || '')}"><div class="field-error" data-error-for="name"></div></div>
          <div class="field"><label for="m-spec">Specialty *</label><input class="input" id="m-spec" name="specialization" value="${esc(master?.specialization || '')}"><div class="field-error" data-error-for="specialization"></div></div>
        </div>
        <div class="form-row">
          <div class="field"><label for="m-photo">Photo URL</label><input class="input" id="m-photo" name="photoUrl" placeholder="https://..." value="${esc(master?.photoUrl || '')}"><div class="field-error" data-error-for="photoUrl"></div></div>
          <div class="field"><label for="m-rating">Rating (0–5)</label><input class="input" id="m-rating" name="rating" type="number" min="0" max="5" step="0.1" value="${master ? Number(master.rating).toFixed(1) : '5.0'}"><div class="field-error" data-error-for="rating"></div></div>
        </div>
        <div class="field"><label for="m-desc">Description</label><textarea class="textarea" id="m-desc" name="description">${esc(master?.description || '')}</textarea></div>
        <fieldset class="field" style="border:0;padding:0;margin:0"><legend style="font-weight:600;font-size:14px;margin-bottom:8px">Master’s services *</legend>
          <div class="chips">${allServices.map(s => `<label class="check" style="border:1.5px solid var(--ink);border-radius: 0;padding:0 14px">
            <input type="checkbox" name="svc" value="${s.id}" ${selected.has(s.id) ? 'checked' : ''}> ${esc(s.name)}${s.active ? '' : ' (off)'}</label>`).join('')}</div>
          <div class="field-error" data-error-for="serviceIds"></div></fieldset>
        <label class="check"><input type="checkbox" name="active" ${master?.active === false ? '' : 'checked'}> Active (available for booking)</label>
        <div class="modal__actions"><button class="btn btn--ghost" type="button" data-close>Back</button><button class="btn btn--red" type="submit">Save</button></div>
      </form>`,
  });
  const form = m.body.querySelector('form');
  m.body.querySelector('[data-close]').addEventListener('click', m.close);
  form.addEventListener('submit', e => {
    e.preventDefault();
    const data = validate(form, {
      name: [rules.required('Enter a name')],
      specialization: [rules.required('Enter a specialty')],
      rating: [[v => v === '' || (Number(v) >= 0 && Number(v) <= 5), 'From 0 to 5']],
      photoUrl: [[v => v === '' || /^(https?:\/\/|\/)/.test(v), 'The URL must start with http(s):// or /']],
    });
    if (!data) return;
    const serviceIds = [...form.querySelectorAll('[name="svc"]:checked')].map(c => Number(c.value));
    if (!serviceIds.length) { form.querySelector('[data-error-for="serviceIds"]').textContent = 'Choose at least one service'; return; }
    const body = { name: data.name, specialization: data.specialization, photoUrl: data.photoUrl, description: data.description,
      rating: data.rating === '' ? null : Number(data.rating), active: form.active.checked, serviceIds };
    withLoading(e.submitter || form.querySelector('[type=submit]'), async () => {
      try {
        const saved = await api(master ? `/api/admin/masters/${master.id}` : '/api/admin/masters', { method: master ? 'PUT' : 'POST', body });
        m.close();
        toast(master ? 'Master saved' : 'Master added. Now set their schedule.');
        if (!master) open('schedule', saved.id); else reload();
      } catch (err) { showError(err, form); }
    });
  });
}

// =====================================================================
// 04 Расписание
// =====================================================================
async function schedule(masterId) {
  main.innerHTML = title('Schedule') + skeletonCards(1, 300);
  let list;
  try {
    list = (await api('/api/admin/masters', { query: { size: 100, sort: 'name', dir: 'asc' } })).content;
  } catch (e) { main.innerHTML = title('Schedule') + errorState(e.message, () => schedule(masterId)); return; }
  if (!list.length) {
    main.innerHTML = title('Schedule') + emptyState({ mark: '∅', title: 'No masters', text: 'Add a master first.' });
    return;
  }
  const current = list.find(m => m.id === masterId) || list[0];
  const byDay = Object.fromEntries(current.schedule.map(d => [d.dayOfWeek, d]));
  main.innerHTML = title('Schedule') + `
    <div class="toolbar"><select class="select" id="sched-master" aria-label="Master">${list.map(m => `<option value="${m.id}" ${m.id === current.id ? 'selected' : ''}>${esc(m.name)}${m.active ? '' : ' (off)'}</option>`).join('')}</select></div>
    <form class="card form" id="sched-form" novalidate>
      <p class="muted" style="margin:0">Tick the working days; unticked days are days off. The break is optional. Existing bookings are not changed.</p>
      <div class="week" role="group" aria-label="Weekly schedule">${DAY_ORDER.map(day => {
        const d = byDay[day];
        return `<div class="week__row ${d ? '' : 'is-off'}" data-day="${day}">
          <label class="check"><input type="checkbox" data-on ${d ? 'checked' : ''}> ${DAY_FULL[day]}</label>
          <label class="field"><span class="muted" style="font-size:12px">Start</span><input class="input" type="time" data-f="workStart" value="${hhmm(d?.workStart) || '09:00'}"></label>
          <label class="field"><span class="muted" style="font-size:12px">End</span><input class="input" type="time" data-f="workEnd" value="${hhmm(d?.workEnd) || '18:00'}"></label>
          <label class="field"><span class="muted" style="font-size:12px">Break from</span><input class="input" type="time" data-f="breakStart" value="${hhmm(d?.breakStart)}"></label>
          <label class="field"><span class="muted" style="font-size:12px">Break until</span><input class="input" type="time" data-f="breakEnd" value="${hhmm(d?.breakEnd)}"></label>
        </div>`; }).join('')}</div>
      <div class="field-error" id="sched-error" role="alert"></div>
      <div class="modal__actions"><button class="btn btn--red" type="submit">Save schedule</button></div>
    </form>`;
  main.querySelector('#sched-master').addEventListener('change', e => open('schedule', Number(e.target.value)));
  main.querySelectorAll('[data-on]').forEach(c => c.addEventListener('change', () => c.closest('.week__row').classList.toggle('is-off', !c.checked)));
  const form = main.querySelector('#sched-form');
  form.addEventListener('submit', e => {
    e.preventDefault();
    const err = main.querySelector('#sched-error');
    err.textContent = '';
    const days = [];
    for (const row of form.querySelectorAll('.week__row')) {
      if (!row.querySelector('[data-on]').checked) continue;
      const v = f => row.querySelector(`[data-f="${f}"]`).value || null;
      const d = { dayOfWeek: row.dataset.day, workStart: v('workStart'), workEnd: v('workEnd'), breakStart: v('breakStart'), breakEnd: v('breakEnd') };
      const name = DAY_FULL[d.dayOfWeek];
      if (!d.workStart || !d.workEnd || d.workStart >= d.workEnd) { err.textContent = `${name}: start must be earlier than end`; return; }
      if (Boolean(d.breakStart) !== Boolean(d.breakEnd)) { err.textContent = `${name}: set both break start and end`; return; }
      if (d.breakStart && (d.breakStart >= d.breakEnd || d.breakStart < d.workStart || d.breakEnd > d.workEnd)) { err.textContent = `${name}: the break must be within working hours`; return; }
      days.push(d);
    }
    withLoading(e.submitter || form.querySelector('[type=submit]'), async () => {
      try {
        await api(`/api/admin/masters/${current.id}/schedule`, { method: 'PUT', body: { days } });
        toast(`Schedule for ${current.name} saved`);
        schedule(current.id);
      } catch (ex) { err.textContent = ex.message; toast(ex.message, 'error'); }
    });
  });
}

// =====================================================================
// 05 Услуги
// =====================================================================
function services() {
  main.innerHTML = title('Services', '<button class="btn btn--red" type="button" data-new>+ New service</button>') + '<div data-view></div>';
  const view = dataTable({
    el: main.querySelector('[data-view]'),
    endpoint: '/api/admin/services',
    defaultSort: 'name', defaultDir: 'asc',
    filters: `
      <input class="input" type="search" name="q" placeholder="Name or description" aria-label="Search">
      <input class="input" name="category" placeholder="Category" aria-label="Category">
      <select class="select" name="active" aria-label="Status"><option value="">All</option><option value="true">Active</option><option value="false">Disabled</option></select>`,
    columns: [
      { label: 'Service', sort: 'name', render: s => `<b>${esc(s.name)}</b><div class="muted">${esc(s.description || '')}</div>` },
      { label: 'Category', sort: 'category', render: s => `<span class="chip">${esc(s.category)}</span>` },
      { label: 'Duration', sort: 'durationMinutes', render: s => `${s.durationMinutes} min` },
      { label: 'Price', sort: 'price', render: s => `<b>${money(s.price)}</b>` },
      { label: 'Status', render: s => activeChip(s.active) },
    ],
    rowActions: s => `
      <button class="btn btn--ghost btn--sm" type="button" data-edit="${s.id}">Edit</button>
      ${s.active ? `<button class="btn btn--ghost-red btn--sm" type="button" data-del="${s.id}" data-name="${esc(s.name)}">Delete</button>`
        : `<button class="btn btn--sm" type="button" data-on="${s.id}">Enable</button>`}`,
    onRendered: (table, rows, reload) => {
      table.querySelectorAll('[data-edit]').forEach(b => b.addEventListener('click', () => serviceForm(rows.find(r => r.id === Number(b.dataset.edit)), reload)));
      table.querySelectorAll('[data-del]').forEach(b => b.addEventListener('click', async () => {
        const ok = await confirmDialog({ title: `Delete “${b.dataset.name}”?`, text: 'The service will be hidden from clients (soft delete). Past bookings are kept and you can enable it again later.', confirmText: 'Delete' });
        if (!ok) return;
        withLoading(b, async () => {
          try { await api(`/api/services/${b.dataset.del}`, { method: 'DELETE' }); toast('Service hidden'); reload(); }
          catch (e) { toast(e.message, 'error'); }
        });
      }));
      table.querySelectorAll('[data-on]').forEach(b => b.addEventListener('click', () => withLoading(b, async () => {
        try { await api(`/api/services/${b.dataset.on}/active`, { method: 'PATCH', body: { active: true } }); toast('Service enabled'); reload(); }
        catch (e) { toast(e.message, 'error'); }
      })));
    },
  });
  main.querySelector('[data-new]').addEventListener('click', () => serviceForm(null, view.reload));
}

function serviceForm(s, reload) {
  const m = openModal({
    title: s ? 'Edit service' : 'New service',
    html: `
      <form class="form" novalidate>
        <div class="field"><label for="s-name">Name *</label><input class="input" id="s-name" name="name" value="${esc(s?.name || '')}"><div class="field-error" data-error-for="name"></div></div>
        <div class="form-row">
          <div class="field"><label for="s-cat">Category *</label><input class="input" id="s-cat" name="category" value="${esc(s?.category || '')}"><div class="field-error" data-error-for="category"></div></div>
          <div class="field"><label for="s-dur">Duration, min *</label><input class="input" id="s-dur" name="durationMinutes" type="number" min="15" max="480" step="5" value="${s?.durationMinutes ?? 60}"><div class="field-error" data-error-for="durationMinutes"></div></div>
          <div class="field"><label for="s-price">Price, ₸ *</label><input class="input" id="s-price" name="price" type="number" min="0" step="0.01" value="${s?.price ?? ''}"><div class="field-error" data-error-for="price"></div></div>
        </div>
        <div class="field"><label for="s-desc">Description</label><textarea class="textarea" id="s-desc" name="description">${esc(s?.description || '')}</textarea></div>
        <label class="check"><input type="checkbox" name="active" ${s?.active === false ? '' : 'checked'}> Active (visible to clients)</label>
        <div class="modal__actions"><button class="btn btn--ghost" type="button" data-close>Back</button><button class="btn btn--red" type="submit">Save</button></div>
      </form>`,
  });
  const form = m.body.querySelector('form');
  m.body.querySelector('[data-close]').addEventListener('click', m.close);
  form.addEventListener('submit', e => {
    e.preventDefault();
    const data = validate(form, {
      name: [rules.required('Enter a name'), rules.max(100, 'Max 100 characters')],
      category: [rules.required('Enter a category'), rules.max(60, 'Max 60 characters')],
      durationMinutes: [[v => Number(v) >= 15 && Number(v) <= 480, '15 to 480 minutes']],
      price: [[v => v !== '' && Number(v) >= 0, 'Enter a price (0 or more)']],
    });
    if (!data) return;
    const body = { name: data.name, category: data.category, description: data.description,
      durationMinutes: Number(data.durationMinutes), price: Number(data.price), active: form.active.checked };
    withLoading(e.submitter || form.querySelector('[type=submit]'), async () => {
      try {
        await api(s ? `/api/services/${s.id}` : '/api/services', { method: s ? 'PUT' : 'POST', body });
        m.close();
        toast(s ? 'Service saved' : 'Service created');
        reload();
      } catch (err) { showError(err, form); }
    });
  });
}

// =====================================================================
// 06 Пользователи
// =====================================================================
function users() {
  main.innerHTML = title('Users') + '<div data-view></div>';
  dataTable({
    el: main.querySelector('[data-view]'),
    endpoint: '/api/admin/users',
    defaultSort: 'createdAt',
    filters: `
      <input class="input" type="search" name="q" placeholder="Name, username or email" aria-label="Search">
      <select class="select" name="role" aria-label="Role"><option value="">All roles</option><option value="USER">USER</option><option value="ADMIN">ADMIN</option></select>
      <select class="select" name="enabled" aria-label="Status"><option value="">All</option><option value="true">Active</option><option value="false">Blocked</option></select>`,
    columns: [
      { label: 'User', sort: 'username', render: u => `<div style="display:flex;gap:12px;align-items:center"><span class="avatar" style="width:44px;height:44px;font-size:14px" aria-hidden="true">${esc(initials(u.fullName || u.username))}</span><div><b>${esc(u.username)}</b><div class="muted">${esc(u.fullName || '')}</div></div></div>` },
      { label: 'Email', sort: 'email', render: u => `${esc(u.email)}<div class="muted">${esc(u.phone || '')}</div>` },
      { label: 'Role', sort: 'role', render: u => `<span class="chip ${u.role === 'ADMIN' ? 'chip--red' : ''}">${u.role}</span>` },
      { label: 'Status', render: u => u.enabled ? '<span class="chip chip--solid">active</span>' : '<span class="chip chip--grey">blocked</span>' },
      { label: 'Registered', sort: 'createdAt', render: u => `<span class="muted">${esc(fmtDateTime(u.createdAt))}</span>` },
    ],
    rowActions: u => u.id === auth.user?.id ? '<span class="muted">that’s you</span>' : `
      <button class="btn btn--ghost btn--sm" type="button" data-role="${u.id}" data-to="${u.role === 'ADMIN' ? 'USER' : 'ADMIN'}" data-name="${esc(u.username)}">${u.role === 'ADMIN' ? 'Make USER' : 'Make ADMIN'}</button>
      <button class="btn ${u.enabled ? 'btn--ghost-red' : ''} btn--sm" type="button" data-enable="${u.id}" data-to="${!u.enabled}" data-name="${esc(u.username)}">${u.enabled ? 'Block' : 'Unblock'}</button>`,
    onRendered: (table, rows, reload) => {
      table.querySelectorAll('[data-role]').forEach(b => b.addEventListener('click', async () => {
        const ok = await confirmDialog({ title: `Make ${b.dataset.name} ${b.dataset.to}?`, text: b.dataset.to === 'ADMIN' ? 'The user will get full access to the admin panel.' : 'The user will lose access to the admin panel.', confirmText: 'Change role' });
        if (!ok) return;
        withLoading(b, async () => {
          try { await api(`/api/admin/users/${b.dataset.role}/role`, { method: 'PATCH', body: { role: b.dataset.to } }); toast('Role changed'); reload(); }
          catch (e) { toast(e.message, 'error'); }
        });
      }));
      table.querySelectorAll('[data-enable]').forEach(b => b.addEventListener('click', async () => {
        const enable = b.dataset.to === 'true';
        if (!enable) {
          const ok = await confirmDialog({ title: `Block ${b.dataset.name}?`, text: 'The user won’t be able to sign in; their current token stops working.', confirmText: 'Block' });
          if (!ok) return;
        }
        withLoading(b, async () => {
          try { await api(`/api/admin/users/${b.dataset.enable}/enabled`, { method: 'PATCH', body: { active: enable } }); toast(enable ? 'User unblocked' : 'User blocked'); reload(); }
          catch (e) { toast(e.message, 'error'); }
        });
      }));
    },
  });
}
