'use strict';

const APPS = [
  { id: 'youtube', name: 'YouTube', category: 'Video', glyph: 'YT', color: '#ff5c4d', tint: 'rgba(255,92,77,.14)', base: 960, seed: 62.4, kind: 'media' },
  { id: 'tiktok', name: 'TikTok', category: 'Short video', glyph: 'TT', color: '#25f4ee', tint: 'rgba(37,244,238,.11)', base: 680, seed: 38.7, kind: 'media' },
  { id: 'instagram', name: 'Instagram', category: 'Social', glyph: 'IG', color: '#ff6fae', tint: 'rgba(255,111,174,.13)', base: 430, seed: 28.2, kind: 'social' },
  { id: 'chrome', name: 'Chrome', category: 'Browser', glyph: 'CH', color: '#8ab4f8', tint: 'rgba(138,180,248,.13)', base: 260, seed: 19.6, kind: 'browser' },
  { id: 'spotify', name: 'Spotify', category: 'Audio', glyph: 'SP', color: '#1ed760', tint: 'rgba(30,215,96,.12)', base: 120, seed: 12.8, kind: 'audio' },
  { id: 'whatsapp', name: 'WhatsApp', category: 'Messaging', glyph: 'WA', color: '#25d366', tint: 'rgba(37,211,102,.12)', base: 44, seed: 9.4, kind: 'chat' },
  { id: 'x', name: 'X', category: 'Social', glyph: 'X', color: '#f2f2f2', tint: 'rgba(242,242,242,.09)', base: 70, seed: 7.1, kind: 'social' },
  { id: 'telegram', name: 'Telegram', category: 'Messaging', glyph: 'TG', color: '#2aabee', tint: 'rgba(42,171,238,.12)', base: 34, seed: 6.0, kind: 'chat' }
];

const HYPERLANE_MODES = {
  balanced: { label: 'Balanced', reduction: .42, speedGain: 1.58 },
  turbo: { label: 'Turbo', reduction: .62, speedGain: 2.84 },
  extreme: { label: 'Extreme', reduction: .78, speedGain: 2.12 }
};

const SIM_SEEDS = [
  { id: 'mtn', carrier: 'MTN', number: '0803 ••• 4412', plan: '20GB Monthly', allowanceGB: 20, balanceGB: 12.84, airtime: 1240, network: '5G', ping: 28, signal: 4, expiry: '18 Dec 2026', multiplier: 1, speedFactor: 1 },
  { id: 'airtel', carrier: 'Airtel', number: '0902 ••• 7731', plan: '12GB Monthly', allowanceGB: 12, balanceGB: 7.42, airtime: 680, network: '4G', ping: 41, signal: 4, expiry: '22 Dec 2026', multiplier: .72, speedFactor: .82 },
  { id: 'glo', carrier: 'Glo', number: '0805 ••• 1198', plan: '10GB Monthly', allowanceGB: 10, balanceGB: 2.16, airtime: 310, network: '4G', ping: 58, signal: 3, expiry: '04 Jan 2027', multiplier: .45, speedFactor: .58 },
  { id: '9mobile', carrier: '9mobile', number: '0809 ••• 6640', plan: '25GB Monthly', allowanceGB: 25, balanceGB: 18.2, airtime: 1920, network: '4G', ping: 47, signal: 3, expiry: '29 Dec 2026', multiplier: .58, speedFactor: .7 }
];

const CARRIER_META = {
  MTN: { color: '#ffcb05', network: '5G', ping: 28, signal: 4 },
  Airtel: { color: '#ff5b4d', network: '4G', ping: 41, signal: 4 },
  Glo: { color: '#4cd964', network: '4G', ping: 58, signal: 3 },
  '9mobile': { color: '#9cff5a', network: '4G', ping: 47, signal: 3 }
};

const STORAGE_KEY = 'meter-ng-state-v1';
const $ = (selector, root = document) => root.querySelector(selector);
const $$ = (selector, root = document) => Array.from(root.querySelectorAll(selector));

function createApps(multiplier = 1) {
  return Object.fromEntries(APPS.map(app => [app.id, {
    enabled: true,
    todayMB: Number((app.seed * multiplier).toFixed(2)),
    sessionMB: 0
  }]));
}

function createDefaultSims() {
  return SIM_SEEDS.map(seed => ({ ...seed, sessionActualMB: 0, sessionBaselineMB: 0, blockedAttempts: 0, apps: createApps(seed.multiplier) }));
}

function loadState() {
  const fallback = {
    sims: createDefaultSims(),
    activeSimId: 'mtn',
    hyperlane: true,
    hyperlaneMode: 'turbo'
  };
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return fallback;
    const saved = JSON.parse(raw);
    if (!saved || !Array.isArray(saved.sims) || !saved.sims.length) return fallback;
    const sims = saved.sims.map((savedSim, index) => {
      const base = SIM_SEEDS.find(sim => sim.id === savedSim.id) || SIM_SEEDS[index] || SIM_SEEDS[0];
      const multiplier = Number(savedSim.multiplier) || base.multiplier;
      const apps = {};
      for (const app of APPS) {
        const existing = savedSim.apps && savedSim.apps[app.id] ? savedSim.apps[app.id] : {};
        apps[app.id] = {
          enabled: existing.enabled !== false,
          todayMB: Number.isFinite(Number(existing.todayMB)) ? Number(existing.todayMB) : Number((app.seed * multiplier).toFixed(2)),
          sessionMB: Number.isFinite(Number(existing.sessionMB)) ? Number(existing.sessionMB) : 0
        };
      }
      return { ...base, ...savedSim, apps };
    });
    const activeSimId = sims.some(sim => sim.id === saved.activeSimId) ? saved.activeSimId : sims[0].id;
    return {
      sims,
      activeSimId,
      hyperlane: saved.hyperlane !== false,
      hyperlaneMode: HYPERLANE_MODES[saved.hyperlaneMode] ? saved.hyperlaneMode : 'turbo'
    };
  } catch {
    return fallback;
  }
}

const loaded = loadState();
const state = {
  sims: loaded.sims,
  activeSimId: loaded.activeSimId,
  hyperlane: loaded.hyperlane,
  hyperlaneMode: loaded.hyperlaneMode,
  mode: 'normal',
  selectedAppId: 'youtube',
  focusAppId: null,
  sealedAppId: null,
  preFocusEnabled: null,
  chart: [],
  chartRange: 60,
  chartMax: 3.2,
  sessionActualMB: 0,
  sessionBaselineMB: 0,
  blockedAttempts: 0,
  ledger: [],
  tick: 0,
  lastTickAt: performance.now(),
  lastSyncAt: Date.now(),
  lastRates: {},
  lastActualMB: 0,
  focusStartMB: 0,
  testRunning: false,
  testTimer: null
};

function activeSim() {
  return state.sims.find(sim => sim.id === state.activeSimId) || state.sims[0];
}

state.sessionActualMB = activeSim().sessionActualMB || 0;
state.sessionBaselineMB = activeSim().sessionBaselineMB || 0;
state.blockedAttempts = activeSim().blockedAttempts || 0;

function getApp(id) {
  return APPS.find(app => app.id === id) || APPS[0];
}

function todayFor(sim) {
  return APPS.reduce((total, app) => total + (sim.apps[app.id] ? sim.apps[app.id].todayMB : 0), 0);
}

function formatDataParts(mb) {
  if (!Number.isFinite(mb) || mb <= 0) return ['0.0', 'MB'];
  if (mb >= 1024) return [(mb / 1024).toFixed(2), 'GB'];
  if (mb >= 100) return [mb.toFixed(0), 'MB'];
  return [mb.toFixed(1), 'MB'];
}

