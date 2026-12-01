const PILOT_ACTORS = [
  { id: 'orch-human-1', label: 'Orchestrator (orch-human-1)', token: 'pilot-orch-token-01' },
  { id: 'human-maintainer-1', label: 'Maintainer (human-maintainer-1)', token: 'pilot-maint-token-01' },
  { id: 'human-dev-1', label: 'Developer (human-dev-1)', token: 'pilot-dev-token-01' },
  { id: 'ai-worker-codex-sim', label: 'AI Worker Codex (ai-worker-codex-sim)', token: 'pilot-ai-codex-token-01' },
  { id: 'human-sec-reviewer-1', label: 'Independent Reviewer (human-sec-reviewer-1)', token: 'pilot-reviewer-token-01' },
  { id: 'human-approver-1', label: 'Human Approver (human-approver-1)', token: 'pilot-approver-token-01' },
  { id: 'human-other-proj', label: 'Other Project Actor (human-other-proj)', token: 'pilot-other-token-01' }
];

const BASE_PATH = window.location.pathname.startsWith('/nextdeveloper') ? '/nextdeveloper' : '';

const state = {
  lang: localStorage.getItem('nd_lang') || 'tr',
  dict: {},
  config: null,
  oidcMode: false,
  accessToken: sessionStorage.getItem('nd_access_token') || null,
  userProfile: null,
  pilotActor: PILOT_ACTORS[0],
  tasks: [],
  selectedTaskId: null,
  selectedDetail: null,
  integrationStatus: null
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
  document.querySelectorAll('.lang-btn').forEach((btn) => {
    btn.classList.toggle('active', btn.dataset.lang === safeLang);
  });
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

async function startOidcLogin() {
  const { url, realm, clientId } = state.config.auth;
  const verifierBytes = crypto.getRandomValues(new Uint8Array(32));
  const verifier = base64Url(verifierBytes);
  const digest = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(verifier));
  const challenge = base64Url(new Uint8Array(digest));
  const stateVal = base64Url(crypto.getRandomValues(new Uint8Array(16)));

  sessionStorage.setItem('nd_pkce_verifier', verifier);
  sessionStorage.setItem('nd_oidc_state', stateVal);

  const redirectUri = `${window.location.origin}${BASE_PATH}/auth/callback`;
  const params = new URLSearchParams({
    client_id: clientId,
    redirect_uri: redirectUri,
    response_type: 'code',
    scope: 'openid profile email',
    state: stateVal,
    code_challenge: challenge,
    code_challenge_method: 'S256'
  });
  window.location.href = `${url.replace(/\/+$/, '')}/realms/${realm}/protocol/openid-connect/auth?${params}`;
}

async function handleOidcCallbackIfPresent() {
  const callbackPath = `${BASE_PATH}/auth/callback`;
  if (!window.location.pathname.startsWith(callbackPath)) return;
  const params = new URLSearchParams(window.location.search);
  const code = params.get('code');
  const returnedState = params.get('state');
  const expectedState = sessionStorage.getItem('nd_oidc_state');
  const verifier = sessionStorage.getItem('nd_pkce_verifier');

  if (!code || !verifier || returnedState !== expectedState) {
    showToast('OIDC callback state/PKCE verification failed.', true);
    window.history.replaceState({}, '', `${BASE_PATH}/`);
    return;
  }

  const { url, realm, clientId } = state.config.auth;
  const tokenUrl = `${url.replace(/\/+$/, '')}/realms/${realm}/protocol/openid-connect/token`;
  const body = new URLSearchParams({
    grant_type: 'authorization_code',
    client_id: clientId,
    code,
    redirect_uri: `${window.location.origin}${BASE_PATH}/auth/callback`,
    code_verifier: verifier
  });

  const resp = await fetch(tokenUrl, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body
  });
  const data = await resp.json();
  if (!resp.ok || !data.access_token) {
    showToast(`OIDC token exchange failed: ${data.error_description || data.error || resp.status}`, true);
  } else {
    state.accessToken = data.access_token;
    sessionStorage.setItem('nd_access_token', data.access_token);
    if (data.id_token) sessionStorage.setItem('nd_id_token', data.id_token);
  }
  window.history.replaceState({}, '', `${BASE_PATH}/`);
}

