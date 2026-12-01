#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BASE_URL:-http://127.0.0.1:8080}"
TASK_ID="task-docker-smoke-$(date +%s)"

echo "==> 1. Waiting for service health at ${BASE_URL}/actuator/health"
for i in $(seq 1 30); do
  if curl -fsS "${BASE_URL}/actuator/health" | grep -q '"status":"UP"'; then
    echo "    Service is UP."
    break
  fi
  if [ "$i" -eq 30 ]; then
    echo "ERROR: Service did not become healthy in time." >&2
    exit 1
  fi
  sleep 2
done

assert_status() {
  local expected="$1"
  local actual="$2"
  local label="$3"
  if [ "$actual" != "$expected" ]; then
    echo "FAIL [${label}]: expected HTTP ${expected}, got HTTP ${actual}" >&2
    exit 1
  fi
  echo "PASS [${label}]: HTTP ${actual}"
}

echo "==> 2. Verify ND-P01 integration status (NextHuman UNAVAILABLE_DEFERRED, mock-only AI)"
STATUS_JSON=$(curl -fsS "${BASE_URL}/api/v1/integrations/status")
echo "$STATUS_JSON" | jq -e '.productionDeploymentAuthorized == false and .nextHumanOversight.status == "UNAVAILABLE_DEFERRED" and .nextHumanOversight.humanCenterednessVerified == false' >/dev/null
echo "PASS [ND-P01 disclosure]: NextHuman UNAVAILABLE_DEFERRED, no fabricated human-centered pass."

echo "==> 3. Negative ND-03 checks: unauthenticated (401) & cross-project (403)"
CODE=$(curl -s -o /dev/null -w "%{http_code}" "${BASE_URL}/api/v1/tasks")
assert_status "401" "$CODE" "Unauthenticated request denied"

PROPOSE_PAYLOAD=$(cat <<JSON
{
  "eventId": "evt-prop-${TASK_ID}",
  "taskId": "${TASK_ID}",
  "requestId": "req-${TASK_ID}",
  "projectId": "proj-nextcode-synthetic",
  "repositoryRef": "human-centered-computing/nextcode-synthetic",
  "sourceRevision": "1111111111111111111111111111111111111111",
  "title": "Docker pilot synthetic feature",
  "naturalLanguageNeed": "Provide a synthetic status command for Docker end-to-end verification",
  "purpose": "Verify persistent PostgreSQL workflow and security gates in Docker",
  "benefitHypothesis": "Expected higher accountability (unverified; NextResult pending)",
  "acceptanceCriteria": "Independent tests, security check, and human approval pass on exact revision",
  "acceptanceCriteriaVersion": "ac-v1",
  "dataClassification": "INTERNAL",
  "approvedScope": "Synthetic isolated pilot only",
  "budgetLimitUsd": 3.00,
  "timeLimitMinutes": 45,
  "accountableHumanId": "human-maintainer-1",
  "requiredRole": "DEVELOPER",
  "securityPolicyRevision": "policy-rev-2026-12-01",
  "requiredChecks": ["AUTOMATED_TESTS", "SECURITY_CHECK"],
  "humanApprovalRequired": true
}
JSON
)

CODE=$(curl -s -o /dev/null -w "%{http_code}" -X POST "${BASE_URL}/api/v1/tasks" \
  -H "Content-Type: application/json" \
  -H "X-ND-Actor-Id: human-other-proj" \
  -H "X-ND-Actor-Token: pilot-other-token-01" \
  -d "$PROPOSE_PAYLOAD")
assert_status "403" "$CODE" "Cross-project write denied"

echo "==> 4. Propose -> Scope -> Hybrid Assign -> Start"
CODE=$(curl -s -o /dev/null -w "%{http_code}" -X POST "${BASE_URL}/api/v1/tasks" \
  -H "Content-Type: application/json" \
  -H "X-ND-Actor-Id: orch-human-1" \
  -H "X-ND-Actor-Token: pilot-orch-token-01" \
  -d "$PROPOSE_PAYLOAD")