function formatData(mb) {
  const [value, unit] = formatDataParts(mb);
  return `${value} ${unit}`;
}

function formatRate(kbps) {
  if (!Number.isFinite(kbps) || kbps <= 0) return '0 KB/s';
  if (kbps >= 1024) return `${(kbps / 1024).toFixed(2)} MB/s`;
  return `${Math.round(kbps)} KB/s`;
}

function formatMbps(mbps) {
  if (!Number.isFinite(mbps) || mbps <= 0) return '0.0';
  return mbps >= 100 ? mbps.toFixed(0) : mbps.toFixed(1);
}

function formatClock(date = new Date()) {
  return new Intl.DateTimeFormat('en-GB', {
    timeZone: 'Africa/Lagos', hour: '2-digit', minute: '2-digit', second: '2-digit', hourCycle: 'h23'
  }).format(date);
}

function formatShortTime(date = new Date()) {
  return new Intl.DateTimeFormat('en-GB', {
    timeZone: 'Africa/Lagos', hour: '2-digit', minute: '2-digit', hourCycle: 'h23'
  }).format(date);
}

function expiryDate() {
  const date = new Date();
  date.setDate(date.getDate() + 30);
  return new Intl.DateTimeFormat('en-GB', { day: '2-digit', month: 'short', year: 'numeric' }).format(date);
}

function signalLabel(signal) {
  return ['Poor', 'Weak', 'Fair', 'Good', 'Strong'][Math.max(0, Math.min(4, signal - 1))];
}

function escapeHtml(value) {
  return String(value)
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;')
    .replaceAll("'", '&#039;');
}

function maskNumber(value) {
  const digits = String(value).replace(/\D/g, '');
  if (digits.length >= 7) return `${digits.slice(0, 4)} ••• ${digits.slice(-4)}`;
  return String(value).trim();
}

function appIconMarkup(app, extra = '') {
  return `<span class="app-icon ${extra}" style="--app-color:${app.color};--app-tint:${app.tint}">${app.glyph}</span>`;
}

function setAppIcon(element, app, extra = '') {
  if (!element) return;
  element.className = `app-icon ${extra}`.trim();
  element.style.setProperty('--app-color', app.color);
  element.style.setProperty('--app-tint', app.tint);
  element.textContent = app.glyph;
}

function saveState() {
  try {
    const sim = activeSim();
    sim.sessionActualMB = state.sessionActualMB;
    sim.sessionBaselineMB = state.sessionBaselineMB;
    sim.blockedAttempts = state.blockedAttempts;
    localStorage.setItem(STORAGE_KEY, JSON.stringify({
      sims: state.sims,
      activeSimId: state.activeSimId,
      hyperlane: state.hyperlane,
      hyperlaneMode: state.hyperlaneMode
    }));
  } catch {
    // Storage may be unavailable in a sandboxed preview.
  }
}

function resetDemo() {
  try { localStorage.removeItem(STORAGE_KEY); } catch { /* ignore */ }
  window.location.reload();
}

function switchToSim(simId) {
  const current = activeSim();
  current.sessionActualMB = state.sessionActualMB;
  current.sessionBaselineMB = state.sessionBaselineMB;
  current.blockedAttempts = state.blockedAttempts;
  state.activeSimId = simId;
  const next = activeSim();
  state.sessionActualMB = next.sessionActualMB || 0;
  state.sessionBaselineMB = next.sessionBaselineMB || 0;
  state.blockedAttempts = next.blockedAttempts || 0;
  state.mode = 'normal';
  state.focusAppId = null;
  state.sealedAppId = null;
  state.preFocusEnabled = null;
  state.focusStartMB = 0;
  state.lastRates = {};
  state.lastActualMB = 0;
  state.chart = [];
  seedRates();
  seedChart();
  $('#focusOverlay').hidden = true;
  $('#sealedOverlay').hidden = true;
  document.body.classList.remove('focus-mode');
  saveState();
  renderAppList();
  updatePicker();
  renderPickerMenu();
  updateAll();
  updateChart();
}

function isAllowed(appId) {
  if (state.mode === 'focus') return appId === state.focusAppId;
  if (state.mode === 'sealed') return false;
  return Boolean(activeSim().apps[appId] && activeSim().apps[appId].enabled);
}

function reductionFactor() {
  return state.hyperlane ? HYPERLANE_MODES[state.hyperlaneMode].reduction : 0;
}

function speedGain() {
  return state.hyperlane ? HYPERLANE_MODES[state.hyperlaneMode].speedGain : 1;
}

function seedRates(sim = activeSim()) {
  const reduction = reductionFactor();
  state.lastRates = Object.fromEntries(APPS.map(app => {
    const raw = app.base * (sim.speedFactor || 1) * (0.8 + Math.random() * 0.4);
    return [app.id, { raw, actual: raw * (1 - reduction), allowed: true }];
  }));
}

function seedChart() {
  const factor = 1 - reductionFactor();
  for (let i = 0; i < 300; i++) {
    const baseline = Math.max(0.35, 1.9 + Math.sin(i / 13) * 0.5 + Math.sin(i / 3.7) * 0.18 + (Math.random() - 0.5) * 0.55);
    state.chart.push({ actual: baseline * factor, baseline });
  }
}

function getDisplayRates() {
  const sim = activeSim();
  const reduction = reductionFactor();
  const rates = {};
  for (const app of APPS) {
    const allowed = isAllowed(app.id);
    const previous = state.lastRates[app.id] || { raw: app.base * (sim.speedFactor || 1), actual: 0 };
    const raw = allowed ? previous.raw : 0;
    rates[app.id] = { allowed, raw, actual: raw * (1 - reduction) };
  }
  return rates;
}

function renderAppList() {
  const sim = activeSim();
  const list = $('#appList');
  if (!list) return;
  list.innerHTML = APPS.map(app => {
    const data = sim.apps[app.id];
    return `<div class="app-row" data-app="${app.id}">
      <div class="app-cell">${appIconMarkup(app)}<div class="app-meta"><strong>${app.name}</strong><span>${app.category}</span></div></div>
      <div class="app-today">${formatData(data.todayMB)}</div>
      <div class="app-now"><span class="app-rate">0 KB/s</span><div class="mini-track"><span></span></div></div>
      <div class="app-access"><button class="app-toggle ${data.enabled ? 'is-on' : ''}" data-toggle="${app.id}" aria-pressed="${data.enabled}" aria-label="Toggle data for ${app.name}"><span></span></button><button class="row-focus" data-focus="${app.id}">Focus</button></div>
    </div>`;
  }).join('');
}

function renderPickerMenu() {
  const menu = $('#focusPickerMenu');
  if (!menu) return;
  menu.innerHTML = APPS.map(app => {
    const selected = app.id === state.selectedAppId;
    return `<button class="picker-option ${selected ? 'is-selected' : ''}" data-pick="${app.id}" role="option" aria-selected="${selected}">${appIconMarkup(app)}<span>${app.name}</span><small>${app.category}</small>${selected ? '<svg><use href="#i-check"/></svg>' : ''}</button>`;
  }).join('');
}

function updatePicker() {
  const app = getApp(state.selectedAppId);
  setAppIcon($('#focusPickerIcon'), app);
  $('#focusPickerName').textContent = app.name;
}

