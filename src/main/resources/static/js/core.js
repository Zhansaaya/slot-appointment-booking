// =====================================================================
// core.js — общий код всех страниц:
// запросы к API с JWT, хранение сессии, навигация, toast, подтверждения,
// форматирование, skeleton, empty state, анимации появления.
// =====================================================================

/** Контакты салона для подвала сайта. Замените на свои. */
export const SITE = {
  phone: '+7 700 000 00 00',
  email: 'hello@slot.example',
  address: 'Salon address — set it in js/core.js',
  hours: 'Daily, by our masters’ schedules',
};

const TOKEN_KEY = 'slot.token';
const USER_KEY = 'slot.user';

// ---------------------------- Сессия ----------------------------

export const auth = {
  get token() { return localStorage.getItem(TOKEN_KEY); },
  get user() {
    try { return JSON.parse(localStorage.getItem(USER_KEY)); } catch { return null; }
  },
  get isLoggedIn() { return Boolean(this.token); },
  get isAdmin() { return this.user?.role === 'ADMIN'; },
  save(authResponse) {
    localStorage.setItem(TOKEN_KEY, authResponse.token);
    localStorage.setItem(USER_KEY, JSON.stringify(authResponse.user));
  },
  updateUser(user) { localStorage.setItem(USER_KEY, JSON.stringify(user)); },
  clear() { localStorage.removeItem(TOKEN_KEY); localStorage.removeItem(USER_KEY); },
};

/** Ошибка API с HTTP-статусом и ошибками полей из ErrorResponse. */
export class ApiError extends Error {
  constructor(status, message, fieldErrors) {
    super(message);
    this.status = status;
    this.fieldErrors = fieldErrors || {};
  }
}

/**
 * fetch-обёртка: добавляет Authorization: Bearer <token>, отправляет/читает JSON,
 * превращает ответы 4xx/5xx в ApiError с сообщением сервера.
 * При 401 на защищённом запросе сессия истекла -> выходим и ведём на вход.
 */
export async function api(path, { method = 'GET', body, query } = {}) {
  const url = new URL(path, window.location.origin);
  if (query) {
    Object.entries(query).forEach(([k, v]) => {
      if (v !== undefined && v !== null && v !== '') url.searchParams.set(k, v);
    });
  }
  const headers = { Accept: 'application/json' };
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  if (auth.token) headers.Authorization = `Bearer ${auth.token}`;

  let response;
  try {
    response = await fetch(url, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) });
  } catch {
    throw new ApiError(0, 'No connection to the server. Check your internet and try again.');
  }
  if (response.status === 204) return null;
  const data = await response.json().catch(() => null);
  if (!response.ok) {
    if (response.status === 401 && auth.token && !path.startsWith('/api/auth')) {
      auth.clear();
      toast('Your session has expired. Please sign in again.', 'error');
      setTimeout(() => goToLogin(), 900);
    }
    throw new ApiError(response.status, data?.message || `Error ${response.status}`, data?.fieldErrors);
  }
  return data;
}

export function goToLogin() {
  const next = encodeURIComponent(location.pathname + location.search);
  location.href = `/login.html?next=${next}`;
}

/** Страница только для вошедших (и, при необходимости, только для ADMIN). */
export function requireAuth({ admin = false } = {}) {
  if (!auth.isLoggedIn) { goToLogin(); return false; }
  if (admin && !auth.isAdmin) { location.href = '/account.html'; return false; }
  return true;
}

// ---------------------------- Навигация ----------------------------

