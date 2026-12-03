const MODULE_ROLES = ["ORCHESTRATOR", "ANALYST", "HUMAN_CENTERED_TRANSFORMATION_ARCHITECT", "OPEN_SOURCE_SPECIALIST", "ARCHITECT", "UX_UI_DESIGNER", "DEVELOPER", "TEST_SPECIALIST", "SECURITY_SPECIALIST", "AUDITOR", "DEVOPS", "HUMAN_APPROVER"];
const PILOT_ACTORS = [
  { id: 'human-maintainer-1', label: 'Maintainer (human-maintainer-1)', token: 'pilot-maint-token-01' },
  { id: 'human-approver-1', label: 'Human Approver (human-approver-1)', token: 'pilot-approver-token-01' },
  { id: 'orch-human-1', label: 'Orchestrator (orch-human-1)', token: 'pilot-orch-token-01' },
  { id: 'human-dev-1', label: 'Developer (human-dev-1)', token: 'pilot-dev-token-01' },
  { id: 'ai-worker-codex-sim', label: 'AI Worker Codex (ai-worker-codex-sim)', token: 'pilot-ai-codex-token-01' },
  { id: 'human-sec-reviewer-1', label: 'Independent Reviewer (human-sec-reviewer-1)', token: 'pilot-reviewer-token-01' },
  { id: 'human-other-proj', label: 'Other Project Actor (human-other-proj)', token: 'pilot-other-token-01' }
];

PILOT_ACTORS.push(...MODULE_ROLES.map(role => ({
  id: `demo-${role.toLowerCase()}`, label: `Demo ${role}`,
  token: `pilot-${role.toLowerCase()}-demo-only`
})));

const BASE_PATH = window.location.pathname.startsWith('/nextdeveloper') ? '/nextdeveloper' : '';

const state = {
  lang: localStorage.getItem('nd_lang') || 'en',
  activeTab: 'factory',
  dict: {},
  config: null,
  oidcMode: false,
  accessToken: sessionStorage.getItem('nd_access_token') || null,
  pilotActor: PILOT_ACTORS[0],
  tasks: [],
  selectedTaskId: null,
  selectedDetail: null,
  integrationStatus: null,
  modules: [],
  providers: [],
  roles: [],
  outbox: []
};

function apiUrl(subPath) {
  return `${BASE_PATH}${subPath}`;
}

function t(key) {
  return state.dict[key] || key;
}

async function loadTranslations(lang) {
  const safeLang = ['tr', 'en', 'de', 'ar'].includes(lang) ? lang : 'en';
  const res = await fetch(`${BASE_PATH}/assets/i18n/${safeLang}.json`, { cache: 'no-store' });
  state.dict = await res.json();
  state.lang = safeLang;
  localStorage.setItem('nd_lang', safeLang);
  document.documentElement.lang = safeLang;
  document.documentElement.dir = safeLang === 'ar' ? 'rtl' : 'ltr';
  document.querySelectorAll('[data-i18n]').forEach((el) => {
    const k = el.getAttribute('data-i18n');
    if (state.dict[k]) el.textContent = state.dict[k];
  });
  document.querySelectorAll('[data-i18n-placeholder]').forEach((el) => {
    const k = el.getAttribute('data-i18n-placeholder');
    if (state.dict[k]) el.setAttribute('placeholder', state.dict[k]);
  });
  document.querySelectorAll('[data-i18n-default]').forEach((el) => {
    const k = el.getAttribute('data-i18n-default');
    if (state.dict[k] && el.dataset.userEdited !== 'true') {
      el.value = state.dict[k];
    }
  });
  document.querySelectorAll('.lang-btn').forEach((btn) => {
    btn.classList.toggle('active', btn.dataset.lang === safeLang);
  });
  const toggleBtn = document.getElementById('sidebar-toggle');
  if (toggleBtn) toggleBtn.setAttribute('aria-label', t('menuToggle'));
  const portalLink = document.getElementById('portal-home-link');
  if (portalLink) portalLink.setAttribute('aria-label', t('portalHome'));
}

function hideToast() {
  const el = document.getElementById('feedback-toast');
  if (el) el.className = 'toast hidden';
}

function showToast(msg, isError = false) {
  const el = document.getElementById('feedback-toast');
  el.textContent = msg;
  el.className = `toast ${isError ? 'toast-err' : 'toast-ok'}`;
}

function base64Url(bytes) {
  let s = '';
  bytes.forEach((b) => { s += String.fromCharCode(b); });
  return btoa(s).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

async function startOidcLogin({ silent = false } = {}) {
  const { url, realm, clientId } = state.config.auth;
  const verifier = base64Url(crypto.getRandomValues(new Uint8Array(32)));
  const digest = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(verifier));
  const challenge = base64Url(new Uint8Array(digest));
  const stateVal = base64Url(crypto.getRandomValues(new Uint8Array(16)));

  sessionStorage.setItem('nd_pkce_verifier', verifier);
  sessionStorage.setItem('nd_oidc_state', stateVal);
  if (silent) {
    sessionStorage.setItem('nd_oidc_silent', '1');
  } else {
    sessionStorage.removeItem('nd_oidc_silent');
    sessionStorage.removeItem('nd_signed_out');
    sessionStorage.removeItem('nd_silent_sso_checked');
  }

  const params = new URLSearchParams({
    client_id: clientId,
    redirect_uri: `${window.location.origin}${BASE_PATH}/auth/callback`,
    response_type: 'code',
    scope: 'openid profile email',
    state: stateVal,
    code_challenge: challenge,
    code_challenge_method: 'S256'
  });
  if (silent) {
    params.set('prompt', 'none');
  }
  window.location.href = `${url.replace(/\/+$/, '')}/realms/${realm}/protocol/openid-connect/auth?${params}`;
}

function isTokenExpiredOrExpiring(token, skewSeconds = 30) {
  const payload = parseJwtPayload(token);
  if (!payload || typeof payload.exp !== 'number') return true;
  return payload.exp <= Math.floor(Date.now() / 1000) + skewSeconds;
}

function clearOidcTokens() {
  sessionStorage.removeItem('nd_access_token');
  sessionStorage.removeItem('nd_refresh_token');
  sessionStorage.removeItem('nd_id_token');
  state.accessToken = null;
}

async function refreshAccessToken() {
  const refreshToken = sessionStorage.getItem('nd_refresh_token');
  if (!refreshToken || !state.config?.auth) return false;
  try {
    const { url, realm, clientId } = state.config.auth;
    const tokenUrl = `${url.replace(/\/+$/, '')}/realms/${realm}/protocol/openid-connect/token`;
    const resp = await fetch(tokenUrl, {
      method: 'POST',
      headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
      body: new URLSearchParams({
        grant_type: 'refresh_token',
        client_id: clientId,
        refresh_token: refreshToken
      })
    });
    const data = await resp.json();
    if (!resp.ok || !data.access_token) {
      clearOidcTokens();
      return false;
    }
    state.accessToken = data.access_token;
    sessionStorage.setItem('nd_access_token', data.access_token);
    if (data.refresh_token) sessionStorage.setItem('nd_refresh_token', data.refresh_token);
    if (data.id_token) sessionStorage.setItem('nd_id_token', data.id_token);
    sessionStorage.removeItem('nd_signed_out');
    sessionStorage.removeItem('nd_silent_sso_checked');
    return true;
  } catch {
    return false;
  }
}

async function handleOidcCallbackIfPresent() {
  if (!window.location.pathname.startsWith(`${BASE_PATH}/auth/callback`)) {
    return { handled: false, signedIn: false };
  }
  const params = new URLSearchParams(window.location.search);
  const error = params.get('error');
  const wasSilent = sessionStorage.getItem('nd_oidc_silent') === '1';
  sessionStorage.removeItem('nd_oidc_silent');

  if (error) {
    sessionStorage.removeItem('nd_pkce_verifier');
    sessionStorage.removeItem('nd_oidc_state');
    if (wasSilent && ['login_required', 'interaction_required', 'consent_required'].includes(error)) {
      sessionStorage.setItem('nd_silent_sso_checked', '1');
    } else {
      showToast(`OIDC login error: ${params.get('error_description') || error}`, true);
    }
    window.history.replaceState({}, '', `${BASE_PATH}/`);
    return { handled: true, signedIn: false };
  }

  const code = params.get('code');
  const returnedState = params.get('state');
  const expectedState = sessionStorage.getItem('nd_oidc_state');
  const verifier = sessionStorage.getItem('nd_pkce_verifier');

  if (!code || !verifier || returnedState !== expectedState) {
    if (!wasSilent) {
      showToast('OIDC callback state/PKCE verification failed.', true);
    }
    sessionStorage.setItem('nd_silent_sso_checked', '1');
    window.history.replaceState({}, '', `${BASE_PATH}/`);
    return { handled: true, signedIn: false };
  }

  const { url, realm, clientId } = state.config.auth;
  const tokenUrl = `${url.replace(/\/+$/, '')}/realms/${realm}/protocol/openid-connect/token`;
  const resp = await fetch(tokenUrl, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({
      grant_type: 'authorization_code',
      client_id: clientId,
      code,
      redirect_uri: `${window.location.origin}${BASE_PATH}/auth/callback`,
      code_verifier: verifier
    })
  });
  const data = await resp.json();
  if (!resp.ok || !data.access_token) {
    showToast(`OIDC token exchange failed: ${data.error_description || data.error || resp.status}`, true);
    sessionStorage.setItem('nd_silent_sso_checked', '1');
    window.history.replaceState({}, '', `${BASE_PATH}/`);
    return { handled: true, signedIn: false };
  }
  state.accessToken = data.access_token;
  sessionStorage.setItem('nd_access_token', data.access_token);
  if (data.refresh_token) sessionStorage.setItem('nd_refresh_token', data.refresh_token);
  if (data.id_token) sessionStorage.setItem('nd_id_token', data.id_token);
  sessionStorage.removeItem('nd_signed_out');
  sessionStorage.removeItem('nd_silent_sso_checked');
  window.history.replaceState({}, '', `${BASE_PATH}/`);
  return { handled: true, signedIn: true };
}