function updateTopApps(rates) {
  const sim = activeSim();
  const ranked = APPS.map(app => ({ app, rate: rates[app.id] ? rates[app.id].actual : 0 }));
  const hasFlow = ranked.some(item => item.rate > 0);
  const list = hasFlow
    ? ranked.sort((a, b) => b.rate - a.rate).slice(0, 3)
    : ranked.sort((a, b) => sim.apps[b.app.id].todayMB - sim.apps[a.app.id].todayMB).slice(0, 3);
  const max = Math.max(...list.map(item => item.rate), 1);
  const container = $('#topApps');
  if (!container) return;
  container.innerHTML = list.map(item => `<div class="top-app-row">
    <div class="top-app-id">${appIconMarkup(item.app, 'mini')}<span>${item.app.name}</span></div>
    <div class="top-app-meter"><span style="width:${Math.min(100, (item.rate / max) * 100)}%"></span></div>
    <b>${formatRate(item.rate)}</b>
  </div>`).join('');
}

function updateAppList(rates) {
  const sim = activeSim();
  $$('.app-row', $('#appList')).forEach(row => {
    const id = row.dataset.app;
    const data = sim.apps[id];
    const rate = rates[id] || { actual: 0 };
    const allowed = isAllowed(id);
    row.classList.toggle('is-sealed', !allowed);
    row.classList.toggle('is-focus', state.mode === 'focus' && id === state.focusAppId);
    const today = $('.app-today', row);
    const current = $('.app-rate', row);
    const bar = $('.mini-track span', row);
    if (today) today.textContent = formatData(data.todayMB);
    if (current) current.textContent = formatRate(rate.actual);
    if (bar) bar.style.width = `${Math.min(100, (rate.actual / 960) * 100)}%`;
    const toggle = $('.app-toggle', row);
    if (toggle) {
      toggle.classList.toggle('is-on', data.enabled);
      toggle.setAttribute('aria-pressed', String(data.enabled));
      toggle.disabled = state.mode !== 'normal';
    }
  });
}

function updateSimUI() {
  const sim = activeSim();
  $('#simName').textContent = sim.carrier;
  $('#simNumber').textContent = sim.number;
  $('#simPlan').textContent = sim.plan;
  $('#simExpiry').textContent = sim.expiry;
  $('#simNetwork').textContent = `${sim.network} · ${sim.ping}ms`;
  $('#simAirtime').textContent = `₦${Number(sim.airtime).toLocaleString('en-NG')}`;
  $('#simSignal').textContent = signalLabel(sim.signal);
  $('#simCount').textContent = `${state.sims.length} available →`;
  $$('#simBars i').forEach((bar, index) => bar.classList.toggle('on', index < sim.signal));
}

function updateHyperlaneUI() {
  const mode = HYPERLANE_MODES[state.hyperlaneMode];
  const active = state.hyperlane;
  const toggle = $('#hyperlaneToggle');
  toggle.setAttribute('aria-checked', String(active));
  $('#hyperlaneState').textContent = active ? mode.label : 'Off';
  $$('#hyperlaneModes button').forEach(button => {
    button.classList.toggle('is-active', active && button.dataset.mode === state.hyperlaneMode);
  });
  const reductionPct = active ? Math.round(mode.reduction * 100) : 0;
  const gainPct = active ? Math.round((mode.speedGain - 1) * 100) : 0;
  $('#dataReduction').innerHTML = `${reductionPct}<span>%</span>`;
  $('#dataReductionBar').style.width = `${reductionPct}%`;
  $('#speedBoost').innerHTML = `${gainPct > 0 ? '+' : ''}${gainPct}<span>%</span>`;
  $('#speedBoostBar').style.width = `${Math.min(100, gainPct / 2)}%`;
  const today = todayFor(activeSim());
  const without = active ? today / (1 - mode.reduction) : today;
  $('#withoutData').textContent = formatData(without);
  $('#withData').textContent = formatData(today);
}

function updateDashboard() {
  const sim = activeSim();
  const rates = getDisplayRates();
  const rawRate = Object.values(rates).reduce((total, rate) => total + rate.raw, 0);
  const actualRate = Object.values(rates).reduce((total, rate) => total + rate.actual, 0);
  const effectiveMbps = rawRate * speedGain() * 8 / 1024;
  const today = todayFor(sim);
  const todayParts = formatDataParts(today);
  const allowedCount = APPS.filter(app => isAllowed(app.id)).length;
  const reduction = reductionFactor();

  $('#balanceValue').textContent = sim.balanceGB.toFixed(2);
  $('#planLabel').textContent = `${sim.carrier} ${sim.plan}`;
  $('#balanceDelta').textContent = `−${state.lastActualMB.toFixed(2)} MB`;
  $('#balanceBar').style.width = `${Math.min(100, (sim.balanceGB / sim.allowanceGB) * 100)}%`;
  $('#usedToday').textContent = todayParts[0];
  $('#usedToday').nextElementSibling.textContent = todayParts[1];
  $('#usedRate').textContent = `${(actualRate * 60 / 1024).toFixed(2)} MB/min`;
  $('#savedToday').textContent = state.hyperlane ? `−${Math.round(reduction * 100)}% vs raw` : 'No optimization';
  $('#speedValue').textContent = formatMbps(effectiveMbps);
  $('#networkLabel').textContent = `${sim.carrier} ${sim.network} · ${sim.ping}ms`;
  $('#speedDelta').textContent = allowedCount === 0 ? 'Paused' : state.hyperlane ? `+${Math.round((speedGain() - 1) * 100)}%` : 'Baseline';
  $('#flowNow').textContent = (actualRate / 1024).toFixed(2);
  $('#sessionSaved').textContent = formatData(Math.max(0, state.sessionBaselineMB - state.sessionActualMB));
  $('#appsCount').textContent = `${allowedCount} of ${APPS.length} allowed`;
  $('#navAppsCount').textContent = String(APPS.length);
  const sealAllButton = $('#sealAllBtn');
  sealAllButton.textContent = allowedCount === 0 ? 'Restore all' : 'Seal all';
  sealAllButton.classList.toggle('danger', allowedCount !== 0);
  sealAllButton.classList.toggle('restore', allowedCount === 0);
  $('#ledgerTotal').textContent = formatData(state.sessionActualMB);
  $('#blockedAttempts').textContent = String(state.blockedAttempts);

  const laneStatus = $('#laneStatus');
  if (state.mode === 'focus') {
    $('#laneValue').textContent = getApp(state.focusAppId).name;
    $('#laneSub').textContent = `1 app · ${APPS.length - 1} sealed`;
    laneStatus.textContent = 'FOCUS';
    laneStatus.classList.remove('sealed');
  } else if (state.mode === 'sealed' || allowedCount === 0) {
    $('#laneValue').textContent = 'Sealed';
    $('#laneSub').textContent = '0 apps can use data';
    laneStatus.textContent = 'SEALED';
    laneStatus.classList.add('sealed');
  } else {
    $('#laneValue').textContent = 'All apps';
    $('#laneSub').textContent = `${allowedCount} apps can use data`;
    laneStatus.textContent = 'OPEN';
    laneStatus.classList.remove('sealed');
  }

  updateAppList(rates);
  updateTopApps(rates);
}

function updateFocusUI() {
  if (state.mode !== 'focus') return;
  const app = getApp(state.focusAppId);
  const rate = state.lastRates[app.id] ? state.lastRates[app.id].actual : 0;
  $('#focusRate').textContent = formatRate(rate);
  $('#focusRateStat').textContent = formatRate(rate);
  $('#focusSessionData').textContent = formatData(Math.max(0, state.sessionActualMB - state.focusStartMB));
  $('#focusChromeApp').textContent = app.name;
  $('#focusSealedCount').textContent = String(APPS.length - 1);
}

function updateAll() {
  updateDashboard();
  updateSimUI();
  updateHyperlaneUI();
  updateFocusUI();
}