export function renderNav(active) {
  const nav = document.querySelector('[data-nav]');
  if (!nav) return;
  const links = [
    { href: '/', key: 'home', label: 'Home' },
    { href: '/booking.html', key: 'booking', label: 'Book now' },
  ];
  if (auth.isLoggedIn) links.push({ href: '/account.html', key: 'account', label: 'My account' });
  if (auth.isAdmin) links.push({ href: '/admin.html', key: 'admin', label: 'Admin' });

  nav.innerHTML = `
    <div class="container nav__inner">
      <a class="logo" href="/" aria-label="Slot. — home">Slot<span>.</span></a>
      <button class="nav__burger" type="button" aria-label="Open menu" aria-expanded="false"><span></span></button>
      <div class="nav__links" id="nav-links">
        ${links.map(l => `<a class="nav__link ${l.key === active ? 'is-active' : ''}" href="${l.href}">${l.label}</a>`).join('')}
        ${auth.isLoggedIn
          ? `<button class="btn btn--ghost btn--sm" type="button" data-logout>Sign out</button>`
          : `<a class="btn btn--red btn--sm" href="/login.html">Sign in</a>`}
      </div>
    </div>`;
  const burger = nav.querySelector('.nav__burger');
  burger.addEventListener('click', () => {
    const open = nav.classList.toggle('is-open');
    burger.setAttribute('aria-expanded', String(open));
    burger.setAttribute('aria-label', open ? 'Close menu' : 'Open menu');
  });
  nav.querySelector('[data-logout]')?.addEventListener('click', () => {
    auth.clear();
    toast('You have signed out', 'info');
    setTimeout(() => { location.href = '/'; }, 400);
  });
}

export function renderFooter() {
  const footer = document.querySelector('[data-footer]');
  if (!footer) return;
  footer.innerHTML = `
    <div class="container">
      <p class="footer__big" aria-hidden="true">Slot<span>.</span></p>
      <div class="footer__grid">
        <div><div class="eyebrow">Phone</div><p><a href="tel:${SITE.phone.replace(/[^+\d]/g, '')}">${esc(SITE.phone)}</a></p></div>
        <div><div class="eyebrow">Email</div><p><a href="mailto:${esc(SITE.email)}">${esc(SITE.email)}</a></p></div>
        <div><div class="eyebrow">Address</div><p>${esc(SITE.address)}</p></div>
        <div><div class="eyebrow">Hours</div><p>${esc(SITE.hours)}</p></div>
      </div>
      <div class="footer__bottom">
        <span>© ${new Date().getFullYear()} Slot. Booking without overlaps.</span>
        <span><a href="/booking.html">Book now</a> · <a href="/swagger-ui.html">API</a></span>
      </div>
    </div>`;
}

// ---------------------------- Toast ----------------------------

export function toast(message, type = 'success', timeout = 4200) {
  let box = document.querySelector('.toasts');
  if (!box) {
    box = document.createElement('div');
    box.className = 'toasts';
    box.setAttribute('role', 'status');
    box.setAttribute('aria-live', 'polite');
    document.body.append(box);
  }
  const el = document.createElement('div');
  el.className = `toast toast--${type}`;
  el.textContent = message;
  box.append(el);
  setTimeout(() => { el.classList.add('is-out'); setTimeout(() => el.remove(), 260); }, timeout);
}

/** Показать ошибку API: тост + подсветка полей формы, если сервер вернул fieldErrors. */
export function showError(error, form) {
  toast(error?.message || 'Something went wrong', 'error');
  if (form && error?.fieldErrors) {
    Object.entries(error.fieldErrors).forEach(([name, msg]) => setFieldError(form, name, msg));
  }
}

// ---------------------------- Модальные окна ----------------------------

/** Подтверждение опасного действия. Возвращает Promise<boolean>. */
export function confirmDialog({ title, text, confirmText = 'Confirm', danger = true }) {
  return new Promise(resolve => {
    const dlg = document.createElement('dialog');
    dlg.className = 'modal';
    dlg.innerHTML = `
      <div class="modal__box">
        <div class="modal__head"><h2 class="modal__title">${esc(title)}</h2></div>
        <p style="margin:0">${esc(text)}</p>
        <div class="modal__actions">
          <button class="btn btn--ghost" type="button" data-no>Back</button>
          <button class="btn ${danger ? 'btn--red' : ''}" type="button" data-yes>${esc(confirmText)}</button>
        </div>
      </div>`;
    document.body.append(dlg);
    const done = value => { dlg.close(); dlg.remove(); resolve(value); };
    dlg.querySelector('[data-no]').addEventListener('click', () => done(false));
    dlg.querySelector('[data-yes]').addEventListener('click', () => done(true));
    dlg.addEventListener('cancel', e => { e.preventDefault(); done(false); });
    dlg.showModal();
    dlg.querySelector('[data-no]').focus();
  });
}