function parseJwtPayload(token) {
  try {
    const part = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/');
    return JSON.parse(atob(part));
  } catch { return null; }
}

function signOutOidc() {
  const idToken = sessionStorage.getItem('nd_id_token');
  clearOidcTokens();
  sessionStorage.setItem('nd_signed_out', '1');
  sessionStorage.removeItem('nd_silent_sso_checked');
  sessionStorage.removeItem('nd_oidc_silent');
  const { url, realm } = state.config.auth;
  const params = new URLSearchParams({ post_logout_redirect_uri: `${window.location.origin}${BASE_PATH}/` });
  if (idToken) params.set('id_token_hint', idToken);
  window.location.href = `${url.replace(/\/+$/, '')}/realms/${realm}/protocol/openid-connect/logout?${params}`;
}

function authHeaders() {
  if (state.oidcMode && state.accessToken) {
    return { Authorization: `Bearer ${state.accessToken}` };
  }
  return { 'X-ND-Actor-Id': state.pilotActor.id, 'X-ND-Actor-Token': state.pilotActor.token };
}

async function apiFetch(path, options = {}, retriedAfterRefresh = false) {
  if (state.oidcMode && state.accessToken && isTokenExpiredOrExpiring(state.accessToken)) {
    await refreshAccessToken();
  }
  const headers = { 'Content-Type': 'application/json', ...authHeaders(), ...(options.headers || {}) };
  const res = await fetch(apiUrl(path), { ...options, headers });
  const text = await res.text();
  let json = null;
  try { json = text ? JSON.parse(text) : null; } catch { json = { raw: text }; }
  if (!res.ok) {
    if (res.status === 401 && state.oidcMode) {
      if (!retriedAfterRefresh && await refreshAccessToken()) {
        return apiFetch(path, options, true);
      }
      clearOidcTokens();
      if (sessionStorage.getItem('nd_signed_out') !== '1' && sessionStorage.getItem('nd_silent_sso_checked') !== '1') {
        await startOidcLogin({ silent: true });
        return null;
      }
      renderAuthControls();
      renderTaskList();
      if (state.activeTab === 'providers') renderSignInCard('providers-grid');
      if (state.activeTab === 'outbox') renderSignInCard('outbox-list');
      throw new Error(t('signInRequiredTab'));
    }
    throw new Error(`[${json?.errorCode || `HTTP_${res.status}`}] ${json?.message || text || res.status}`);
  }
  return json;
}