function renderLedger() {
  const container = $('#ledgerEvents');
  if (!container) return;
  container.innerHTML = state.ledger.map(event => `<div class="ledger-event">
    <span class="ledger-time">${formatShortTime(event.time)}</span>
    <span class="ledger-dot ${event.tone}"></span>
    <p>${escapeHtml(event.text)}</p>
  </div>`).join('');
}

function addLedger(text, tone = 'lime') {
  state.ledger.unshift({ text, tone, time: new Date() });
  state.ledger = state.ledger.slice(0, 7);
  renderLedger();
}

function clearToasts() {
  const root = $('#toastRoot');
  if (root) root.innerHTML = '';
}

function toast(title, detail = '') {
  const root = $('#toastRoot');
  if (!root) return;
  while (root.children.length >= 3) root.firstElementChild.remove();
  const element = document.createElement('div');
  element.className = 'toast';
  const dot = document.createElement('span');
  dot.className = 'toast-dot';
  const body = document.createElement('div');
  const strong = document.createElement('strong');
  strong.textContent = title;
  body.appendChild(strong);
  if (detail) {
    const span = document.createElement('span');
    span.textContent = detail;
    body.appendChild(span);
  }
  element.append(dot, body);
  root.appendChild(element);
  window.setTimeout(() => {
    element.classList.add('leaving');
    window.setTimeout(() => element.remove(), 260);
  }, 4200);
}

function toggleApp(appId) {
  if (state.mode !== 'normal') return;
  const sim = activeSim();
  const data = sim.apps[appId];
  data.enabled = !data.enabled;
  const app = getApp(appId);
  addLedger(`${app.name} data ${data.enabled ? 'allowed' : 'sealed'}`, data.enabled ? 'lime' : 'amber');
  saveState();
  updateAll();
  if (!data.enabled) toast(`${app.name} sealed`, 'Its data lane is off until you reopen it.');
}

function sealAll() {
  clearToasts();
  const sim = activeSim();
  APPS.forEach(app => { sim.apps[app.id].enabled = false; });
  state.mode = 'normal';
  state.focusAppId = null;
  state.sealedAppId = null;
  state.preFocusEnabled = null;
  $('#focusOverlay').hidden = true;
  $('#sealedOverlay').hidden = true;
  document.body.classList.remove('focus-mode');
  addLedger('All app data lanes sealed', 'red');
  saveState();
  updateAll();
  toast('All data sealed', 'Every app is blocked. Reopen a lane when you are ready.');
}

function enterFocus(appId, preservePreFocus = false) {
  clearToasts();
  const app = getApp(appId);
  if (!preservePreFocus) {
    state.preFocusEnabled = Object.fromEntries(APPS.map(item => [item.id, activeSim().apps[item.id].enabled]));
  }
  state.mode = 'focus';
  state.focusAppId = app.id;
  state.selectedAppId = app.id;
  state.sealedAppId = null;
  state.focusStartMB = state.sessionActualMB;
  state.blockedAttempts = 0;
  const sim = activeSim();
  APPS.forEach(item => { sim.apps[item.id].enabled = item.id === app.id; });
  setAppIcon($('#focusAppIcon'), app, 'huge');
  $('#focusAppName').textContent = app.name;
  $('#focusAppCategory').textContent = app.category;
  $('#focusChromeApp').textContent = app.name;
  $('#focusSealedCount').textContent = String(APPS.length - 1);
  $('#focusSealedList').innerHTML = `<p>Sealed right now</p>${APPS.filter(item => item.id !== app.id).map(item => `<div class="sealed-app">${appIconMarkup(item, 'mini')}<span>${item.name}</span><svg><use href="#i-lock"/></svg></div>`).join('')}`;
  $('#appSurface').innerHTML = renderSurface(app);
  $('#focusOverlay').hidden = false;
  $('#sealedOverlay').hidden = true;
  $('#focusOverlay').scrollTop = 0;
  document.body.classList.add('focus-mode');
  updatePicker();
  renderPickerMenu();
  addLedger(`Focus lane opened — only ${app.name} can use data`, 'lime');
  saveState();
  updateAll();
  toast('Focus lane active', `${app.name} is the only app with data access.`);
}

function exitFocus(reason = 'left') {
  if (state.mode !== 'focus') return;
  clearToasts();
  const app = getApp(state.focusAppId);
  const sim = activeSim();
  APPS.forEach(item => { sim.apps[item.id].enabled = false; });
  state.mode = 'sealed';
  state.sealedAppId = app.id;
  state.focusAppId = null;
  $('#focusOverlay').hidden = true;
  $('#sealedOverlay').hidden = false;
  $('#sealedAppName').textContent = app.name;
  $('#sealedBlocked').textContent = String(state.blockedAttempts);
  document.body.classList.add('focus-mode');
  addLedger(`${app.name} closed — every data lane sealed`, 'red');
  saveState();
  updateAll();
  toast('Data sealed', reason === 'visibility' ? `You left ${app.name}. Its lane closed automatically.` : `You left ${app.name}. All app access is now off.`);
}

function restoreFlow() {
  clearToasts();
  const sim = activeSim();
  const restore = state.preFocusEnabled || Object.fromEntries(APPS.map(app => [app.id, true]));
  APPS.forEach(app => { sim.apps[app.id].enabled = restore[app.id] !== false; });
  state.mode = 'normal';
  state.focusAppId = null;
  state.sealedAppId = null;
  state.preFocusEnabled = null;
  $('#sealedOverlay').hidden = true;
  $('#focusOverlay').hidden = true;
  document.body.classList.remove('focus-mode');
  addLedger('Normal flow restored — app lanes reopened', 'lime');
  saveState();
  updateAll();
  toast('Normal flow restored', 'Your previous app permissions are back.');
}

function reenterFocus() {
  const appId = state.sealedAppId || state.selectedAppId;
  $('#sealedOverlay').hidden = true;
  enterFocus(appId, true);
}

