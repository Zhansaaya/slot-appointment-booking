// Главная: услуги, мастера и статистика — из API.
import { api, initPage, esc, money, avatar, STAR, DAY_NAMES, DAY_ORDER, skeletonCards, emptyState, errorState, observeReveal, countUp } from './core.js';

initPage('home');

// Живые часы в hero (без анимации, если пользователь просил уменьшить движение — это просто время)
const clock = document.getElementById('hero-clock');
const tick = () => { clock.textContent = new Date().toLocaleTimeString('en-US', { hour: '2-digit', minute: '2-digit' }); };
tick();
setInterval(tick, 15000);

async function loadServices() {
  const box = document.getElementById('services');
  box.innerHTML = skeletonCards(3, 230);
  try {
    const services = await api('/api/services');
    document.querySelector('[data-hero="services"]').textContent = services.length;
    if (!services.length) {
      box.innerHTML = emptyState({ mark: '∅', title: 'The menu is empty', text: 'The administrator hasn’t added services yet.' });
      return;
    }
    box.innerHTML = services.slice(0, 6).map((s, i) => `
      <a class="card card--hover card--corner svc reveal" style="--d:${i * 0.06}s" href="/booking.html?service=${s.id}">
        <div class="svc__meta"><span class="chip">${esc(s.category)}</span><span class="chip chip--solid">${s.durationMinutes} min</span></div>
        <h3 style="font-size:24px">${esc(s.name)}</h3>
        <p class="muted" style="margin:0">${esc(s.description || '')}</p>
        <div class="svc__price">${money(s.price)}</div>
      </a>`).join('');
    observeReveal(box);
  } catch (e) {
    box.innerHTML = errorState(e.message, loadServices);
  }
}

async function loadMasters() {
  const box = document.getElementById('masters');
  box.innerHTML = skeletonCards(4, 260);
  try {
    const masters = await api('/api/masters');
    document.querySelector('[data-hero="masters"]').textContent = masters.length;
    if (!masters.length) {
      box.innerHTML = emptyState({ mark: '∅', title: 'No masters yet', text: 'Our team will appear here soon.' });
      return;
    }
    box.innerHTML = masters.map((m, i) => `
      <a class="card card--hover master reveal" style="--d:${i * 0.06}s" href="/booking.html?master=${m.id}">
        <div class="master__top">${avatar(m, 'avatar--lg')}
          <div><h3 style="font-size:19px">${esc(m.name)}</h3><span class="rating">${STAR}${Number(m.rating).toFixed(1)}</span></div></div>
        <div class="chip chip--red" style="align-self:flex-start">${esc(m.specialization)}</div>
        <p class="muted" style="margin:0">${esc(m.description || '')}</p>
        <div class="chips" aria-label="Working days">${DAY_ORDER.map(d => `<span class="chip ${m.workDays.includes(d) ? 'chip--solid' : 'chip--grey'}" title="${m.workDays.includes(d) ? 'working' : 'day off'}">${DAY_NAMES[d]}</span>`).join('')}</div>
      </a>`).join('');
    observeReveal(box);
  } catch (e) {
    box.innerHTML = errorState(e.message, loadMasters);
  }
}

async function loadStats() {
  try {
    const s = await api('/api/public/stats');
    Object.entries(s).forEach(([k, v]) => {
      const el = document.querySelector(`[data-stat="${k}"]`);
      if (el) countUp(el, v);
    });
  } catch {
    document.querySelectorAll('[data-stat]').forEach(el => { el.textContent = '—'; });
  }
}

loadServices();
loadMasters();
loadStats();