function initialsOf(name) {
  return String(name || 'NL')
    .split(/[._\-\s@]+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((part) => part.charAt(0).toUpperCase())
    .join('') || 'NL';
}

function renderAuthControls() {
  const box = document.getElementById('auth-controls');
  box.innerHTML = '';
  if (state.oidcMode) {
    if (state.accessToken) {
      const payload = parseJwtPayload(state.accessToken);
      const displayName = payload?.name || payload?.preferred_username || payload?.sub || 'NextID User';
      const chip = document.createElement('div');
      chip.className = 'profile-chip';
      const avatar = document.createElement('span');
      avatar.className = 'avatar';
      avatar.setAttribute('aria-hidden', 'true');
      avatar.textContent = initialsOf(displayName);
      const nameEl = document.createElement('span');
      nameEl.className = 'profile-name';
      nameEl.textContent = displayName;
      nameEl.title = displayName;
      const btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'profile-logout';
      btn.textContent = t('signOut');
      btn.onclick = signOutOidc;
      chip.append(avatar, nameEl, btn);
      box.append(chip);
    } else {
      const btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'btn btn-primary';
      btn.textContent = t('signIn');
      btn.onclick = startOidcLogin;
      box.append(btn);
    }
    return;
  }
  const label = document.createElement('span');
  label.className = 'actor-label';
  label.textContent = `${t('actorLabel')}:`;
  const select = document.createElement('select');
  select.setAttribute('aria-label', t('actorLabel'));
  PILOT_ACTORS.forEach((a) => {
    const opt = document.createElement('option');
    opt.value = a.id; opt.textContent = a.label; opt.selected = a.id === state.pilotActor.id;
    select.append(opt);
  });
  select.onchange = () => {
    state.pilotActor = PILOT_ACTORS.find((a) => a.id === select.value) || PILOT_ACTORS[0];
    showToast(`${t('actorLabel')}: ${state.pilotActor.id}`);
  };
  box.append(label, select);
}

function switchTab(tab) {
  state.activeTab = tab;
  hideToast();
  document.querySelectorAll('.tab-btn').forEach((btn) => {
    const active = btn.dataset.tab === tab;
    btn.classList.toggle('active', active);
    btn.setAttribute('aria-selected', String(active));
  });
  ['factory', 'roles', 'providers', 'outbox'].forEach((id) => {
    document.getElementById(`tab-${id}`).classList.toggle('hidden', id !== tab);
  });
  if (tab === 'roles') loadRoles();
  if (tab === 'providers') loadProvidersAndContracts();
  if (tab === 'outbox') loadOutbox();
}

function translateSectionTitle(section) {
  const keyMap = {
    'Kontrol Merkezi': 'sectionControlCenter',
    'Kimlik ve Yetki': 'sectionIdentity',
    'Süreçler': 'sectionProcesses',
    'Veri ve Katılım': 'sectionData',
    'Operasyon': 'sectionOperations',
    'Analiz ve Sistem': 'sectionSystem'
  };
  const key = keyMap[section];
  return key ? t(key) : section;
}

function renderSidebarModules() {
  const nav = document.getElementById('nextlife-modules');
  if (!nav) return;
  nav.innerHTML = '';

  const homeUrl = state.config?.portalHomeUrl || '/home';
  const sections = [
    {
      title: 'Kontrol Merkezi',
      items: [{ id: 'home', label: t('navDashboard'), url: homeUrl, icon: '⌂', description: t('portalHome') }]
    }
  ];

  const modules = state.modules.length
    ? state.modules
    : [{
      id: 'nextdeveloper',
      label: 'NextDeveloper',
      url: `${BASE_PATH || '/'}`,
      section: 'Analiz ve Sistem',
      icon: 'DV',
      description: t('subtitle')
    }];

  const sectionOrder = [];
  const grouped = new Map();
  modules.forEach((m) => {
    const sec = m.section || 'Analiz ve Sistem';
    if (!grouped.has(sec)) {
      grouped.set(sec, []);
      sectionOrder.push(sec);
    }
    grouped.get(sec).push(m);
  });

  sectionOrder.forEach((title) => {
    sections.push({ title, items: grouped.get(title) });
  });

  sections.forEach((sec) => {
    const sectionEl = document.createElement('section');
    sectionEl.className = 'nav-section';
    const heading = document.createElement('h2');
    heading.textContent = translateSectionTitle(sec.title);
    sectionEl.append(heading);

    sec.items.forEach((item) => {
      const a = document.createElement('a');
      if (item.id === 'nextdeveloper') {
        a.className = 'active';
        a.setAttribute('aria-current', 'page');
      }
      a.href = item.url || '#';
      a.title = item.description || item.label;

      const iconEl = document.createElement('span');
      iconEl.className = 'nav-icon';
      iconEl.setAttribute('aria-hidden', 'true');
      iconEl.textContent = item.icon || String(item.label || 'NL').slice(0, 2).toUpperCase();

      const labelEl = document.createElement('span');
      labelEl.className = 'nav-label';
      labelEl.textContent = item.label;

      a.append(iconEl, labelEl);
      sectionEl.append(a);
    });

    nav.append(sectionEl);
  });
}

async function loadNextLifeModules() {
  try {
    const res = await fetch('/api/modules', { cache: 'no-store' });
    if (res.ok) {
      const data = await res.json();
      state.modules = Array.isArray(data.modules) ? data.modules : [];
    }
  } catch { /* standalone without gateway */ }
  renderSidebarModules();
}

function setupSidebarShell() {
  const sidebar = document.getElementById('nl-sidebar');
  const toggleBtn = document.getElementById('sidebar-toggle');
  const backdrop = document.getElementById('sidebar-backdrop');
  if (!sidebar || !toggleBtn) return;

  const isMobile = () => window.matchMedia('(max-width: 820px)').matches;

  const closeMobile = () => {
    sidebar.classList.remove('open');
    if (backdrop) backdrop.classList.add('hidden');
    if (isMobile()) toggleBtn.setAttribute('aria-pressed', 'false');
  };

  if (localStorage.getItem('nd_sidebar_collapsed') === '1' && !isMobile()) {
    sidebar.classList.add('collapsed');
    toggleBtn.setAttribute('aria-pressed', 'true');
  }

  toggleBtn.onclick = () => {
    if (isMobile()) {
      const opened = sidebar.classList.toggle('open');
      if (backdrop) backdrop.classList.toggle('hidden', !opened);
      toggleBtn.setAttribute('aria-pressed', String(opened));
    } else {
      const collapsed = sidebar.classList.toggle('collapsed');
      localStorage.setItem('nd_sidebar_collapsed', collapsed ? '1' : '0');
      toggleBtn.setAttribute('aria-pressed', String(collapsed));
    }
  };

  if (backdrop) backdrop.onclick = closeMobile;
  document.addEventListener('keydown', (e) => {
    if (e.key === 'Escape' && sidebar.classList.contains('open')) closeMobile();
  });
  window.addEventListener('resize', () => {
    if (!isMobile()) closeMobile();
  });

  const brandLogo = document.getElementById('brand-logo');
  const brandFallback = document.getElementById('brand-fallback');
  if (brandLogo && brandFallback) {
    const showFallback = () => {
      brandLogo.classList.add('hidden');
      brandFallback.classList.remove('hidden');
    };
    brandLogo.addEventListener('error', showFallback);
    if (brandLogo.complete && brandLogo.naturalWidth === 0) showFallback();
  }
}

function renderSignInCard(targetId) {
  const target = document.getElementById(targetId);
  if (!target) return;
  target.innerHTML = '';
  const box = document.createElement('div');
  box.className = 'info-card';
  const p = document.createElement('p');
  p.className = 'muted';
  p.style.margin = '0 0 10px';
  p.textContent = t('signInRequiredTab');
  const btn = document.createElement('button');
  btn.type = 'button';
  btn.className = 'btn btn-primary';
  btn.textContent = t('signIn');
  btn.onclick = startOidcLogin;
  box.append(p, btn);
  target.append(box);
}

function renderContractsGrid() {
  const s = state.integrationStatus || {};
  const grid = document.getElementById('contracts-grid');
  if (!grid) return;
  grid.innerHTML = `
    <div class="info-card"><strong>${escapeHtml(t('nextIdStatusLabel'))}</strong><br/><code>${escapeHtml(s.nextIdOidc?.mode)}</code></div>
    <div class="info-card"><strong>${escapeHtml(t('nextLogStatusLabel'))}</strong><br/><code>${escapeHtml(s.nextLogAudit?.mode)}</code></div>
    <div class="info-card"><strong>${escapeHtml(t('nextHumanStatusLabel'))}</strong><br/><code>${escapeHtml(s.nextHumanOversight?.status)}</code> (verified=${s.nextHumanOversight?.humanCenterednessVerified})<br/><span class="muted">${escapeHtml(s.nextHumanOversight?.fallbackGate)}</span></div>
    <div class="info-card"><strong>${escapeHtml(t('nextContributionStatusLabel'))}</strong><br/><code>${escapeHtml(s.nextContribution?.status)}</code><br/><span class="muted">${escapeHtml(s.nextContribution?.disclosure)}</span></div>
    <div class="info-card"><strong>${escapeHtml(t('nextAiStatusLabel'))}</strong><br/><code>${escapeHtml(s.nextAiGateway?.mode || 'UNCONFIGURED_FAIL_CLOSED')}</code></div>
    <div class="info-card"><strong>${s.aiProviders?.mode === 'NEXTAI_CENTRAL_ONLY' ? 'NextAI · Codex / Gemini' : 'Host CLI Bridge (Codex / Gemini)'}</strong><br/><code>${escapeHtml(s.cliBridge?.status || 'UNCONFIGURED')}</code><br/><span class="muted">codex-cli: ${escapeHtml(s.cliBridge?.providers?.['codex-cli']?.authenticated ? 'authenticated' : (s.cliBridge?.providers?.['codex-cli']?.note || 'unconfigured'))} · gemini-cli: ${escapeHtml(s.cliBridge?.providers?.['gemini-cli']?.authenticated ? 'authenticated' : (s.cliBridge?.providers?.['gemini-cli']?.note || 'unconfigured'))}</span></div>
    <div class="info-card"><strong>GitHub 12-Workspace Bridge (SSH / gh)</strong><br/><code>${escapeHtml(s.githubWorkspaces?.status || 'UNCONFIGURED')}</code><br/><span class="muted">org: ${escapeHtml((s.githubWorkspaces?.allowedOwners || ['human-centered-computing']).join(', '))} · roles: ${s.githubWorkspaces?.reachableCanonicalRoles ?? '—'}/${s.githubWorkspaces?.totalCanonicalRoles ?? 12} · gh PR: ${s.githubWorkspaces?.ghCliAuthenticated ? 'ready' : 'compare-url'}</span></div>
    <div class="info-card"><strong>Isolated Test Runner (Credential-Free)</strong><br/><code>${escapeHtml(s.isolatedTestRunner?.status || 'UNCONFIGURED')}</code><br/><span class="muted">credentialFree=${s.isolatedTestRunner?.credentialFree !== false} · network-internal</span></div>
    <div class="info-card"><strong>NextProject</strong><br/><code>${escapeHtml(s.nextProject?.status || 'UNCONFIGURED')}</code><br/><span class="muted">https://nextlife.harran.edu.tr/nextproject</span></div>
    <div class="info-card"><strong>NextRoadmap</strong><br/><code>${escapeHtml(s.nextRoadmap?.status)}</code></div>
  `;
}

function isActiveMode(value) {
  const upper = String(value || '').toUpperCase();
  return Boolean(upper)
    && !upper.includes('MOCK')
    && !upper.includes('UNAVAILABLE')
    && !upper.includes('DEFERRED')
    && !upper.includes('UNCONFIGURED')
    && !upper.includes('DISABLED')
    && !upper.includes('FAIL');
}

async function loadIntegrationStatus() {
  const strip = document.getElementById('integration-strip');
  try {
    const res = await fetch(apiUrl('/api/v1/integrations/status'), { cache: 'no-store' });
    state.integrationStatus = await res.json();
    const s = state.integrationStatus;
    const idMode = s.nextIdOidc?.mode || 'UNKNOWN';
    const logMode = s.nextLogAudit?.mode || 'UNKNOWN';
    const nhStatus = s.nextHumanOversight?.status || 'UNAVAILABLE_DEFERRED';
    const ncStatus = s.nextContribution?.status || 'LOCAL_MOCK_ADAPTER';
    const adapters = s.aiProviders?.registeredMockAdapters || [];
    if(s.aiProviders?.mode === 'NEXTAI_CENTRAL_ONLY' && (!state.oidcMode || state.accessToken)) {
      try { state.providers = await apiFetch('/api/v1/providers'); } catch { state.providers = []; }
    }

    const disclosure = document.getElementById('disclosure-text');
    if (disclosure) {
      disclosure.textContent = `${t('disclosureBanner')} ${t('nextHumanStatusLabel')}: ${nhStatus} · ${t('nextContributionStatusLabel')}: ${ncStatus}.`;
    }

    const idOnline = isActiveMode(idMode);
    const logOnline = isActiveMode(logMode);
    const nhOnline = isActiveMode(nhStatus);
    const ncOnline = isActiveMode(ncStatus);

    strip.innerHTML = `
      <article class="metric-card ${idOnline ? 'online' : 'info'}">
        <small>${idOnline ? '<i></i>' : ''}${escapeHtml(t('nextIdStatusLabel'))}</small>
        <strong>${escapeHtml(idMode)}</strong>
      </article>
      <article class="metric-card ${logOnline ? 'online' : 'info'}">
        <small>${logOnline ? '<i></i>' : ''}${escapeHtml(t('nextLogStatusLabel'))}</small>
        <strong>${escapeHtml(logMode)}</strong>
      </article>
      <article class="metric-card ${nhOnline ? 'online' : 'warning'}">
        <small>${nhOnline ? '<i></i>' : ''}${escapeHtml(t('nextHumanStatusLabel'))}</small>
        <strong>${escapeHtml(nhStatus)}</strong>
      </article>
      <article class="metric-card ${ncOnline ? 'online' : 'warning'}">
        <small>${ncOnline ? '<i></i>' : ''}${escapeHtml(t('nextContributionStatusLabel'))}</small>
        <strong>${escapeHtml(ncStatus)}</strong>
      </article>
      <article class="metric-card info">
        <small>${escapeHtml(t('adaptersLabel'))}</small>
        <strong>${escapeHtml(adapters.join(', ') || '—')}</strong>
      </article>
    `;
  } catch (err) {
    strip.innerHTML = `<article class="metric-card danger"><small>Status</small><strong>${escapeHtml(err.message)}</strong></article>`;
  }
}

const ROLE_DEFAULT_REPO = {
  ORCHESTRATOR: 'human-centered-computing/nextdeveloper',
  ANALYST: 'human-centered-computing/nextroadmap',
  HUMAN_CENTERED_TRANSFORMATION_ARCHITECT: 'human-centered-computing/nexthumancenteredtransformationarchitect',
  ARCHITECT: 'human-centered-computing/nextarchitecture',
  UX_UI_DESIGNER: 'human-centered-computing/nextdesign',
  DEVELOPER: 'human-centered-computing/nextcode',
  OPEN_SOURCE_SPECIALIST: 'human-centered-computing/nextopensource',
  TEST_SPECIALIST: 'human-centered-computing/nextsecurity',
  SECURITY_SPECIALIST: 'human-centered-computing/nextsecurity',
  AUDITOR: 'human-centered-computing/nextaudit',
  DEVOPS: 'human-centered-computing/nextdevops',
  HUMAN_APPROVER: 'human-centered-computing/nextapproval',
};

async function loadRoles(forceRefresh = false) {
  const wrap = document.getElementById('roles-table-wrap');
  try {
    let rows = [];
    let ghMeta = null;
    if (!state.oidcMode || state.accessToken) {
      try {
        ghMeta = await apiFetch(`/api/v1/github/workspaces${forceRefresh ? '?refresh=1' : ''}`);
        if (Array.isArray(ghMeta?.roleWorkspaces) && ghMeta.roleWorkspaces.length) {
          rows = ghMeta.roleWorkspaces;
        }
      } catch { /* fallback to public /api/v1/roles */ }
    }
    if (!rows.length) {
      const res = await fetch(apiUrl('/api/v1/roles'), { cache: 'no-store' });
      const text = await res.text();
      if (!res.ok) throw new Error(`[HTTP_${res.status}] ${text || res.status}`);
      rows = text ? JSON.parse(text) : [];
    }
    state.roles = rows;
    state.githubWorkspaces = ghMeta;
    const summaryBar = ghMeta
      ? `<div class="card-header" style="margin-bottom:10px">
           <span class="muted">GitHub Org: <code>${escapeHtml((ghMeta.allowedOwners || []).join(', '))}</code> · Connected: <strong>${ghMeta.reachableCanonicalRoles}/${ghMeta.totalCanonicalRoles}</strong> · Transport: <code>${escapeHtml(ghMeta.transport)}</code> · Draft PR CLI: <code>${ghMeta.ghCliAuthenticated ? 'gh authenticated' : 'SSH + Compare URL'}</code></span>
           <button type="button" class="btn btn-ghost" id="refresh-gh-workspaces">🔄 GitHub HEAD Yenile</button>
         </div>`
      : '';
    wrap.innerHTML = `
      ${summaryBar}
      <table class="data-table">
        <thead><tr><th>Role</th><th>Canonical Workspace</th><th>GitHub Repository</th><th>Live HEAD</th><th>Actor Mode</th><th>Action</th></tr></thead>
        <tbody>
          ${rows.map((r) => `
            <tr>
              <td><code>${escapeHtml(r.role)}</code><div class="muted" style="font-size:12px">${escapeHtml(r.responsibility)}</div></td>
              <td><strong>${escapeHtml(r.workspace)}</strong></td>
              <td>${r.githubUrl ? `<a href="${escapeHtml(r.githubUrl)}" target="_blank" rel="noopener noreferrer"><code>${escapeHtml(r.repositoryRef)}</code></a>` : `<code>${escapeHtml(r.repositoryRef || '—')}</code>`}</td>
              <td>${r.reachable
                ? `<span class="badge badge-ok">CONNECTED</span><br/><code>${escapeHtml((r.headSha || '').slice(0, 10))}</code> <span class="muted">(${escapeHtml(r.defaultBranch || 'main')})</span>`
                : `<span class="badge badge-warn">${ghMeta ? 'OFFLINE' : 'SIGN IN'}</span>`}</td>
              <td><span class="badge ${r.humanOnly ? 'badge-warn' : 'badge-ok'}">${r.humanOnly ? 'HUMAN ONLY' : 'Human / AI / Hybrid'}</span></td>
              <td><button type="button" class="btn btn-ghost use-role-repo-btn" data-role="${escapeHtml(r.role)}" data-repo="${escapeHtml(r.repositoryRef || '')}">Görev Hedefi Yap</button></td>
            </tr>
          `).join('')}
        </tbody>
      </table>
    `;
    const refreshBtn = document.getElementById('refresh-gh-workspaces');
    if (refreshBtn) refreshBtn.onclick = () => loadRoles(true);
    wrap.querySelectorAll('.use-role-repo-btn').forEach((btn) => {
      btn.onclick = () => {
        const roleSel = document.getElementById('propose-role');
        const repoInput = document.getElementById('propose-repo');
        if (roleSel && btn.dataset.role) roleSel.value = btn.dataset.role;
        if (repoInput && btn.dataset.repo) repoInput.value = btn.dataset.repo;
        switchTab('factory');
        showToast(`Hedef çalışma alanı seçildi: ${btn.dataset.role} → ${btn.dataset.repo}`);
      };
    });
  } catch (err) { showToast(err.message, true); }
}

async function loadProvidersAndContracts() {
  if (!state.integrationStatus) {
    await loadIntegrationStatus();
  }
  renderContractsGrid();
  if (state.oidcMode && !state.accessToken) {
    renderSignInCard('providers-grid');
    return;
  }
  try {
    state.providers = await apiFetch('/api/v1/providers');
    document.getElementById('providers-grid').innerHTML = (state.integrationStatus?.aiProviders?.mode === 'NEXTAI_CENTRAL_ONLY' ? `<div class="info-card"><a href="/nextai">${escapeHtml(t('providersManagedByNextAI'))}</a></div>` : '') + state.providers.map((p) => `
      <div class="info-card">
        <div class="task-row">
          <strong><code>${escapeHtml(p.providerId)}</code></strong>
          <span class="badge ${p.mockOnly ? 'badge-warn' : 'badge-ok'}">${p.mockOnly ? 'MOCK' : 'CONFIGURABLE'}</span>
        </div>
        <p>${escapeHtml(p.displayName)}</p>
        <div class="muted">Model: <code>${escapeHtml(p.modelVersion)}</code> · ${p.secretReferenceName.startsWith('nextai://') ? escapeHtml(t('providerCostUnverified')) : 'Max cost: $' + p.maxCostPerCallUsd} · Max retries: ${p.maxRetries}</div>
        <div class="muted">Capabilities: <code>${escapeHtml(p.supportedCapabilities.join(', '))}</code></div>
        <div class="muted">Allowed data: <code>${escapeHtml(p.allowedClassifications.join(', '))}</code></div>
        <div class="muted">Config ref: <code>${escapeHtml(p.secretReferenceName)}</code></div>
      </div>
    `).join('');
  } catch (err) { showToast(err.message, true); }
}

async function loadOutbox() {
  if (state.oidcMode && !state.accessToken) {
    renderSignInCard('outbox-list');
    return;
  }
  try {
    state.outbox = await apiFetch('/api/v1/outbox?limit=50');
    document.getElementById('outbox-list').innerHTML = state.outbox.map((o) => `
      <div class="evidence-item">
        <strong>${escapeHtml(o.eventType)}</strong> · task: <code>${escapeHtml(o.taskId)}</code> · status: <code>${escapeHtml(o.status)}</code> · <span class="muted">${escapeHtml(o.createdAt)}</span>
      </div>
    `).join('') || '<div class="muted">—</div>';
  } catch (err) { showToast(err.message, true); }
}

async function loadTasks() {
  if (state.oidcMode && !state.accessToken) {
    document.getElementById('task-list').innerHTML = `<li class="muted">${t('signIn')}</li>`;
    return;
  }
  try {
    state.tasks = await apiFetch('/api/v1/tasks');
    renderTaskList();
    if (state.selectedTaskId) {
      await loadTaskDetail(state.selectedTaskId);
    } else if (state.tasks.length > 0) {
      await loadTaskDetail(state.tasks[0].taskId);
    }
  } catch (err) { showToast(err.message, true); }
}

function renderTaskList() {
  const list = document.getElementById('task-list');
  list.innerHTML = '';
  if (state.oidcMode && !state.accessToken) {
    list.innerHTML = `<li class="muted">${escapeHtml(t('signIn'))}</li>`;
    return;
  }
  if (!state.tasks.length) {
    list.innerHTML = `<li class="muted">${escapeHtml(t('emptyTasks'))}</li>`;
    return;
  }
  state.tasks.forEach((item) => {
    const li = document.createElement('li');
    li.className = `task-item ${item.taskId === state.selectedTaskId ? 'selected' : ''}`;
    li.tabIndex = 0;
    li.innerHTML = `
      <div class="task-row">
        <strong>${escapeHtml(item.title)}</strong>
        <span class="badge badge-state-${item.state}">${item.state}</span>
      </div>
      <div class="muted"><code>${escapeHtml(item.taskId)}</code> · ${escapeHtml(item.projectId)} ${item.currentRevisionId ? `· <code>${escapeHtml(item.currentRevisionId)}</code>` : ''}</div>
    `;
    li.onclick = () => loadTaskDetail(item.taskId);
    li.onkeydown = (e) => { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); loadTaskDetail(item.taskId); } };
    list.append(li);
  });
}