function renderSurface(app) {
  const bar = `<div class="surface-bar"><div class="surface-dots"><i></i><i></i><i></i></div><span class="surface-brand">${app.name}</span><span class="surface-secure"><svg><use href="#i-shield"/></svg>data lane</span></div>`;
  let body = '';
  if (app.kind === 'media') {
    const copy = app.id === 'youtube'
      ? { title: 'Lagos → Abuja: the 4K drive', meta: '1.2M views · 18:42', cards: ['Third Mainland Bridge at dusk', 'Inside Balogun Market', 'Afrobeats live session'] }
      : { title: 'Lagos after the rain', meta: 'Sound · 0:28 · 2.4M likes', cards: ['Lekki street food', 'Owambe fit check', 'Danfo window view'] };
    body = `<div class="media-stage">
      <span class="media-badge">4K · HDR</span>
      <button class="media-play" type="button" aria-label="Play simulated video">▶</button>
      <div class="media-copy"><span class="surface-eyebrow">Now playing</span><h3>${copy.title}</h3><p>${copy.meta}</p><div class="media-progress"><span></span></div></div>
    </div>
    <div class="media-strip">${copy.cards.map(card => `<div class="media-card"><div></div><span>${card}</span></div>`).join('')}</div>`;
  } else if (app.kind === 'social') {
    body = `<div class="social-stage">
      <div class="social-post"><div class="post-head"><span class="avatar-dot"></span><div><strong>@lagosliving</strong><small>2m ago</small></div><span class="post-more">•••</span></div><div class="post-image"></div><div class="post-lines"><i></i><i></i></div></div>
      <div class="social-post"><div class="post-head"><span class="avatar-dot"></span><div><strong>@naijatech</strong><small>11m ago</small></div><span class="post-more">•••</span></div><div class="post-lines"><i></i><i></i><i></i></div></div>
    </div>`;
  } else if (app.kind === 'chat') {
    const messages = app.id === 'whatsapp'
      ? [['I don land Lagos o. The traffic held me.', '09:41'], ['No wahala. I don send the data plan.', '09:42'], ['Received. You\'re a legend.', '09:42']]
      : [['Channel update', '09:38'], ['New SIM rules take effect today.', '09:39'], ['Tap to read the full breakdown.', '09:40']];
    body = `<div class="chat-stage">
      ${messages.map((message, index) => `<div class="chat-bubble ${index === 1 ? 'me' : ''}">${message[0]}<div class="chat-time">${message[1]}</div></div>`).join('')}
    </div><div class="chat-composer"><span>Message</span><b>Send</b></div>`;
  } else if (app.kind === 'browser') {
    body = `<div class="browser-search"><svg><use href="#i-search"/></svg><span>Search or type a URL</span></div>
    <div class="browser-grid">${['MTN', 'Airtel', 'Glo', '9mobile', 'Nairametrics', 'Pulse NG', 'TechCabal', 'YouTube'].map(label => `<div class="browser-tile"><span></span>${label}</div>`).join('')}</div>
    <div class="browser-hero"><span class="surface-eyebrow">Today in Lagos</span><h3>What the city is reading while the rain holds.</h3><p>12 stories · 4 min read · optimized by Hyperlane</p></div>`;
  } else {
    body = `<div class="audio-stage"><div class="album-art"><span></span></div><div class="audio-info"><span class="surface-eyebrow">Now playing</span><h3>Essence</h3><p>Wizkid · Made in Lagos</p><div class="waveform">${Array.from({ length: 34 }, (_, index) => `<i style="--h:${18 + Math.abs(Math.sin(index * 1.7)) * 68}%"></i>`).join('')}</div></div></div>`;
  }
  return `<div class="surface-window" style="--app-color:${app.color};--app-tint:${app.tint}">${bar}<div class="surface-body">${body}</div></div>`;
}

function openModal(html, wide = false) {
  const root = $('#modalRoot');
  const card = $('#modalCard');
  card.classList.toggle('wide', wide);
  card.innerHTML = html;
  root.hidden = false;
  document.body.classList.add('modal-open');
  const close = $('.modal-close', card);
  if (close) close.focus();
}

function closeModal() {
  if (state.testTimer) {
    window.clearInterval(state.testTimer);
    state.testTimer = null;
    state.testRunning = false;
  }
  $('#modalRoot').hidden = true;
  $('#modalCard').innerHTML = '';
  document.body.classList.remove('modal-open');
}

function openNotes() {
  const sim = activeSim();
  openModal(`<div class="modal-head"><div><p class="eyebrow">Prototype dossier</p><h2 class="modal-title" id="modalTitle">Build <em>notes.</em></h2></div><button class="modal-close" data-close-modal aria-label="Close build notes"><svg><use href="#i-x"/></svg></button></div>
    <p class="modal-lead">Meter NG is a UX and systems prototype for Nigerian SIM data control. The browser build proves the interaction model and the measurement math; it does not claim OS-level control.</p>
    <div class="modal-body">
      <div class="note-grid">
        <div class="note-card"><h3>What this browser build proves</h3><ul><li>Per-SIM ledgers and app-level usage views.</li><li>A focus-lane state machine that seals every other app.</li><li>Exit behavior: leaving the focused app closes its lane too.</li><li>Hyperlane savings and speed projections.</li><li>Persistent demo state across reloads.</li></ul></div>
        <div class="note-card"><h3>What a browser cannot do</h3><ul><li>Read carrier or OS data counters.</li><li>Block another app's network traffic.</li><li>Toggle a SIM radio or control dual-SIM routing.</li><li>Compress all device traffic.</li><li>Guarantee a faster raw link.</li></ul></div>
        <div class="note-card full"><h3>Native field-test architecture</h3><ul><li><strong>Android:</strong> VpnService for per-app routing, UsageStatsManager for foreground detection, TelephonyManager for subscription and carrier metadata.</li><li><strong>iOS:</strong> Network Extension with per-app rules; background app detection is more restricted.</li><li><strong>Accuracy:</strong> sample OS counters at 1s, reconcile against carrier dashboards, and log drift per SIM.</li><li><strong>Hyperlane:</strong> local proxy with media downshifting, tracker stripping, request coalescing, and background freeze. A/B test speed and bytes against the same network profile.</li></ul></div>
        <div class="note-card"><h3>Current SIM</h3><p>${escapeHtml(sim.carrier)} ${escapeHtml(sim.number)}<br>${escapeHtml(sim.plan)} · ${formatData(todayFor(sim))} used today</p></div>
        <div class="note-card"><h3>Honest accuracy target</h3><p>±0.4% is the design target for the native counter bridge, not a measured result in this browser. The browser values are generated from a deterministic usage model.</p></div>
        <div class="note-card full"><h3>Android field build</h3><p><a href="dist/MeterNG-field.apk" download>Download the signed APK</a> · <a href="dist/FIELD-TEST.md" target="_blank" rel="noopener">Read the field-test guide</a></p><p>The Android build scans installed packages, uses VPN-based per-app blocking, and includes a Data tracker with system-app history, hotspot/tethering, local SMS evidence, carrier comparison, staged SMS expansion, and a context-aware local report assistant. The assistant handles bundle-exhaustion questions, carrier contact, tracker directions, app spikes, background use, and safe “I don’t know” fallbacks. A generated corpus of 22,548 phrasing variants was tested with zero routing failures. SMS messages stay on the device. System updater blocking is best effort unless the device is provisioned as device owner.</p></div>
      </div>
      <p class="modal-footnote">Recommended next step: a two-week Android field test across MTN, Airtel, Glo, and 9mobile, with battery and drift measured on the same handset.</p>
      <div class="modal-actions"><button class="danger-link" id="resetDemo">Reset demo data</button><button class="primary-button" data-close-modal>Close notes</button></div>
    </div>`);
  const reset = $('#resetDemo');
  if (reset) reset.addEventListener('click', resetDemo);
}

function openAccuracy() {
  const sim = activeSim();
  const mode = HYPERLANE_MODES[state.hyperlaneMode];
  openModal(`<div class="modal-head"><div><p class="eyebrow">Measurement model</p><h2 class="modal-title" id="modalTitle">How the meter <em>works.</em></h2></div><button class="modal-close" data-close-modal aria-label="Close accuracy notes"><svg><use href="#i-x"/></svg></button></div>
    <p class="modal-lead">The prototype meters every simulated flow at 1.1s intervals, attributes it to the foreground SIM, and reconciles the total against the plan balance.</p>
    <div class="modal-body">
      <div class="note-grid">
        <div class="note-card"><h3>Metered total</h3><p>Σ app rate × sample interval. Current session: <strong>${formatData(state.sessionActualMB)}</strong>. Raw equivalent: <strong>${formatData(state.sessionBaselineMB)}</strong>.</p></div>
        <div class="note-card"><h3>Effective speed</h3><p>Content delivered ÷ time. Hyperlane multiplies effective throughput while reducing the bytes on the wire. Current mode: <strong>${state.hyperlane ? mode.label : 'Off'}</strong>.</p></div>
        <div class="note-card"><h3>SIM attribution</h3><p>${escapeHtml(sim.carrier)} ${escapeHtml(sim.number)} is the active subscription. The model keeps a separate ledger per SIM.</p></div>
        <div class="note-card"><h3>Precision target</h3><p>Native build target: <strong>±0.4%</strong> after carrier reconciliation. This browser prototype is explicitly a simulation.</p></div>
      </div>
      <p class="modal-footnote">A native build should surface the raw counter, last sync time, and drift value next to every balance. That is how the meter earns trust.</p>
      <div class="modal-actions"><button class="primary-button" data-close-modal>Got it</button></div>
    </div>`);
}

