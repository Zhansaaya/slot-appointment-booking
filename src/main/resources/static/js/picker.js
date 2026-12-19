// =====================================================================
// picker.js — выбор даты и времени у мастера.
// Используется в записи (шаги 03–04) и при переносе записи в кабинете.
// Календарь: GET /api/masters/{id}/calendar  · Слоты: GET /api/appointments/available
// =====================================================================
import { api, esc, hhmm, isoDate, parseDate, plural, errorState } from './core.js';

const WD = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'];
const REASON = { PAST: 'time has passed', BREAK: 'master’s break', BOOKED: 'booked' };
const DAY_REASON = { PAST: 'past day', DAY_OFF: 'master’s day off', FULLY_BOOKED: 'fully booked', TOO_FAR: 'booking not open yet' };

const toMin = t => { const [h, m] = hhmm(t).split(':').map(Number); return h * 60 + m; };

/**
 * @param {object} o
 * @param {HTMLElement} o.calendarEl  куда рисовать календарь
 * @param {HTMLElement} o.slotsEl     куда рисовать шкалу дня и слоты
 * @param {number} o.masterId
 * @param {number} o.serviceId
 * @param {(sel: {date: string, time: string|null, end: string|null}) => void} o.onChange
 * @param {string} [o.initialDate]
 * @param {{date: string, start: string}} [o.current] текущая запись при переносе (подсвечивается как "ваша")
 */