/** Модальное окно с произвольным содержимым. Возвращает { dialog, body, close }. */
export function openModal({ title, html, wide = false, onClose }) {
  const dlg = document.createElement('dialog');
  dlg.className = `modal ${wide ? 'modal--wide' : ''}`;
  dlg.innerHTML = `
    <div class="modal__box">
      <div class="modal__head">
        <h2 class="modal__title">${esc(title)}</h2>
        <button class="modal__close" type="button" aria-label="Close">×</button>
      </div>
      <div data-body>${html}</div>
    </div>`;
  document.body.append(dlg);
  const close = () => { if (dlg.open) dlg.close(); dlg.remove(); onClose?.(); };
  dlg.querySelector('.modal__close').addEventListener('click', close);
  dlg.addEventListener('cancel', e => { e.preventDefault(); close(); });
  dlg.showModal();
  return { dialog: dlg, body: dlg.querySelector('[data-body]'), close };
}

// ---------------------------- Формы ----------------------------

export function setFieldError(form, name, message) {
  const input = form.querySelector(`[name="${name}"]`);
  const holder = form.querySelector(`[data-error-for="${name}"]`);
  if (input) { input.classList.add('is-invalid'); input.setAttribute('aria-invalid', 'true'); }
  if (holder) holder.textContent = message;
}

export function clearErrors(form) {
  form.querySelectorAll('.is-invalid').forEach(el => { el.classList.remove('is-invalid'); el.removeAttribute('aria-invalid'); });
  form.querySelectorAll('[data-error-for]').forEach(el => { el.textContent = ''; });
}

/**
 * Простая проверка формы на клиенте (сервер всё равно проверит ещё раз — доверять клиенту нельзя).
 * rules: { field: [ [проверка(value, data) -> bool, 'сообщение'], ... ] }
 */
export function validate(form, rules) {
  clearErrors(form);
  const data = Object.fromEntries(new FormData(form).entries());
  let ok = true;
  for (const [name, checks] of Object.entries(rules)) {
    for (const [test, message] of checks) {
      if (!test((data[name] ?? '').toString().trim(), data)) {
        setFieldError(form, name, message);
        ok = false;
        break;
      }
    }
  }
  if (!ok) form.querySelector('.is-invalid')?.focus();
  return ok ? data : null;
}

export const rules = {
  required: msg => [v => v.length > 0, msg],
  min: (n, msg) => [v => v.length >= n, msg],
  max: (n, msg) => [v => v.length <= n, msg],
  email: [v => /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(v), 'Invalid email'],
  phone: [v => v === '' || /^[+0-9 ()-]{6,30}$/.test(v), 'Invalid phone number'],
};

/** Защита от повторного нажатия: кнопка блокируется, пока выполняется action. */
export async function withLoading(button, action) {
  if (!button || button.dataset.busy === '1') return undefined;
  button.dataset.busy = '1';
  button.classList.add('is-loading');
  button.disabled = true;
  try {
    return await action();
  } finally {
    button.dataset.busy = '';
    button.classList.remove('is-loading');
    button.disabled = false;
  }
}

// ---------------------------- Форматирование ----------------------------