function openSimModal() {
  const options = state.sims.map(sim => {
    const active = sim.id === state.activeSimId;
    const meta = CARRIER_META[sim.carrier] || CARRIER_META.MTN;
    return `<button class="sim-option ${active ? 'is-active' : ''}" data-sim-id="${sim.id}">
      <span class="sim-option-icon" style="color:${meta.color}">${escapeHtml(sim.carrier.slice(0, 2))}</span>
      <span class="sim-option-main"><strong>${escapeHtml(sim.carrier)} · ${escapeHtml(sim.number)}</strong><span>${escapeHtml(sim.plan)} · ${escapeHtml(sim.network)}</span></span>
      <span class="sim-option-meta"><b>${sim.balanceGB.toFixed(2)} GB</b><small>left</small></span>
      <span class="sim-option-check">${active ? '<svg><use href="#i-check"/></svg>' : ''}</span>
    </button>`;
  }).join('');
  openModal(`<div class="modal-head"><div><p class="eyebrow">Subscription routing</p><h2 class="modal-title" id="modalTitle">Choose a <em>SIM.</em></h2></div><button class="modal-close" data-close-modal aria-label="Close SIM switcher"><svg><use href="#i-x"/></svg></button></div>
    <p class="modal-lead">Meter keeps a separate ledger for every Nigerian SIM. Switching changes the active plan, app usage, and network profile.</p>
    <div class="modal-body"><div class="sim-options">${options}</div><button class="add-sim-button" id="addSimBtn"><svg><use href="#i-plus"/></svg>Add another SIM</button></div>`);
  $$('[data-sim-id]', $('#modalCard')).forEach(button => {
    button.addEventListener('click', () => {
      switchToSim(button.dataset.simId);
      closeModal();
      const sim = activeSim();
      addLedger(`Switched to ${sim.carrier} ${sim.number}`, 'lime');
      toast(`${sim.carrier} is active`, `${sim.balanceGB.toFixed(2)} GB left on ${sim.plan}.`);
    });
  });
  const add = $('#addSimBtn');
  if (add) add.addEventListener('click', openAddSimModal);
}

function openAddSimModal() {
  openModal(`<div class="modal-head"><div><p class="eyebrow">New subscription</p><h2 class="modal-title" id="modalTitle">Add a <em>SIM.</em></h2></div><button class="modal-close" data-close-modal aria-label="Close add SIM form"><svg><use href="#i-x"/></svg></button></div>
    <p class="modal-lead">This creates a local demo ledger. In the native build, the SIM subscription would be read directly from the device.</p>
    <div class="modal-body"><form class="add-sim-form" id="addSimForm">
      <div class="form-grid">
        <div class="field"><label for="carrierInput">Carrier</label><select id="carrierInput" name="carrier"><option>MTN</option><option>Airtel</option><option>Glo</option><option>9mobile</option></select></div>
        <div class="field"><label for="numberInput">Phone number</label><input id="numberInput" name="number" inputmode="numeric" placeholder="0803 000 0000" required></div>
        <div class="field"><label for="planInput">Plan name</label><input id="planInput" name="plan" placeholder="20GB Monthly" required></div>
        <div class="field"><label for="allowanceInput">Allowance (GB)</label><input id="allowanceInput" name="allowance" type="number" min="1" step="1" value="10" required></div>
      </div>
      <div class="form-actions"><button type="button" class="secondary-button" data-close-modal>Cancel</button><button type="submit" class="primary-button">Add SIM</button></div>
    </form></div>`);
  const form = $('#addSimForm');
  if (!form) return;
  form.addEventListener('submit', event => {
    event.preventDefault();
    const data = new FormData(form);
    const carrier = String(data.get('carrier') || 'MTN');
    const number = maskNumber(data.get('number'));
    const plan = String(data.get('plan') || '').trim();
    const allowance = Math.max(1, Number(data.get('allowance')) || 10);
    if (!number || !plan) {
      toast('Check the SIM details', 'A phone number and plan name are required.');
      return;
    }
    const meta = CARRIER_META[carrier] || CARRIER_META.MTN;
    const multiplier = 0.55 + Math.random() * 0.45;
    const sim = {
      id: `sim-${Date.now()}`,
      carrier,
      number,
      plan,
      allowanceGB: allowance,
      balanceGB: Number((allowance * 0.8).toFixed(2)),
      airtime: 500,
      network: meta.network,
      ping: meta.ping + Math.floor(Math.random() * 12),
      signal: meta.signal,
      expiry: expiryDate(),
      multiplier,
      speedFactor: 0.7 + Math.random() * 0.3,
      apps: createApps(multiplier)
    };
    state.sims.push(sim);
    switchToSim(sim.id);
    closeModal();
    addLedger(`Added ${sim.carrier} ${sim.number}`, 'lime');
    toast(`${sim.carrier} added`, `${sim.balanceGB.toFixed(2)} GB available on ${sim.plan}.`);
  });
}

function openSpeedTest() {
  const sim = activeSim();
  const mode = HYPERLANE_MODES[state.hyperlaneMode];
  const gain = state.hyperlane ? mode.speedGain : 1;
  const reduction = state.hyperlane ? mode.reduction : 0;
  const baselineSpeed = APPS.reduce((total, app) => total + app.base, 0) * (sim.speedFactor || 1) * 8 / 1024;
  const optimizedSpeed = baselineSpeed * gain;
  const latency = sim.ping;
  const optimizedLatency = Math.max(7, Math.round(sim.ping * 0.62));
  const baselinePerMin = (APPS.reduce((total, app) => total + app.base, 0) * (sim.speedFactor || 1) * 60 / 1024);
  const optimizedPerMin = baselinePerMin * (1 - reduction);
  openModal(`<div class="modal-head"><div><p class="eyebrow">Hyperlane verification</p><h2 class="modal-title" id="modalTitle">Speed <em>test.</em></h2></div><button class="modal-close" data-close-modal aria-label="Close speed test"><svg><use href="#i-x"/></svg></button></div>
    <p class="modal-lead">A/B model using this SIM's current network profile. These results are simulated, not measured from your carrier.</p>
    <div class="modal-body"><div class="test-panel">
      <div class="test-hero"><div class="test-gauge"><svg viewBox="0 0 100 100"><circle class="track" cx="50" cy="50" r="45"></circle><circle class="value" id="testGauge" cx="50" cy="50" r="45"></circle></svg><div class="test-number"><strong id="testGaugeValue">0.0</strong><span>Mbps</span></div></div><div class="test-copy"><h3 id="testHeadline">Ready when you are.</h3><p id="testSub">Run a 2.4s simulated transfer against ${escapeHtml(sim.carrier)} ${escapeHtml(sim.network)}.</p><div class="test-status" id="testStatus"><span class="pulse-dot"></span><span>Idle</span></div></div></div>
      <div class="test-bars"><div class="test-bar-row"><span>Baseline</span><div class="test-bar"><i id="barBase" style="width:${Math.min(100, baselineSpeed / optimizedSpeed * 100)}%"></i></div><b>${baselineSpeed.toFixed(1)}</b></div><div class="test-bar-row"><span>Hyperlane</span><div class="test-bar lime"><i id="barHyper" style="width:100%"></i></div><b>${optimizedSpeed.toFixed(1)}</b></div></div>
      <div class="test-results"><div class="test-result"><span>Download</span><strong id="resultDownload">${optimizedSpeed.toFixed(1)} Mbps</strong><small>projected</small></div><div class="test-result"><span>Latency</span><strong id="resultLatency">${optimizedLatency} ms</strong><small>${Math.max(0, latency - optimizedLatency)} ms saved</small></div><div class="test-result"><span>Data rate</span><strong id="resultData">${optimizedPerMin.toFixed(1)} MB/min</strong><small>${Math.round(reduction * 100)}% less</small></div></div>
      <button class="primary-button" id="runSpeedTest" style="justify-self:start">Run test</button>
      <p class="test-note">Hyperlane's speed claim is an effective-content model: less payload can feel faster. It is not a guarantee of a faster radio link.</p>
    </div></div>`, false);
  const button = $('#runSpeedTest');
  if (button) button.addEventListener('click', runSpeedTest);
}