function parseJwtPayload(token) {
  try {
    const part = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/');
    return JSON.parse(atob(part));
  } catch {
    return null;
  }
}

function signOutOidc() {
  const idToken = sessionStorage.getItem('nd_id_token');
  sessionStorage.removeItem('nd_access_token');
  sessionStorage.removeItem('nd_id_token');
  state.accessToken = null;
  const { url, realm } = state.config.auth;
  const params = new URLSearchParams({ post_logout_redirect_uri: `${window.location.origin}${BASE_PATH}/` });
  if (idToken) params.set('id_token_hint', idToken);
  window.location.href = `${url.replace(/\/+$/, '')}/realms/${realm}/protocol/openid-connect/logout?${params}`;
}

function authHeaders() {
  if (state.oidcMode && state.accessToken) {
    return { Authorization: `Bearer ${state.accessToken}` };
  }
  return {
    'X-ND-Actor-Id': state.pilotActor.id,
    'X-ND-Actor-Token': state.pilotActor.token
  };
}

async function apiFetch(path, options = {}) {
  const headers = {
    'Content-Type': 'application/json',
    ...authHeaders(),
    ...(options.headers || {})
  };
  const res = await fetch(apiUrl(path), { ...options, headers });
  const text = await res.text();
  let json = null;
  try { json = text ? JSON.parse(text) : null; } catch { json = { raw: text }; }
  if (!res.ok) {
    const code = json?.errorCode || `HTTP_${res.status}`;
    const msg = json?.message || text || `HTTP ${res.status}`;
    throw new Error(`[${code}] ${msg}`);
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
      btn.type = 'button';
      btn.className = 'btn';
      btn.textContent = t('signOut');
      btn.onclick = signOutOidc;
      box.append(span, btn);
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
  label.textContent = `${t('actorLabel')}:`;
  const select = document.createElement('select');
  select.setAttribute('aria-label', t('actorLabel'));
  PILOT_ACTORS.forEach((a) => {
    const opt = document.createElement('option');
    opt.value = a.id;
    opt.textContent = a.label;
    opt.selected = a.id === state.pilotActor.id;
    select.append(opt);
  });
  select.onchange = () => {
    state.pilotActor = PILOT_ACTORS.find((a) => a.id === select.value) || PILOT_ACTORS[0];
    showToast(`${t('actorLabel')}: ${state.pilotActor.id}`);
  };
  box.append(label, select);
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
      a.href = m.url;
      a.textContent = m.label;
      a.title = m.description || m.label;
      nav.append(a);
    });
  } catch {
    // Standalone mode without NextLife gateway/module-registry
  }
}

async function loadIntegrationStatus() {
  const strip = document.getElementById('integration-strip');
  try {
    const res = await fetch(apiUrl('/api/v1/integrations/status'), { cache: 'no-store' });
    state.integrationStatus = await res.json();
    const s = state.integrationStatus;
    strip.innerHTML = `
      <span class="status-pill"><strong>${t('nextIdStatusLabel')}:</strong> ${s.nextIdOidc?.mode || 'N/A'}</span>
      <span class="status-pill"><strong>${t('nextLogStatusLabel')}:</strong> ${s.nextLogAudit?.mode || 'N/A'}</span>
      <span class="status-pill"><strong>${t('nextHumanStatusLabel')}:</strong> ${s.nextHumanOversight?.status || 'UNAVAILABLE_DEFERRED'}</span>
      <span class="status-pill"><strong>AI:</strong> ${(s.aiProviders?.registeredMockAdapters || []).join(', ')} (mock)</span>
    `;
  } catch (err) {
    strip.textContent = `Status error: ${err.message}`;
  }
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
  } catch (err) {
    showToast(err.message, true);
  }
}

