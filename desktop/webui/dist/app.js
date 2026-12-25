/* PcPulse desktop UI — vanilla JS, no build step. */
(() => {
'use strict';
const $ = (s, el = document) => el.querySelector(s);
const $$ = (s, el = document) => [...el.querySelectorAll(s)];
const esc = s => String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

// ------------------------------------------------------------------ icons
const IC = {
  qr: '<rect width="5" height="5" x="3" y="3" rx="1"/><rect width="5" height="5" x="16" y="3" rx="1"/><rect width="5" height="5" x="3" y="16" rx="1"/><path d="M21 16h-3a2 2 0 0 0-2 2v3"/><path d="M21 21v.01"/><path d="M12 7v3a2 2 0 0 1-2 2H7"/><path d="M3 12h.01"/><path d="M12 3h.01"/><path d="M12 16v.01"/><path d="M16 12h1"/><path d="M21 12v.01"/><path d="M12 21v-1"/>',
  activity: '<path d="M22 12h-2.48a2 2 0 0 0-1.93 1.46l-2.35 8.36a.25.25 0 0 1-.48 0L9.24 2.18a.25.25 0 0 0-.48 0l-2.35 8.36A2 2 0 0 1 4.49 12H2"/>',
  phone: '<rect width="14" height="20" x="5" y="2" rx="2" ry="2"/><path d="M12 18h.01"/>',
  cpu: '<rect width="16" height="16" x="4" y="4" rx="2"/><rect width="6" height="6" x="9" y="9" rx="1"/><path d="M15 2v2"/><path d="M15 20v2"/><path d="M2 15h2"/><path d="M2 9h2"/><path d="M20 15h2"/><path d="M20 9h2"/><path d="M9 2v2"/><path d="M9 20v2"/>',
  shield: '<path d="M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-.67-.01C7.5 20.5 4 18 4 13V6a1 1 0 0 1 1-1c2 0 4.5-1.2 6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1z"/><path d="m9 12 2 2 4-4"/>',
  sliders: '<line x1="21" x2="14" y1="4" y2="4"/><line x1="10" x2="3" y1="4" y2="4"/><line x1="21" x2="12" y1="12" y2="12"/><line x1="8" x2="3" y1="12" y2="12"/><line x1="21" x2="16" y1="20" y2="20"/><line x1="12" x2="3" y1="20" y2="20"/><line x1="14" x2="14" y1="2" y2="6"/><line x1="8" x2="8" y1="10" y2="14"/><line x1="16" x2="16" y1="18" y2="22"/>',
  info: '<circle cx="12" cy="12" r="10"/><path d="M12 16v-4"/><path d="M12 8h.01"/>',
  monitor: '<rect width="20" height="14" x="2" y="3" rx="2"/><line x1="8" x2="16" y1="21" y2="21"/><line x1="12" x2="12" y1="17" y2="21"/>',
  disk: '<line x1="22" x2="2" y1="12" y2="12"/><path d="M5.45 5.11 2 12v6a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-6l-3.45-6.89A2 2 0 0 0 16.76 4H7.24a2 2 0 0 0-1.79 1.11z"/><line x1="6" x2="6.01" y1="16" y2="16"/><line x1="10" x2="10.01" y1="16" y2="16"/>',
  ram: '<path d="M6 19v-3"/><path d="M10 19v-3"/><path d="M14 19v-3"/><path d="M18 19v-3"/><path d="M8 11V9"/><path d="M16 11V9"/><path d="M12 11V9"/><path d="M2 15h20"/><path d="M2 7a2 2 0 0 1 2-2h16a2 2 0 0 1 2 2v1.1a2 2 0 0 0 0 3.837V17a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2v-5.1a2 2 0 0 0 0-3.837Z"/>',
  zap: '<path d="M4 14a1 1 0 0 1-.78-1.63l9.9-10.2a.5.5 0 0 1 .86.46l-1.92 6.02A1 1 0 0 0 13 10h7a1 1 0 0 1 .78 1.63l-9.9 10.2a.5.5 0 0 1-.86-.46l1.92-6.02A1 1 0 0 0 11 14z"/>',
  fan: '<path d="M10.827 16.379a6.082 6.082 0 0 1-8.618-7.002l5.412 1.45a6.082 6.082 0 0 1 7.002-8.618l-1.45 5.412a6.082 6.082 0 0 1 8.618 7.002l-5.412-1.45a6.082 6.082 0 0 1-7.002 8.618l1.45-5.412Z"/><path d="M12 12v.01"/>',
  battery: '<rect width="16" height="10" x="2" y="7" rx="2" ry="2"/><line x1="22" x2="22" y1="11" y2="13"/>',
  gpu: '<path d="m12.83 2.18a2 2 0 0 0-1.66 0L2.6 6.08a1 1 0 0 0 0 1.83l8.58 3.91a2 2 0 0 0 1.66 0l8.58-3.9a1 1 0 0 0 0-1.83Z"/><path d="m22 17.65-9.17 4.16a2 2 0 0 1-1.66 0L2 17.65"/><path d="m22 12.65-9.17 4.16a2 2 0 0 1-1.66 0L2 12.65"/>',
  down: '<path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><polyline points="7 10 12 15 17 10"/><line x1="12" x2="12" y1="15" y2="3"/>',
  up: '<path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><polyline points="17 8 12 3 7 8"/><line x1="12" x2="12" y1="3" y2="15"/>',
  copy: '<rect width="14" height="14" x="8" y="8" rx="2" ry="2"/><path d="M4 16c-1.1 0-2-.9-2-2V4c0-1.1.9-2 2-2h10c1.1 0 2 .9 2 2"/>',
  refresh: '<path d="M3 12a9 9 0 0 1 9-9 9.75 9.75 0 0 1 6.74 2.74L21 8"/><path d="M21 3v5h-5"/><path d="M21 12a9 9 0 0 1-9 9 9.75 9.75 0 0 1-6.74-2.74L3 16"/><path d="M8 16H3v5"/>',
  check: '<path d="M20 6 9 17l-5-5"/>',
  warn: '<path d="m21.73 18-8-14a2 2 0 0 0-3.48 0l-8 14A2 2 0 0 0 4 21h16a2 2 0 0 0 1.73-3"/><path d="M12 9v4"/><path d="M12 17h.01"/>',
  trash: '<path d="M3 6h18"/><path d="M19 6v14c0 1-1 2-2 2H7c-1 0-2-1-2-2V6"/><path d="M8 6V4c0-1 1-2 2-2h4c1 0 2 1 2 2v2"/>',
  wifi: '<path d="M12 20h.01"/><path d="M2 8.82a15 15 0 0 1 20 0"/><path d="M5 12.859a10 10 0 0 1 14 0"/><path d="M8.5 16.429a5 5 0 0 1 7 0"/>',
  help: '<circle cx="12" cy="12" r="10"/><path d="M9.09 9a3 3 0 0 1 5.83 1c0 2-3 3-3 3"/><path d="M12 17h.01"/>',
  power: '<path d="M12 2v10"/><path d="M18.4 6.6a9 9 0 1 1-12.77.04"/>',
  edit: '<path d="M17 3a2.85 2.83 0 1 1 4 4L7.5 20.5 2 22l1.5-5.5Z"/>',
  plug: '<path d="M12 22v-5"/><path d="M9 8V2"/><path d="M15 8V2"/><path d="M18 8v5a4 4 0 0 1-4 4h-4a4 4 0 0 1-4-4V8Z"/>',
  server: '<rect width="20" height="8" x="2" y="2" rx="2" ry="2"/><rect width="20" height="8" x="2" y="14" rx="2" ry="2"/><line x1="6" x2="6.01" y1="6" y2="6"/><line x1="6" x2="6.01" y1="18" y2="18"/>',
  folder: '<path d="M20 20a2 2 0 0 0 2-2V8a2 2 0 0 0-2-2h-7.9a2 2 0 0 1-1.69-.9L9.6 3.9A2 2 0 0 0 7.93 3H4a2 2 0 0 0-2 2v13a2 2 0 0 0 2 2Z"/>',
  board: '<rect width="18" height="18" x="3" y="3" rx="2"/><path d="M7 7h4v4H7z"/><path d="M15 7h2"/><path d="M15 11h2"/><path d="M7 15h10"/>',
  therm: '<path d="M14 4v10.54a4 4 0 1 1-4 0V4a2 2 0 0 1 4 0Z"/>',
};
const icon = (n, c = '') => `<svg class="${c}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">${IC[n] || ''}</svg>`;

// ------------------------------------------------------------------ state / i18n
const S = { st: null, m: null, page: 'connect', hw: null, logs: [], selftest: null, sparks: {}, firstMetrics: true };
const langOf = () => (S.st?.settings?.language === 'ru' ? 'ru' : 'en');
const t = k => (I18N[langOf()][k] ?? I18N.en[k] ?? I18N.ru[k] ?? k);
const U = () => langOf() === 'en' ? { gb: 'GB', mb: 'MB', mhz: 'MHz', ghz: 'GHz', w: 'W', rpm: 'RPM', kbs: 'KB/s', mbs: 'MB/s', d: 'd', h: 'h', m: 'm', s: 's' }
                                  : { gb: 'ГБ', mb: 'МБ', mhz: 'МГц', ghz: 'ГГц', w: 'Вт', rpm: 'об/мин', kbs: 'КБ/с', mbs: 'МБ/с', d: 'д', h: 'ч', m: 'м', s: 'с' };
const num = (v, d = 0) => v == null || isNaN(v) ? '—' : Number(v).toLocaleString(langOf() === 'en' ? 'en-US' : 'ru-RU', { maximumFractionDigits: d, minimumFractionDigits: d });
const fmtMhz = v => v == null ? '—' : `${num(v)} ${U().mhz}`;
const fmtMB = mb => mb == null ? '—' : mb >= 1024 ? `${num(mb / 1024, mb >= 10240 ? 0 : 1)} ${U().gb}` : `${num(mb)} ${U().mb}`;
const fmtGB = gb => gb == null ? '—' : gb >= 1000 ? `${num(gb / 1000, 2)} ${langOf() === 'en' ? 'TB' : 'ТБ'}` : `${num(gb, gb < 100 ? 1 : 0)} ${U().gb}`;
const fmtRate = k => k == null ? '—' : k >= 1024 ? `${num(k / 1024, 1)} ${U().mbs}` : `${num(k, 0)} ${U().kbs}`;
const fmtTemp = c => c == null ? '—' : (S.st.settings.tempUnit === 'F' ? `${num(c * 9 / 5 + 32)}°F` : `${num(c)}°C`);
const tempCls = c => c == null ? '' : c >= 90 ? 'crit' : c >= 78 ? 'hot' : '';
const fmtUptime = s => { s = Math.max(0, s | 0); const d = (s / 86400) | 0, h = ((s % 86400) / 3600) | 0, m = ((s % 3600) / 60) | 0; const u = U(); return d ? `${d}${u.d} ${h}${u.h}` : h ? `${h}${u.h} ${m}${u.m}` : `${m}${u.m} ${s % 60}${u.s}`; };
const ago = ts => { if (!ts) return '—'; const d = Date.now() / 1000 - ts; if (d < 60) return t('ago.now'); if (d < 3600) return `${(d / 60) | 0} ${t('ago.min')}`; if (d < 86400) return `${(d / 3600) | 0} ${t('ago.hour')}`; return `${(d / 86400) | 0} ${t('ago.day')}`; };

async function api(path, body) {
  const r = await fetch(path, { method: body === undefined ? 'GET' : 'POST', headers: { 'Content-Type': 'application/json' }, body: body === undefined ? undefined : JSON.stringify(body) });
  if (r.status === 204) return null;
  const j = await r.json().catch(() => null);
  if (!r.ok) throw new Error(j?.message || r.statusText);
  return j;
}

// ------------------------------------------------------------------ theming
const THEMES = {
  aurora: ['#7c5cff', '#22d3ee', '#0a0e1f'], midnight: ['#4f8cff', '#8ab4ff', '#070b16'], cyber: ['#ff2e97', '#00f0ff', '#0b0614'],
  emerald: ['#10e0a0', '#b6ff6b', '#06110f'], sunset: ['#ff7a45', '#ff3d81', '#150b12'], ocean: ['#00b4ff', '#00ffd0', '#041420'],
  amoled: ['#8b9cff', '#5eead4', '#000000'], light: ['#5b5bf5', '#06b6d4', '#eef1fb'],
};
const ACCENTS = ['#7c5cff', '#4f8cff', '#00b4ff', '#10e0a0', '#a3e635', '#fbbf24', '#ff7a45', '#ff3d81', '#d946ef'];
function hexToHsl(h) { h = h.replace('#', ''); const r = parseInt(h.slice(0, 2), 16) / 255, g = parseInt(h.slice(2, 4), 16) / 255, b = parseInt(h.slice(4, 6), 16) / 255; const mx = Math.max(r, g, b), mn = Math.min(r, g, b); let H = 0, Sx = 0, L = (mx + mn) / 2; if (mx !== mn) { const d = mx - mn; Sx = L > .5 ? d / (2 - mx - mn) : d / (mx + mn); H = mx === r ? (g - b) / d + (g < b ? 6 : 0) : mx === g ? (b - r) / d + 2 : (r - g) / d + 4; H *= 60; } return [H, Sx * 100, L * 100]; }
function applyAppearance() {
  const s = S.st.settings, root = document.documentElement;
  let th = s.theme;
  if (th === 'system') th = matchMedia('(prefers-color-scheme: light)').matches ? 'light' : 'aurora';
  root.dataset.theme = th in THEMES ? th : 'aurora';
  root.lang = s.language;
  if (s.accent && /^#[0-9a-f]{6}$/i.test(s.accent)) {
    const [h, sat, l] = hexToHsl(s.accent);
    root.style.setProperty('--a1', s.accent);
    root.style.setProperty('--a2', `hsl(${(h + 48) % 360} ${Math.min(95, sat + 10)}% ${Math.min(68, l + 12)}%)`);
    root.style.setProperty('--glow1', `hsl(${h} ${sat}% ${l}% / .35)`);
    root.style.setProperty('--glow2', `hsl(${(h + 48) % 360} ${sat}% ${l}% / .25)`);
  } else ['--a1', '--a2', '--glow1', '--glow2'].forEach(p => root.style.removeProperty(p));
  document.body.classList.toggle('noanim', !s.animations);
  document.body.classList.toggle('compact', !!s.compact);
  requestAnimationFrame(() => {
    const bg = getComputedStyle(root).getPropertyValue('--bg').trim() || '#0a0e1f';
    api('/ui/chrome', { bg, dark: root.dataset.theme !== 'light' }).catch(() => {});
  });
}

// ------------------------------------------------------------------ small widgets
let gid = 0;
function gaugeHTML(id, label) {
  const g = `gg${++gid}`;
  return `<div class="gauge" id="${id}"><svg viewBox="0 0 120 120"><defs><linearGradient id="${g}" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="var(--a1)"/><stop offset="1" stop-color="var(--a2)"/></linearGradient></defs><circle class="track" cx="60" cy="60" r="52"/><circle class="val" cx="60" cy="60" r="52" stroke="url(#${g})" stroke-dasharray="326.7" stroke-dashoffset="326.7"/></svg><div class="c"><b>—</b><span>${esc(label)}</span></div></div>`;
}
function setGauge(id, pct, text) {
  const el = document.getElementById(id); if (!el) return;
  const v = pct == null ? 0 : Math.max(0, Math.min(100, pct));
  $('.val', el).style.strokeDashoffset = 326.7 * (1 - v / 100);
  $('.c b', el).innerHTML = text ?? (pct == null ? '—' : `${Math.round(pct)}<small>%</small>`);
}
class Spark {
  constructor(el, { max = 100, color = 'var(--a2)', n = 90 } = {}) { this.el = el; this.max = max; this.n = n; this.d = []; this.color = color; this.auto = max == null; this.gid = `sp${++gid}`; this.build(); }
  build() { this.el.innerHTML = `<defs><linearGradient id="${this.gid}" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="${this.color}"/><stop offset="1" stop-color="${this.color}" stop-opacity="0"/></linearGradient></defs><path class="area" fill="url(#${this.gid})"/><path class="line" stroke="${this.color}"/>`; }
  set(arr) { this.d = arr.slice(-this.n); this.draw(); }
  push(v) { this.d.push(v ?? 0); if (this.d.length > this.n) this.d.shift(); this.draw(); }
  draw() {
    const W = 300, H = 64; if (this.d.length < 2) return; const d = this.d.length < this.n ? Array(this.n - this.d.length).fill(this.d[0]).concat(this.d) : this.d;
    const mx = this.auto ? Math.max(10, ...d) * 1.15 : this.max, step = W / (this.n - 1), off = 0;
    const pts = d.map((v, i) => [off + i * step, H - 4 - Math.min(1, v / mx) * (H - 8)]);
    let p = `M${pts[0][0].toFixed(1)} ${pts[0][1].toFixed(1)}`;
    for (let i = 1; i < pts.length; i++) { const [x0, y0] = pts[i - 1], [x1, y1] = pts[i], cx = (x0 + x1) / 2; p += ` C${cx.toFixed(1)} ${y0.toFixed(1)} ${cx.toFixed(1)} ${y1.toFixed(1)} ${x1.toFixed(1)} ${y1.toFixed(1)}`; }
    $('.line', this.el).setAttribute('d', p);
    $('.area', this.el).setAttribute('d', `${p} L${pts.at(-1)[0].toFixed(1)} ${H} L${pts[0][0].toFixed(1)} ${H} Z`);
  }
}
const sparkSVG = id => `<svg class="spark" id="${id}" viewBox="0 0 300 64" preserveAspectRatio="none"></svg>`;
function toast(text, ic = 'check') {
  const el = document.createElement('div'); el.className = 'toast'; el.innerHTML = `${icon(ic)}<span>${esc(text)}</span>`;
  $('#toasts').appendChild(el); setTimeout(() => { el.style.opacity = 0; el.style.transition = '.4s'; setTimeout(() => el.remove(), 400); }, 3600);
}
function modal(html) { $('#dialog').innerHTML = html; $('#modal').classList.add('on'); }
function closeModal() { $('#modal').classList.remove('on'); }

// ------------------------------------------------------------------ layout
const NAV = [['connect', 'qr'], ['live', 'activity'], ['devices', 'phone'], ['hardware', 'cpu'], ['diag', 'shield'], ['settings', 'sliders'], ['about', 'info']];
const LOGO = '<svg viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"><path d="M2.5 12.5h4l2.4-7 4.2 13 2.5-6h5.9"/></svg>';

function buildShell() {
  $('#side').innerHTML = `
    <div class="brand"><div class="logo">${LOGO}</div><div><b>PcPulse</b><small>v${esc(S.st.version)}</small></div></div>
    <nav class="nav">${NAV.map(([id, ic]) => `<button data-page="${id}" class="${S.page === id ? 'on' : ''}">${icon(ic)}<span>${t('nav.' + id)}</span>${id === 'devices' ? '<em class="badge" id="navBadge" hidden></em>' : ''}</button>`).join('')}</nav>
    <div class="spacer"></div>
    <div class="srv"><div class="row"><i class="dot" id="srvDot"></i><span id="srvText"></span></div><small id="srvSub"></small></div>`;
  $$('.nav button').forEach(b => b.onclick = () => go(b.dataset.page));
  $('#main').innerHTML = NAV.map(([id]) => `<section class="page ${S.page === id ? 'on' : ''}" id="p-${id}"></section>`).join('');
  S.sparks = {};
  buildConnect(); buildLive(); buildDevices(); buildHardware(); buildDiag(); buildSettings(); buildAbout();
  updateServerBadge();
}
function go(p) {
  S.page = p;
  $$('.nav button').forEach(b => b.classList.toggle('on', b.dataset.page === p));
  $$('.page').forEach(s => s.classList.toggle('on', s.id === 'p-' + p));
  $('#main').scrollTo(0, 0);
  if (p === 'hardware' && !S.hw) loadHardware();
  if (p === 'diag') { refreshLogs(); refreshFirewall(); renderDiag(); }
  if (p === 'live' && S.m) updateLive(S.m);
}
function updateServerBadge() {
  const p = S.st.pairing, ok = !p.listenError;
  $('#srvDot').className = 'dot' + (ok ? '' : ' bad');
  $('#srvText').textContent = ok ? t('status.running') : t('status.error');
  const n = (S.st.devices || []).filter(d => d.online).length;
  $('#srvSub').textContent = ok ? `:${p.port} · ${n} ${t('status.phones')}` : p.listenError;
  const b = $('#navBadge'); if (b) { b.hidden = !n; b.textContent = n; }
}

// ------------------------------------------------------------------ CONNECT
function buildConnect() {
  $('#p-connect').innerHTML = `
    <div class="head"><div><h1>${t('connect.title')}</h1><p>${t('connect.sub')}</p></div></div>
    <div class="connect">
      <div class="card qrcard">
        <div class="qrwrap"><div class="qrbox" id="qrbox"></div></div>
        <div class="qrtimer"><i id="qrbar"></i></div>
        <div class="qrmeta">${t('connect.qrExpires')} <b id="qrleft">—</b></div>
        <button class="btn primary" id="qrrefresh">${icon('refresh')}${t('connect.refresh')}</button>
        <div class="manual"><small>${t('connect.manual')}</small><div class="code" id="manual">••••-••••</div></div>
        <div class="addrs" id="addrs"></div>
      </div>
      <div>
        <div class="steps">
          ${[1, 2, 3, 4].map(i => `<div class="step"><div class="n">${i}</div><div><b>${t(`step${i}.t`)}</b><span>${t(`step${i}.d`)}</span></div></div>`).join('')}
        </div>
        <div id="fwBox"></div>
        <div id="listenErr"></div>
        <details class="tips card" style="margin-top:16px;padding:16px 20px"><summary>${icon('help')}${t('tip.title')}</summary><ul>${[1, 2, 3, 4, 5].map(i => `<li>${t('tip.' + i)}</li>`).join('')}</ul></details>
      </div>
    </div>`;
  $('#qrrefresh').onclick = async () => { await api('/ui/pairing/refresh', {}); };
  updatePairing(S.st.pairing); renderFirewall(S.st.firewall);
}
function updatePairing(p) {
  S.st.pairing = p;
  const box = $('#qrbox'); if (!box) return;
  box.innerHTML = p.svg || ''; $('#manual').textContent = p.manual;
  $('#addrs').innerHTML = (p.addrs || []).map(a => `<span class="chip acc">${icon('wifi')}${esc(t('kind.' + a.kind))} · <span class="mono">${esc(a.ip)}</span>:${p.port}</span>`).join('') || `<span class="chip bad">${icon('warn')}${t('err.listen')}</span>`;
  $('#listenErr').innerHTML = p.listenError ? `<div class="callout bad">${icon('warn')}<div class="t"><b>${t('diag.listenErr')}</b><span>${esc(p.listenError)}<br>${t('err.listen')}</span></div></div>` : '';
  tickQR(); updateServerBadge();
}
function tickQR() {
  const p = S.st?.pairing; if (!p) return; const bar = $('#qrbar'); if (!bar) return;
  const left = Math.max(0, (p.expiresAt - Date.now()) / 1000);
  bar.style.width = (100 * left / p.lifetimeSec).toFixed(1) + '%';
  $('#qrleft').textContent = `${(left / 60) | 0}:${String(Math.floor(left % 60)).padStart(2, '0')}`;
  $('#qrbox').classList.toggle('dim', left <= 0);
}
function renderFirewall(fw) {
  S.st.firewall = fw; const box = $('#fwBox'); if (!box) return;
  if (S.st.goos !== 'windows') { box.innerHTML = ''; return; }
  box.innerHTML = fw.ok
    ? `<div class="callout ok">${icon('shield')}<div class="t"><b>${t('fw.ok')}</b></div></div>`
    : `<div class="callout">${icon('warn')}<div class="t"><b>${t('fw.warn.t')}</b><span>${t('fw.warn.d')}${fw.detail ? '<br>' + esc(t('fw.detail.' + fw.detail)) : ''}</span></div><button class="btn primary" id="fwfix">${t('fw.fix')}</button></div>`;
  const b = $('#fwfix'); if (b) b.onclick = async () => { b.disabled = true; try { await api('/ui/firewall/fix', {}); } catch (e) { toast(e.message, 'warn'); } setTimeout(refreshFirewall, 2500); setTimeout(refreshFirewall, 7000); };
}
function bindSensorFix(box) {
  $$('[data-fix]', box).forEach(b => b.onclick = async () => {
    try {
      if (b.dataset.fix === 'admin') await api('/ui/admin-restart', {});
      else { const r = await api('/ui/driver/install', {}); toast(t(r?.manual ? 'sensors.driverManual' : 'sensors.driverStarted'), 'ok'); }
    } catch (e) { toast(e.message, 'warn'); }
  });
}
async function refreshFirewall() { try { renderFirewall(await api('/ui/firewall')); if (S.page === 'diag') renderDiag(); } catch {} }

function showApproval(a) {
  modal(`<div class="big">${icon('phone')}</div><h2>${t('approval.title')}</h2><p><b style="color:var(--text)">${esc(a.name)}</b>${a.model ? ' (' + esc(a.model) + ')' : ''} ${t('approval.d')}<br><span class="mono" style="font-size:12px">${esc(a.ip)}</span></p>
    <div class="acts"><button class="btn" id="apDeny">${t('approval.deny')}</button><button class="btn primary" id="apAllow">${icon('check')}${t('approval.allow')}</button></div>`);
  const done = async allow => { closeModal(); try { await api('/ui/approval/' + a.id, { allow }); } catch {} };
  $('#apAllow').onclick = () => done(true); $('#apDeny').onclick = () => done(false);
  S.approvalId = a.id;
}

// ------------------------------------------------------------------ LIVE
function buildLive() {
  $('#p-live').innerHTML = `
    <div class="head"><div><h1>${t('live.title')}</h1><p id="liveSub">${t('live.sub')}</p></div><div class="grow"></div><div class="livehead" id="liveBadges"></div></div>
    <div class="grid g2">
      <div class="card" id="cpuCard"><h3>${icon('cpu')}${t('live.cpu')}</h3>
        <div class="mcard">${gaugeHTML('gCpu', t('m.load'))}<div class="info"><div class="name" id="cpuName">—</div>
          <div class="kv"><div><small>${t('m.freq')}</small><b id="cpuMhz">—</b></div><div><small>${t('m.temp')}</small><b id="cpuTemp">—</b></div><div><small>${t('m.power')}</small><b id="cpuPow">—</b></div><div><small>${t('m.procs')} / ${t('m.threads')}</small><b id="cpuProcs">—</b></div></div></div></div>
        ${sparkSVG('spCpu')}<div class="cores" id="cores"></div></div>
      <div id="gpuCards" style="display:contents"></div>
      <div class="card"><h3>${icon('ram')}${t('live.ram')}</h3>
        <div class="mcard">${gaugeHTML('gRam', t('m.used'))}<div class="info"><div class="name" id="ramName">—</div>
          <div class="kv"><div><small>${t('m.used')}</small><b id="ramUsed">—</b></div><div><small>${t('m.free')}</small><b id="ramFree">—</b></div><div><small>${t('m.swap')}</small><b id="ramSwap">—</b></div><div><small>${t('m.uptime')}</small><b id="upt">—</b></div></div></div></div>
        ${sparkSVG('spRam')}</div>
      <div class="card"><h3>${icon('wifi')}${t('live.net')}</h3>
        <div class="kv" style="margin-bottom:6px"><div><small>${icon('down')} ${t('m.down')}</small><b id="netDown">—</b></div><div><small>${icon('up')} ${t('m.up')}</small><b id="netUp">—</b></div></div>
        ${sparkSVG('spNet')}</div>
      <div class="card"><h3>${icon('disk')}${t('live.disks')}</h3><div class="list" id="diskList"></div></div>
      <div class="card" id="boardCard"><h3>${icon('fan')}${t('live.fans')}</h3><div class="kv" id="boardKv"></div><div class="sensor-hint" id="sensorHint"></div></div>
    </div>`;
  S.sparks.cpu = new Spark($('#spCpu')); S.sparks.ram = new Spark($('#spRam'), { color: 'var(--a1)' }); S.sparks.net = new Spark($('#spNet'), { max: null });
  if (S.hist) { S.sparks.cpu.set(S.hist.cpu); S.sparks.ram.set(S.hist.ram); S.sparks.net.set(S.hist.down); }
  S.gpuKey = '';
}
function buildGpuCards(gpus) {
  const key = gpus.map(g => g.name).join('|'); if (key === S.gpuKey) return; S.gpuKey = key;
  $('#gpuCards').innerHTML = gpus.map((g, i) => `
    <div class="card"><h3>${icon('gpu')}${t('live.gpu')}${gpus.length > 1 ? ' ' + (i + 1) : ''}</h3>
      <div class="mcard">${gaugeHTML('gGpu' + i, t('m.load'))}<div class="info"><div class="name" id="gpuName${i}">${esc(g.name)}</div>
        <div class="kv"><div><small>${t('m.core')}</small><b id="gpuMhz${i}">—</b></div><div><small>${t('m.memclock')}</small><b id="gpuMem${i}">—</b></div><div><small>${t('m.temp')}</small><b id="gpuTemp${i}">—</b></div><div><small>${t('m.power')}</small><b id="gpuPow${i}">—</b></div></div></div></div>
      <div class="li" style="margin-top:14px"><div class="t">${t('m.vram')}<span id="gpuVram${i}">—</span></div><div class="bar"><i id="gpuVramBar${i}" style="width:0"></i></div></div>
      ${sparkSVG('spGpu' + i)}</div>`).join('') || `<div class="card"><h3>${icon('gpu')}${t('live.gpu')}</h3><div class="empty" style="padding:30px">${t('m.na')}</div></div>`;
  gpus.forEach((g, i) => { S.sparks['gpu' + i] = new Spark($('#spGpu' + i), { color: 'var(--a1)' }); if (i === 0 && S.hist) S.sparks.gpu0.set(S.hist.gpu); });
}
function updateLive(m) {
  S.m = m; if (S.page !== 'live') { pushSparks(m); return; }
  const c = m.cpu;
  setGauge('gCpu', c.load); $('#cpuName').textContent = c.name || '—';
  $('#cpuMhz').textContent = fmtMhz(c.mhz); const ct = $('#cpuTemp'); ct.textContent = (c.tempApprox ? '≈ ' : '') + fmtTemp(c.tempC); ct.className = tempCls(c.tempC);
  $('#cpuPow').textContent = c.powerW != null ? `${num(c.powerW, 1)} ${U().w}` : '—'; $('#cpuProcs').textContent = `${c.processes || '—'} / ${c.threads || '—'}`;
  const cores = $('#cores'); if (cores.children.length !== c.cores.length) cores.innerHTML = c.cores.map((_, i) => `<div class="core"><i></i><span>${i}</span></div>`).join('');
  c.cores.forEach((k, i) => { const e = cores.children[i]; if (e) { e.firstChild.style.height = k.load + '%'; e.title = `#${i}: ${k.load}%` + (k.mhz ? ` · ${Math.round(k.mhz)} ${U().mhz}` : ''); } });
  buildGpuCards(m.gpus);
  m.gpus.forEach((g, i) => {
    setGauge('gGpu' + i, g.load); $('#gpuMhz' + i).textContent = fmtMhz(g.coreMhz); $('#gpuMem' + i).textContent = fmtMhz(g.memMhz);
    const e = $('#gpuTemp' + i); e.textContent = fmtTemp(g.tempC); e.className = tempCls(g.tempC);
    $('#gpuPow' + i).textContent = g.powerW != null ? `${num(g.powerW, 0)} ${U().w}` : '—';
    const used = g.vramUsedMB, tot = g.vramTotalMB; $('#gpuVram' + i).textContent = used != null ? `${fmtMB(used)}${tot ? ' / ' + fmtMB(tot) : ''}` : '—';
    $('#gpuVramBar' + i).style.width = (used != null && tot ? Math.min(100, used / tot * 100) : 0) + '%';
  });
  const r = m.ram; setGauge('gRam', r.pct); $('#ramName').textContent = `${fmtMB(r.usedMB)} / ${fmtMB(r.totalMB)}`;
  $('#ramUsed').textContent = fmtMB(r.usedMB); $('#ramFree').textContent = fmtMB(r.availMB); $('#ramSwap').textContent = r.swapTotalMB ? `${fmtMB(r.swapUsedMB)} / ${fmtMB(r.swapTotalMB)}` : '—'; $('#upt').textContent = fmtUptime(m.uptime);
  $('#netDown').textContent = fmtRate(m.net.downKBs); $('#netUp').textContent = fmtRate(m.net.upKBs);
  $('#diskList').innerHTML = m.disks.map(d => `<div class="li"><div class="t">${esc(d.name)} <span>${fmtGB(d.usedGB)} / ${fmtGB(d.totalGB)} · ${icon('down').replace('<svg', '<svg width="12" height="12"')}${num(d.readMBs, 1)} ${icon('up').replace('<svg', '<svg width="12" height="12"')}${num(d.writeMBs, 1)} ${U().mbs}</span></div><div class="bar ${d.pct > 90 ? 'warn' : ''}"><i style="width:${d.pct}%"></i></div></div>`).join('');
  const kv = [];
  (m.board?.fans || []).forEach(f => kv.push(`<div><small>${icon('fan').replace('<svg', '<svg width="12" height="12"')} ${esc(f.n)}</small><b>${num(f.rpm)} ${U().rpm}</b></div>`));
  m.gpus.forEach(g => { if (g.fanRpm != null) kv.push(`<div><small>${esc(g.name.split(' ').slice(-2).join(' '))} · ${t('m.fan')}</small><b>${num(g.fanRpm)} ${U().rpm}</b></div>`); else if (g.fanPct != null) kv.push(`<div><small>GPU · ${t('m.fan')}</small><b>${num(g.fanPct)}%</b></div>`); if (g.hotspotC != null) kv.push(`<div><small>GPU ${t('m.hotspot')}</small><b class="${tempCls(g.hotspotC)}">${fmtTemp(g.hotspotC)}</b></div>`); });
  (m.board?.temps || []).slice(0, 6).forEach(x => kv.push(`<div><small>${icon('therm').replace('<svg', '<svg width="12" height="12"')} ${esc(x.n)}</small><b class="${tempCls(x.c)}">${fmtTemp(x.c)}</b></div>`));
  (m.storage || []).forEach(s => { if (s.tempC != null) kv.push(`<div><small>${icon('disk').replace('<svg', '<svg width="12" height="12"')} ${esc(s.name)}</small><b class="${tempCls(s.tempC)}">${fmtTemp(s.tempC)}${s.lifeLeftPct != null ? ` · ${num(s.lifeLeftPct)}%` : ''}</b></div>`); });
  if (m.battery?.pct != null) kv.push(`<div><small>${icon('battery').replace('<svg', '<svg width="12" height="12"')} ${t('live.battery')}</small><b>${num(m.battery.pct)}% ${m.battery.charging ? '⚡' : ''}</b></div>`);
  $('#boardKv').innerHTML = kv.join('') || `<div style="grid-column:1/-1;color:var(--muted)">${t('m.na')}</div>`;
  const sn = m.sensors, lvl = !sn.helper ? 'none' : sn.hasCpuTemp && sn.driver && !c.tempApprox ? 'full' : 'limited';
  let fix = '';
  if (lvl === 'limited' && S.st.goos === 'windows') {
    if (!sn.admin) fix = `<span>${t('sensors.hint')}</span><button class="btn sm" data-fix="admin">${icon('shield')}${t('sensors.admin')}</button>`;
    else if (!sn.driver) fix = `<span>${t('sensors.driver')}</span><button class="btn sm" data-fix="driver">${icon('down')}${t('sensors.driverBtn')}</button>`;
    else fix = `<span>${t(c.tempC == null ? 'sensors.unsupported' : 'sensors.approx')}</span>`;
  }
  const hint = `<span class="chip ${lvl === 'full' ? 'ok' : lvl === 'limited' ? 'warn' : 'bad'}">${t('sensors.' + lvl)}</span>` + fix;
  // re-render only on change so a button is not replaced while it is being clicked
  const box = $('#sensorHint');
  if (box.dataset.html !== hint) { box.dataset.html = hint; box.innerHTML = hint; bindSensorFix(box); }
  S.sparks.cpu.push(c.load); S.sparks.ram.push(r.pct); S.sparks.net.push(m.net.downKBs); m.gpus.forEach((g, i) => S.sparks['gpu' + i]?.push(g.load));
  $('#liveBadges').innerHTML = `<span class="chip">${icon('activity').replace('<svg', '<svg width="14" height="14"')} ${t('m.uptime')}: ${fmtUptime(m.uptime)}</span>`;
}
function pushSparks(m) { S.sparks.cpu?.push(m.cpu.load); S.sparks.ram?.push(m.ram.pct); S.sparks.net?.push(m.net.downKBs); }

// ------------------------------------------------------------------ DEVICES
function buildDevices() { $('#p-devices').innerHTML = `<div class="head"><div><h1>${t('dev.title')}</h1><p>${t('dev.sub')}</p></div><div class="grow"></div><button class="btn" id="discAll">${icon('plug')}${t('dev.disconnectAll')}</button></div><div id="devList"></div>`; $('#discAll').onclick = () => api('/ui/disconnect-all', {}); renderDevices(); }
function renderDevices() {
  const list = S.st.devices || []; const box = $('#devList'); if (!box) return;
  box.innerHTML = list.length ? list.map(d => `<div class="dev"><div class="ic">${icon('phone')}<i class="dot ${d.online ? '' : 'off'}"></i></div>
      <div class="t"><b>${esc(d.name)}</b>${d.model ? ` <span class="chip">${esc(d.model)}</span>` : ''}<small>${d.online ? `${t('dev.online')} · ${t('dev.since')} ${ago(d.since)}` : `${t('dev.offline')} · ${t('dev.last')} ${ago(d.lastSeen)}`} · <span class="mono">${esc(d.lastIp || '')}</span></small></div>
      <button class="btn sm" data-rn="${esc(d.id)}">${icon('edit')}${t('dev.rename')}</button>${d.online ? `<button class="btn sm" data-kick="${esc(d.id)}">${icon('plug')}${t('dev.disconnect')}</button>` : ''}
      <button class="btn sm danger" data-forget="${esc(d.id)}">${icon('trash')}${t('dev.forget')}</button></div>`).join('')
    : `<div class="card empty">${icon('phone')}<b>${t('dev.empty')}</b>${t('dev.emptyHint')}</div>`;
  $$('[data-forget]', box).forEach(b => b.onclick = () => { if (confirm(t('dev.forgetConfirm'))) api(`/ui/device/${b.dataset.forget}/revoke`, {}); });
  $$('[data-kick]', box).forEach(b => b.onclick = async () => { await api('/ui/disconnect-all', {}); });
  $$('[data-rn]', box).forEach(b => b.onclick = () => { const d = list.find(x => x.id === b.dataset.rn); const n = prompt(t('dev.rename'), d?.name || ''); if (n && n.trim()) api(`/ui/device/${d.id}/rename`, { name: n.trim() }); });
  updateServerBadge();
}

// ------------------------------------------------------------------ HARDWARE
function buildHardware() { $('#p-hardware').innerHTML = `<div class="head"><div><h1>${t('hw.title')}</h1><p>${t('hw.sub')}</p></div><div class="grow"></div><button class="btn" id="hwRescan">${icon('refresh')}${t('hw.rescan')}</button></div><div class="hw" id="hwBody"><div class="card empty">${t('hw.loading')}</div></div>`; $('#hwRescan').onclick = () => loadHardware(true); if (S.hw) renderHardware(); }
async function loadHardware(force) { $('#hwBody').innerHTML = `<div class="card empty">${t('hw.loading')}</div>`; try { S.hw = (await api('/ui/info' + (force ? '?refresh=1' : ''))).hw; renderHardware(); } catch (e) { $('#hwBody').innerHTML = `<div class="card empty">${esc(e.message)}</div>`; } }
const raw = h => ({ __raw: h });
const rows = a => `<div class="rows">${a.filter(r => r && r[1] != null && r[1] !== '' && r[1] !== '—').map(([k, v]) => `<div><span>${k}</span><b>${v && v.__raw !== undefined ? v.__raw : esc(v)}</b></div>`).join('')}</div>`;
function renderHardware() {
  const h = S.hw, el = $('#hwBody'); if (!el || !h) return; const out = [];
  const cpu = h.cpu || {}; out.push(`<h2>${icon('cpu')}${t('hw.cpu')}</h2><div class="hwgrid"><div class="card hwc"><div class="title">${esc(cpu.name || '—')}</div><div class="sub">${esc(cpu.manufacturer || '')}</div>${rows([[t('hw.cores'), cpu.cores], [t('hw.threads'), cpu.threads], [t('hw.maxfreq'), cpu.maxMhz ? fmtMhz(cpu.maxMhz) : null], [t('hw.cache'), cpu.l2KB ? `${num(cpu.l2KB / 1024, 1)} / ${num((cpu.l3KB || 0) / 1024, 0)} ${U().mb}` : null], [t('hw.socket'), cpu.socket], [t('hw.virt'), cpu.virtualization == null ? null : cpu.virtualization ? t('hw.yes') : t('hw.no')]])}</div></div>`);
  out.push(`<h2>${icon('gpu')}${t('hw.gpu')}</h2><div class="hwgrid">${(h.gpus || []).map(g => `<div class="card hwc"><div class="title">${esc(g.name)}</div><div class="sub">${esc(g.processor || '')}</div>${rows([[t('hw.vram'), g.vramMB ? fmtMB(g.vramMB) : null], [t('hw.driver'), g.driver ? `${g.driver}${g.driverDate ? ' · ' + g.driverDate : ''}` : null]])}</div>`).join('') || `<div class="card hwc">${t('m.na')}</div>`}</div>`);
  const ram = h.ram || {}; out.push(`<h2>${icon('ram')}${t('hw.ram')}</h2><div class="hwgrid"><div class="card hwc"><div class="title">${ram.totalGB ? fmtGB(ram.totalGB) : '—'}</div><div class="sub">${t('hw.slots')}: ${ram.used ?? '—'} / ${ram.slots ?? '—'}</div>${rows([[t('hw.type'), (ram.modules || [])[0]?.type], [t('hw.speed'), (ram.modules || [])[0]?.mhz ? fmtMhz(ram.modules[0].mhz) : null]])}</div>${(ram.modules || []).map(m => `<div class="card hwc"><div class="title">${fmtGB(m.capGB)} ${esc(m.type || '')}</div><div class="sub">${esc(m.slot || '')}</div>${rows([[t('hw.mfg'), m.manufacturer], [t('hw.part'), m.part], [t('hw.speed'), m.mhz ? fmtMhz(m.mhz) : null], ['', m.form]])}</div>`).join('')}</div>`);
  out.push(`<h2>${icon('disk')}${t('hw.disks')}</h2><div class="hwgrid">${(h.disks || []).map(d => `<div class="card hwc"><div class="title">${esc(d.model || '—')}</div><div class="sub">${esc([d.media, d.bus].filter(Boolean).join(' · '))}</div>${rows([[t('hw.size'), d.sizeGB ? fmtGB(d.sizeGB) : null], [t('hw.health'), d.health ? raw(`<span class="chip ${d.health === 'healthy' ? 'ok' : d.health === 'warning' ? 'warn' : 'bad'}">${t('hw.' + d.health)}</span>`) : null], ['RPM', d.rpm], ['Firmware', d.firmware]])}</div>`).join('') || `<div class="card hwc">${t('m.na')}</div>`}</div>`);
  out.push(`<h2>${icon('monitor')}${t('hw.monitors')}</h2><div class="hwgrid">${(h.monitors || []).map(m => { const c = m.current || {}, n = m.native || {}; return `<div class="card hwc"><div class="monitor"><div class="mon-art"><div class="mon-screen">${m.diagonalIn ? num(m.diagonalIn, 1) + '″' : ''}</div><div class="mon-stand"></div><div class="mon-stand2"></div></div><div style="flex:1;min-width:0"><div class="title">${esc(m.name)}</div><div class="sub">${esc(m.manufacturer || '')}${c.primary ? ' · ' + t('hw.primary') : ''}</div></div></div><div style="height:12px"></div>${rows([[t('hw.res'), c.w ? `${c.w}×${c.h}${m.aspect ? ' (' + m.aspect + ')' : ''}` : null], [t('hw.refresh'), c.hz ? `${c.hz} Hz` : null], [t('hw.native'), n.w ? `${n.w}×${n.h} @ ${num(n.hz, 0)} Hz` : null], [t('hw.range'), m.maxHz ? `${m.minHz}–${m.maxHz} Hz` : null], [t('hw.diag'), m.diagonalIn ? `${num(m.diagonalIn, 1)}″ (${m.widthCm}×${m.heightCm} cm)` : null], [t('hw.depth'), m.bitDepth ? `${m.bitDepth} ${t('hw.bits')}` : null], [t('hw.hdr'), m.hdr ? t('hw.yes') : t('hw.no')], [t('hw.made'), m.year ? `${m.week ? m.week + ' ' + t('hw.week') + ' ' : ''}${m.year}` : null], [t('hw.serial'), m.serial]])}</div>`; }).join('') || `<div class="card hwc">${t('m.na')}</div>`}</div>`);
  const os = h.os || {}, b = h.board || {}; out.push(`<h2>${icon('board')}${t('hw.board')}</h2><div class="hwgrid"><div class="card hwc"><div class="title">${esc(b.product || b.systemModel || '—')}</div><div class="sub">${esc(b.manufacturer || b.systemManufacturer || '')}</div>${rows([[t('hw.bios'), b.biosVersion ? `${b.biosVendor || ''} ${b.biosVersion}${b.biosDate ? ' · ' + b.biosDate : ''}` : null]])}</div><div class="card hwc"><div class="title">${esc(os.caption || '—')}</div><div class="sub">${esc(os.host || '')}</div>${rows([[t('hw.build'), os.version ? `${os.version}${os.build ? ' (' + os.build + ')' : ''}` : null], ['', os.arch], [t('hw.installed'), os.installDate]])}</div></div>`);
  el.innerHTML = out.join('');
}

// ------------------------------------------------------------------ DIAGNOSTICS
function buildDiag() {
  $('#p-diag').innerHTML = `<div class="head"><div><h1>${t('diag.title')}</h1><p>${t('diag.sub')}</p></div><div class="grow"></div><button class="btn primary" id="selftest">${icon('activity')}${t('diag.selftest')}</button></div>
    <div class="grid g2"><div class="card" id="dgServer"></div><div class="card" id="dgSensors"></div></div>
    <div class="card" style="margin-top:18px"><h3>${icon('wifi')}${t('diag.adapters')}</h3><p style="color:var(--muted);margin:-4px 0 12px">${t('diag.adapters.d')}</p><table class="table"><thead><tr><th>${t('hw.model')}</th><th>IP</th><th>${t('hw.type')}</th><th></th><th id="stTh"></th></tr></thead><tbody id="dgAdapters"></tbody></table></div>
    <div class="card" style="margin-top:18px"><h3>${icon('server')}${t('diag.logs')}<span style="flex:1"></span><button class="btn sm" id="openLogs">${icon('folder')}${t('diag.openLogs')}</button></h3><div class="log" id="logBox"></div></div>`;
  $('#selftest').onclick = runSelfTest; $('#openLogs').onclick = () => api('/ui/open-folder', {});
  renderDiag();
}
function renderDiag() {
  const p = S.st.pairing, fw = S.st.firewall, sn = S.m?.sensors || S.st.sensors || {};
  $('#dgServer').innerHTML = `<h3>${icon('server')}${t('diag.server')}</h3>${rows([[t('diag.port'), `${p.port} (TCP/UDP)`], [t('diag.fp'), raw(`<span class="mono" style="font-size:11px">${esc((p.fingerprint || '').slice(0, 22))}…</span>`)], [t('diag.fw'), S.st.goos === 'windows' ? raw(`<span class="chip ${fw.ok ? 'ok' : 'warn'}">${fw.ok ? t('fw.ok') : esc(t('fw.detail.' + fw.detail))}</span>`) : '—'], [t('diag.listenErr'), p.listenError || null]])}`;
  $('#dgSensors').innerHTML = `<h3>${icon('therm')}${t('diag.sensors')}</h3>${rows([[t('diag.helper'), raw(`<span class="chip ${sn.helper ? 'ok' : 'bad'}">${sn.helper ? t('diag.running') : t('diag.stopped')}</span>`)], [t('diag.admin'), raw(`<span class="chip ${sn.admin ? 'ok' : 'warn'}">${sn.admin ? t('hw.yes') : t('hw.no')}</span>`)], [t('diag.driver'), raw(`<span class="chip ${sn.driver ? 'ok' : 'warn'}">${sn.driver ? t('hw.yes') : t('hw.no')}</span>`)], [t('m.temp') + ' CPU', raw(`<span class="chip ${sn.hasCpuTemp ? 'ok' : 'warn'}">${sn.hasCpuTemp ? t('hw.yes') : t('hw.no')}</span>`)], ['GPU', raw(`<span class="chip ${sn.hasGpu ? 'ok' : 'warn'}">${sn.hasGpu ? t('hw.yes') : t('hw.no')}</span>`)]])}${S.st.goos === 'windows' && (!sn.admin || !sn.driver) ? `<div class="sensor-hint">${!sn.admin ? `<button class="btn sm" data-fix="admin">${icon('shield')}${t('sensors.admin')}</button>` : ''}${!sn.driver ? `<span>${t('sensors.driver')}</span><button class="btn sm" data-fix="driver">${icon('down')}${t('sensors.driverBtn')}</button>` : ''}</div>` : ''}`;
  bindSensorFix($('#dgSensors'));
  const inQR = new Set((p.addrs || []).map(a => a.ip + a.interface));
  const st = S.selftest || {};
  $('#stTh').textContent = S.selftest ? t('diag.selftest') : '';
  $('#dgAdapters').innerHTML = (p.allAddrs || []).map(a => `<tr><td>${esc(a.interface)}</td><td class="mono">${esc(a.ip)}/${a.prefix}</td><td><span class="chip">${t('kind.' + a.kind)}</span></td><td>${inQR.has(a.ip + a.interface) ? `<span class="chip acc">${icon('qr').replace('<svg', '<svg width="13" height="13"')}${t('diag.inQR')}</span>` : `<span style="color:var(--faint)">${t('diag.skipped')}</span>`}</td><td>${st[a.ip] ? `<span class="chip ${st[a.ip].ok ? 'ok' : 'bad'}">${st[a.ip].ok ? t('diag.test.ok') + ' · ' + st[a.ip].ms + ' ms' : t('diag.test.fail')}</span>` : ''}</td></tr>`).join('');
}
async function runSelfTest() {
  const b = $('#selftest'); b.disabled = true; b.lastChild.textContent = t('diag.selftest.run');
  try { const r = await api('/ui/selftest', {}); S.selftest = Object.fromEntries(r.results.map(x => [x.ip, x])); renderFirewall(r.firewall); } catch (e) { toast(e.message, 'warn'); }
  b.disabled = false; b.lastChild.textContent = t('diag.selftest'); renderDiag();
}
async function refreshLogs() { try { const r = await api('/ui/logs'); const box = $('#logBox'); if (box) { box.textContent = r.lines.join('\n'); box.scrollTop = box.scrollHeight; } } catch {} }

// ------------------------------------------------------------------ SETTINGS
async function setSetting(k, v) {
  try { S.st.settings = await api('/ui/settings', { [k]: v }); applyAppearance(); if (['language', 'theme', 'accent', 'compact', 'tempUnit'].includes(k)) rebuildAll(); } catch (e) { toast(e.message, 'warn'); }
}
const sw = (k, label, hint) => `<div class="setrow"><div class="t"><b>${label}</b>${hint ? `<small>${hint}</small>` : ''}</div><div class="switch ${S.st.settings[k] ? 'on' : ''}" data-sw="${k}"></div></div>`;
function buildSettings() {
  const s = S.st.settings, win = S.st.goos === 'windows';
  const adapters = [...new Map((S.st.pairing.allAddrs || []).map(a => [a.interface, a])).values()];
  $('#p-settings').innerHTML = `<div class="head"><div><h1>${t('set.title')}</h1><p>${t('set.sub')}</p></div></div>
  <div class="card"><h3>${icon('sliders')}${t('set.appearance')}</h3>
    <div class="themes">${[...Object.keys(THEMES), 'system'].map(k => { const c = THEMES[k] || ['#7c5cff', '#22d3ee', '#0a0e1f']; return `<div class="theme ${s.theme === k ? 'on' : ''}" data-theme="${k}"><div class="sw" style="background:${c[2]}"><i style="background:${c[0]}"></i><i style="background:${c[1]}"></i></div>${t('theme.' + k)}</div>`; }).join('')}</div>
    <div class="setrow"><div class="t"><b>${t('set.accent')}</b></div><div class="colors"><i data-acc="" title="${t('set.accentAuto')}" style="background:conic-gradient(var(--a1),var(--a2),var(--a1))" class="${!s.accent ? 'on' : ''}"></i>${ACCENTS.map(c => `<i data-acc="${c}" style="background:${c}" class="${s.accent === c ? 'on' : ''}"></i>`).join('')}<input type="color" id="accPick" value="${s.accent || '#7c5cff'}"></div></div>
    <div class="setrow"><div class="t"><b>${t('set.lang')}</b></div><div class="seg" id="segLang"><button data-v="ru" class="${s.language === 'ru' ? 'on' : ''}">Русский</button><button data-v="en" class="${s.language === 'en' ? 'on' : ''}">English</button></div></div>
    <div class="setrow"><div class="t"><b>${t('set.tempUnit')}</b></div><div class="seg" id="segTemp"><button data-v="C" class="${s.tempUnit === 'C' ? 'on' : ''}">°C</button><button data-v="F" class="${s.tempUnit === 'F' ? 'on' : ''}">°F</button></div></div>
    ${sw('animations', t('set.animations'))}${sw('compact', t('set.compact'))}</div>
  <div class="card" style="margin-top:18px"><h3>${icon('wifi')}${t('set.connection')}</h3>
    <div class="setrow"><div class="t"><b>${t('set.pcname')}</b><small>${t('set.pcnameHint')}</small></div><input type="text" id="inName" value="${esc(s.pcName)}" placeholder="${esc(S.st.pc.name)}"></div>
    <div class="setrow"><div class="t"><b>${t('set.port')}</b><small>${t('set.portHint')}</small></div><input type="number" id="inPort" min="1024" max="65535" value="${s.port}"></div>
    <div class="setrow"><div class="t"><b>${t('set.qrlife')}</b></div><select class="sel" id="inQr">${[60, 120, 180, 300, 600, 1800].map(v => `<option value="${v}" ${s.qrLifetimeSec === v ? 'selected' : ''}>${v / 60 >= 1 ? v / 60 + ' ' + (langOf() === 'en' ? 'min' : 'мин') : v + ' ' + t('set.seconds')}</option>`).join('')}</select></div>
    <div class="setrow"><div class="t"><b>${t('set.adapter')}</b></div><select class="sel" id="inAdapter"><option value="">${t('set.adapterAuto')}</option>${adapters.map(a => `<option value="${esc(a.interface)}" ${s.adapterPref === a.interface ? 'selected' : ''}>${esc(a.interface)} · ${esc(a.ip)}</option>`).join('')}</select></div>
    ${sw('requireApproval', t('set.approval'), t('set.approvalD'))}${sw('discovery', t('set.discovery'), t('set.discoveryD'))}</div>
  <div class="card" style="margin-top:18px"><h3>${icon('shield')}${t('set.permissions')}</h3>
    ${sw('allowControl', t('set.pControl'), t('set.pControlD'))}${sw('allowPower', t('set.pPower'), t('set.pPowerD'))}${sw('allowScreenshot', t('set.pShot'), t('set.pShotD'))}${sw('allowMedia', t('set.pMedia'), t('set.pMediaD'))}${sw('allowClipboard', t('set.pClip'), t('set.pClipD'))}${sw('allowRun', t('set.pRun'), t('set.pRunD'))}</div>
  <div class="card" style="margin-top:18px"><h3>${icon('power')}${t('set.system')}</h3>
    ${win ? sw('startWithWindows', t('set.autostart'), t('set.autostartD')) + sw('minimizeToTray', t('set.tray'), t('set.trayD')) : ''}${sw('keepAwake', t('set.keepAwake'), t('set.keepAwakeD'))}${sw('advancedSensors', t('set.advSensors'), t('set.advSensorsD'))}
    <div class="setrow"><div class="t"><b>${t('set.interval')}</b></div><select class="sel" id="inInt">${[500, 1000, 2000, 3000].map(v => `<option value="${v}" ${s.updateIntervalMs === v ? 'selected' : ''}>${v / 1000} ${t('set.seconds')}</option>`).join('')}</select></div></div>
  <div class="card" style="margin-top:18px;border-color:color-mix(in srgb,var(--bad) 30%,var(--stroke))"><h3 style="color:var(--bad)">${icon('warn').replace('<svg', '<svg style="color:var(--bad)"')}${t('set.danger')}</h3>
    <div class="setrow"><div class="t"><b>${t('set.forgetAll')}</b><small>${t('set.forgetAllD')}</small></div><button class="btn danger" id="forgetAll">${icon('trash')}${t('set.forgetAllBtn')}</button></div></div>`;
  const root = $('#p-settings');
  $$('[data-sw]', root).forEach(e => e.onclick = () => { const k = e.dataset.sw, v = !S.st.settings[k]; e.classList.toggle('on', v); setSetting(k, v); });
  $$('[data-theme]', root).forEach(e => e.onclick = () => setSetting('theme', e.dataset.theme));
  $$('[data-acc]', root).forEach(e => e.onclick = () => setSetting('accent', e.dataset.acc));
  $('#accPick').onchange = e => setSetting('accent', e.target.value);
  $$('#segLang button', root).forEach(e => e.onclick = () => setSetting('language', e.dataset.v));
  $$('#segTemp button', root).forEach(e => e.onclick = () => setSetting('tempUnit', e.dataset.v));
  let tm; const deb = f => { clearTimeout(tm); tm = setTimeout(f, 600); };
  $('#inName').oninput = e => deb(() => setSetting('pcName', e.target.value.trim()));
  $('#inPort').onchange = e => setSetting('port', parseInt(e.target.value) || 47821);
  $('#inQr').onchange = e => setSetting('qrLifetimeSec', parseInt(e.target.value));
  $('#inInt').onchange = e => setSetting('updateIntervalMs', parseInt(e.target.value));
  $('#inAdapter').onchange = e => setSetting('adapterPref', e.target.value);
  $('#forgetAll').onclick = () => { if (confirm(t('set.forgetAllConfirm'))) (S.st.devices || []).forEach(d => api(`/ui/device/${d.id}/revoke`, {})); };
}

// ------------------------------------------------------------------ ABOUT
function buildAbout() {
  const feats = ['f1', 'f2', 'f3', 'f4', 'f5', 'f6'].map((k, i) => `<div>${icon(['qr', 'shield', 'activity', 'cpu', 'disk', 'phone'][i])}<span>${t('about.' + k)}</span></div>`).join('');
  $('#p-about').innerHTML = `<div class="card about-hero"><div class="logo">${LOGO}</div><h1>PcPulse</h1><div class="chip acc" style="margin-top:10px">${t('about.version')} ${esc(S.st.version)}</div><p>${t('about.desc')}</p></div>
    <div class="grid g2" style="margin-top:18px"><div class="card"><h3>${icon('zap')}${t('about.features')}</h3><div class="feat" style="grid-template-columns:1fr">${feats}</div></div>
    <div class="card"><h3>${icon('info')}${t('about.credits')}</h3>${rows([['', t('about.credit1')], ['', t('about.credit2')], ['', t('about.license')], [t('about.folder'), raw(`<span class="mono" style="font-size:11px">${esc(S.st.dir)}</span>`)]])}
      <p style="color:var(--muted);margin:16px 0">${icon('shield').replace('<svg', '<svg width="16" height="16" style="vertical-align:-3px;color:var(--ok)"')} ${t('about.privacy')}</p>
      <div style="display:flex;gap:10px;flex-wrap:wrap"><button class="btn" id="abFolder">${icon('folder')}${t('about.openFolder')}</button><button class="btn danger" id="abQuit">${icon('power')}${t('about.quit')}</button></div></div></div>`;
  $('#abFolder').onclick = () => api('/ui/open-folder', {}); $('#abQuit').onclick = () => api('/ui/quit', {});
}

// ------------------------------------------------------------------ boot
function rebuildAll() { const keep = S.page; buildShell(); S.gpuKey = ''; if (S.m && keep === 'live') updateLive(S.m); }
function connectEvents() {
  const es = new EventSource('/ui/events');
  es.onmessage = ev => {
    const { event, data } = JSON.parse(ev.data);
    switch (event) {
      case 'metrics': updateLive(data); if (S.page === 'diag') renderDiag(); break;
      case 'pairing': updatePairing(data); break;
      case 'devices': S.st.devices = data; renderDevices(); break;
      case 'settings': S.st.settings = data; applyAppearance(); break;
      case 'approval': showApproval(data); break;
      case 'approval-timeout': if (S.approvalId === data.id) closeModal(); break;
      case 'toast': toast(`${data.name} — ${t('toast.' + data.kind)}`, data.kind === 'disconnected' ? 'plug' : 'check'); break;
      case 'message': toast(`${t('toast.message')}: ${data.text}`, 'phone'); break;
      case 'hw-ready': if (S.page === 'hardware' && !S.hw) loadHardware(); break;
    }
  };
  es.onerror = () => {};
}
async function boot() {
  S.st = await api('/ui/state'); S.m = S.st.metrics?.ts ? S.st.metrics : null;
  applyAppearance(); buildShell(); connectEvents();
  (S.st.approvals || []).forEach(showApproval);
  if (S.m) { buildGpuCards(S.m.gpus); }
  try { S.hist = await api('/ui/history'); S.sparks.cpu?.set(S.hist.cpu); S.sparks.ram?.set(S.hist.ram); S.sparks.net?.set(S.hist.down); } catch {}
  setInterval(tickQR, 1000);
  setInterval(() => { if (S.page === 'devices') renderDevices(); if (S.page === 'connect') refreshFirewall(); }, 8000);
  matchMedia('(prefers-color-scheme: light)').addEventListener?.('change', () => { if (S.st.settings.theme === 'system') applyAppearance(); });
  document.addEventListener('keydown', e => { if (e.key === 'Escape') closeModal(); });
  document.addEventListener('contextmenu', e => e.preventDefault());
  const q = new URLSearchParams(location.search).get('page'); if (q) go(q);
}
boot().catch(e => { document.body.insertAdjacentHTML('beforeend', `<pre style="position:fixed;top:10px;left:10px;color:#f66">${esc(e.stack || e.message)}</pre>`); });
})();