async function loadNextProjects() {
  const sel = document.getElementById('nextproject-select');
  if (!sel) return;
  if (state.oidcMode && !state.accessToken) return;
  try {
    const projects = await apiFetch('/api/v1/nextproject/projects');
    state.nextProjects = Array.isArray(projects) ? projects : [];
    const cur = sel.value;
    sel.innerHTML = `<option value="">— ${state.nextProjects.length ? `NextProject'ten seçin (${state.nextProjects.length} proje)` : 'NextProject henüz boş (elle girin veya proje oluşturun)'} —</option>`
      + state.nextProjects.map((p) =>
        `<option value="${escapeHtml(p.id)}">${escapeHtml(p.title)} [${escapeHtml(p.status || 'DRAFT')}] (${escapeHtml(String(p.id).slice(0, 8))})</option>`
      ).join('');
    if (cur) sel.value = cur;
    document.getElementById('project-source-status').textContent = t('workspaceSelectSource');
  } catch (error) {
    state.nextProjects=[];
    sel.innerHTML='';
    document.getElementById('project-source-status').textContent=t('workspaceSourceUnavailable')+' '+error.message;
  }
}

async function applySelectedNextProject(projectId) {
  if (!projectId) return;
  try {
    const imported = await apiFetch(`/api/v1/nextproject/projects/${encodeURIComponent(projectId)}/factory-export`);
    state.projectSource=imported;
    const p=imported.project;
    document.getElementById('project-source-status').textContent = t('workspaceSourceVersion')+': '+imported.sourceVersion;
    const projInput = document.getElementById('propose-project-id');
    const titleInput = document.getElementById('propose-title');
    const needInput = document.getElementById('propose-need');
    const purposeInput = document.getElementById('propose-purpose');
    const benefitInput = document.getElementById('propose-benefit');
    if (projInput) {projInput.value=p.id || projectId;projInput.readOnly=true;}
    if(titleInput)titleInput.readOnly=true;
    if(needInput)needInput.readOnly=true;
    if (titleInput) titleInput.value = p.title || '';
    if (needInput) {
      needInput.value = p.baseline
        ? `${p.problem || ''}\nMevcut Durum (Baseline): ${p.baseline}`.trim()
        : (p.problem || '');
    }
    if (purposeInput) {
      purposeInput.value = `NextProject (${p.id || projectId}) kapsamında 12 kanonik rol ile doğrulanmış yazılım üretimi`;
      purposeInput.dataset.userEdited = 'true';
    }
    if (benefitInput) {
      benefitInput.value = p.expected_benefit || p.expectedBenefit || 'Expected benefit from NextProject (unverified until NextResult)';
      benefitInput.dataset.userEdited = 'true';
    }
    showToast(`NextProject yüklendi: ${p.title}`);
  } catch (err) { showToast(err.message, true); }
}