function renderTaskList() {
  const list = document.getElementById('task-list');
  list.innerHTML = '';
  if (!state.tasks.length) {
    list.innerHTML = `<li class="muted">${t('emptyTasks')}</li>`;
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
  } catch (err) {
    showToast(err.message, true);
  }
}

function renderTaskDetail() {
  const container = document.getElementById('task-detail');
  const d = state.selectedDetail;
  if (!d) return;
  const task = d.task;
  const spec = task.spec;
  const rev = task.currentRevisionId || 'rev-v1';

  container.innerHTML = `
    <div class="card-header">
      <div>
        <h2>${escapeHtml(spec.title)}</h2>
        <div class="muted"><code>${escapeHtml(spec.taskId)}</code> · ${escapeHtml(spec.projectId)} · ${escapeHtml(spec.dataClassification)}</div>
      </div>
      <span class="badge badge-state-${task.state}">${task.state}</span>
    </div>

    <div class="meta-grid">
      <div class="meta-box"><strong>Need:</strong><br/>${escapeHtml(spec.naturalLanguageNeed)}</div>
      <div class="meta-box"><strong>Purpose & Benefit Hypothesis:</strong><br/>${escapeHtml(spec.purpose)}<br/><span class="muted">${escapeHtml(spec.benefitHypothesis)}</span></div>
      <div class="meta-box"><strong>State Reason:</strong><br/>${escapeHtml(task.stateReason)}</div>
      <div class="meta-box"><strong>NextHuman Oversight:</strong><br/><code>${escapeHtml(d.nextHumanOversight?.availabilityStatus)}</code> (verified=${d.nextHumanOversight?.humanCenterednessVerified})</div>
    </div>

    <h3>${t('sectionActions')}</h3>
    <div class="actions-grid">
      <button type="button" class="btn" id="act-scope">${t('btnScope')}</button>
      <button type="button" class="btn" id="act-assign">${t('btnAssignHybrid')}</button>
      <button type="button" class="btn" id="act-start">${t('btnStart')}</button>
      <button type="button" class="btn" id="act-codex">${t('btnRunCodex')}</button>
      <button type="button" class="btn" id="act-gemini">${t('btnRunGemini')}</button>
      <button type="button" class="btn" id="act-rev">${t('btnSubmitRev')}</button>
      <button type="button" class="btn" id="act-chk-test">${t('btnCheckTests')}</button>
      <button type="button" class="btn" id="act-chk-sec">${t('btnCheckSec')}</button>
      <button type="button" class="btn btn-primary" id="act-approve">${t('btnApprove')}</button>
      <button type="button" class="btn btn-primary" id="act-deliver">${t('btnDeliver')}</button>
      <button type="button" class="btn btn-warn" id="act-block">${t('btnStopBlock')}</button>
      <button type="button" class="btn btn-danger" id="act-cancel">${t('btnCancel')}</button>
    </div>

    <h3>${t('tabRevisions')} (${task.revisions.length})</h3>
    <div class="evidence-list">
      ${task.revisions.map((r) => `<div class="evidence-item"><code>${escapeHtml(r.revisionId)}</code> · uploader: <code>${escapeHtml(r.submittedByUploaderId)}</code> · ${escapeHtml(r.summary)}</div>`).join('') || '<div class="muted">—</div>'}
    </div>

    <h3 style="margin-top:14px">${t('tabChecks')} (${task.checkEvidence.length})</h3>
    <div class="evidence-list">
      ${task.checkEvidence.map((c) => `<div class="evidence-item"><strong>${c.checkType}: ${c.outcome}</strong> on <code>${escapeHtml(c.revisionId)}</code> by <code>${escapeHtml(c.reviewerActorId)}</code> — ${escapeHtml(c.summary)}</div>`).join('') || '<div class="muted">—</div>'}
    </div>

    <h3 style="margin-top:14px">${t('tabAi')} (${(d.aiExecutions || []).length})</h3>
    <div class="evidence-list">
      ${(d.aiExecutions || []).map((a) => `<div class="evidence-item"><strong>${escapeHtml(a.providerId)}</strong> (${escapeHtml(a.modelVersion)}, mock=${a.mockExecution}) — ${escapeHtml(a.proposedArtifactSummary)}</div>`).join('') || '<div class="muted">—</div>'}
    </div>

    <h3 style="margin-top:14px">${t('tabAudit')} (${task.auditTrail.length})</h3>
    <div class="evidence-list">
      ${task.auditTrail.map((ev) => `<div class="evidence-item"><strong>${escapeHtml(ev.eventType)}</strong> (${ev.fromState || 'START'} → ${ev.toState}) by <code>${escapeHtml(ev.actorId)}</code> · ${escapeHtml(ev.summary)}</div>`).join('')}
    </div>
  `;

  const id = spec.taskId;
  const nextRev = `rev-v${task.revisions.length + 1}`;
  const runAction = async (fn, successMsg) => {
    try {
      await fn();
      showToast(successMsg);
      await loadTasks();
      await loadTaskDetail(id);
    } catch (err) {
      showToast(err.message, true);
    }
  };

  document.getElementById('act-scope').onclick = () => runAction(() =>
    apiFetch(`/api/v1/tasks/${id}/scope`, { method: 'POST', body: JSON.stringify({ rationale: 'Human scope approved via UI' }) }),
    'Scope approved.'
  );
  document.getElementById('act-assign').onclick = () => runAction(() =>
    apiFetch(`/api/v1/tasks/${id}/assign`, {
      method: 'POST',
      body: JSON.stringify({
        mode: 'HYBRID',
        accountableHumanId: state.oidcMode ? (parseJwtPayload(state.accessToken)?.preferred_username || 'human-maintainer-1') : 'human-maintainer-1',
        participants: [
          { actorId: state.oidcMode ? (parseJwtPayload(state.accessToken)?.preferred_username || 'human-dev-1') : 'human-dev-1', actorType: 'HUMAN', role: 'DEVELOPER', workSegment: 'Implementation', authority: 'author' },
          { actorId: 'ai-worker-codex-sim', actorType: 'AI_WORKLOAD', role: 'DEVELOPER', workSegment: 'Test scaffolding', authority: 'assistant', aiProvider: 'mock-codex', aiModelVersion: 'mock-codex-sim-1.0' }
        ]
      })
    }),
    'Assigned in HYBRID mode.'
  );
  document.getElementById('act-start').onclick = () => runAction(() =>
    apiFetch(`/api/v1/tasks/${id}/start`, { method: 'POST', body: JSON.stringify({}) }),
    'Work started.'
  );
  document.getElementById('act-codex').onclick = () => runAction(() =>
    apiFetch(`/api/v1/tasks/${id}/execute-ai`, {
      method: 'POST',
      body: JSON.stringify({ providerId: 'mock-codex', role: 'DEVELOPER', promptSummary: spec.naturalLanguageNeed, requiredCapabilities: ['CODE_GENERATION'], maxAttempts: 2 })
    }),
    'Mock Codex executed.'
  );
  document.getElementById('act-gemini').onclick = () => runAction(() =>
    apiFetch(`/api/v1/tasks/${id}/execute-ai`, {
      method: 'POST',
      body: JSON.stringify({ providerId: 'mock-gemini', role: 'DEVELOPER', promptSummary: spec.naturalLanguageNeed, requiredCapabilities: ['TECHNICAL_REVIEW'], maxAttempts: 2 })
    }),
    'Mock Gemini executed.'
  );
  document.getElementById('act-rev').onclick = () => runAction(() =>
    apiFetch(`/api/v1/tasks/${id}/revisions`, {
      method: 'POST',
      body: JSON.stringify({
        artifactId: `art-${id}`,
        revisionId: nextRev,
        contentDigest: `sha256:ui-${Date.now()}`,
        contributors: [
          { actorId: state.oidcMode ? (parseJwtPayload(state.accessToken)?.preferred_username || 'human-dev-1') : 'human-dev-1', actorType: 'HUMAN', role: 'DEVELOPER', workSegment: 'Core changes', humanAuthorshipProof: true },
          { actorId: 'ai-worker-codex-sim', actorType: 'AI_WORKLOAD', role: 'DEVELOPER', workSegment: 'Mock draft', aiProvider: 'mock-codex', aiModelVersion: 'mock-codex-sim-1.0', humanAuthorshipProof: false }
        ],
        summary: `Revision ${nextRev} submitted via UI`
      })
    }),
    `Submitted ${nextRev}.`
  );
  document.getElementById('act-chk-test').onclick = () => runAction(() =>
    apiFetch(`/api/v1/tasks/${id}/checks`, {
      method: 'POST',
      body: JSON.stringify({ revisionId: rev, checkType: 'AUTOMATED_TESTS', outcome: 'PASSED', summary: 'Automated tests passed', reproducibleCommand: 'mvn -B test' })
    }),
    `AUTOMATED_TESTS PASSED recorded for ${rev}.`
  );
  document.getElementById('act-chk-sec').onclick = () => runAction(() =>
    apiFetch(`/api/v1/tasks/${id}/checks`, {
      method: 'POST',
      body: JSON.stringify({ revisionId: rev, checkType: 'SECURITY_CHECK', outcome: 'PASSED', summary: 'Repository guard passed', reproducibleCommand: 'repository_guard.py' })
    }),
    `SECURITY_CHECK PASSED recorded for ${rev}.`
  );
  document.getElementById('act-approve').onclick = () => runAction(() =>
    apiFetch(`/api/v1/tasks/${id}/decisions`, {
      method: 'POST',
      body: JSON.stringify({ revisionId: rev, decisionType: 'APPROVE', rationale: 'Independent checks verified', limitations: 'Phase A local pilot only' })
    }),
    `Human approval recorded for ${rev}.`
  );
  document.getElementById('act-deliver').onclick = () => runAction(() =>
    apiFetch(`/api/v1/tasks/${id}/deliver`, {
      method: 'POST',
      body: JSON.stringify({ revisionId: rev, deliveryNote: 'Simulated delivery via UI' })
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

  await loadTranslations(state.lang);

  document.querySelectorAll('.lang-btn').forEach((btn) => {
    btn.onclick = async () => {
      await loadTranslations(btn.dataset.lang);
      renderAuthControls();
      await loadIntegrationStatus();
      renderTaskList();
      renderTaskDetail();
    };
  });

  if (state.oidcMode) {
    await handleOidcCallbackIfPresent();
  }

  renderAuthControls();
  await Promise.all([loadNextLifeModules(), loadIntegrationStatus()]);
  await loadTasks();

  document.getElementById('refresh-tasks').onclick = () => loadTasks();

  document.getElementById('propose-form').onsubmit = async (e) => {
    e.preventDefault();
    const fd = new FormData(e.target);
    try {
      const created = await apiFetch('/api/v1/tasks', {
        method: 'POST',
        body: JSON.stringify({
          projectId: fd.get('projectId'),
          repositoryRef: 'human-centered-computing/nextcode-synthetic',
          sourceRevision: '1111111111111111111111111111111111111111',
          title: fd.get('title'),
          naturalLanguageNeed: fd.get('naturalLanguageNeed'),
          purpose: fd.get('purpose'),
          benefitHypothesis: fd.get('benefitHypothesis'),
          acceptanceCriteria: 'Independent tests, security check, and human approval pass on exact revision',
          acceptanceCriteriaVersion: 'ac-v1',
          dataClassification: fd.get('dataClassification'),
          approvedScope: 'Isolated synthetic branch only',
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
    } catch (err) {
      showToast(err.message, true);
    }
  };
}

init();