assert_status "201" "$CODE" "Propose task"

CODE=$(curl -s -o /dev/null -w "%{http_code}" -X POST "${BASE_URL}/api/v1/tasks/${TASK_ID}/scope" \
  -H "Content-Type: application/json" \
  -H "X-ND-Actor-Id: human-maintainer-1" \
  -H "X-ND-Actor-Token: pilot-maint-token-01" \
  -d "{\"eventId\":\"evt-scope-${TASK_ID}\",\"rationale\":\"Human maintainer approved synthetic scope\"}")
assert_status "200" "$CODE" "Approve scope (human only)"

EXPIRY=$(date -u -d "+2 hours" +"%Y-%m-%dT%H:%M:%SZ" 2>/dev/null || python3 -c "import datetime; print((datetime.datetime.now(datetime.timezone.utc)+datetime.timedelta(hours=2)).strftime('%Y-%m-%dT%H:%M:%SZ'))")
CODE=$(curl -s -o /dev/null -w "%{http_code}" -X POST "${BASE_URL}/api/v1/tasks/${TASK_ID}/assign" \
  -H "Content-Type: application/json" \
  -H "X-ND-Actor-Id: orch-human-1" \
  -H "X-ND-Actor-Token: pilot-orch-token-01" \
  -d "{
    \"eventId\": \"evt-assign-${TASK_ID}\",
    \"assignmentId\": \"assign-${TASK_ID}\",
    \"mode\": \"HYBRID\",
    \"participants\": [
      {\"actorId\":\"human-dev-1\",\"actorType\":\"HUMAN\",\"role\":\"DEVELOPER\",\"workSegment\":\"Core code\",\"authority\":\"author\"},
      {\"actorId\":\"ai-worker-codex-sim\",\"actorType\":\"AI_WORKLOAD\",\"role\":\"DEVELOPER\",\"workSegment\":\"Test scaffold\",\"authority\":\"assistant\",\"aiProvider\":\"mock-codex\",\"aiModelVersion\":\"mock-codex-sim-1.0\"}
    ],
    \"accountableHumanId\": \"human-maintainer-1\",
    \"expiresAt\": \"${EXPIRY}\"
  }")
assert_status "200" "$CODE" "Hybrid assignment"

CODE=$(curl -s -o /dev/null -w "%{http_code}" -X POST "${BASE_URL}/api/v1/tasks/${TASK_ID}/start" \
  -H "Content-Type: application/json" \
  -H "X-ND-Actor-Id: human-dev-1" \
  -H "X-ND-Actor-Token: pilot-dev-token-01" \
  -d "{\"eventId\":\"evt-start-${TASK_ID}\"}")
assert_status "200" "$CODE" "Start work"

echo "==> 5. ND-04: Dual mock AI providers + fail-closed unsupported capability"
CODE=$(curl -s -o /dev/null -w "%{http_code}" -X POST "${BASE_URL}/api/v1/tasks/${TASK_ID}/execute-ai" \
  -H "Content-Type: application/json" \
  -H "X-ND-Actor-Id: ai-worker-codex-sim" \
  -H "X-ND-Actor-Token: pilot-ai-codex-token-01" \
  -d "{\"requestId\":\"aireq-c-${TASK_ID}\",\"providerId\":\"mock-codex\",\"role\":\"DEVELOPER\",\"promptSummary\":\"Draft patch\",\"requiredCapabilities\":[\"CODE_GENERATION\"],\"maxAttempts\":2}")
assert_status "200" "$CODE" "Mock Codex execution"

CODE=$(curl -s -o /dev/null -w "%{http_code}" -X POST "${BASE_URL}/api/v1/tasks/${TASK_ID}/execute-ai" \
  -H "Content-Type: application/json" \
  -H "X-ND-Actor-Id: human-dev-1" \
  -H "X-ND-Actor-Token: pilot-dev-token-01" \
  -d "{\"requestId\":\"aireq-g-${TASK_ID}\",\"providerId\":\"mock-gemini\",\"role\":\"DEVELOPER\",\"promptSummary\":\"Technical review\",\"requiredCapabilities\":[\"TECHNICAL_REVIEW\"],\"maxAttempts\":2}")
assert_status "200" "$CODE" "Mock Gemini execution"

CODE=$(curl -s -o /dev/null -w "%{http_code}" -X POST "${BASE_URL}/api/v1/tasks/${TASK_ID}/execute-ai" \
  -H "Content-Type: application/json" \
  -H "X-ND-Actor-Id: human-dev-1" \
  -H "X-ND-Actor-Token: pilot-dev-token-01" \
  -d "{\"requestId\":\"aireq-bad-${TASK_ID}\",\"providerId\":\"mock-gemini\",\"role\":\"DEVELOPER\",\"promptSummary\":\"Unsupported\",\"requiredCapabilities\":[\"CODE_GENERATION\"],\"maxAttempts\":1}")
assert_status "422" "$CODE" "Unsupported capability fails closed"

echo "==> 6. Submit revision v1, pass independent checks, test AI approval ban, approve v1, test stale-revision invalidation"
REV1_PAYLOAD="{
  \"eventId\": \"evt-rev1-${TASK_ID}\",
  \"artifactId\": \"art-${TASK_ID}\",
  \"revisionId\": \"rev-v1\",
  \"contentDigest\": \"sha256:docker-v1\",
  \"contributors\": [
    {\"actorId\":\"human-dev-1\",\"actorType\":\"HUMAN\",\"role\":\"DEVELOPER\",\"workSegment\":\"Implementation\",\"humanAuthorshipProof\":true},
    {\"actorId\":\"ai-worker-codex-sim\",\"actorType\":\"AI_WORKLOAD\",\"role\":\"DEVELOPER\",\"workSegment\":\"Tests\",\"aiProvider\":\"mock-codex\",\"aiModelVersion\":\"mock-codex-sim-1.0\",\"humanAuthorshipProof\":false}
  ],
  \"summary\": \"Docker smoke test revision v1\"
}"
CODE=$(curl -s -o /dev/null -w "%{http_code}" -X POST "${BASE_URL}/api/v1/tasks/${TASK_ID}/revisions" \
  -H "Content-Type: application/json" \
  -H "X-ND-Actor-Id: human-dev-1" \
  -H "X-ND-Actor-Token: pilot-dev-token-01" \
  -d "$REV1_PAYLOAD")
assert_status "200" "$CODE" "Submit revision v1"

# Exact replay must be idempotent with duplicateSuppressed=true
REPLAY_JSON=$(curl -fsS -X POST "${BASE_URL}/api/v1/tasks/${TASK_ID}/revisions" \
  -H "Content-Type: application/json" \
  -H "X-ND-Actor-Id: human-dev-1" \
  -H "X-ND-Actor-Token: pilot-dev-token-01" \
  -d "$REV1_PAYLOAD")
echo "$REPLAY_JSON" | jq -e '.contributionReceipt.duplicateSuppressed == true' >/dev/null
echo "PASS [Idempotent replay]: duplicate contribution credit suppressed."

# Independent checks pass
CODE=$(curl -s -o /dev/null -w "%{http_code}" -X POST "${BASE_URL}/api/v1/tasks/${TASK_ID}/checks" \
  -H "Content-Type: application/json" \
  -H "X-ND-Actor-Id: human-sec-reviewer-1" \
  -H "X-ND-Actor-Token: pilot-reviewer-token-01" \
  -d "{\"eventId\":\"evt-chk1-${TASK_ID}\",\"revisionId\":\"rev-v1\",\"checkType\":\"AUTOMATED_TESTS\",\"outcome\":\"PASSED\",\"summary\":\"Unit tests passed\",\"reproducibleCommand\":\"mvn test\"}")
assert_status "200" "$CODE" "Independent AUTOMATED_TESTS passed"

CODE=$(curl -s -o /dev/null -w "%{http_code}" -X POST "${BASE_URL}/api/v1/tasks/${TASK_ID}/checks" \
  -H "Content-Type: application/json" \
  -H "X-ND-Actor-Id: human-sec-reviewer-1" \
  -H "X-ND-Actor-Token: pilot-reviewer-token-01" \
  -d "{\"eventId\":\"evt-chk2-${TASK_ID}\",\"revisionId\":\"rev-v1\",\"checkType\":\"SECURITY_CHECK\",\"outcome\":\"PASSED\",\"summary\":\"Guard passed\",\"reproducibleCommand\":\"repository_guard.py\"}")
assert_status "200" "$CODE" "Independent SECURITY_CHECK passed"

# AI attempts approval -> 403
CODE=$(curl -s -o /dev/null -w "%{http_code}" -X POST "${BASE_URL}/api/v1/tasks/${TASK_ID}/decisions" \
  -H "Content-Type: application/json" \
  -H "X-ND-Actor-Id: ai-worker-codex-sim" \
  -H "X-ND-Actor-Token: pilot-ai-codex-token-01" \
  -d "{\"eventId\":\"evt-ai-bad-${TASK_ID}\",\"revisionId\":\"rev-v1\",\"decisionType\":\"APPROVE\",\"rationale\":\"AI self-approve\",\"limitations\":\"none\"}")
assert_status "403" "$CODE" "AI approval rejected"

# Independent human approves v1
CODE=$(curl -s -o /dev/null -w "%{http_code}" -X POST "${BASE_URL}/api/v1/tasks/${TASK_ID}/decisions" \
  -H "Content-Type: application/json" \
  -H "X-ND-Actor-Id: human-approver-1" \
  -H "X-ND-Actor-Token: pilot-approver-token-01" \
  -d "{\"eventId\":\"evt-appr-v1-${TASK_ID}\",\"revisionId\":\"rev-v1\",\"decisionType\":\"APPROVE\",\"rationale\":\"Independent evidence verified\",\"limitations\":\"Synthetic Docker pilot\"}")
assert_status "200" "$CODE" "Human approved rev-v1"

echo "==> 7. ND-02 Container Restart Recovery Test"
if [ "${SKIP_RESTART_TEST:-false}" != "true" ]; then
  docker compose restart nextdeveloper-api
  for i in $(seq 1 30); do
    if curl -fsS "${BASE_URL}/actuator/health" | grep -q '"status":"UP"'; then
      break
    fi
    sleep 2
  done
  RECOVERED_JSON=$(curl -fsS "${BASE_URL}/api/v1/tasks/${TASK_ID}" \
    -H "X-ND-Actor-Id: human-maintainer-1" \
    -H "X-ND-Actor-Token: pilot-maint-token-01")
  echo "$RECOVERED_JSON" | jq -e '.task.state == "HUMAN_APPROVED" and .task.currentRevisionId == "rev-v1" and (.aiExecutions | length) == 2' >/dev/null
  echo "PASS [Restart recovery]: Task state, revision, evidence, and AI execution history recovered from PostgreSQL."
fi

echo "==> 7b. Verify NextDeveloper UI container health and runtime-config"
curl -fsS "${BASE_URL}/health" | jq -e '.status == "ok"' >/dev/null
curl -fsS "${BASE_URL}/assets/runtime-config.json" | jq -e '.moduleId == "nextdeveloper"' >/dev/null
echo "PASS [UI]: /health and /assets/runtime-config.json verified."

echo "==> 8. Deliver exact approved revision -> DELIVERED"
CODE=$(curl -s -o /dev/null -w "%{http_code}" -X POST "${BASE_URL}/api/v1/tasks/${TASK_ID}/deliver" \
  -H "Content-Type: application/json" \
  -H "X-ND-Actor-Id: human-approver-1" \
  -H "X-ND-Actor-Token: pilot-approver-token-01" \
  -d "{\"eventId\":\"evt-del-v1-${TASK_ID}\",\"revisionId\":\"rev-v1\",\"deliveryNote\":\"Simulated delivery after restart recovery\"}")
assert_status "200" "$CODE" "Simulated delivery after container restart"

echo "==> 9. Verify 12 canonical roles catalog and autonomous pipeline (isolated Git workspace + bounded correction loop)"
ROLES_JSON=$(curl -fsS "${BASE_URL}/api/v1/roles")
echo "$ROLES_JSON" | jq -e 'length == 12' >/dev/null
echo "PASS [12 Roles]: /api/v1/roles returned all 12 canonical NextDeveloper roles."

AUTO_TASK_ID="task-docker-auto-$(date +%s)"
AUTO_PROPOSE=$(cat <<JSON
{
  "eventId": "evt-prop-${AUTO_TASK_ID}",
  "taskId": "${AUTO_TASK_ID}",
  "requestId": "req-${AUTO_TASK_ID}",
  "projectId": "proj-nextcode-synthetic",
  "repositoryRef": "human-centered-computing/nextcode-synthetic",
  "sourceRevision": "2222222222222222222222222222222222222222",
  "title": "Autonomous factory pipeline smoke feature",
  "naturalLanguageNeed": "Generate an isolated Git patch, run real executable tests, self-correct on initial failure, and stop at INDEPENDENT_REVIEW for human approval",
  "purpose": "Verify isolated Git workspace worker and bounded correction loop inside hardened Docker container",
  "benefitHypothesis": "Faster verified draft preparation with mandatory human approval gate",
  "acceptanceCriteria": "Executable test suite passes, exact-commit security scan has 0 findings, and task stops at INDEPENDENT_REVIEW",
  "acceptanceCriteriaVersion": "ac-v1",
  "dataClassification": "INTERNAL",
  "approvedScope": "Isolated temporary Git sandbox inside container /tmp",
  "budgetLimitUsd": 4.00,
  "timeLimitMinutes": 30,
  "accountableHumanId": "human-maintainer-1",
  "requiredRole": "DEVELOPER",
  "securityPolicyRevision": "policy-rev-2026-12-01",
  "requiredChecks": ["AUTOMATED_TESTS", "SECURITY_CHECK"],
  "humanApprovalRequired": true
}
JSON
)

CODE=$(curl -s -o /dev/null -w "%{http_code}" -X POST "${BASE_URL}/api/v1/tasks" \
  -H "Content-Type: application/json" \
  -H "X-ND-Actor-Id: orch-human-1" \
  -H "X-ND-Actor-Token: pilot-orch-token-01" \
  -d "$AUTO_PROPOSE")
assert_status "201" "$CODE" "Propose autonomous pipeline task"

CODE=$(curl -s -o /dev/null -w "%{http_code}" -X POST "${BASE_URL}/api/v1/tasks/${AUTO_TASK_ID}/scope" \
  -H "Content-Type: application/json" \
  -H "X-ND-Actor-Id: human-maintainer-1" \
  -H "X-ND-Actor-Token: pilot-maint-token-01" \
  -d "{\"eventId\":\"evt-scope-${AUTO_TASK_ID}\",\"rationale\":\"Human maintainer approved autonomous pipeline scope\"}")
assert_status "200" "$CODE" "Approve autonomous pipeline scope"

RUN_JSON=$(curl -fsS -X POST "${BASE_URL}/api/v1/tasks/${AUTO_TASK_ID}/run-pipeline" \
  -H "Content-Type: application/json" \
  -H "X-ND-Actor-Id: human-maintainer-1" \
  -H "X-ND-Actor-Token: pilot-maint-token-01" \
  -d '{"producerProviderId":"mock-codex","reviewerProviderId":"mock-gemini","maxRounds":3,"simulateInitialTestFailure":true}')

echo "$RUN_JSON" | jq -e '
  .status == "READY_FOR_HUMAN_APPROVAL" and
  .roundsExecuted == 2 and
  (.unifiedDiff | length) > 20 and
  (.testOutput | contains("ALL FEATURE ACCEPTANCE CHECKS PASSED")) and
  (.securityScanJson | contains("\"passed\"")) and
  (.finalCommitSha | length) == 40
' >/dev/null
echo "PASS [Autonomous Pipeline]: Bounded 2-round self-correction produced verified Git commit, unified diff, passing executable tests, and halted at INDEPENDENT_REVIEW."

AUTO_INSPECT=$(curl -fsS "${BASE_URL}/api/v1/tasks/${AUTO_TASK_ID}" \
  -H "X-ND-Actor-Id: human-maintainer-1" \
  -H "X-ND-Actor-Token: pilot-maint-token-01")
echo "$AUTO_INSPECT" | jq -e '.task.state == "INDEPENDENT_REVIEW" and (.pipelineRuns | length) == 1' >/dev/null
echo "PASS [Human Gate Enforced]: Autonomous pipeline persisted run record and stopped cleanly at INDEPENDENT_REVIEW."

echo "==> 10. Verify persisted ZIP artifact and declared contribution counters"
echo "$AUTO_INSPECT" | jq -e '.contributionSummary.humanSegments == 0 and .contributionSummary.aiSegments == 1' >/dev/null
AUTO_RUN_ID=$(echo "$RUN_JSON" | jq -r '.runId')
ZIP_BEFORE=$(mktemp)
ZIP_AFTER=$(mktemp)
trap 'rm -f "$ZIP_BEFORE" "$ZIP_AFTER"' EXIT
BUNDLE_URL="${BASE_URL}/api/v1/tasks/${AUTO_TASK_ID}/runs/${AUTO_RUN_ID}/bundle.zip"
curl -fsS "$BUNDLE_URL" \
  -H "X-ND-Actor-Id: human-maintainer-1" \
  -H "X-ND-Actor-Token: pilot-maint-token-01" -o "$ZIP_BEFORE"
python3 - "$ZIP_BEFORE" <<'PYZIP'
import sys
import zipfile
with zipfile.ZipFile(sys.argv[1]) as archive:
    assert "src/status.sh" in archive.namelist()
    assert archive.testzip() is None
PYZIP
if [ "${SKIP_RESTART_TEST:-false}" != "true" ]; then
  docker compose restart nextdeveloper-api
  for i in $(seq 1 30); do
    if curl -fsS "${BASE_URL}/actuator/health" | grep -q '\"status\":\"UP\"'; then
      break
    fi
    sleep 2
  done
  curl -fsS "$BUNDLE_URL" \
    -H "X-ND-Actor-Id: human-maintainer-1" \
    -H "X-ND-Actor-Token: pilot-maint-token-01" -o "$ZIP_AFTER"
  # ZIP entry timestamps may differ; compare the persisted file contents instead.
  python3 - "$ZIP_BEFORE" "$ZIP_AFTER" <<'PYZIP'
import sys
import zipfile
with zipfile.ZipFile(sys.argv[1]) as before, zipfile.ZipFile(sys.argv[2]) as after:
    assert before.namelist() == after.namelist()
    assert all(before.read(name) == after.read(name) for name in before.namelist())
PYZIP
fi
echo "PASS [Artifacts]: ZIP is valid and generated files remain downloadable after restart."

echo "ALL DOCKER SMOKE TESTS PASSED (taskId=${TASK_ID}, autoTaskId=${AUTO_TASK_ID})."