export function esc(value) {
  return String(value ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
}

const priceFmt = new Intl.NumberFormat('en-US', { maximumFractionDigits: 2 });
export const money = v => `${priceFmt.format(Number(v))} ₸`;

export const DAY_NAMES = { MONDAY: 'Mon', TUESDAY: 'Tue', WEDNESDAY: 'Wed', THURSDAY: 'Thu', FRIDAY: 'Fri', SATURDAY: 'Sat', SUNDAY: 'Sun' };
export const DAY_FULL = { MONDAY: 'Monday', TUESDAY: 'Tuesday', WEDNESDAY: 'Wednesday', THURSDAY: 'Thursday', FRIDAY: 'Friday', SATURDAY: 'Saturday', SUNDAY: 'Sunday' };
export const DAY_ORDER = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'];

/** "2026-12-21" -> Date в локальной полуночи (без сдвига часового пояса). */
export function parseDate(iso) {
  const [y, m, d] = iso.split('-').map(Number);
  return new Date(y, m - 1, d);
}
export function isoDate(date) {
  const p = n => String(n).padStart(2, '0');
  return `${date.getFullYear()}-${p(date.getMonth() + 1)}-${p(date.getDate())}`;
}
export const fmtDate = iso => parseDate(iso).toLocaleDateString('en-US', { day: 'numeric', month: 'long', weekday: 'short' });
export const fmtDateShort = iso => parseDate(iso).toLocaleDateString('en-US', { day: 'numeric', month: 'short' });
export const fmtDateTime = iso => iso ? new Date(iso).toLocaleString('en-US', { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' }) : '—';
/** Время из API бывает "10:30" или "10:30:00" — показываем HH:mm. */
export const hhmm = t => (t || '').slice(0, 5);
export const plural = (n, one, few, many) => {
  const m10 = n % 10, m100 = n % 100;
  if (m10 === 1 && m100 !== 11) return one;
  if (m10 >= 2 && m10 <= 4 && (m100 < 12 || m100 > 14)) return few;
  return many;
};

export function initials(name) {
  return (name || '?').split(/\s+/).filter(Boolean).slice(0, 2).map(s => s[0].toUpperCase()).join('');
}

export function avatar(master, size = '') {
  const cls = `avatar ${size}`;
  if (master.photoUrl) {
    return `<span class="${cls}"><img src="${esc(master.photoUrl)}" alt="" loading="lazy" onerror="this.parentElement.textContent='${esc(initials(master.name))}'"></span>`;
  }
  return `<span class="${cls}" aria-hidden="true">${esc(initials(master.name))}</span>`;
}

export const STAR = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 2l2.9 6.6 7.1.6-5.4 4.7 1.6 7-6.2-3.7-6.2 3.7 1.6-7L2 9.2l7.1-.6z"/></svg>';

// ---------------------------- Состояния загрузки и пустые состояния ----------------------------

export function skeletonCards(count = 3, height = 180) {
  return Array.from({ length: count }, () => `<div class="skeleton skeleton-card" style="height:${height}px"></div>`).join('');
}

export function emptyState({ mark = '0', title, text, action }) {
  return `<div class="empty">
    <div class="empty__mark" aria-hidden="true">${esc(mark)}</div>
    <div class="empty__title">${esc(title)}</div>
    ${text ? `<p>${esc(text)}</p>` : ''}
    ${action ? `<a class="btn btn--red" href="${esc(action.href)}">${esc(action.label)}</a>` : ''}
  </div>`;
}

export function errorState(message, retry) {
  const id = `retry-${Math.random().toString(36).slice(2)}`;
  setTimeout(() => document.getElementById(id)?.addEventListener('click', retry), 0);
  return `<div class="empty">
    <div class="empty__mark" aria-hidden="true">!</div>
    <div class="empty__title">Couldn’t load</div>
    <p>${esc(message)}</p>
    ${retry ? `<button class="btn" type="button" id="${id}">Try again</button>` : ''}
  </div>`;
}

// ---------------------------- Анимации ----------------------------

/** Плавное появление элементов .reveal при прокрутке. */
export function observeReveal(root = document) {
  const items = root.querySelectorAll('.reveal:not(.is-in)');
  if (!('IntersectionObserver' in window)) { items.forEach(i => i.classList.add('is-in')); return; }
  const io = new IntersectionObserver(entries => {
    entries.forEach(e => { if (e.isIntersecting) { e.target.classList.add('is-in'); io.unobserve(e.target); } });
  }, { threshold: 0.12 });
  items.forEach(i => io.observe(i));
}

/** Счётчик от 0 до значения (уважает настройку "уменьшить движение"). */
export function countUp(el, value) {
  const reduce = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  if (reduce || value < 2) { el.textContent = value; return; }
  const start = performance.now(), dur = 1100;
  const step = now => {
    const t = Math.min(1, (now - start) / dur);
    el.textContent = Math.round(value * (1 - Math.pow(1 - t, 3)));
    if (t < 1) requestAnimationFrame(step);
  };
  requestAnimationFrame(step);
}

// ---------------------------- Вступительная анимация ----------------------------

/**
 * Лента выходит из левого края к центру и завязывается бантом, затем экран плавно открывается.
 * Показывается один раз за сессию браузера; клик или Esc пропускают её.
 * Если в системе включено "уменьшить движение" — не показывается вовсе.
 */
export function playIntro() {
  try {
    if (sessionStorage.getItem('slot.intro') || window.matchMedia('(prefers-reduced-motion: reduce)').matches) return;
    sessionStorage.setItem('slot.intro', '1');
  } catch { return; }

  const el = document.createElement('div');
  el.className = 'intro';
  el.setAttribute('aria-hidden', 'true');
  el.innerHTML = `
    <div class="intro__ribbon"></div>
    <svg class="intro__bow" viewBox="0 0 260 160" xmlns="http://www.w3.org/2000/svg">
      <defs>
        <linearGradient id="bowRed" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stop-color="#9A1A30"/><stop offset=".55" stop-color="#7A0F22"/><stop offset="1" stop-color="#480814"/>
        </linearGradient>
        <linearGradient id="bowGold" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0" stop-color="#8A6420"/><stop offset=".3" stop-color="#FFF4C8"/><stop offset=".55" stop-color="#C9A04A"/><stop offset=".8" stop-color="#F3D98A"/><stop offset="1" stop-color="#8A6420"/>
        </linearGradient>
      </defs>
      <g class="tail-l"><path d="M124 86 L86 176 L100 167 L110 184 L138 92 Z" fill="url(#bowRed)" stroke="url(#bowGold)" stroke-width="2.2" stroke-linejoin="round"/></g>
      <g class="tail-r"><path d="M136 86 L174 176 L160 167 L150 184 L122 92 Z" fill="url(#bowRed)" stroke="url(#bowGold)" stroke-width="2.2" stroke-linejoin="round"/></g>
      <g class="loop-l">
        <path d="M130 80 C108 38 48 18 30 46 C14 72 62 106 130 80 Z" fill="url(#bowRed)" stroke="url(#bowGold)" stroke-width="2.4" stroke-linejoin="round"/>
        <path d="M128 78 C104 60 70 50 52 58" fill="none" stroke="#3E0711" stroke-width="1.4" stroke-linecap="round" opacity=".7"/>
      </g>
      <g class="loop-r">
        <path d="M130 80 C152 38 212 18 230 46 C246 72 198 106 130 80 Z" fill="url(#bowRed)" stroke="url(#bowGold)" stroke-width="2.4" stroke-linejoin="round"/>
        <path d="M132 78 C156 60 190 50 208 58" fill="none" stroke="#3E0711" stroke-width="1.4" stroke-linecap="round" opacity=".7"/>
      </g>
      <g class="knot"><rect x="117" y="65" width="26" height="30" rx="8" fill="url(#bowRed)" stroke="url(#bowGold)" stroke-width="2"/>
        <path d="M122 72 Q130 80 122 88" fill="none" stroke="#3E0711" stroke-width="1.2" opacity=".6"/></g>
      <g class="spark"><path d="M214 30 l3 9 9 3 -9 3 -3 9 -3 -9 -9 -3 9 -3 z" fill="url(#bowGold)"/></g>
      <g class="spark2"><path d="M44 26 l2 6 6 2 -6 2 -2 6 -2 -6 -6 -2 6 -2 z" fill="url(#bowGold)"/></g>
      <g class="spark3"><path d="M176 132 l2 5 5 2 -5 2 -2 5 -2 -5 -5 -2 5 -2 z" fill="url(#bowGold)"/></g>
    </svg>
    <div class="intro__text"><div class="intro__logo">Slot<span>.</span></div><div class="intro__tag">your time · your choice</div></div>
    <button class="intro__skip" type="button" tabindex="-1">skip</button>`;
  document.body.append(el);

  const remove = () => { el.remove(); document.removeEventListener('keydown', onKey); };
  const skip = () => el.classList.add('is-skipped');
  const onKey = e => { if (e.key === 'Escape') skip(); };
  el.addEventListener('click', skip);
  document.addEventListener('keydown', onKey);
  el.addEventListener('animationend', e => { if (e.target === el && e.animationName === 'intro-out') remove(); });
  setTimeout(remove, 6000); // страховка, если animationend не придёт
}

export function initPage(active) {
  playIntro();
  renderNav(active);
  renderFooter();
  observeReveal();
}
