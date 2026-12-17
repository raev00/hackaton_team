/* tickety — фронтенд для Spring-бэкенда.
   Страницы переключаются по адресу после #: #catalog, #listing-5, #sell, #edit-5, #my, #my-orders, #login, #register */
(() => {
'use strict';

/* ================== НАСТРОЙКИ ==================
   API_BASE пустой: сайт и API на одном сервере (Render или localhost:8080).
   Если открываете сайт отдельно от сервера, укажите адрес сервера, например 'https://tickety.onrender.com'. */
const API_BASE = '';
const COMMISSION = 20;      // комиссия сервиса, сом (как OrderService.COMMISSION на сервере)
const MAX_PERCENT = 80;     // цена не выше 80% от номинала (как ListingService.MAX_PERCENT)
const CATEGORIES = { CONCERT: 'Концерт', EVENT: 'Мероприятие', CINEMA: 'Кино' };
const STATUSES = { DRAFT: 'Черновик', ACTIVE: 'В продаже', SOLD: 'Продан', CANCELLED: 'Снят' };
const CITIES = ['Бишкек', 'Ош', 'Каракол', 'Джалал-Абад', 'Чолпон-Ата', 'Алматы'];

/* ================== ПОМОЩНИКИ ================== */
const $ = s => document.querySelector(s);
const esc = v => String(v ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const money = n => new Intl.NumberFormat('ru-RU').format(n) + ' сом';
const fdate = d => {
  if (!d) return '—';
  const t = new Date(d);   // "2027-01-31T19:00:00" без пояса читается как местное время
  return isNaN(t) ? String(d) : t.toLocaleString('ru-RU', { day: 'numeric', month: 'long', year: 'numeric', hour: '2-digit', minute: '2-digit' });
};
const toInput = d => (d ? String(d).slice(0, 16) : '');   // для <input type="datetime-local">
const maxPrice = original => Math.floor(original * MAX_PERCENT / 100);
const store = {
  get(k) { try { return JSON.parse(localStorage.getItem(k)); } catch { return null; } },
  set(k, v) { try { v == null ? localStorage.removeItem(k) : localStorage.setItem(k, JSON.stringify(v)); } catch {} }
};

let session = store.get('tk_session');   // { token, email, name }
const setSession = s => { session = s; store.set('tk_session', s); };

/* ================== ЗАПРОСЫ К API ================== */
async function api(method, path, body) {
  const headers = {};
  if (session?.token) headers.Authorization = 'Bearer ' + session.token;
  let payload;
  if (body instanceof Blob) payload = body;   // файл билета: тело запроса целиком, без form-data
  else if (body !== undefined) { payload = JSON.stringify(body); headers['Content-Type'] = 'application/json'; }

  let res;
  try { res = await fetch(API_BASE + path, { method, headers, body: payload }); }
  catch { throw new Error('Сервер недоступен. Если сайт долго не открывался, подождите минуту и попробуйте снова.'); }

  if (!res.ok) {
    let msg = 'Ошибка ' + res.status;
    try { const j = await res.json(); if (j.error) msg = j.error; } catch {}
    if (res.status === 401 && session) { setSession(null); renderNav(); }
    const e = new Error(msg); e.status = res.status; throw e;
  }
  if (path.endsWith('/file') && method === 'GET') {
    const cd = res.headers.get('Content-Disposition') || '';
    return { blob: await res.blob(), name: (cd.match(/filename="?([^";]+)"?/) || [])[1] };
  }
  const text = await res.text();
  return text ? JSON.parse(text) : null;
}

/* Мои объявления и заказы: нужны, чтобы понять, чей билет открыт */
async function myListings() { return session ? api('GET', '/api/my/listings') : []; }
async function myOrders() { return session ? api('GET', '/api/my/orders') : []; }

/* ================== ИНТЕРФЕЙС ================== */
let toastTimer;
function toast(msg, bad) {
  const t = $('#toast'); t.textContent = msg; t.className = 'toast' + (bad ? ' bad' : ''); t.hidden = false;
  clearTimeout(toastTimer); toastTimer = setTimeout(() => (t.hidden = true), 4000);
}
function openModal(html) { const m = $('#modal'); m.innerHTML = html; m.hidden = false; return m; }
function closeModal() { const m = $('#modal'); m.hidden = true; m.innerHTML = ''; m.onclick = null; }
function confirmBox(title, text, okText, danger) {
  return new Promise(res => {
    const m = openModal(`<div role="dialog" aria-modal="true"><h3>${esc(title)}</h3><p class="muted" style="margin:0">${esc(text)}</p>
      <div class="row"><button class="${danger ? 'btn-red' : ''}" data-a="1">${esc(okText)}</button><button class="btn-ghost" data-a="0">Отмена</button></div></div>`);
    m.querySelector('[data-a="1"]').focus();
    m.onclick = e => { const a = e.target.dataset?.a; if (a == null && e.target !== m) return; closeModal(); res(a === '1'); };
  });
}
const go = h => { location.hash = h; };
function needLogin() { if (session) return false; store.set('tk_after', location.hash); go('login'); return true; }
const isPage = id => !!$('#' + id);   // защита: пользователь мог уйти на другую страницу, пока шёл запрос

function fileOk(f) {
  if (!f) return 'Выберите файл';
  if (!/^(application\/pdf|image\/png|image\/jpe?g)$/.test(f.type) && !/\.(pdf|png|jpe?g)$/i.test(f.name)) return 'Подходит только PDF, PNG или JPG';
  if (f.size > 5 * 1024 * 1024) return 'Файл больше 5 МБ';
  return '';
}
function saveFile({ blob, name }) {
  const a = document.createElement('a');
  a.href = URL.createObjectURL(blob); a.download = name || 'ticket';
  document.body.appendChild(a); a.click(); a.remove();
  setTimeout(() => URL.revokeObjectURL(a.href), 5000);
}
const fileCache = {};
async function getFile(id) { return (fileCache[id] ||= await api('GET', `/api/listings/${id}/file`)); }
async function download(id) { try { saveFile(await getFile(id)); } catch (e) { toast(e.message, true); } }
async function preview(id, box) {
  try {
    const f = await getFile(id);
    if (!box.isConnected) return;
    box.className = 'prev';
    if (/^image\//.test(f.blob.type)) { const img = new Image(); img.alt = 'Файл билета'; img.src = URL.createObjectURL(f.blob); box.replaceChildren(img); }
    else box.innerHTML = '<p>Билет в формате PDF. Нажмите «Скачать», чтобы открыть.</p>';
  } catch { box.replaceChildren(); }
}

function renderNav() {
  const h = location.hash.slice(1) || 'catalog';
  const a = (href, t) => `<a href="#${href}" class="${h.startsWith(href) ? 'on' : ''}">${t}</a>`;
  $('#nav').innerHTML = a('catalog', 'Билеты') + '<a class="btn btn-red" href="#sell">Продать билет</a>' +
    (session ? a('my', 'Мой кабинет') + '<button class="btn-ghost" id="logout" style="border-color:var(--line)">Выйти</button>' : a('login', 'Войти'));
  $('#logout')?.addEventListener('click', async () => {
    try { await api('POST', '/api/auth/logout'); } catch {}
    setSession(null); toast('Вы вышли из аккаунта'); go('catalog'); renderNav();
  });
}

const card = l => `<a class="tk" href="#listing-${l.id}">
  <div class="tk-top"><span class="tk-cat">${esc(CATEGORIES[l.category] || l.category)}</span><h3>${esc(l.title)}</h3>
    <div class="tk-meta">${esc(fdate(l.eventDate))}<br>${esc(l.city)} · ${esc(l.venue)}</div></div>
  <div class="tk-bot"><span class="price">${esc(money(l.price))}</span><span class="old">${esc(money(l.originalPrice))}</span></div></a>`;

/* ================== ГЛАВНАЯ: КАТАЛОГ ================== */
const filters = store.get('tk_filters') || {};
const HERO = `<svg viewBox="0 0 420 300" aria-hidden="true">
  <g transform="rotate(-8 210 150)"><rect x="40" y="70" width="320" height="150" rx="18" fill="#141214"/><circle cx="40" cy="145" r="16" fill="#ff4b2b"/><circle cx="360" cy="145" r="16" fill="#ff4b2b"/>
  <line x1="270" y1="82" x2="270" y2="208" stroke="#ff4b2b" stroke-width="4" stroke-dasharray="8 8"/>
  <text x="70" y="125" fill="#fff" font-family="Unbounded" font-weight="800" font-size="30">ADMIT</text><text x="70" y="162" fill="#ffd23f" font-family="Unbounded" font-weight="800" font-size="30">ONE</text>
  <text x="70" y="196" fill="#a8a2a6" font-family="Manrope" font-size="14">РЯД 7 · МЕСТО 12</text></g>
  <g transform="rotate(10 250 120)"><rect x="150" y="10" width="230" height="110" rx="14" fill="#ffd23f"/><circle cx="150" cy="65" r="12" fill="#ff4b2b"/><circle cx="380" cy="65" r="12" fill="#ff4b2b"/>
  <text x="178" y="60" fill="#141214" font-family="Unbounded" font-weight="800" font-size="22">tickety</text><text x="178" y="88" fill="#141214" font-family="Manrope" font-weight="600" font-size="13">не дороже 80% номинала</text></g></svg>`;

function pageCatalog() {
  $('#app').innerHTML = `
  <section class="hero"><div class="wrap">
    <div><h1>Не смог пойти? Продай билет тому, кто сможет</h1>
      <p>Концерты, мероприятия и кино — билеты от людей, не дороже 80% от номинала. Файл билета вы получаете сразу после оплаты.</p>
      <form class="search" id="sf"><input id="q" placeholder="Название или площадка" aria-label="Поиск" value="${esc(filters.q || '')}"><button>Найти</button></form></div>
    ${HERO}
  </div></section>
  <section class="wrap" id="catalog">
    <div class="chips" id="chips">${[['', 'Все'], ...Object.entries(CATEGORIES)].map(([k, v]) =>
      `<button class="chip ${(filters.category || '') === k ? 'on' : ''}" data-c="${k}">${v}</button>`).join('')}</div>
    <form class="filters" id="ff">
      <div><label for="city">Город</label><input id="city" list="cities" placeholder="Любой" value="${esc(filters.city || '')}"><datalist id="cities">${CITIES.map(c => `<option value="${esc(c)}">`).join('')}</datalist></div>
      <div><label for="minPrice">Цена от</label><input id="minPrice" type="number" min="0" inputmode="numeric" value="${esc(filters.minPrice || '')}"></div>
      <div><label for="maxPrice">Цена до</label><input id="maxPrice" type="number" min="0" inputmode="numeric" value="${esc(filters.maxPrice || '')}"></div>
      <div><label for="dateFrom">Дата с</label><input id="dateFrom" type="date" value="${esc(filters.dateFrom || '')}"></div>
      <div><label for="dateTo">Дата по</label><input id="dateTo" type="date" value="${esc(filters.dateTo || '')}"></div>
      <div class="row"><button style="flex:1">Применить</button><button type="button" class="btn-ghost" id="reset" aria-label="Сбросить фильтры">✕</button></div>
    </form>
    <div class="bar"><h2>Билеты в продаже</h2><span class="muted" id="count"></span></div>
    <div class="grid" id="grid"><div class="empty">Загружаем билеты…</div></div>
  </section>`;

  const load = async () => {
    store.set('tk_filters', filters);
    const qs = new URLSearchParams(Object.entries(filters).filter(([, v]) => v !== '' && v != null)).toString();
    try {
      const list = await api('GET', '/api/listings' + (qs ? '?' + qs : ''));
      if (!isPage('grid')) return;
      $('#count').textContent = list.length ? list.length + ' шт.' : '';
      $('#grid').innerHTML = list.length ? list.map(card).join('') : '<div class="empty">Ничего не нашлось. Попробуйте изменить фильтры.</div>';
    } catch (e) { if (isPage('grid')) $('#grid').innerHTML = `<div class="empty">${esc(e.message)}</div>`; }
  };
  const read = () => {
    filters.q = $('#q').value.trim();
    ['city', 'minPrice', 'maxPrice', 'dateFrom', 'dateTo'].forEach(k => (filters[k] = $('#' + k).value.trim()));
  };
  $('#sf').onsubmit = e => { e.preventDefault(); read(); load(); };
  $('#ff').onsubmit = e => { e.preventDefault(); read(); load(); };
  $('#chips').onclick = e => {
    const c = e.target.dataset?.c; if (c == null) return;
    filters.category = c;
    document.querySelectorAll('.chip').forEach(b => b.classList.toggle('on', b.dataset.c === c));
    load();
  };
  $('#reset').onclick = () => { Object.keys(filters).forEach(k => delete filters[k]); pageCatalog(); };
  load();
}

/* ================== СТРАНИЦА БИЛЕТА ================== */
async function pageListing(id) {
  $('#app').innerHTML = `<div class="wrap page"><a class="back" href="#catalog">← Все билеты</a><div id="d" class="muted">Загрузка…</div></div>`;
  let l, mineList = [], orders = [];
  try {
    [mineList, orders] = await Promise.all([myListings().catch(() => []), myOrders().catch(() => [])]);
    l = mineList.find(x => x.id === id);                       // своё объявление (в т.ч. черновик)
    if (!l) l = await api('GET', '/api/listings/' + id);       // чужое: только в продаже или проданное
  } catch (e) { if (isPage('d')) $('#d').textContent = e.status === 404 ? 'Билет не найден или снят с продажи.' : e.message; return; }
  if (!isPage('d')) return;

  const mine = mineList.some(x => x.id === l.id);
  const bought = orders.some(o => o.listingId === l.id);
  let actions;
  if (mine) {
    const editable = l.status === 'DRAFT' || l.status === 'ACTIVE';
    actions = `<span class="tag ${l.status === 'ACTIVE' ? 'ok' : l.status === 'DRAFT' ? 'warn' : 'dark'}">Ваше объявление · ${esc(STATUSES[l.status])}</span>
      ${l.status === 'DRAFT' ? '<p class="note">Покупатели не видят объявление, пока вы не загрузите файл билета.</p>' : ''}
      ${editable ? `<div class="row"><a class="btn" href="#edit-${l.id}">Изменить</a><button class="btn-ghost" id="del">Снять с продажи</button></div>
        <div class="drop ${l.hasFile ? 'has' : ''}" id="drop"><input type="file" id="file" accept=".pdf,.png,.jpg,.jpeg,application/pdf,image/png,image/jpeg">
          <b>${l.hasFile ? 'Файл билета загружен' : 'Загрузите файл билета'}</b>
          <div class="note">${l.hasFile ? 'Нажмите, чтобы заменить. ' : 'После загрузки объявление появится в каталоге. '}PDF, PNG или JPG до 5 МБ</div></div>` : ''}
      ${l.hasFile ? '<button class="btn-ghost" id="dl">Скачать файл билета</button><div id="prev"></div>' : ''}`;
  } else if (bought) {
    actions = '<span class="tag ok">Вы купили этот билет</span><button class="btn-red" id="dl">Скачать билет</button><div id="prev"></div>';
  } else if (l.status === 'SOLD') {
    actions = '<span class="tag dark">Билет уже продан</span>';
  } else if (!l.hasFile) {
    actions = '<span class="tag warn">Скоро в продаже</span><p class="note">Продавец ещё не загрузил файл билета.</p>';
  } else {
    actions = `<p class="note">+ ${money(COMMISSION)} сервисный сбор при оплате</p>
      <button class="btn-red btn-big" id="buy">Купить билет</button>
      <p class="note">${session ? 'Файл билета будет доступен сразу после оплаты.' : 'Чтобы купить, войдите в аккаунт.'}</p>`;
  }

  $('#d').outerHTML = `<div class="detail">
    <div><div class="bigtk"><div class="main"><span class="tk-cat">${esc(CATEGORIES[l.category] || l.category)}</span><h1>${esc(l.title)}</h1>
      <dl><div><dt>Когда</dt><dd>${esc(fdate(l.eventDate))}</dd></div><div><dt>Город</dt><dd>${esc(l.city)}</dd></div>
          <div><dt>Площадка</dt><dd>${esc(l.venue)}</dd></div><div><dt>Номинал</dt><dd>${esc(money(l.originalPrice))}</dd></div></dl></div>
      <div class="stub"><span>№ ${esc(String(l.id).padStart(4, '0'))}</span></div></div>
      ${l.description ? `<p class="desc">${esc(l.description)}</p>` : ''}</div>
    <aside class="panel"><span class="note">Цена</span><span class="price">${esc(money(l.price))}</span>
      <span class="note">Экономия ${esc(money(l.originalPrice - l.price))} от номинала</span>${actions}</aside></div>`;

  $('#buy')?.addEventListener('click', async () => { if (needLogin()) return; if (await payDialog(l)) pageListing(id); });
  $('#dl')?.addEventListener('click', () => download(l.id));
  if ($('#prev')) preview(l.id, $('#prev'));
  $('#del')?.addEventListener('click', async () => {
    if (!await confirmBox('Снять с продажи?', 'Объявление исчезнет из каталога. Это нельзя отменить.', 'Снять', true)) return;
    try { await api('DELETE', '/api/listings/' + l.id); toast('Объявление снято с продажи'); go('my'); } catch (e) { toast(e.message, true); }
  });
  if ($('#drop')) {
    $('#drop').onclick = e => { if (e.target.id !== 'file') $('#file').click(); };
    $('#file').onchange = async e => {
      const f = e.target.files[0], bad = fileOk(f); if (bad) return toast(bad, true);
      try { await api('POST', `/api/listings/${l.id}/file`, f); delete fileCache[l.id]; toast('Файл загружен, объявление в продаже'); pageListing(id); }
      catch (err) { toast(err.message, true); }
    };
  }
}

/* ================== ОПЛАТА ==================
   Учебная форма: данные карты проверяются только в браузере и на сервер не отправляются.
   На сервер уходит только POST /api/listings/{id}/buy. */
const digits = v => v.replace(/\D/g, '');
const luhn = n => { let s = 0; for (let i = 0; i < n.length; i++) { let d = +n[n.length - 1 - i]; if (i % 2) { d *= 2; if (d > 9) d -= 9; } s += d; } return s % 10 === 0; };
const brand = n => /^4/.test(n) ? 'VISA' : /^(5[1-5]|2[2-7])/.test(n) ? 'Mastercard' : /^220[0-4]/.test(n) ? 'МИР' : /^9417/.test(n) ? 'Элкарт' : '';

function payDialog(l) {
  return new Promise(done => {
    let busy = false, paid = false;
    const close = () => { if (busy) return; closeModal(); done(paid); };
    const total = l.price + COMMISSION;
    const m = openModal(`<div role="dialog" aria-modal="true" aria-labelledby="pt">
      <h3 id="pt">Оплата билета</h3>
      <div class="sum"><div><span>${esc(l.title)}</span><span>${esc(money(l.price))}</span></div>
        <div class="muted"><span>Сервисный сбор</span><span>${esc(money(COMMISSION))}</span></div>
        <div><span>Итого</span><b>${esc(money(total))}</b></div></div>
      <div class="card-face" aria-hidden="true"><div class="r"><span>tickety pay</span><span class="brand" id="cv-brand"></span></div>
        <div class="num" id="cv-num">•••• •••• •••• ••••</div><div class="r"><span id="cv-name">ИМЯ ВЛАДЕЛЬЦА</span><span id="cv-exp">ММ/ГГ</span></div></div>
      <form id="pf" novalidate style="display:grid;gap:12px">
        <div><label for="c-num">Номер карты</label><input id="c-num" inputmode="numeric" autocomplete="cc-number" placeholder="0000 0000 0000 0000" maxlength="23"></div>
        <div><label for="c-name">Имя на карте</label><input id="c-name" autocomplete="cc-name" placeholder="IVAN IVANOV" maxlength="40"></div>
        <div class="two"><div><label for="c-exp">Срок действия</label><input id="c-exp" inputmode="numeric" autocomplete="cc-exp" placeholder="ММ/ГГ" maxlength="5"></div>
          <div><label for="c-cvv">CVV</label><input id="c-cvv" type="password" inputmode="numeric" autocomplete="cc-csc" placeholder="•••" maxlength="4"></div></div>
        <div class="err" id="perr" role="alert"></div>
        <button class="btn-red btn-big" id="pbtn">Оплатить ${esc(money(total))}</button>
        <button type="button" class="btn-ghost" id="pcancel">Отмена</button>
        <p class="note">Тестовая оплата: данные карты проверяются в браузере и никуда не отправляются. Для проверки: 4242 4242 4242 4242.</p>
      </form></div>`);
    m.onclick = e => { if (e.target === m) close(); };
    const num = $('#c-num'), exp = $('#c-exp'), cvv = $('#c-cvv'), nm = $('#c-name');
    num.focus();
    num.oninput = () => {
      const d = digits(num.value).slice(0, 19); num.value = d.replace(/(.{4})/g, '$1 ').trim();
      $('#cv-num').textContent = (d + '•'.repeat(Math.max(0, 16 - d.length))).replace(/(.{4})/g, '$1 ').trim();
      $('#cv-brand').textContent = brand(d);
    };
    exp.oninput = () => { let d = digits(exp.value).slice(0, 4); if (d.length >= 3) d = d.slice(0, 2) + '/' + d.slice(2); exp.value = d; $('#cv-exp').textContent = d || 'ММ/ГГ'; };
    cvv.oninput = () => { cvv.value = digits(cvv.value).slice(0, 4); };
    nm.oninput = () => { nm.value = nm.value.toUpperCase().replace(/[^A-Z\s-]/g, ''); $('#cv-name').textContent = nm.value || 'ИМЯ ВЛАДЕЛЬЦА'; };
    $('#pcancel').onclick = close;
    $('#pf').onsubmit = async e => {
      e.preventDefault();
      const n = digits(num.value), [mm, yy] = exp.value.split('/').map(Number), now = new Date();
      const expired = !mm || mm > 12 || yy === undefined || isNaN(yy) || (2000 + yy) * 12 + mm < now.getFullYear() * 12 + now.getMonth() + 1;
      const error = n.length < 13 || !luhn(n) ? 'Неверный номер карты'
        : nm.value.trim().length < 3 ? 'Введите имя владельца латиницей, как на карте'
        : expired ? 'Неверный или истёкший срок действия'
        : cvv.value.length < 3 ? 'Введите CVV — 3 цифры на обороте карты' : '';
      if (error) { $('#perr').textContent = error; return; }
      busy = true; $('#perr').textContent = '';
      $('#pbtn').disabled = $('#pcancel').disabled = true; $('#pbtn').textContent = 'Проводим оплату…';
      await new Promise(r => setTimeout(r, 1000));
      let r;
      try { r = await api('POST', `/api/listings/${l.id}/buy`); }
      catch (ex) {
        busy = false; $('#perr').textContent = ex.message;
        $('#pbtn').disabled = $('#pcancel').disabled = false; $('#pbtn').textContent = `Оплатить ${money(total)}`; return;
      }
      busy = false; paid = true;
      openModal(`<div role="dialog" aria-modal="true"><div class="done">✓</div><h3>Оплата прошла</h3>
        <p class="muted" style="margin:0">Заказ № ${esc(r.orderId)}: ${esc(money(r.total))} списано с карты •••• ${esc(n.slice(-4))}. Билет ваш — скачайте его ниже или в «Моих заказах».</p>
        <div id="pprev"></div><button class="btn-red" id="pdl">Скачать билет</button><button class="btn-ghost" id="pok">Готово</button></div>`);
      preview(l.id, $('#pprev'));
      $('#pdl').onclick = () => download(l.id);
      $('#pok').onclick = close;
      $('#modal').onclick = e => { if (e.target.id === 'modal') close(); };
    };
  });
}

/* ================== ПРОДАТЬ / ИЗМЕНИТЬ ================== */
async function pageForm(id) {
  if (needLogin()) return;
  let l = { category: 'CONCERT', city: 'Бишкек' };
  if (id) {
    try { l = (await myListings()).find(x => x.id === id); } catch (e) { toast(e.message, true); return go('my'); }
    if (!l) { toast('Это не ваше объявление', true); return go('catalog'); }
  }
  $('#app').innerHTML = `<div class="wrap page"><div class="formcard">
    <a class="back" href="${id ? '#listing-' + id : '#catalog'}">← Назад</a>
    <h1>${id ? 'Изменить объявление' : 'Продать билет'}</h1>
    <form id="lf" class="fgrid" novalidate>
      <div class="full"><label for="f-title">Название</label><input id="f-title" maxlength="200" value="${esc(l.title || '')}" placeholder="Например, концерт Ninety One"></div>
      <div><label for="f-category">Категория</label><select id="f-category">${Object.entries(CATEGORIES).map(([k, v]) => `<option value="${k}" ${l.category === k ? 'selected' : ''}>${v}</option>`).join('')}</select></div>
      <div><label for="f-eventDate">Дата и время</label><input id="f-eventDate" type="datetime-local" value="${esc(toInput(l.eventDate))}"></div>
      <div><label for="f-city">Город</label><input id="f-city" list="cities2" maxlength="100" value="${esc(l.city || '')}"><datalist id="cities2">${CITIES.map(c => `<option value="${esc(c)}">`).join('')}</datalist></div>
      <div><label for="f-venue">Площадка</label><input id="f-venue" maxlength="200" value="${esc(l.venue || '')}" placeholder="Зал, стадион, кинотеатр"></div>
      <div><label for="f-originalPrice">Номинал, сом</label><input id="f-originalPrice" type="number" min="1" max="1000000" inputmode="numeric" value="${esc(l.originalPrice || '')}"><div class="hint">Цена, напечатанная на билете</div></div>
      <div><label for="f-price">Ваша цена, сом</label><input id="f-price" type="number" min="1" inputmode="numeric" value="${esc(l.price || '')}"><div class="hint" id="ph">Не выше ${MAX_PERCENT}% от номинала</div></div>
      <div class="full"><label for="f-description">Описание</label><textarea id="f-description" rows="4" maxlength="1000" placeholder="Ряд, место, сектор, как передадите билет">${esc(l.description || '')}</textarea></div>
      ${id ? '' : `<div class="full"><label>Файл билета</label><div class="drop" id="drop"><input type="file" id="f-file" accept=".pdf,.png,.jpg,.jpeg,application/pdf,image/png,image/jpeg">
        <b id="fname">Выберите файл</b><div class="note">PDF, PNG или JPG до 5 МБ. Без файла объявление останется черновиком.</div></div></div>`}
      <div class="full err" id="err" role="alert"></div>
      <div class="full row"><button class="btn-red btn-big" id="save">${id ? 'Сохранить' : 'Опубликовать'}</button></div>
    </form></div></div>`;

  const orig = $('#f-originalPrice'), price = $('#f-price');
  const hint = () => {
    const o = Number(orig.value);
    $('#ph').textContent = o > 0 ? `Максимум ${money(maxPrice(o))} (${MAX_PERCENT}% от номинала)` : `Не выше ${MAX_PERCENT}% от номинала`;
  };
  orig.oninput = hint; hint();

  let file = null;
  if ($('#drop')) {
    $('#drop').onclick = e => { if (e.target.id !== 'f-file') $('#f-file').click(); };
    $('#f-file').onchange = e => {
      const f = e.target.files[0], bad = fileOk(f);
      if (bad) { file = null; $('#err').textContent = bad; return; }
      file = f; $('#err').textContent = ''; $('#fname').textContent = f.name; $('#drop').classList.add('has');
    };
  }

  $('#lf').onsubmit = async e => {
    e.preventDefault();
    const v = k => $('#f-' + k).value.trim();
    const data = { title: v('title'), category: v('category'), city: v('city'), venue: v('venue'), eventDate: v('eventDate'),
                   description: v('description'), originalPrice: Number(v('originalPrice')) || null, price: Number(v('price')) || null };
    const err = !data.title ? 'Укажите название' : !data.eventDate ? 'Укажите дату и время'
      : new Date(data.eventDate) <= new Date() ? 'Мероприятие уже прошло'
      : !data.city ? 'Укажите город' : !data.venue ? 'Укажите площадку'
      : !(data.originalPrice > 0) ? 'Укажите номинал билета' : !(data.price > 0) ? 'Укажите цену'
      : data.price > maxPrice(data.originalPrice) ? `Цена не может быть выше ${MAX_PERCENT}% от номинала (максимум ${money(maxPrice(data.originalPrice))})`
      : !data.description ? 'Добавьте описание: ряд, место, как передадите билет' : '';
    if (err) { $('#err').textContent = err; return; }

    $('#save').disabled = true; $('#err').textContent = '';
    try {
      let newId = id;
      if (id) await api('PUT', '/api/listings/' + id, data);
      else newId = (await api('POST', '/api/listings', data)).id;
      if (file) {
        try { await api('POST', `/api/listings/${newId}/file`, file); }
        catch (fe) { toast('Объявление сохранено как черновик, но файл не загрузился: ' + fe.message, true); return go('listing-' + newId); }
      }
      toast(id ? 'Изменения сохранены' : file ? 'Объявление опубликовано' : 'Черновик сохранён. Загрузите файл, чтобы начать продажу');
      go('listing-' + newId);
    } catch (ex) { $('#err').textContent = ex.message; $('#save').disabled = false; }
  };
}

/* ================== КАБИНЕТ ================== */
async function pageMy(tab) {
  if (needLogin()) return;
  $('#app').innerHTML = `<div class="wrap page"><h1>Привет, ${esc(session.name || session.email)}</h1>
    <div class="tabs"><a class="chip ${tab === 'listings' ? 'on' : ''}" href="#my">Мои объявления</a><a class="chip ${tab === 'orders' ? 'on' : ''}" href="#my-orders">Мои заказы</a></div>
    <div class="list" id="list"><p class="muted">Загрузка…</p></div></div>`;
  try {
    if (tab === 'listings') {
      const list = (await myListings()).filter(l => l.status !== 'CANCELLED');
      if (!isPage('list')) return;
      $('#list').innerHTML = list.length ? list.map(l => `<div class="item"><div><h3>${esc(l.title)}</h3>
          <div class="muted" style="font-size:14px">${esc(fdate(l.eventDate))} · ${esc(l.city)} · <b style="color:var(--ink)">${esc(money(l.price))}</b></div>
          <div class="row" style="margin-top:8px"><span class="tag ${l.status === 'ACTIVE' ? 'ok' : l.status === 'DRAFT' ? 'warn' : 'dark'}">${esc(STATUSES[l.status])}</span>
          ${l.status === 'DRAFT' ? '<span class="note">загрузите файл, чтобы начать продажу</span>' : ''}</div></div>
          <div class="row"><a class="btn btn-ghost" href="#listing-${l.id}">Открыть</a>${l.status === 'DRAFT' || l.status === 'ACTIVE' ? `<a class="btn" href="#edit-${l.id}">Изменить</a>` : ''}</div></div>`).join('')
        : '<div class="empty">У вас пока нет объявлений.<br><br><a class="btn btn-red" href="#sell">Продать билет</a></div>';
    } else {
      const list = await myOrders();
      if (!isPage('list')) return;
      $('#list').innerHTML = list.length ? list.map(o => `<div class="item"><div><h3>${esc(o.title)}</h3>
          <div class="muted" style="font-size:14px">${esc(fdate(o.eventDate))} · оплачено ${esc(money(o.total))} (билет ${esc(money(o.price))} + сбор ${esc(money(o.commission))})</div>
          <div class="note">Заказ № ${esc(o.id)} от ${esc(fdate(o.createdAt))}</div></div>
          <div class="row"><button class="btn-red" data-dl="${o.listingId}">Скачать билет</button><a class="btn btn-ghost" href="#listing-${o.listingId}">Открыть</a></div></div>`).join('')
        : '<div class="empty">Вы ещё ничего не купили.<br><br><a class="btn" href="#catalog">Смотреть билеты</a></div>';
      $('#list').onclick = e => { const id = e.target.dataset?.dl; if (id) download(Number(id)); };
    }
  } catch (e) { if (isPage('list')) $('#list').innerHTML = `<div class="empty">${esc(e.message)}</div>`; }
}

/* ================== ВХОД И РЕГИСТРАЦИЯ ================== */
function pageAuth(mode) {
  if (session) return go('my');
  const reg = mode === 'register';
  $('#app').innerHTML = `<div class="wrap page"><div class="authcard"><h1>${reg ? 'Регистрация' : 'Вход'}</h1>
    <form id="af" style="display:grid;gap:16px" novalidate>
      ${reg ? '<div><label for="a-name">Имя</label><input id="a-name" autocomplete="name" maxlength="100"></div>' : ''}
      <div><label for="a-email">Email</label><input id="a-email" type="email" autocomplete="email" maxlength="200"></div>
      <div><label for="a-password">Пароль</label><input id="a-password" type="password" autocomplete="${reg ? 'new-password' : 'current-password'}" maxlength="100">
        ${reg ? '<div class="hint">Не короче 8 символов</div>' : ''}</div>
      <div class="err" id="err" role="alert"></div>
      <button class="btn-red btn-big" id="go">${reg ? 'Создать аккаунт' : 'Войти'}</button>
      <p class="muted" style="margin:0;text-align:center">${reg ? 'Уже есть аккаунт? <a href="#login">Войти</a>' : 'Нет аккаунта? <a href="#register">Зарегистрироваться</a>'}</p>
    </form></div></div>`;
  $('#af').onsubmit = async e => {
    e.preventDefault();
    const email = $('#a-email').value.trim(), password = $('#a-password').value, name = reg ? $('#a-name').value.trim() : '';
    const err = reg && !name ? 'Введите имя' : !email ? 'Введите email' : !password ? 'Введите пароль'
      : reg && password.length < 8 ? 'Пароль должен быть не короче 8 символов' : '';
    if (err) { $('#err').textContent = err; return; }
    $('#go').disabled = true; $('#go').textContent = reg ? 'Создаём аккаунт…' : 'Входим…'; $('#err').textContent = '';
    try {
      let user = null;
      if (reg) user = await api('POST', '/api/auth/register', { email, name, password });
      const { token } = await api('POST', '/api/auth/login', { email, password });
      setSession({ token, email: user?.email || email.toLowerCase(), name: user?.name || store.get('tk_name_' + email.toLowerCase()) || '' });
      if (user) store.set('tk_name_' + user.email, user.name);
      toast(reg ? 'Аккаунт создан' : 'Вы вошли'); renderNav();
      const after = store.get('tk_after'); store.set('tk_after', null);
      go(after ? after.slice(1) : 'catalog');
    } catch (ex) {
      if (isPage('err')) { $('#err').textContent = ex.message; $('#go').disabled = false; $('#go').textContent = reg ? 'Создать аккаунт' : 'Войти'; }
    }
  };
}

/* ================== ПЕРЕКЛЮЧЕНИЕ СТРАНИЦ ================== */
function route() {
  const h = location.hash.slice(1) || 'catalog';
  renderNav(); closeModal(); window.scrollTo(0, 0);
  let m;
  if ((m = h.match(/^listing-(\d+)$/))) return pageListing(Number(m[1]));
  if ((m = h.match(/^edit-(\d+)$/))) return pageForm(Number(m[1]));
  if (h === 'sell') return pageForm();
  if (h === 'my') return pageMy('listings');
  if (h === 'my-orders') return pageMy('orders');
  if (h === 'login' || h === 'register') return pageAuth(h);
  return pageCatalog();
}
addEventListener('hashchange', route);
route();
})();