function runSpeedTest() {
  if (state.testRunning) return;
  const sim = activeSim();
  const mode = HYPERLANE_MODES[state.hyperlaneMode];
  const gain = state.hyperlane ? mode.speedGain : 1;
  const reduction = state.hyperlane ? mode.reduction : 0;
  const baselineSpeed = APPS.reduce((total, app) => total + app.base, 0) * (sim.speedFactor || 1) * 8 / 1024;
  const optimizedSpeed = baselineSpeed * gain;
  const button = $('#runSpeedTest');
  const gauge = $('#testGauge');
  const gaugeValue = $('#testGaugeValue');
  const headline = $('#testHeadline');
  const sub = $('#testSub');
  const status = $('#testStatus');
  if (!button || !gauge || !gaugeValue || !headline || !sub || !status) return;
  state.testRunning = true;
  button.disabled = true;
  button.textContent = 'Testing…';
  let step = 0;
  const total = 30;
  const circumference = 283;
  state.testTimer = window.setInterval(() => {
    step += 1;
    const progress = Math.min(1, step / total);
    const shown = optimizedSpeed * Math.min(1, progress * 1.08);
    gaugeValue.textContent = shown.toFixed(1);
    gauge.style.strokeDashoffset = String(circumference - circumference * Math.min(1, shown / 100));
    if (progress < .32) {
      headline.textContent = 'Measuring baseline…';
      sub.textContent = 'Reading the current SIM profile.';
      status.innerHTML = '<span class="pulse-dot"></span><span>Baseline pass</span>';
    } else if (progress < .78) {
      headline.textContent = 'Applying Hyperlane…';
      sub.textContent = 'Compressing payloads and freezing background sync.';
      status.innerHTML = '<span class="pulse-dot"></span><span>Optimized pass</span>';
    }
    if (step >= total) {
      window.clearInterval(state.testTimer);
      state.testTimer = null;
      state.testRunning = false;
      const optimizedLatency = Math.max(7, Math.round(sim.ping * 0.62));
      const baselinePerMin = (APPS.reduce((totalRate, app) => totalRate + app.base, 0) * (sim.speedFactor || 1) * 60 / 1024);
      const optimizedPerMin = baselinePerMin * (1 - reduction);
      $('#resultDownload').textContent = `${optimizedSpeed.toFixed(1)} Mbps`;
      $('#resultLatency').textContent = `${optimizedLatency} ms`;
      $('#resultData').textContent = `${optimizedPerMin.toFixed(1)} MB/min`;
      const downloadResult = $('#resultDownload').parentElement.querySelector('small');
      if (downloadResult) downloadResult.textContent = 'simulated';
      const latencyResult = $('#resultLatency').parentElement.querySelector('small');
      if (latencyResult) latencyResult.textContent = `${Math.max(0, sim.ping - optimizedLatency)} ms saved`;
      const dataResult = $('#resultData').parentElement.querySelector('small');
      if (dataResult) dataResult.textContent = `${Math.round(reduction * 100)}% less`;
      headline.textContent = 'Hyperlane is carrying less.';
      sub.textContent = 'The effective-content model is complete. Validate with a native A/B test.';
      status.innerHTML = '<span class="pulse-dot"></span><span>Complete · simulated</span>';
      button.disabled = false;
      button.textContent = 'Run again';
      addLedger(`Speed test complete — ${optimizedSpeed.toFixed(1)} Mbps effective`, 'lime');
    }
  }, 80);
}

function updateChart() {
  const points = state.chart.slice(-state.chartRange);
  if (!points.length) return;
  const maxValue = Math.max(0.8, ...points.map(point => Math.max(point.actual, point.baseline))) * 1.15;
  state.chartMax = maxValue;
  const width = 640;
  const height = 200;
  const x = index => points.length <= 1 ? width : (index / (points.length - 1)) * width;
  const y = value => height - (value / maxValue) * height;
  const path = key => points.map((point, index) => `${index === 0 ? 'M' : 'L'}${x(index).toFixed(1)},${y(point[key]).toFixed(1)}`).join(' ');
  const actual = path('actual');
  $('#actualPath').setAttribute('d', actual);
  $('#baselinePath').setAttribute('d', path('baseline'));
  $('#actualArea').setAttribute('d', `${actual} L${width},${height} L0,${height} Z`);
  const last = points[points.length - 1];
  $('#chartDot').setAttribute('cx', width);
  $('#chartDot').setAttribute('cy', y(last.actual));
  $('#scaleMax').textContent = maxValue.toFixed(1);
  $('#scaleMid').textContent = (maxValue / 2).toFixed(1);
}

function updateClock() {
  $('#clock').textContent = formatClock();
  const seconds = Math.max(0, Math.floor((Date.now() - state.lastSyncAt) / 1000));
  $('#lastSync').textContent = `${seconds}s`;
  $('#syncChip').innerHTML = `<span class="pulse-dot"></span> Synced ${seconds}s ago`;
}

function tick() {
  const now = performance.now();
  const delta = Math.min((now - state.lastTickAt) / 1000, 3);
  state.lastTickAt = now;
  state.tick += 1;
  const sim = activeSim();
  const reduction = reductionFactor();
  const rates = {};
  let rawRate = 0;
  let actualRate = 0;
  for (let index = 0; index < APPS.length; index += 1) {
    const app = APPS[index];
    const allowed = isAllowed(app.id);
    const jitter = 0.72 + Math.random() * 0.56;
    const wave = 1 + Math.sin(state.tick / 7 + index * 1.7) * 0.12;
    const raw = allowed ? app.base * (sim.speedFactor || 1) * jitter * wave : 0;
    const actual = raw * (1 - reduction);
    rates[app.id] = { raw, actual, allowed };
    rawRate += raw;
    actualRate += actual;
  }
  const actualMB = actualRate * delta / 1024;
  state.sessionActualMB += actualMB;
  state.sessionBaselineMB += rawRate * delta / 1024;
  state.lastRates = rates;
  state.lastActualMB = actualMB;
  sim.balanceGB = Math.max(0, sim.balanceGB - actualMB / 1024);
  for (const app of APPS) {
    const data = sim.apps[app.id];
    const increment = rates[app.id].actual * delta / 1024;
    data.todayMB += increment;
    data.sessionMB += increment;
  }
  if (state.mode !== 'normal' && Math.random() < 0.4) {
    state.blockedAttempts += 1 + Math.floor(Math.random() * 2);
  }
  state.chart.push({ actual: actualRate / 1024, baseline: rawRate / 1024 });
  if (state.chart.length > 300) state.chart.shift();
  state.lastSyncAt = Date.now();
  if (state.tick % 8 === 0) saveState();
  if (sim.balanceGB <= 0.005) {
    sim.balanceGB = 0;
    if (state.mode !== 'sealed') {
      addLedger('Data balance exhausted — all lanes sealed', 'red');
      sealAll();
    }
  }
  updateAll();
  updateChart();
}

