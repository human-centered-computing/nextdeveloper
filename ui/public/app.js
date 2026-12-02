const PILOT_ACTORS = [
  { id: 'human-maintainer-1', label: 'Maintainer (human-maintainer-1)', token: 'pilot-maint-token-01' },
  { id: 'human-approver-1', label: 'Human Approver (human-approver-1)', token: 'pilot-approver-token-01' },
  { id: 'orch-human-1', label: 'Orchestrator (orch-human-1)', token: 'pilot-orch-token-01' },
  { id: 'human-dev-1', label: 'Developer (human-dev-1)', token: 'pilot-dev-token-01' },
  { id: 'ai-worker-codex-sim', label: 'AI Worker Codex (ai-worker-codex-sim)', token: 'pilot-ai-codex-token-01' },
  { id: 'human-sec-reviewer-1', label: 'Independent Reviewer (human-sec-reviewer-1)', token: 'pilot-reviewer-token-01' },
  { id: 'human-other-proj', label: 'Other Project Actor (human-other-proj)', token: 'pilot-other-token-01' }
];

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

function renderAuthControls() {
  const box = document.getElementById('auth-controls');
  box.innerHTML = '';
  if (state.oidcMode) {
    if (state.accessToken) {
      const payload = parseJwtPayload(state.accessToken);
      const span = document.createElement('span');
      span.textContent = payload?.preferred_username || payload?.sub || 'NextID User';
      const btn = document.createElement('button');
      btn.type = 'button'; btn.className = 'btn'; btn.textContent = t('signOut');
      btn.onclick = signOutOidc;
      box.append(span, btn);
    } else {
      const btn = document.createElement('button');
      btn.type = 'button'; btn.className = 'btn btn-primary'; btn.textContent = t('signIn');
      btn.onclick = startOidcLogin;
      box.append(btn);
    }
    return;
  }
  const label = document.createElement('span');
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

async function loadNextLifeModules() {
  const nav = document.getElementById('nextlife-modules');
  nav.innerHTML = '';
  try {
    const res = await fetch('/api/modules', { cache: 'no-store' });
    if (!res.ok) return;
    const data = await res.json();
    (data.modules || []).forEach((m) => {
      const a = document.createElement('a');
      a.className = `module-chip ${m.id === 'nextdeveloper' ? 'active' : ''}`;
      a.href = m.url; a.textContent = m.label; a.title = m.description || m.label;
      nav.append(a);
    });
  } catch { /* standalone without gateway */ }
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
    <div class="info-card"><strong>Host CLI Bridge (Codex / Gemini)</strong><br/><code>${escapeHtml(s.cliBridge?.status || 'UNCONFIGURED')}</code><br/><span class="muted">codex-cli: ${escapeHtml(s.cliBridge?.providers?.['codex-cli']?.authenticated ? 'authenticated' : (s.cliBridge?.providers?.['codex-cli']?.note || 'unconfigured'))} · gemini-cli: ${escapeHtml(s.cliBridge?.providers?.['gemini-cli']?.authenticated ? 'authenticated' : (s.cliBridge?.providers?.['gemini-cli']?.note || 'unconfigured'))}</span></div>
    <div class="info-card"><strong>Isolated Test Runner (Credential-Free)</strong><br/><code>${escapeHtml(s.isolatedTestRunner?.status || 'UNCONFIGURED')}</code><br/><span class="muted">credentialFree=${s.isolatedTestRunner?.credentialFree !== false} · network-internal</span></div>
    <div class="info-card"><strong>NextRoadmap</strong><br/><code>${escapeHtml(s.nextRoadmap?.status)}</code></div>
  `;
}

async function loadIntegrationStatus() {
  const strip = document.getElementById('integration-strip');
  try {
    const res = await fetch(apiUrl('/api/v1/integrations/status'), { cache: 'no-store' });
    state.integrationStatus = await res.json();
    const s = state.integrationStatus;
    const nhStatus = s.nextHumanOversight?.status || 'UNAVAILABLE_DEFERRED';
    const ncStatus = s.nextContribution?.status || 'LOCAL_MOCK_ADAPTER';
    const disclosure = document.getElementById('disclosure-text');
    if (disclosure) {
      disclosure.textContent = `${t('disclosureBanner')} ${t('nextHumanStatusLabel')}: ${nhStatus} · ${t('nextContributionStatusLabel')}: ${ncStatus}.`;
    }
    strip.innerHTML = `
      <span class="status-pill"><strong>${escapeHtml(t('nextIdStatusLabel'))}:</strong> ${escapeHtml(s.nextIdOidc?.mode)}</span>
      <span class="status-pill"><strong>${escapeHtml(t('nextLogStatusLabel'))}:</strong> ${escapeHtml(s.nextLogAudit?.mode)}</span>
      <span class="status-pill"><strong>${escapeHtml(t('nextHumanStatusLabel'))}:</strong> ${escapeHtml(nhStatus)}</span>
      <span class="status-pill"><strong>${escapeHtml(t('nextContributionStatusLabel'))}:</strong> ${escapeHtml(ncStatus)}</span>
      <span class="status-pill"><strong>${escapeHtml(t('adaptersLabel'))}:</strong> ${escapeHtml((s.aiProviders?.registeredMockAdapters || []).join(', '))}</span>
    `;
  } catch (err) {
    strip.textContent = `Status error: ${err.message}`;
  }
}

async function loadRoles() {
  try {
    const res = await fetch(apiUrl('/api/v1/roles'), { cache: 'no-store' });
    const text = await res.text();
    if (!res.ok) {
      if (res.status === 401 && state.oidcMode && !state.accessToken) {
        renderSignInCard('roles-table-wrap');
        return;
      }
      throw new Error(`[HTTP_${res.status}] ${text || res.status}`);
    }
    state.roles = text ? JSON.parse(text) : [];
    document.getElementById('roles-table-wrap').innerHTML = `
      <table class="data-table">
        <thead><tr><th>Role</th><th>Canonical Workspace</th><th>Actor Mode</th><th>Responsibility</th></tr></thead>
        <tbody>
          ${state.roles.map((r) => `
            <tr>
              <td><code>${escapeHtml(r.role)}</code></td>
              <td><strong>${escapeHtml(r.workspace)}</strong></td>
              <td><span class="badge ${r.humanOnly ? 'badge-warn' : 'badge-ok'}">${r.humanOnly ? 'HUMAN ONLY' : 'Human / AI / Hybrid'}</span></td>
              <td>${escapeHtml(r.responsibility)}</td>
            </tr>
          `).join('')}
        </tbody>
      </table>
    `;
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
    document.getElementById('providers-grid').innerHTML = state.providers.map((p) => `
      <div class="info-card">
        <div class="task-row">
          <strong><code>${escapeHtml(p.providerId)}</code></strong>
          <span class="badge ${p.mockOnly ? 'badge-warn' : 'badge-ok'}">${p.mockOnly ? 'MOCK' : 'CONFIGURABLE'}</span>
        </div>
        <p>${escapeHtml(p.displayName)}</p>
        <div class="muted">Model: <code>${escapeHtml(p.modelVersion)}</code> · Max cost: $${p.maxCostPerCallUsd} · Max retries: ${p.maxRetries}</div>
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

async function loadTaskDetail(taskId) {
  state.selectedTaskId = taskId;
  renderTaskList();
  try {
    state.selectedDetail = await apiFetch(`/api/v1/tasks/${encodeURIComponent(taskId)}`);
    renderTaskDetail();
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
  const defaultProducer = isLocalOnlyData
    ? (localLlmReady ? 'local-llm' : 'mock-codex')
    : (codexReady ? 'codex-cli' : (localLlmReady ? 'local-llm' : 'mock-codex'));
  const defaultReviewer = localLlmReady ? 'local-llm' : 'mock-gemini';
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

    <div class="pipeline-box">
      <h3>${t('pipelineTitle')}</h3>
      <p class="muted" style="margin:0 0 8px">${t('pipelineDesc')}</p>
      <div class="pipeline-controls">
        <label>
          <span>${t('fieldProducer')}</span>
          <select id="pipe-producer">
            <option value="codex-cli"${defaultProducer === 'codex-cli' ? ' selected' : ''}>codex-cli (Host Codex CLI Subscription)</option>
            <option value="gemini-cli">gemini-cli (Host Gemini CLI Subscription)</option>
            <option value="local-llm"${defaultProducer === 'local-llm' ? ' selected' : ''}>local-llm (llama.cpp / Ollama)</option>
            <option value="mock-codex"${defaultProducer === 'mock-codex' ? ' selected' : ''}>mock-codex (Synthetic)</option>
            <option value="openai-codex">openai-codex (Live API)</option>
            <option value="google-gemini">google-gemini (Live API)</option>
          </select>
        </label>
        <label>
          <span>${t('fieldReviewer')}</span>
          <select id="pipe-reviewer">
            <option value="local-llm"${defaultReviewer === 'local-llm' ? ' selected' : ''}>local-llm (llama.cpp / Ollama)</option>
            <option value="gemini-cli">gemini-cli (Host Gemini CLI Subscription)</option>
            <option value="codex-cli">codex-cli (Host Codex CLI Subscription)</option>
            <option value="mock-gemini"${defaultReviewer === 'mock-gemini' ? ' selected' : ''}>mock-gemini (Synthetic)</option>
            <option value="google-gemini">google-gemini (Live API)</option>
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
        <button type="button" class="btn btn-primary" id="act-run-pipeline">▶ ${t('btnRunPipeline')}</button>
      </div>
    </div>

    <h3>${t('sectionHumanGate')}</h3>
    <div class="actions-grid">
      <button type="button" class="btn btn-success" id="act-approve">${t('btnApprove')}</button>
      <button type="button" class="btn btn-primary" id="act-deliver">${t('btnDeliver')}</button>
      <button type="button" class="btn btn-warn" id="act-block">${t('btnStopBlock')}</button>
      <button type="button" class="btn btn-danger" id="act-cancel">${t('btnCancel')}</button>
    </div>

    ${latestRun ? `
      <h3>${t('sectionPrProposal')}</h3>
      <div class="meta-grid">
        <div class="meta-box"><strong>PR Proposal:</strong><br/>${escapeHtml(latestRun.prProposalTitle)}<br/><span class="muted">Branch: <code>${escapeHtml(latestRun.branchName)}</code></span></div>
        <div class="meta-box"><strong>Exact Commit SHA:</strong><br/><code>${escapeHtml(latestRun.finalCommitSha)}</code><br/><span class="muted">Rounds: ${latestRun.roundsExecuted}/${latestRun.maxRounds} · ${escapeHtml(latestRun.status)}</span></div>
        <div class="meta-box"><strong>Independent Technical Review:</strong><br/>${escapeHtml(latestRun.independentReviewNotes)}</div>
        <div class="meta-box"><strong>Security Snapshot Scan:</strong><br/><code>${escapeHtml(latestRun.securityScanJson)}</code></div>
      </div>
      ${producedFilePaths.length ? `<div class="status-strip" style="margin:8px 0">${producedFilePaths.map((p) => `<span class="status-pill"><code>${escapeHtml(p)}</code></span>`).join('')}</div>` : ''}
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
  const pipeBtn = document.getElementById('act-run-pipeline');
  pipeBtn.onclick = () => runAction(() =>
    apiFetch(`/api/v1/tasks/${id}/run-pipeline`, {
      method: 'POST',
      body: JSON.stringify({
        producerProviderId: document.getElementById('pipe-producer').value,
        reviewerProviderId: document.getElementById('pipe-reviewer').value,
        maxRounds: Number(document.getElementById('pipe-rounds').value || 2),
        simulateInitialTestFailure: document.getElementById('pipe-sim-fail').checked
      })
    }),
    'Factory pipeline completed; inspect diff, tests & download ZIP before human approval.',
    '⏳ Çalışıyor: kod üretimi, izole testler ve bağımsız inceleme...',
    pipeBtn
  );
  document.getElementById('act-approve').onclick = () => runAction(() =>
    apiFetch(`/api/v1/tasks/${id}/decisions`, {
      method: 'POST',
      body: JSON.stringify({ revisionId: rev, decisionType: 'APPROVE', rationale: 'Independent diff, test and security evidence verified', limitations: 'Phase A isolated factory pilot' })
    }),
    `Human approval recorded for ${rev}.`
  );
  document.getElementById('act-deliver').onclick = () => runAction(() =>
    apiFetch(`/api/v1/tasks/${id}/deliver`, {
      method: 'POST',
      body: JSON.stringify({ revisionId: rev, deliveryNote: 'Simulated delivery authorized by human' })
    }),
    `Simulated delivery complete for ${rev}.`
  );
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

async function init() {
  const cfgRes = await fetch(`${BASE_PATH}/assets/runtime-config.json`, { cache: 'no-store' });
  state.config = await cfgRes.json();
  state.oidcMode = Boolean(state.config?.auth?.url && state.config?.auth?.realm && state.config?.auth?.clientId && state.config?.auth?.enabled !== false);

  if (state.config?.portalHomeUrl) {
    const portalLink = document.getElementById('portal-home-link');
    portalLink.href = state.config.portalHomeUrl;
    portalLink.classList.remove('hidden');
  }

  document.querySelectorAll('[data-i18n-default]').forEach((el) => {
    el.addEventListener('input', () => { el.dataset.userEdited = 'true'; });
  });

  await loadTranslations(state.lang);

  document.querySelectorAll('.lang-btn').forEach((btn) => {
    btn.onclick = async () => {
      await loadTranslations(btn.dataset.lang);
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
  await Promise.all([loadNextLifeModules(), loadIntegrationStatus()]);
  await loadTasks();

  document.getElementById('refresh-tasks').onclick = () => loadTasks();
  document.getElementById('refresh-outbox').onclick = () => loadOutbox();
}

const proposeFormEl = document.getElementById('propose-form');
if (proposeFormEl) {
  proposeFormEl.onsubmit = async (e) => {
    e.preventDefault();
    const fd = new FormData(e.target);
    try {
      const created = await apiFetch('/api/v1/tasks', {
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
          requiredRole: 'DEVELOPER',
          requiredChecks: ['AUTOMATED_TESTS', 'SECURITY_CHECK'],
          humanApprovalRequired: true
        })
      });
      e.target.reset();
      showToast(`Created task ${created.spec.taskId}`);
      state.selectedTaskId = created.spec.taskId;
      await loadTasks();
    } catch (err) { showToast(err.message, true); }
  };
}

init();