async function startFactoryJob(operation,request) {
  const task=state.selectedTaskId;
  const active=(state.selectedJobs || []).find(job=>['QUEUED','RUNNING'].includes(job.state));
  if(active) {pollFactoryJob(task,active.job_id);return active;}
  const job=await apiFetch(`/api/v1/tasks/${encodeURIComponent(task)}/jobs`,{
    method:'POST',headers:{'Idempotency-Key':crypto.randomUUID()},body:JSON.stringify({operation,...request})
  });
  state.selectedJobs=[job];pollFactoryJob(task,job.job_id);return job;
}
function pollFactoryJob(task,job) {
  clearTimeout(state.jobPollTimer);
  state.jobPollTimer=setTimeout(async()=>{
    if(state.selectedTaskId!==task)return;
    try {
      const current=await apiFetch(`/api/v1/tasks/${encodeURIComponent(task)}/jobs/${encodeURIComponent(job)}`);
      state.selectedJobs=[current];
      if(['QUEUED','RUNNING'].includes(current.state)) {const status=document.getElementById('job-status');if(status)status.textContent=t('workspaceJob')+': '+current.state;pollFactoryJob(task,job);}
      else {await loadTaskDetail(task);showToast(current.error_message || t('workspaceJobFinished'),current.state!=='SUCCEEDED');}
    } catch(error){showToast(error.message,true);}
  },1500);
}

async function loadTaskDetail(taskId) {
  state.selectedTaskId = taskId;
  renderTaskList();
  try {
    const [detail, stages, reports, history, delivery, jobs, binding] = await Promise.all([
      apiFetch(`/api/v1/tasks/${encodeURIComponent(taskId)}`),
      apiFetch(`/api/v1/tasks/${encodeURIComponent(taskId)}/role-stages`),
      apiFetch(`/api/v1/tasks/${encodeURIComponent(taskId)}/module-reports`),
      apiFetch(`/api/v1/tasks/${encodeURIComponent(taskId)}/role-stages/history`),
      apiFetch(`/api/v1/tasks/${encodeURIComponent(taskId)}/delivery`),
      apiFetch(`/api/v1/tasks/${encodeURIComponent(taskId)}/jobs`),
      apiFetch(`/api/v1/tasks/${encodeURIComponent(taskId)}/project-binding`)
    ]);
    state.selectedDetail = detail;
    state.moduleReports = reports;
    state.delivery = delivery;
    state.selectedJobs = jobs;state.projectBinding=binding;
    state.stageHistory = history;
    state.selectedRoleStages = Array.isArray(stages) ? stages : [];
    renderTaskDetail();
    const active=jobs.find(job=>['QUEUED','RUNNING'].includes(job.state));
    if(active)pollFactoryJob(taskId,active.job_id);
  } catch (err) { showToast(err.message, true); }
}

function renderUnifiedDiff(diffText) {
  if (!diffText) return '<span class="muted">No diff recorded yet.</span>';
  return diffText.split('\n').map((line) => {
    const safe = escapeHtml(line);
    if (line.startsWith('+') && !line.startsWith('+++')) return `<span class="diff-add">${safe}</span>`;
    if (line.startsWith('-') && !line.startsWith('---')) return `<span class="diff-del">${safe}</span>`;
    if (line.startsWith('@@')) return `<span class="diff-hunk">${safe}</span>`;
    return `<span>${safe}</span>\n`;
  }).join('');
}