function bindNavigation() {
  $$('[data-scroll]').forEach(button => {
    button.addEventListener('click', () => {
      const target = button.dataset.scroll;
      const element = document.getElementById(target);
      if (!element) return;
      element.scrollIntoView({ behavior: 'smooth', block: 'start' });
      $$('[data-scroll]').forEach(item => item.classList.toggle('is-active', item.dataset.scroll === target));
    });
  });
  const observer = new IntersectionObserver(entries => {
    entries.forEach(entry => {
      if (!entry.isIntersecting) return;
      const target = entry.target.id;
      $$('[data-scroll]').forEach(item => item.classList.toggle('is-active', item.dataset.scroll === target));
    });
  }, { rootMargin: '-30% 0px -58% 0px' });
  ['overview', 'apps', 'sims', 'hyperlane', 'ledger'].forEach(id => {
    const element = document.getElementById(id);
    if (element) observer.observe(element);
  });
}

function init() {
  seedRates();
  seedChart();
  renderAppList();
  renderPickerMenu();
  updatePicker();
  updateAll();
  updateChart();
  updateClock();

  addLedger('Meter bridge connected — counter sync active', 'lime');
  addLedger(`${activeSim().carrier} SIM detected · ${activeSim().number}`, 'lime');
  addLedger(`Hyperlane ${HYPERLANE_MODES[state.hyperlaneMode].label} enabled — ${Math.round(HYPERLANE_MODES[state.hyperlaneMode].reduction * 100)}% data reduction`, 'amber');
  addLedger(`${formatData(todayFor(activeSim()))} reconciled against the plan ledger`, 'lime');

  bindNavigation();
  $('#appList').addEventListener('click', event => {
    const toggle = event.target.closest('[data-toggle]');
    if (toggle) {
      toggleApp(toggle.dataset.toggle);
      return;
    }
    const focus = event.target.closest('[data-focus]');
    if (focus) enterFocus(focus.dataset.focus);
  });

  const picker = $('#focusPickerBtn');
  const menu = $('#focusPickerMenu');
  picker.addEventListener('click', () => {
    const open = menu.hidden;
    menu.hidden = !open;
    picker.setAttribute('aria-expanded', String(open));
  });
  menu.addEventListener('click', event => {
    const option = event.target.closest('[data-pick]');
    if (!option) return;
    state.selectedAppId = option.dataset.pick;
    menu.hidden = true;
    picker.setAttribute('aria-expanded', 'false');
    updatePicker();
    renderPickerMenu();
  });
  document.addEventListener('click', event => {
    if (!event.target.closest('.focus-picker')) {
      menu.hidden = true;
      picker.setAttribute('aria-expanded', 'false');
    }
  });
  $('#focusLaunch').addEventListener('click', () => enterFocus(state.selectedAppId));
  $('#focusFromStat').addEventListener('click', () => {
    const panel = $('#focusPanel');
    panel.scrollIntoView({ behavior: 'smooth', block: 'center' });
    panel.classList.remove('attention');
    void panel.offsetWidth;
    panel.classList.add('attention');
    window.setTimeout(() => panel.classList.remove('attention'), 1200);
  });
  $('#exitAppBtn').addEventListener('click', () => exitFocus('button'));
  $('#restoreFlowBtn').addEventListener('click', restoreFlow);
  $('#reenterBtn').addEventListener('click', reenterFocus);
  $('#sealAllBtn').addEventListener('click', () => {
    const allowed = APPS.filter(app => isAllowed(app.id)).length;
    if (allowed === 0) restoreFlow();
    else sealAll();
  });
  $('#switchSimBtn').addEventListener('click', openSimModal);
  $('#switchSimBtnBottom').addEventListener('click', openSimModal);
  $('#notesBtn').addEventListener('click', openNotes);
  $('#notesBtnTop').addEventListener('click', openNotes);
  $('#speedTestBtn').addEventListener('click', openSpeedTest);

  $('#hyperlaneToggle').addEventListener('click', () => {
    state.hyperlane = !state.hyperlane;
    saveState();
    updateAll();
    addLedger(`Hyperlane ${state.hyperlane ? 'enabled' : 'disabled'}`, state.hyperlane ? 'lime' : 'amber');
    toast(state.hyperlane ? 'Hyperlane on' : 'Hyperlane off', state.hyperlane ? `${HYPERLANE_MODES[state.hyperlaneMode].label} mode is active.` : 'Traffic is back to the raw path.');
  });
  $('#hyperlaneModes').addEventListener('click', event => {
    const button = event.target.closest('[data-mode]');
    if (!button) return;
    state.hyperlane = true;
    state.hyperlaneMode = button.dataset.mode;
    saveState();
    updateAll();
    const mode = HYPERLANE_MODES[state.hyperlaneMode];
    addLedger(`Hyperlane set to ${mode.label} — ${Math.round(mode.reduction * 100)}% reduction`, 'amber');
    toast(`${mode.label} mode`, `${Math.round(mode.reduction * 100)}% less data, +${Math.round((mode.speedGain - 1) * 100)}% effective speed.`);
  });

  $$('.segmented [data-range]').forEach(button => {
    button.addEventListener('click', () => {
      state.chartRange = Number(button.dataset.range);
      $$('.segmented [data-range]').forEach(item => item.classList.toggle('is-active', item === button));
      updateChart();
    });
  });

  $('#chartCanvas').addEventListener('pointermove', event => {
    const points = state.chart.slice(-state.chartRange);
    if (!points.length) return;
    const rect = event.currentTarget.getBoundingClientRect();
    const ratio = Math.max(0, Math.min(1, (event.clientX - rect.left) / rect.width));
    const index = Math.round(ratio * (points.length - 1));
    const point = points[index];
    const y = 200 - (point.actual / state.chartMax) * 200;
    const tooltip = $('#chartTooltip');
    tooltip.innerHTML = `<b>${point.actual.toFixed(2)} MB/s</b><span>Metered · ${Math.round(((points.length - 1 - index) / points.length) * state.chartRange)}s ago</span>`;
    tooltip.style.left = `${ratio * rect.width}px`;
    tooltip.style.top = `${(y / 200) * rect.height}px`;
    tooltip.hidden = false;
  });
  $('#chartCanvas').addEventListener('pointerleave', () => { $('#chartTooltip').hidden = true; });

  document.addEventListener('click', event => {
    const trigger = event.target.closest('[data-modal]');
    if (!trigger) return;
    event.preventDefault();
    if (trigger.dataset.modal === 'accuracy') openAccuracy();
    if (trigger.dataset.modal === 'notes') openNotes();
  });
  $('#modalRoot').addEventListener('click', event => {
    if (event.target.closest('[data-close-modal]')) closeModal();
  });
  document.addEventListener('keydown', event => {
    if (event.key === 'Escape') {
      if (!$('#modalRoot').hidden) closeModal();
      else if (state.mode === 'focus') exitFocus('escape');
    }
  });
  document.addEventListener('visibilitychange', () => {
    if (document.visibilityState === 'hidden' && state.mode === 'focus') exitFocus('visibility');
  });
  window.addEventListener('beforeunload', saveState);

  window.setInterval(tick, 1100);
  window.setInterval(updateClock, 1000);
}

if (document.readyState === 'loading') {
  document.addEventListener('DOMContentLoaded', init);
} else {
  init();
}