export function createPicker(o) {
  const state = { days: [], monthOffset: 0, date: null, time: null, end: null, slotsData: null, requestId: 0 };

  async function loadCalendar() {
    o.calendarEl.innerHTML = '<div class="skeleton" style="height:360px;border-radius: 0"></div>';
    try {
      state.days = await api(`/api/masters/${o.masterId}/calendar`, { query: { serviceId: o.serviceId, days: 62 } });
      const preferred = o.initialDate && state.days.find(d => d.date === o.initialDate && d.available);
      const first = preferred || state.days.find(d => d.available);
      if (first) {
        const firstMonth = parseDate(state.days[0].date);
        const target = parseDate(first.date);
        state.monthOffset = (target.getFullYear() - firstMonth.getFullYear()) * 12 + target.getMonth() - firstMonth.getMonth();
      }
      renderCalendar();
      if (first) selectDate(first.date);
      else o.slotsEl.innerHTML = `<p class="muted">No free days in the next 2 months. Please choose another master.</p>`;
    } catch (e) {
      o.calendarEl.innerHTML = errorState(e.message, loadCalendar);
    }
  }

  function renderCalendar() {
    const byDate = new Map(state.days.map(d => [d.date, d]));
    const start = parseDate(state.days[0].date);
    const last = parseDate(state.days[state.days.length - 1].date);
    const month = new Date(start.getFullYear(), start.getMonth() + state.monthOffset, 1);
    const maxOffset = (last.getFullYear() - start.getFullYear()) * 12 + last.getMonth() - start.getMonth();
    const lead = (month.getDay() + 6) % 7; // понедельник — первый день недели
    const daysInMonth = new Date(month.getFullYear(), month.getMonth() + 1, 0).getDate();

    let cells = WD.map(w => `<div class="cal__wd" aria-hidden="true">${w}</div>`).join('');
    cells += '<div class="cal__day cal__day--empty"></div>'.repeat(lead);
    for (let d = 1; d <= daysInMonth; d++) {
      const iso = isoDate(new Date(month.getFullYear(), month.getMonth(), d));
      const info = byDate.get(iso);
      const ok = info?.available;
      const why = info ? (DAY_REASON[info.reason] || '') : 'outside booking period';
      const label = `${d} ${month.toLocaleDateString('en-US', { month: 'long' })}: ${ok ? `${info.freeSlots} ${plural(info.freeSlots, 'free slot', 'free slots', 'free slots')}` : why}`;
      cells += `<button type="button" class="cal__day ${iso === state.date ? 'is-selected' : ''}" data-date="${iso}"
                 ${ok ? '' : 'disabled'} aria-label="${esc(label)}" aria-pressed="${iso === state.date}" title="${esc(label)}">
                 ${d}${ok ? `<small>${info.freeSlots}</small>` : ''}</button>`;
    }

    o.calendarEl.innerHTML = `
      <div class="cal">
        <div class="cal__head">
          <button class="cal__nav" type="button" data-prev ${state.monthOffset <= 0 ? 'disabled' : ''} aria-label="Previous month">←</button>
          <div class="cal__month" aria-live="polite">${month.toLocaleDateString('en-US', { month: 'long', year: 'numeric' })}</div>
          <button class="cal__nav" type="button" data-next ${state.monthOffset >= maxOffset ? 'disabled' : ''} aria-label="Next month">→</button>
        </div>
        <div class="cal__grid">${cells}</div>
        <div class="cal__legend">
          <span><i></i>Available (number = free slots)</span>
          <span><i class="l-off"></i>Day off / unavailable</span>
          <span><i class="l-sel"></i>Selected</span>
        </div>
      </div>`;
    o.calendarEl.querySelector('[data-prev]').addEventListener('click', () => { state.monthOffset--; renderCalendar(); });
    o.calendarEl.querySelector('[data-next]').addEventListener('click', () => { state.monthOffset++; renderCalendar(); });
    o.calendarEl.querySelectorAll('.cal__day[data-date]:not([disabled])').forEach(b =>
      b.addEventListener('click', () => selectDate(b.dataset.date)));
  }

  async function selectDate(date) {
    state.date = date;
    state.time = null;
    state.end = null;
    renderCalendar();
    emit();
    const requestId = ++state.requestId; // ответ на старый запрос (если пользователь быстро кликает) игнорируем
    o.slotsEl.innerHTML = `<div class="skeleton" style="height:56px;margin-bottom:16px"></div>
      <div class="slots">${'<div class="skeleton" style="width:120px;height:46px;border-radius: 0"></div>'.repeat(6)}</div>`;
    try {
      const data = await api('/api/appointments/available', { query: { masterId: o.masterId, serviceId: o.serviceId, date } });
      if (requestId !== state.requestId) return;
      state.slotsData = data;
      renderSlots();
    } catch (e) {
      if (requestId === state.requestId) o.slotsEl.innerHTML = errorState(e.message, () => selectDate(date));
    }
  }

  function renderSlots() {
    const d = state.slotsData;
    if (!d.working) {
      o.slotsEl.innerHTML = '<p class="muted">The master is off on this day.</p>';
      return;
    }
    const ws = toMin(d.workStart), we = toMin(d.workEnd), span = we - ws;
    const pct = m => `${((m - ws) / span * 100).toFixed(3)}%`;
    const width = (a, b) => `${((b - a) / span * 100).toFixed(3)}%`;
    const segs = d.busy.map(b => `<div class="daybar__seg" style="left:${pct(toMin(b.start))};width:${width(toMin(b.start), toMin(b.end))}" title="Booked ${hhmm(b.start)}–${hhmm(b.end)}"></div>`).join('');
    const brk = d.breakStart ? `<div class="daybar__seg daybar__seg--break" style="left:${pct(toMin(d.breakStart))};width:${width(toMin(d.breakStart), toMin(d.breakEnd))}" title="Break ${hhmm(d.breakStart)}–${hhmm(d.breakEnd)}"></div>` : '';
    const pick = state.time ? `<div class="daybar__pick" style="left:${pct(toMin(state.time))};width:${width(toMin(state.time), toMin(state.end))}">${state.time}–${state.end}</div>` : '';
    const hours = [];
    for (let h = Math.ceil(ws / 60); h <= Math.floor(we / 60); h++) hours.push(`<span>${String(h).padStart(2, '0')}</span>`);
    const free = d.slots.filter(s => s.available).length;
    const isCurrent = s => o.current && o.current.date === d.date && hhmm(o.current.start) === hhmm(s.start);

    o.slotsEl.innerHTML = `
      <div class="daybar" role="img" aria-label="Working day ${hhmm(d.workStart)}–${hhmm(d.workEnd)}">${brk}${segs}${pick}</div>
      <div class="daybar__scale" aria-hidden="true">${hours.join('')}</div>
      <p class="muted" style="margin:14px 0 10px">Working ${hhmm(d.workStart)}–${hhmm(d.workEnd)}${d.breakStart ? ` · break ${hhmm(d.breakStart)}–${hhmm(d.breakEnd)}` : ''} · service ${d.durationMinutes} min · free: <b>${free}</b></p>
      ${d.slots.length === 0 ? '<p class="muted">No slots on this day.</p>' : `
      <div class="slots">
        ${d.slots.map(s => `<button type="button" class="slot ${hhmm(s.start) === state.time ? 'is-selected' : ''}" data-start="${hhmm(s.start)}" data-end="${hhmm(s.end)}"
            ${s.available ? '' : 'disabled'} aria-pressed="${hhmm(s.start) === state.time}"
            title="${s.available ? `${hhmm(s.start)}–${hhmm(s.end)}` : (isCurrent(s) ? 'your current booking' : REASON[s.reason] || 'unavailable')}">
            ${hhmm(s.start)}${isCurrent(s) ? ' · yours' : ''}</button>`).join('')}
      </div>`}`;
    o.slotsEl.querySelectorAll('.slot:not([disabled])').forEach(b => b.addEventListener('click', () => {
      state.time = b.dataset.start;
      state.end = b.dataset.end;
      renderSlots();
      emit();
    }));
  }

  function emit() {
    o.onChange?.({ date: state.date, time: state.time, end: state.end });
  }

  loadCalendar();
  return {
    refresh: () => (state.date ? selectDate(state.date) : loadCalendar()),
    reload: loadCalendar,
  };
}