function renderTaskDetail() {
  const container = document.getElementById('task-detail');
  const d = state.selectedDetail;
  if (!d) return;
  const task = d.task;
  const spec = task.spec;
  const rev = task.currentRevisionId || 'rev-v1';
  const contribution = d.contributionSummary || {};
  const latestRun = (d.pipelineRuns && d.pipelineRuns.length > 0) ? d.pipelineRuns[0] : null;
  const s = state.integrationStatus || {};
  const isLocalOnlyData = spec.dataClassification === 'CONFIDENTIAL' || spec.dataClassification === 'RESTRICTED';
  const codexReady = Boolean(s.cliBridge?.providers?.['codex-cli']?.authenticated);
  const localLlmReady = Boolean(s.aiProviders?.localLlmConfigured);
  const centralOnly = state.oidcMode || s.aiProviders?.mode === 'NEXTAI_CENTRAL_ONLY';
  let defaultProducer = isLocalOnlyData
    ? (localLlmReady || centralOnly ? 'local-llm' : 'mock-codex')
    : (codexReady ? 'codex-cli' : (localLlmReady || centralOnly ? 'local-llm' : 'mock-codex'));
  let defaultReviewer = localLlmReady || centralOnly ? 'local-llm' : 'mock-gemini';
  const readyProviders=state.providers.filter(p=>p.enabled!==false && !p.displayName.includes('unavailable') && p.allowedClassifications.includes(spec.dataClassification));
  if(centralOnly){if(!readyProviders.some(p=>p.providerId===defaultProducer))defaultProducer=readyProviders[0]?.providerId || '';
    if(defaultReviewer===defaultProducer || !readyProviders.some(p=>p.providerId===defaultReviewer))defaultReviewer=readyProviders.find(p=>p.providerId!==defaultProducer)?.providerId || 'human-review';}
  let producedFilePaths = [];
  if (latestRun?.generatedFilesJson) {
    try {
      const parsed = JSON.parse(latestRun.generatedFilesJson);
      const arr = Array.isArray(parsed) ? parsed : (parsed.files || []);
      producedFilePaths = arr.map((f) => f.path).filter(Boolean);
    } catch { /* ignore malformed artifact json */ }
  }

  container.innerHTML = `
    <div class="card-header">
      <div>
        <h2>${escapeHtml(spec.title)}</h2>
        <div class="muted"><code>${escapeHtml(spec.taskId)}</code> · ${escapeHtml(spec.projectId)} · <code>${escapeHtml(spec.repositoryRef)}</code> · ${escapeHtml(spec.dataClassification)}</div>
      </div>
      <span class="badge badge-state-${task.state}">${task.state}</span>
    </div>

    <div class="meta-grid">
      <div class="meta-box"><strong>Natural Language Need:</strong><br/>${escapeHtml(spec.naturalLanguageNeed)}</div>
      <div class="meta-box"><strong>Purpose & Benefit Hypothesis:</strong><br/>${escapeHtml(spec.purpose)}<br/><span class="muted">${escapeHtml(spec.benefitHypothesis)}</span></div>
      <div class="meta-box"><strong>State Reason:</strong><br/>${escapeHtml(task.stateReason)}</div>
      <div class="meta-box"><strong>NextHuman Oversight:</strong><br/><code>${escapeHtml(d.nextHumanOversight?.availabilityStatus)}</code> (verified=${d.nextHumanOversight?.humanCenterednessVerified})</div>
    </div>

    ${(state.selectedJobs || []).length ? `<section id="job-status" class="info-card" role="status"><strong>${t('workspaceJob')}</strong> ${escapeHtml(state.selectedJobs[0].state)}<p>${escapeHtml(state.selectedJobs[0].error_message || '')}</p><code>${escapeHtml(state.selectedJobs[0].job_id)}</code></section>` : ''}
    ${state.projectBinding?.source_digest ? `<details><summary>${t('workspaceSourceVersion')}</summary><p>${escapeHtml(state.projectBinding.source_need)}</p><p>${escapeHtml(state.projectBinding.clarification || '')}</p><code>${escapeHtml(state.projectBinding.source_digest)}</code></details>` : ''}
    <div class="pipeline-box">
      <h3>${t('pipelineTitle')}</h3>
      <p class="muted" style="margin:0 0 8px">${t('pipelineDesc')}</p>
      <div class="pipeline-controls">
        <label>
          <span>${t('fieldProducer')}</span>
          <select id="pipe-producer">
            ${centralOnly ? state.providers.map(p => `<option value="${escapeHtml(p.providerId)}"${p.providerId === defaultProducer ? ' selected' : ''}${p.enabled === false || p.displayName.includes('unavailable') || (isLocalOnlyData && !p.allowedClassifications.includes(spec.dataClassification)) ? ' disabled' : ''}>${escapeHtml(p.displayName)}</option>`).join('') : `
            <option value="codex-cli"${defaultProducer === 'codex-cli' ? ' selected' : ''}>codex-cli (Host Codex CLI Subscription)</option>
            <option value="gemini-cli">gemini-cli (Host Gemini CLI Subscription)</option>
            <option value="local-llm"${defaultProducer === 'local-llm' ? ' selected' : ''}>local-llm (llama.cpp / Ollama)</option>
            <option value="mock-codex"${defaultProducer === 'mock-codex' ? ' selected' : ''}>mock-codex (Synthetic)</option>
            <option value="openai-codex">openai-codex (Live API)</option>
            <option value="google-gemini">google-gemini (Live API)</option>
          `}
          </select>
        </label>
        <label>
          <span>${t('fieldReviewer')}</span>
          <select id="pipe-reviewer">
            ${state.delivery?.managed ? `<option value="human-review"${defaultReviewer === 'human-review' ? ' selected' : ''}>${t('deliveryHumanReview')}</option>` : ''}
            ${centralOnly ? state.providers.map(p => `<option value="${escapeHtml(p.providerId)}"${p.providerId === defaultReviewer ? ' selected' : ''}${p.enabled === false || p.displayName.includes('unavailable') || (isLocalOnlyData && !p.allowedClassifications.includes(spec.dataClassification)) ? ' disabled' : ''}>${escapeHtml(p.displayName)}</option>`).join('') : `
            <option value="local-llm"${defaultReviewer === 'local-llm' ? ' selected' : ''}>local-llm (llama.cpp / Ollama)</option>
            <option value="gemini-cli">gemini-cli (Host Gemini CLI Subscription)</option>
            <option value="codex-cli">codex-cli (Host Codex CLI Subscription)</option>
            <option value="mock-gemini"${defaultReviewer === 'mock-gemini' ? ' selected' : ''}>mock-gemini (Synthetic)</option>
            <option value="google-gemini">google-gemini (Live API)</option>
          `}
          </select>
        </label>
        <label>
          <span>${t('fieldMaxRounds')}</span>
          <input id="pipe-rounds" type="number" min="1" max="3" value="2" />
        </label>
      </div>
      <label class="checkbox-row">
        <input id="pipe-sim-fail" type="checkbox" />
        <span>${t('fieldSimFail')}</span>
      </label>
      <div class="actions-grid" style="margin-bottom:0">
        <button type="button" class="btn" id="act-scope">${t('btnScope')}</button>
        <button type="button" class="btn btn-primary" id="act-run-12role"${state.delivery?.managed ? ' hidden' : ''}>🚀 12 Rol Sıralı Üretim + Docker/NextLife</button>
        <button type="button" class="btn" id="act-run-pipeline"${state.delivery?.managed ? ' hidden' : ''}>▶ ${t('btnRunPipeline')}</button>
      </div>
    </div>

    ${(state.selectedRoleStages && state.selectedRoleStages.length) ? `
      <h3>12 Kanonik Rol Sıralı Akışı (${state.selectedRoleStages.length}/12)</h3>
      <table class="data-table" style="margin-bottom:14px">
        <thead><tr><th>#</th><th>Rol / Alan</th><th>GitHub Deposu &amp; Dosya</th><th>Durum</th><th>Özet / Yayın</th></tr></thead>
        <tbody>
          ${state.selectedRoleStages.map((st) => `
            <tr>
              <td><strong>${st.stageOrder}</strong></td>
              <td><code>${escapeHtml(st.role)}</code><br/><span class="muted">${escapeHtml(st.workspaceName)}</span></td>
              <td><code>${escapeHtml(st.repositoryRef)}</code><br/><span class="muted">${escapeHtml(st.targetPath)}</span></td>
              <td><span class="badge ${st.status === 'COMPLETED' || st.status === 'PUBLISHED' ? 'badge-ok' : 'badge-warn'}">${escapeHtml(st.status)}</span></td>
              <td>
                <div>${escapeHtml(st.artifactSummary || '')}</div>
                ${st.publishedUrl ? `<div><a href="${escapeHtml(st.publishedUrl)}" target="_blank" rel="noopener noreferrer"><code>${escapeHtml(st.publishedBranch || 'PR')}</code> ↗</a></div>` : ''}
                ${st.artifactContent ? `<details><summary class="muted">İçeriği gör</summary><pre class="console-view" style="max-height:180px;overflow:auto">${escapeHtml(st.artifactContent)}</pre></details>` : ''}
                ${(task.state === 'HUMAN_APPROVED' || task.state === 'DELIVERED') && st.stageOrder <= 11 ? `<button type="button" class="btn btn-ghost publish-stage-btn" data-stage="${st.stageOrder}" style="margin-top:4px">🐙 GitHub'a Gönder</button>` : ''}
              </td>
            </tr>
          `).join('')}
        </tbody>
      </table>
    ` : ''}

    <h3>${t('deliveryTitle')}</h3>
    <p>${t('deliveryNotice')}</p>
    <p><strong>${escapeHtml(state.delivery?.nextRole || '')}</strong> ${escapeHtml(state.delivery?.release_status || '')}</p>
    ${state.delivery?.managed && state.delivery.profile !== 'CODE_ONLY' ? `<p>${t('deliveryProfile')}: ${escapeHtml(state.delivery.profile)} · ${escapeHtml(state.delivery.environment_name)} · ${escapeHtml(state.delivery.development_mode)}</p>` : `
      <label>${t('deliveryProfile')}<input id="delivery-profile" placeholder="example-staging" /></label>
      <label>${t('deliveryMode')}<select id="delivery-mode"><option>AI</option><option>HUMAN</option><option>HYBRID</option></select></label>
      <button type="button" class="btn" id="delivery-init" ${state.delivery?.enabled ? '' : 'disabled'}>${t('deliveryInit')}</button>`}
    ${state.delivery?.managed ? `<label>${t('deliveryReviewMode')}<select id="delivery-review-mode"><option value="AI">AI</option><option value="HUMAN"${defaultReviewer === 'human-review' ? ' selected' : ''}>${t('deliveryHumanReview')}</option></select></label><div class="actions-grid">
      <button type="button" class="btn" id="delivery-next">${t('deliveryNext')}</button>
      <button type="button" class="btn" id="delivery-publish">${t('deliveryPublish')}</button>
      <button type="button" class="btn" id="delivery-deploy">${t('deliveryDeploy')}</button><button type="button" class="btn" id="delivery-reconcile">${t('deliveryReconcile')}</button>
    </div><details><summary>${t('deliveryHumanCode')}</summary><p>${t('deliveryHumanHint')}</p>
      <label>${t('deliveryFiles')}<input id="delivery-human-files" type="file" webkitdirectory multiple /></label>
      <label>${t('deliveryTest')}<select id="delivery-human-test"><option value="python3 -m unittest discover -s tests -v">Python</option><option value="sh tests/run_tests.sh">tests/run_tests.sh</option></select></label>
      <details><summary>${t('deliveryAdvanced')}</summary><textarea id="delivery-human-code" rows="8" aria-label="${t('deliveryAdvanced')}"></textarea></details>
      <button type="button" class="btn" id="delivery-human-submit">${t('deliveryHumanSubmit')}</button></details>` : ''}
    <h3>${t('moduleWorkspace')}</h3>
    <p class="muted">${t('moduleNotice')}</p>
    <label>${t('moduleRole')}<select id="module-role">${MODULE_ROLES.filter(r => r !== 'HUMAN_APPROVER').map(r => `<option>${r}</option>`).join('')}</select></label>
    <label>${t('moduleContent')}<textarea id="module-content" maxlength="65536" rows="6"></textarea></label>
    <button type="button" class="btn" id="module-assist">${t('moduleAssist')}</button>
    <button type="button" class="btn" id="module-submit">${t('moduleSubmit')}</button>
    ${(state.moduleReports || []).map(r => `<details><summary>${escapeHtml(r.role)} · ${escapeHtml(r.author_id)} · ${r.approved === true ? t('moduleApproved') : r.approved === false ? t('moduleChanges') : t('moduleWaiting')}</summary>
      <p><code>${escapeHtml(r.report_id)}</code> · ${escapeHtml(r.created_at)} · ${escapeHtml(r.source_revision)}</p>
      <pre class="console-view">${escapeHtml(r.content)}</pre>
      ${r.reviewer_id ? `<p>${escapeHtml(r.reviewer_id)}: ${escapeHtml(r.rationale)}</p>` : `<label>${t('moduleRationale')}<textarea class="module-rationale" rows="2"></textarea></label><button type="button" class="btn module-decision" data-report="${escapeHtml(r.report_id)}" data-approved="true">${t('moduleApprove')}</button><button type="button" class="btn module-decision" data-report="${escapeHtml(r.report_id)}" data-approved="false">${t('moduleRequestChanges')}</button>`}
    </details>`).join('')}
    <details><summary>${t('moduleHistory')} (${(state.stageHistory || []).length})</summary>
      ${(state.stageHistory || []).map(r => `<details><summary>${escapeHtml(r.role)} · ${escapeHtml(r.status)} · ${escapeHtml(r.created_at)}</summary><pre class="console-view">${escapeHtml(r.artifact_content || '')}</pre></details>`).join('')}
    </details>

    <h3>${t('sectionHumanGate')}</h3><label>${t('moduleRationale')}<textarea id="final-decision-rationale" rows="3"></textarea></label>
    <div class="actions-grid">
      <button type="button" class="btn btn-success" id="act-approve">${t('btnApprove')}</button>
      <button type="button" class="btn btn-primary" id="act-publish-gh"${state.delivery?.managed ? ' hidden' : ''}${(task.state === 'HUMAN_APPROVED' || task.state === 'DELIVERED') && latestRun?.generatedFilesJson ? '' : ' disabled title="Requires HUMAN_APPROVED state with verified artifacts"'}>🐙 GitHub Dal &amp; PR Gönder (nd/...)</button>
      <button type="button" class="btn btn-primary" id="act-deliver"${state.delivery?.managed ? ' hidden' : ''}>${t('btnDeliver')}</button>
      <button type="button" class="btn" id="act-request-changes">${t('moduleRequestChanges')}</button>
      <button type="button" class="btn btn-warn" id="act-block">${t('btnStopBlock')}</button>
      <button type="button" class="btn btn-danger" id="act-cancel">${t('btnCancel')}</button>
    </div>
    <div id="github-publish-result"></div>

    ${latestRun ? `
      <h3>${t('sectionPrProposal')}</h3>
      <div class="meta-grid">
        <div class="meta-box"><strong>PR Proposal:</strong><br/>${escapeHtml(latestRun.prProposalTitle)}<br/><span class="muted">Branch: <code>${escapeHtml(latestRun.branchName)}</code></span></div>
        <div class="meta-box"><strong>Exact Commit SHA:</strong><br/><code>${escapeHtml(latestRun.finalCommitSha)}</code><br/><span class="muted">Rounds: ${latestRun.roundsExecuted}/${latestRun.maxRounds} · ${escapeHtml(latestRun.status)}</span></div>
        <div class="meta-box"><strong>Independent Technical Review:</strong><br/>${escapeHtml(latestRun.independentReviewNotes)}</div>
        <div class="meta-box"><strong>Security Snapshot Scan:</strong><br/><code>${escapeHtml(latestRun.securityScanJson)}</code></div>
      </div>
      ${producedFilePaths.length ? `<div class="file-chips">${producedFilePaths.map((p) => `<span class="status-pill"><code>${escapeHtml(p)}</code></span>`).join('')}</div>` : ''}
      <div class="diff-view">${renderUnifiedDiff(latestRun.unifiedDiff)}</div>
      <div class="console-view" style="margin-top:8px">$ ${escapeHtml(latestRun.testCommand)}\n${escapeHtml(latestRun.testOutput)}</div>
      <p class="muted" style="margin-top:6px">${escapeHtml(latestRun.limitations)}</p>
      ${latestRun.generatedFilesJson ? `<button type="button" class="btn btn-primary" id="act-download">${t('downloadBundle')}</button>` : ''}
    ` : ''}

    <h3>${t('contributionTitle')}</h3>
    <p>${t('humanSegments')}: ${contribution.humanSegments || 0} · ${t('aiSegments')}: ${contribution.aiSegments || 0}</p>
    <p class="muted">${t('contributionDisclosure')}</p>
    ${(task.currentRevision?.contributors || task.revisions.find(r => r.revisionId === task.currentRevisionId)?.contributors || []).map(c =>
      `<div class="evidence-item"><code>${escapeHtml(c.actorId)}</code> · ${escapeHtml(c.actorType)} · ${escapeHtml(c.role)} · ${escapeHtml(c.workSegment)} · ${escapeHtml(c.aiProvider || '')} ${escapeHtml(c.aiModelVersion || '')}</div>`).join('')}

    <h3 style="margin-top:16px">${t('tabRevisions')} (${task.revisions.length})</h3>
    <div class="evidence-list">
      ${task.revisions.map((r) => `<div class="evidence-item"><code>${escapeHtml(r.revisionId)}</code> · digest: <code>${escapeHtml(r.contentDigest)}</code> · uploader: <code>${escapeHtml(r.submittedByUploaderId)}</code> · ${escapeHtml(r.summary)}</div>`).join('') || '<div class="muted">—</div>'}
    </div>

    <h3 style="margin-top:14px">${t('tabChecks')} (${task.checkEvidence.length})</h3>
    <div class="evidence-list">
      ${task.checkEvidence.map((c) => `<div class="evidence-item"><strong>${c.checkType}: ${c.outcome}</strong> on <code>${escapeHtml(c.revisionId)}</code> by <code>${escapeHtml(c.reviewerActorId)}</code> — ${escapeHtml(c.summary)}</div>`).join('') || '<div class="muted">—</div>'}
    </div>

    <h3 style="margin-top:14px">${t('tabAudit')} (${task.auditTrail.length})</h3>
    <div class="evidence-list">
      ${task.auditTrail.map((ev) => `<div class="evidence-item"><strong>${escapeHtml(ev.eventType)}</strong> (${ev.fromState || 'START'} → ${ev.toState}) by <code>${escapeHtml(ev.actorId)}</code> · ${escapeHtml(ev.summary)}</div>`).join('')}
    </div>
  `;

  const id = spec.taskId;
  const runAction = async (fn, successMsg, pendingMsg = '', triggerBtn = null) => {
    const origText = triggerBtn ? triggerBtn.textContent : '';
    try {
      if (triggerBtn) { triggerBtn.disabled = true; if (pendingMsg) triggerBtn.textContent = pendingMsg; }
      if (pendingMsg) showToast(pendingMsg);
      await fn();
      showToast(successMsg);
      await loadTasks();
      await loadTaskDetail(id);
    } catch (err) {
      showToast(err.message, true);
    } finally {
      if (triggerBtn) { triggerBtn.disabled = false; triggerBtn.textContent = origText; }
    }
  };

  const downloadButton = document.getElementById('act-download');
  if (downloadButton) downloadButton.onclick = async () => {
    try {
      if (state.oidcMode && state.accessToken && isTokenExpiredOrExpiring(state.accessToken)) await refreshAccessToken();
      const response = await fetch(apiUrl(`/api/v1/tasks/${encodeURIComponent(id)}/runs/${encodeURIComponent(latestRun.runId)}/bundle.zip`), { headers: authHeaders() });
      if (!response.ok) throw new Error(`HTTP ${response.status}`);
      const url = URL.createObjectURL(await response.blob());
      const link = document.createElement('a');
      link.href = url; link.download = `${id}-${latestRun.runId}.zip`; link.click();
      setTimeout(() => URL.revokeObjectURL(url), 1000);
    } catch (err) { showToast(err.message, true); }
  };

  document.getElementById('act-scope').onclick = () => runAction(() =>
    apiFetch(`/api/v1/tasks/${id}/scope`, { method: 'POST', body: JSON.stringify({ rationale: 'Human scope approved via Factory UI' }) }),
    'Scope approved by human.'
  );
  const deliveryBase = `/api/v1/tasks/${encodeURIComponent(state.selectedTaskId)}/delivery`;
  const initDelivery = document.getElementById('delivery-init');
  if (initDelivery) initDelivery.onclick = () => runAction(() => apiFetch(deliveryBase, {
    method: 'POST', body: JSON.stringify({profile: document.getElementById('delivery-profile').value, developmentMode: document.getElementById('delivery-mode')?.value || state.delivery?.development_mode || 'AI'})
  }), t('deliveryUpdated'));
  const nextDelivery = document.getElementById('delivery-next');
  if (nextDelivery) nextDelivery.onclick = () => runAction(() => startFactoryJob('DELIVERY_ADVANCE', {producerProviderId: document.getElementById('pipe-producer').value,
      reviewerProviderId: document.getElementById('delivery-review-mode').value === 'HUMAN' ? 'human-review' : document.getElementById('pipe-reviewer').value, maxRounds: Number(document.getElementById('pipe-rounds').value || 2)
  }), t('workspaceQueued'), '', nextDelivery);
  const publishDelivery = document.getElementById('delivery-publish');
  if (publishDelivery) publishDelivery.onclick = () => runAction(() => apiFetch(deliveryBase+'/publish', {method:'POST'}),t('deliveryUpdated'));
  const deployDelivery = document.getElementById('delivery-deploy');
  if (deployDelivery) deployDelivery.onclick = () => runAction(() => apiFetch(deliveryBase+'/deploy', {method:'POST'}),t('deliveryUpdated'),t('deliveryWorking'),deployDelivery);
  const reconcileDelivery = document.getElementById('delivery-reconcile');
  if (reconcileDelivery) reconcileDelivery.onclick = () => runAction(() => apiFetch(deliveryBase+'/reconcile', {
    method:'POST', body:JSON.stringify({rollback:false})
  }),t('deliveryUpdated'));
  const humanCode = document.getElementById('delivery-human-submit');
  if (humanCode) humanCode.onclick = () => runAction(async () => {
    const raw = document.getElementById('delivery-human-code').value.trim();
    let bundle;
    if (raw) bundle = JSON.parse(raw);
    else {
      const selected = Array.from(document.getElementById('delivery-human-files').files);
      if (!selected.length || selected.length > 20) throw new Error(t('deliveryFilesLimit'));
      const files = [];
      for (const file of selected) {
        const path = file.webkitRelativePath ? file.webkitRelativePath.split('/').slice(1).join('/') : file.name;
        const content = new TextDecoder('utf-8', {fatal:true}).decode(await file.arrayBuffer());
        files.push({path,content});
      }
      bundle = {files, testCommand:document.getElementById('delivery-human-test').value};
    }
    return apiFetch(deliveryBase+'/human-code', {method:'POST',body:JSON.stringify(bundle)});
  },t('deliveryUpdated'));
  document.getElementById('module-assist').onclick = async () => {
    const button = document.getElementById('module-assist');
    button.disabled = true;
    try {
      const result = await apiFetch(`/api/v1/tasks/${encodeURIComponent(state.selectedTaskId)}/module-reports/assist`, {
        method: 'POST', body: JSON.stringify({role: document.getElementById('module-role').value,
          providerId: document.getElementById('pipe-producer').value, prompt: document.getElementById('module-content').value})
      });
      document.getElementById('module-content').value += `\n\n${result.proposedArtifactSummary || ''}`;
    } catch (err) { showToast(err.message, true); }
    finally { button.disabled = false; }
  };
  document.getElementById('module-submit').onclick = async () => {
    try {
      await apiFetch(`/api/v1/tasks/${encodeURIComponent(state.selectedTaskId)}/module-reports`, {
        method: 'POST', body: JSON.stringify({role: document.getElementById('module-role').value, content: document.getElementById('module-content').value})
      });
      await loadTaskDetail(state.selectedTaskId);
    } catch (err) { showToast(err.message, true); }
  };
  container.querySelectorAll('.module-decision').forEach(btn => {
    btn.onclick = async () => {
      try {
        await apiFetch(`/api/v1/tasks/${encodeURIComponent(state.selectedTaskId)}/module-reports/${encodeURIComponent(btn.dataset.report)}/decision`, {
          method: 'POST', body: JSON.stringify({approved: btn.dataset.approved === 'true', rationale: btn.parentElement.querySelector('.module-rationale').value})
        });
        await loadTaskDetail(state.selectedTaskId);
      } catch (err) { showToast(err.message, true); }
    };
  });
  const twelveRoleBtn = document.getElementById('act-run-12role');
  if (twelveRoleBtn) {
    twelveRoleBtn.onclick = () => runAction(() =>
      apiFetch(`/api/v1/tasks/${id}/run-12-role-pipeline`, {
        method: 'POST',
        body: JSON.stringify({
          producerProviderId: document.getElementById('pipe-producer').value,
          reviewerProviderId: document.getElementById('pipe-reviewer').value,
          maxRounds: Number(document.getElementById('pipe-rounds').value || 2),
          runDockerVerify: true
        })
      }),
      '12 rol sıralı üretim, izole testler ve yerel Docker + NextLife denetimi tamamlandı!',
      '⏳ 12 rol çalışıyor: NextRoadmap analizi → kodlama → izole test → yerel Docker & NextLife denetimi...',
      twelveRoleBtn
    );
  }
  container.querySelectorAll('.publish-stage-btn').forEach((btn) => {
    btn.onclick = async () => {
      const stageOrder = Number(btn.dataset.stage);
      const orig = btn.textContent;
      try {
        btn.disabled = true;
        btn.textContent = '⏳ Gönderiliyor...';
        const res = await apiFetch(`/api/v1/tasks/${encodeURIComponent(id)}/role-stages/${stageOrder}/publish-github`, { method: 'POST' });
        showToast(`Aşama ${stageOrder} GitHub'a gönderildi: ${res.repositoryRef}@${res.branchName}`);
        await loadTaskDetail(id);
      } catch (err) {
        showToast(err.message, true);
      } finally {
        btn.disabled = false;
        btn.textContent = orig;
      }
    };
  });
  const pipeBtn = document.getElementById('act-run-pipeline');
  pipeBtn.onclick = () => runAction(() => startFactoryJob('PIPELINE', {
    producerProviderId:document.getElementById('pipe-producer').value,
    reviewerProviderId:document.getElementById('pipe-reviewer').value,
    maxRounds:Number(document.getElementById('pipe-rounds').value || 2)
  }),t('workspaceQueued'),'',pipeBtn);
  document.getElementById('act-approve').onclick = () => runAction(() => {
    const reason = document.getElementById('final-decision-rationale').value.trim();
    if (!reason) throw new Error(t('deliveryReasonRequired'));
    return apiFetch(`/api/v1/tasks/${id}/decisions`, {
      method: 'POST',
      body: JSON.stringify({ revisionId: rev, decisionType: 'APPROVE', rationale: reason, limitations: 'See current specialist reports and exact-revision evidence' })
    });
  },
    `Human approval recorded for ${rev}.`
  );
  const ghPubBtn = document.getElementById('act-publish-gh');
  if (ghPubBtn) {
    ghPubBtn.onclick = async () => {
      const origText = ghPubBtn.textContent;
      try {
        ghPubBtn.disabled = true;
        ghPubBtn.textContent = '⏳ GitHub dalı doğrulanıp gönderiliyor...';
        const published = await apiFetch(`/api/v1/tasks/${encodeURIComponent(id)}/publish-github`, {
          method: 'POST',
          body: JSON.stringify({ runId: latestRun?.runId || '' })
        });
        const box = document.getElementById('github-publish-result');
        if (box) {
          box.innerHTML = `
            <div class="info-card" style="margin:10px 0">
              <strong>🐙 GitHub'a Gönderildi (<code>${escapeHtml(published.repositoryRef)}</code>)</strong><br/>
              Dal: <a href="${escapeHtml(published.branchUrl)}" target="_blank" rel="noopener noreferrer"><code>${escapeHtml(published.branchName)}</code></a> · Commit: <code>${escapeHtml((published.pushedCommitSha || '').slice(0, 12))}</code><br/>
              ${published.pullRequestUrl
                ? `Draft PR: <a href="${escapeHtml(published.pullRequestUrl)}" target="_blank" rel="noopener noreferrer">${escapeHtml(published.pullRequestUrl)}</a>`
                : `PR Aç (Compare): <a href="${escapeHtml(published.comparePrUrl)}" target="_blank" rel="noopener noreferrer">${escapeHtml(published.comparePrUrl)}</a>`}<br/>
              <span class="muted">${escapeHtml(published.note || '')}</span>
            </div>
          `;
        }
        showToast(`GitHub dalı yayınlandı: ${published.repositoryRef}@${published.branchName}`);
      } catch (err) {
        showToast(err.message, true);
      } finally {
        ghPubBtn.disabled = false;
        ghPubBtn.textContent = origText;
      }
    };
  }
  document.getElementById('act-deliver').onclick = () => runAction(() =>
    apiFetch(`/api/v1/tasks/${id}/deliver`, {
      method: 'POST',
      body: JSON.stringify({ revisionId: rev, deliveryNote: 'Simulated delivery authorized by human' })
    }),
    `Simulated delivery complete for ${rev}.`
  );
  document.getElementById('act-request-changes').onclick = () => runAction(() => {
    const reason = document.getElementById('final-decision-rationale').value.trim();
    if (!reason) throw new Error(t('deliveryReasonRequired'));
    return apiFetch(`/api/v1/tasks/${encodeURIComponent(id)}/decisions`, {
      method:'POST',body:JSON.stringify({revisionId:rev,decisionType:'REQUEST_CHANGES',rationale:reason,limitations:'New revision and renewed review required'})
    });
  },t('deliveryUpdated'));
  document.getElementById('act-block').onclick = () => runAction(() =>
    apiFetch(`/api/v1/tasks/${id}/decisions`, {
      method: 'POST',
      body: JSON.stringify({ revisionId: rev, decisionType: 'STOP_BLOCK', rationale: 'Paused by human operator', limitations: 'Manual hold' })
    }),
    'Task stopped/blocked by human.'
  );
  document.getElementById('act-cancel').onclick = () => runAction(() =>
    apiFetch(`/api/v1/tasks/${id}/decisions`, {
      method: 'POST',
      body: JSON.stringify({ revisionId: rev, decisionType: 'REJECT_CANCEL', rationale: 'Cancelled by human operator', limitations: 'Human rejection' })
    }),
    'Task cancelled by human.'
  );
}

