// Вход и регистрация.
import { api, auth, renderNav, validate, rules, withLoading, showError, toast, clearErrors } from './core.js';

renderNav('');

const next = new URLSearchParams(location.search).get('next');
// Перенаправляем только на свои страницы (защита от open redirect)
const target = next && next.startsWith('/') && !next.startsWith('//') ? next : null;

if (auth.isLoggedIn) location.replace(target || (auth.isAdmin ? '/admin.html' : '/account.html'));

const tabs = { login: document.getElementById('tab-login'), register: document.getElementById('tab-register') };
const forms = { login: document.getElementById('form-login'), register: document.getElementById('form-register') };

function show(name) {
  Object.keys(tabs).forEach(k => {
    tabs[k].setAttribute('aria-selected', String(k === name));
    forms[k].hidden = k !== name;
  });
  forms[name].querySelector('input').focus();
}
tabs.login.addEventListener('click', () => show('login'));
tabs.register.addEventListener('click', () => show('register'));
if (location.hash === '#register') show('register');

function finish(result, message) {
  auth.save(result);
  toast(message);
  const fallback = result.user.role === 'ADMIN' ? '/admin.html' : '/account.html';
  setTimeout(() => { location.href = target || fallback; }, 350);
}

forms.login.addEventListener('submit', e => {
  e.preventDefault();
  const data = validate(forms.login, {
    login: [rules.required('Enter your username or email')],
    password: [rules.required('Enter your password')],
  });
  if (!data) return;
  withLoading(e.submitter || e.currentTarget.querySelector("[type=submit]"), async () => {
    try {
      finish(await api('/api/auth/login', { method: 'POST', body: data }), 'Welcome!');
    } catch (err) {
      showError(err, forms.login);
    }
  });
});

forms.register.addEventListener('submit', e => {
  e.preventDefault();
  const data = validate(forms.register, {
    username: [rules.required('Choose a username'), rules.min(3, 'At least 3 characters'), rules.max(50, 'Max 50 characters'),
      [v => /^[A-Za-z0-9._-]+$/.test(v), 'Latin letters, digits, dot, _ and - only']],
    email: [rules.required('Enter your email'), rules.email],
    phone: [rules.phone],
    fullName: [rules.max(120, 'Max 120 characters')],
    password: [rules.required('Choose a password'), rules.min(8, 'At least 8 characters'), rules.max(72, 'Max 72 characters')],
  });
  if (!data) return;
  withLoading(e.submitter || e.currentTarget.querySelector("[type=submit]"), async () => {
    try {
      clearErrors(forms.register);
      finish(await api('/api/auth/register', { method: 'POST', body: data }), 'Account created');
    } catch (err) {
      showError(err, forms.register);
    }
  });
});