function escapeHtml(str) {
  return String(str ?? '').replace(/[&<>"']/g, (ch) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[ch]));
}

async function refreshActiveView() {
  await loadIntegrationStatus();
  if (state.activeTab === 'factory') await loadTasks();
  if (state.activeTab === 'roles') await loadRoles();
  if (state.activeTab === 'providers') await loadProvidersAndContracts();
  if (state.activeTab === 'outbox') await loadOutbox();
}

async function init() {
  setupSidebarShell();

  const cfgRes = await fetch(`${BASE_PATH}/assets/runtime-config.json`, { cache: 'no-store' });
  state.config = await cfgRes.json();
  state.oidcMode = Boolean(state.config?.auth?.url && state.config?.auth?.realm && state.config?.auth?.clientId && state.config?.auth?.enabled !== false);

  const portalLink = document.getElementById('portal-home-link');
  if (portalLink && state.config?.portalHomeUrl) {
    portalLink.href = state.config.portalHomeUrl;
  }

  document.querySelectorAll('[data-i18n-default]').forEach((el) => {
    el.addEventListener('input', () => { el.dataset.userEdited = 'true'; });
  });

  await loadTranslations(state.lang);

  document.querySelectorAll('.lang-btn').forEach((btn) => {
    btn.onclick = async () => {
      await loadTranslations(btn.dataset.lang);
      renderSidebarModules();
      renderAuthControls();
      await loadIntegrationStatus();
      renderTaskList();
      renderTaskDetail();
      if (state.activeTab === 'providers') loadProvidersAndContracts();
      if (state.activeTab === 'outbox') loadOutbox();
    };
  });

  document.querySelectorAll('.tab-btn').forEach((btn) => {
    btn.onclick = () => switchTab(btn.dataset.tab);
  });

  if (state.oidcMode) {
    const cb = await handleOidcCallbackIfPresent();
    if (!cb.handled) {
      if (state.accessToken && isTokenExpiredOrExpiring(state.accessToken)) {
        const refreshed = await refreshAccessToken();
        if (!refreshed) clearOidcTokens();
      }
      if (!state.accessToken
          && sessionStorage.getItem('nd_signed_out') !== '1'
          && sessionStorage.getItem('nd_silent_sso_checked') !== '1') {
        await startOidcLogin({ silent: true });
        return;
      }
    }
  }

  renderAuthControls();
  await Promise.all([loadNextLifeModules(), loadIntegrationStatus(), loadNextProjects()]);
  await loadTasks();

  const npSelect = document.getElementById('nextproject-select');
  if (npSelect) npSelect.onchange = () => applySelectedNextProject(npSelect.value);
  const npRefresh = document.getElementById('refresh-nextprojects');
  if (npRefresh) npRefresh.onclick = () => loadNextProjects();

  const heroRefresh = document.getElementById('hero-refresh');
  if (heroRefresh) heroRefresh.onclick = () => refreshActiveView();
  document.getElementById('refresh-tasks').onclick = () => loadTasks();
  document.getElementById('refresh-outbox').onclick = () => loadOutbox();
}

const proposeRoleEl = document.getElementById('propose-role');
if (proposeRoleEl) {
  proposeRoleEl.onchange = () => {
    const repoEl = document.getElementById('propose-repo');
    if (!state.projectSource && repoEl && ROLE_DEFAULT_REPO[proposeRoleEl.value]) {
      repoEl.value = ROLE_DEFAULT_REPO[proposeRoleEl.value];
    }
  };
}

const proposeFormEl = document.getElementById('propose-form');
if (proposeFormEl) {
  proposeFormEl.onsubmit = async (e) => {
    e.preventDefault();
    const fd = new FormData(e.target);
    try {
      let created;
      if(state.projectSource) {
        const selected=state.projectSource.projectId;
        const response=await apiFetch(`/api/v1/projects/${encodeURIComponent(selected)}/tasks`, {
          method:'POST',headers:{'Idempotency-Key':crypto.randomUUID()},body:JSON.stringify({
            repositoryRef:fd.get('repositoryRef'),sourceRevision:fd.get('sourceRevision') || null,
            canonicalModule:fd.get('canonicalModule'),workspacePath:fd.get('workspacePath'),developmentMode:'AI',
            clarification:fd.get('clarification'),acceptanceCriteria:fd.get('acceptanceCriteria'),approvedScope:fd.get('approvedScope'),
            dataClassification:fd.get('dataClassification'),budgetLimitUsd:3,timeLimitMinutes:45
          })
        });
        created={spec:{taskId:response.taskId}};
      } else {
        if(state.oidcMode)throw new Error(t('workspaceSelectSource'));
        created = await apiFetch('/api/v1/tasks', {
        method: 'POST',
        body: JSON.stringify({
          projectId: fd.get('projectId'),
          repositoryRef: fd.get('repositoryRef'),
          sourceRevision: '1111111111111111111111111111111111111111',
          title: fd.get('title'),
          naturalLanguageNeed: fd.get('naturalLanguageNeed'),
          purpose: fd.get('purpose'),
          benefitHypothesis: fd.get('benefitHypothesis'),
          acceptanceCriteria: 'Isolated Git tests, exact-commit security scan, and independent review pass',
          acceptanceCriteriaVersion: 'ac-v1',
          dataClassification: fd.get('dataClassification'),
          approvedScope: 'Isolated feature branch only; human merge decision required',
          budgetLimitUsd: 3.0,
          timeLimitMinutes: 45,
          accountableHumanId: state.oidcMode ? (parseJwtPayload(state.accessToken)?.preferred_username || 'human-maintainer-1') : 'human-maintainer-1',
          requiredRole: fd.get('requiredRole') || 'DEVELOPER',
          requiredChecks: ['AUTOMATED_TESTS', 'SECURITY_CHECK'],
          humanApprovalRequired: true
        })
      });
      }
      e.target.reset();state.projectSource=null;
      showToast(`Created task ${created.spec.taskId}`);
      state.selectedTaskId = created.spec.taskId;
      await loadTasks();
    } catch (err) { showToast(err.message, true); }
  };
}

init();
