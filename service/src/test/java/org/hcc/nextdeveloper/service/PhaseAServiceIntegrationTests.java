package org.hcc.nextdeveloper.service;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.hcc.nextdeveloper.core.contracts.AiCapability;
import org.hcc.nextdeveloper.core.model.ActionType;
import org.hcc.nextdeveloper.core.model.ActorType;
import org.hcc.nextdeveloper.core.model.AssignmentMode;
import org.hcc.nextdeveloper.core.model.CheckOutcome;
import org.hcc.nextdeveloper.core.model.CheckType;
import org.hcc.nextdeveloper.core.model.ContributionSegment;
import org.hcc.nextdeveloper.core.model.DataClassification;
import org.hcc.nextdeveloper.core.model.DecisionType;
import org.hcc.nextdeveloper.core.model.ParticipantSegment;
import org.hcc.nextdeveloper.core.model.Role;
import org.hcc.nextdeveloper.service.api.ApiDtos.AssignTaskRequest;
import org.hcc.nextdeveloper.service.api.ApiDtos.DeliverRequest;
import org.hcc.nextdeveloper.service.api.ApiDtos.ExecuteAiRequest;
import org.hcc.nextdeveloper.service.api.ApiDtos.HumanDecisionRequest;
import org.hcc.nextdeveloper.service.api.ApiDtos.IndependentCheckRequest;
import org.hcc.nextdeveloper.service.api.ApiDtos.IssueGrantRequest;
import org.hcc.nextdeveloper.service.api.ApiDtos.ProposeTaskRequest;
import org.hcc.nextdeveloper.service.api.ApiDtos.ScopeApprovalRequest;
import org.hcc.nextdeveloper.service.api.ApiDtos.StartWorkRequest;
import org.hcc.nextdeveloper.service.api.ApiDtos.SubmitRevisionRequest;
import org.hcc.nextdeveloper.service.security.ActorAuthenticationService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PhaseAServiceIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("ND-P01: Integration status discloses deferred NextHuman and mock-only Phase A boundaries")
    void integrationStatusDisclosesDeferredOversight() throws Exception {
        mockMvc.perform(get("/api/v1/integrations/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.productionDeploymentAuthorized", is(false)))
                .andExpect(jsonPath("$.nextHumanOversight.status", is("UNAVAILABLE_DEFERRED")))
                .andExpect(jsonPath("$.nextHumanOversight.humanCenterednessVerified", is(false)))
                .andExpect(jsonPath("$.nextContribution.disclosure",
                        containsString("LOCAL_MOCK_NOT_BLOCKCHAIN")));
    }

    @Test
    @DisplayName("ND-02 + ND-03 + ND-04: End-to-end persistent workflow with two mock AI providers, negative security checks, and outbox")
    void endToEndPersistentWorkflowAndNegativeChecks() throws Exception {
        String taskId = "task-int-e2e-1";

        // 1. Missing credentials fail closed with 401
        mockMvc.perform(get("/api/v1/tasks"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode", is("UNAUTHORIZED")));

        // 2. Cross-project actor fails closed with 403 WRONG_PROJECT
        ProposeTaskRequest propose = new ProposeTaskRequest(
                "evt-prop-e2e-1", taskId, "req-e2e-1", "proj-nextcode-synthetic",
                "human-centered-computing/nextcode-synthetic", "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
                "Add synthetic health check", "Need an accessible health endpoint",
                "Verify end-to-end Phase A flow", "Expected faster diagnostics (unverified)",
                "Automated tests and independent review pass", "ac-v1",
                DataClassification.INTERNAL, "Isolated branch only",
                new BigDecimal("2.00"), 30, "human-maintainer-1", Role.DEVELOPER,
                "policy-rev-2026-12-01", Set.of(CheckType.AUTOMATED_TESTS, CheckType.SECURITY_CHECK), true
        );
        mockMvc.perform(post("/api/v1/tasks")
                        .header(ActorAuthenticationService.HEADER_ACTOR_ID, "human-other-proj")
                        .header(ActorAuthenticationService.HEADER_ACTOR_TOKEN, "pilot-other-token-01")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(propose)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode", is("WRONG_PROJECT")));

        // 3. Orchestrator proposes task -> PROPOSED
        mockMvc.perform(post("/api/v1/tasks")
                        .header(ActorAuthenticationService.HEADER_ACTOR_ID, "orch-human-1")
                        .header(ActorAuthenticationService.HEADER_ACTOR_TOKEN, "pilot-orch-token-01")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(propose)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.state", is("PROPOSED")));

        // 4. AI workload tries to approve scope -> 403 AI_DECISION_FORBIDDEN
        mockMvc.perform(post("/api/v1/tasks/" + taskId + "/scope")
                        .header(ActorAuthenticationService.HEADER_ACTOR_ID, "ai-worker-codex-sim")
                        .header(ActorAuthenticationService.HEADER_ACTOR_TOKEN, "pilot-ai-codex-token-01")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ScopeApprovalRequest("evt-bad-scope", "AI tries"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode", is("AI_DECISION_FORBIDDEN")));

        // 5. Maintainer approves scope -> SCOPED
        mockMvc.perform(post("/api/v1/tasks/" + taskId + "/scope")
                        .header(ActorAuthenticationService.HEADER_ACTOR_ID, "human-maintainer-1")
                        .header(ActorAuthenticationService.HEADER_ACTOR_TOKEN, "pilot-maint-token-01")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ScopeApprovalRequest("evt-scope-e2e-1", "Scope approved"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state", is("SCOPED")));

        // 6. Orchestrator assigns HYBRID task with distinct human + AI participants -> ASSIGNED
        AssignTaskRequest assign = new AssignTaskRequest(
                "evt-assign-e2e-1", "assign-e2e-1", AssignmentMode.HYBRID,
                List.of(
                        new ParticipantSegment("human-dev-1", ActorType.HUMAN, Role.DEVELOPER,
                                "Design & implementation", "author", null, null),
                        new ParticipantSegment("ai-worker-codex-sim", ActorType.AI_WORKLOAD, Role.DEVELOPER,
                                "Mock code synthesis", "assistant", "mock-codex", "mock-codex-sim-1.0")
                ),
                "human-maintainer-1", Instant.now().plusSeconds(3600)
        );
        mockMvc.perform(post("/api/v1/tasks/" + taskId + "/assign")
                        .header(ActorAuthenticationService.HEADER_ACTOR_ID, "orch-human-1")
                        .header(ActorAuthenticationService.HEADER_ACTOR_TOKEN, "pilot-orch-token-01")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(assign)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state", is("ASSIGNED")));

        // 7. Human developer starts work -> IN_PROGRESS
        mockMvc.perform(post("/api/v1/tasks/" + taskId + "/start")
                        .header(ActorAuthenticationService.HEADER_ACTOR_ID, "human-dev-1")
                        .header(ActorAuthenticationService.HEADER_ACTOR_TOKEN, "pilot-dev-token-01")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new StartWorkRequest("evt-start-e2e-1"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state", is("IN_PROGRESS")));

        // 8. ND-04: Execute BOTH mock providers under identical domain contract
        mockMvc.perform(post("/api/v1/tasks/" + taskId + "/execute-ai")
                        .header(ActorAuthenticationService.HEADER_ACTOR_ID, "ai-worker-codex-sim")
                        .header(ActorAuthenticationService.HEADER_ACTOR_TOKEN, "pilot-ai-codex-token-01")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ExecuteAiRequest(
                                "aireq-codex-1", "mock-codex", Role.DEVELOPER,
                                "Synthesize patch", Set.of(AiCapability.CODE_GENERATION), 2))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.providerId", is("mock-codex")))
                .andExpect(jsonPath("$.mockExecution", is(true)));

        mockMvc.perform(post("/api/v1/tasks/" + taskId + "/execute-ai")
                        .header(ActorAuthenticationService.HEADER_ACTOR_ID, "human-dev-1")
                        .header(ActorAuthenticationService.HEADER_ACTOR_TOKEN, "pilot-dev-token-01")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ExecuteAiRequest(
                                "aireq-gemini-1", "mock-gemini", Role.DEVELOPER,
                                "Review design trade-offs", Set.of(AiCapability.TECHNICAL_REVIEW), 2))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.providerId", is("mock-gemini")))
                .andExpect(jsonPath("$.mockExecution", is(true)));

        // Unsupported capability fails closed (422 CAPABILITY_UNSUPPORTED)
        mockMvc.perform(post("/api/v1/tasks/" + taskId + "/execute-ai")
                        .header(ActorAuthenticationService.HEADER_ACTOR_ID, "human-dev-1")
                        .header(ActorAuthenticationService.HEADER_ACTOR_TOKEN, "pilot-dev-token-01")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ExecuteAiRequest(
                                "aireq-gemini-bad", "mock-gemini", Role.DEVELOPER,
                                "Unsupported codegen", Set.of(AiCapability.CODE_GENERATION), 2))))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode", is("CAPABILITY_UNSUPPORTED")));

        // 9. Submit revision & verify idempotent replay suppresses duplicate contribution credit
        SubmitRevisionRequest submitReq = new SubmitRevisionRequest(
                "evt-rev-e2e-1", "art-e2e-1", "rev-e2e-v1", "sha256:e2ev1",
                List.of(
                        new ContributionSegment("human-dev-1", ActorType.HUMAN, Role.DEVELOPER,
                                "Core implementation", null, null, true),
                        new ContributionSegment("ai-worker-codex-sim", ActorType.AI_WORKLOAD, Role.DEVELOPER,
                                "Mock code scaffold", "mock-codex", "mock-codex-sim-1.0", false)
                ),
                "Initial synthetic revision"
        );
        mockMvc.perform(post("/api/v1/tasks/" + taskId + "/revisions")
                        .header(ActorAuthenticationService.HEADER_ACTOR_ID, "human-dev-1")
                        .header(ActorAuthenticationService.HEADER_ACTOR_TOKEN, "pilot-dev-token-01")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(submitReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.task.state", is("SUBMITTED")))
                .andExpect(jsonPath("$.contributionReceipt.duplicateSuppressed", is(false)));

        // Exact replay of same event -> duplicateSuppressed=true
        mockMvc.perform(post("/api/v1/tasks/" + taskId + "/revisions")
                        .header(ActorAuthenticationService.HEADER_ACTOR_ID, "human-dev-1")
                        .header(ActorAuthenticationService.HEADER_ACTOR_TOKEN, "pilot-dev-token-01")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(submitReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contributionReceipt.duplicateSuppressed", is(true)));

        // 10. Independent checks pass (reviewer is distinct from authors)
        mockMvc.perform(post("/api/v1/tasks/" + taskId + "/checks")
                        .header(ActorAuthenticationService.HEADER_ACTOR_ID, "human-sec-reviewer-1")
                        .header(ActorAuthenticationService.HEADER_ACTOR_TOKEN, "pilot-reviewer-token-01")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new IndependentCheckRequest(
                                "evt-chk-e2e-1", "rev-e2e-v1", CheckType.AUTOMATED_TESTS, CheckOutcome.PASSED,
                                "All unit tests passed", "mvn test"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state", is("INDEPENDENT_REVIEW")));

        mockMvc.perform(post("/api/v1/tasks/" + taskId + "/checks")
                        .header(ActorAuthenticationService.HEADER_ACTOR_ID, "human-sec-reviewer-1")
                        .header(ActorAuthenticationService.HEADER_ACTOR_TOKEN, "pilot-reviewer-token-01")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new IndependentCheckRequest(
                                "evt-chk-e2e-2", "rev-e2e-v1", CheckType.SECURITY_CHECK, CheckOutcome.PASSED,
                                "Repository guard passed", "repository_guard.py"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state", is("INDEPENDENT_REVIEW")));

        // Conflicting replay of check event -> 409 CONFLICTING_REPLAY
        mockMvc.perform(post("/api/v1/tasks/" + taskId + "/checks")
                        .header(ActorAuthenticationService.HEADER_ACTOR_ID, "human-sec-reviewer-1")
                        .header(ActorAuthenticationService.HEADER_ACTOR_TOKEN, "pilot-reviewer-token-01")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new IndependentCheckRequest(
                                "evt-chk-e2e-2", "rev-e2e-v1", CheckType.SECURITY_CHECK, CheckOutcome.FAILED,
                                "Conflicting outcome", "repository_guard.py"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode", is("CONFLICTING_REPLAY")));

        // 11. Independent human approves exact revision -> HUMAN_APPROVED
        mockMvc.perform(post("/api/v1/tasks/" + taskId + "/decisions")
                        .header(ActorAuthenticationService.HEADER_ACTOR_ID, "human-approver-1")
                        .header(ActorAuthenticationService.HEADER_ACTOR_TOKEN, "pilot-approver-token-01")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new HumanDecisionRequest(
                                "evt-dec-e2e-1", "rev-e2e-v1", DecisionType.APPROVE,
                                "Verified independent test and security checks", "Synthetic local pilot only"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state", is("HUMAN_APPROVED")));

        // 12. Simulated delivery succeeds for exact approved revision -> DELIVERED
        mockMvc.perform(post("/api/v1/tasks/" + taskId + "/deliver")
                        .header(ActorAuthenticationService.HEADER_ACTOR_ID, "human-approver-1")
                        .header(ActorAuthenticationService.HEADER_ACTOR_TOKEN, "pilot-approver-token-01")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new DeliverRequest(
                                "evt-del-e2e-1", "rev-e2e-v1", "Simulated delivery verified"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state", is("DELIVERED")));

        // 13. Inspect task shows persisted state, NextHuman UNAVAILABLE_DEFERRED, and AI executions
        mockMvc.perform(get("/api/v1/tasks/" + taskId)
                        .header(ActorAuthenticationService.HEADER_ACTOR_ID, "human-maintainer-1")
                        .header(ActorAuthenticationService.HEADER_ACTOR_TOKEN, "pilot-maint-token-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.task.state", is("DELIVERED")))
                .andExpect(jsonPath("$.nextHumanOversight.availabilityStatus", is("UNAVAILABLE_DEFERRED")))
                .andExpect(jsonPath("$.aiExecutions.length()", is(2)));

        // 14. Outbox recorded transactional domain events
        mockMvc.perform(get("/api/v1/outbox")
                        .header(ActorAuthenticationService.HEADER_ACTOR_ID, "human-maintainer-1")
                        .header(ActorAuthenticationService.HEADER_ACTOR_TOKEN, "pilot-maint-token-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].taskId", is(taskId)));
    }

    @Test
    @DisplayName("ND-03: Grant revocation and data classification policy fail closed")
    void grantRevocationAndDataPolicyFailClosed() throws Exception {
        // Issue a short-lived grant on a custom project then revoke it
        String grantId = "grant-temp-revoke-1";
        IssueGrantRequest issueReq = new IssueGrantRequest(
                grantId, "human-uploader-1", "proj-nextcode-synthetic", Role.DEVELOPER,
                Set.of(ActionType.EXECUTE_AI), Set.of(DataClassification.INTERNAL),
                null, Instant.now().plusSeconds(600)
        );
        mockMvc.perform(post("/api/v1/grants")
                        .header(ActorAuthenticationService.HEADER_ACTOR_ID, "human-maintainer-1")
                        .header(ActorAuthenticationService.HEADER_ACTOR_TOKEN, "pilot-maint-token-01")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(issueReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.revoked", is(false)));

        mockMvc.perform(post("/api/v1/grants/" + grantId + "/revoke")
                        .header(ActorAuthenticationService.HEADER_ACTOR_ID, "human-maintainer-1")
                        .header(ActorAuthenticationService.HEADER_ACTOR_TOKEN, "pilot-maint-token-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revoked", is(true)));

        // CONFIDENTIAL task cannot be executed by mock-codex (only PUBLIC/INTERNAL allowed)
        String confTaskId = "task-conf-policy-1";
        ProposeTaskRequest confPropose = new ProposeTaskRequest(
                "evt-prop-conf-1", confTaskId, "req-conf-1", "proj-nextcode-synthetic",
                "human-centered-computing/nextcode-synthetic", "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb",
                "Confidential task", "Confidential synthetic analysis", "Test data policy",
                "Expected data protection", "Mock codex rejected on confidential data", "ac-v1",
                DataClassification.CONFIDENTIAL, "Isolated test", new BigDecimal("2.00"), 30,
                "human-maintainer-1", Role.DEVELOPER, "policy-rev-2026-12-01",
                Set.of(CheckType.SECURITY_CHECK), true
        );
        mockMvc.perform(post("/api/v1/tasks")
                        .header(ActorAuthenticationService.HEADER_ACTOR_ID, "orch-human-1")
                        .header(ActorAuthenticationService.HEADER_ACTOR_TOKEN, "pilot-orch-token-01")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(confPropose)))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/tasks/" + confTaskId + "/scope")
                        .header(ActorAuthenticationService.HEADER_ACTOR_ID, "human-maintainer-1")
                        .header(ActorAuthenticationService.HEADER_ACTOR_TOKEN, "pilot-maint-token-01")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ScopeApprovalRequest("evt-sc-c1", "ok"))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/tasks/" + confTaskId + "/assign")
                        .header(ActorAuthenticationService.HEADER_ACTOR_ID, "orch-human-1")
                        .header(ActorAuthenticationService.HEADER_ACTOR_TOKEN, "pilot-orch-token-01")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AssignTaskRequest(
                                "evt-as-c1", "assign-c1", AssignmentMode.HUMAN_ONLY,
                                List.of(new ParticipantSegment("human-dev-1", ActorType.HUMAN, Role.DEVELOPER,
                                        "Confidential work", "author", null, null)),
                                "human-maintainer-1", Instant.now().plusSeconds(3600)))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/tasks/" + confTaskId + "/execute-ai")
                        .header(ActorAuthenticationService.HEADER_ACTOR_ID, "human-dev-1")
                        .header(ActorAuthenticationService.HEADER_ACTOR_TOKEN, "pilot-dev-token-01")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ExecuteAiRequest(
                                "aireq-conf-blocked", "mock-codex", Role.DEVELOPER,
                                "Should fail data policy", Set.of(AiCapability.REASONING), 1))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode", is("DATA_POLICY_VIOLATION")));
    }

    @Test
    @DisplayName("ND-P01 / A3-A4: Autonomous factory pipeline runs isolated Git branch, recovers via bounded correction loop, and halts for human approval")
    void autonomousPipelineWithBoundedCorrectionLoop() throws Exception {
        String taskId = "task-auto-pipe-1";
        ProposeTaskRequest propose = new ProposeTaskRequest(
                "evt-prop-pipe-1", taskId, "req-pipe-1", "proj-nextcode-synthetic",
                "human-centered-computing/nextcode-synthetic", "cccccccccccccccccccccccccccccccccccccccc",
                "Autonomous accessible status endpoint", "Users need a status command with accessible output",
                "Validate autonomous isolated Git worker and bounded correction loop",
                "Expected lower manual orchestration effort (unverified until NextResult)",
                "Real shell tests and Git snapshot security scan pass", "ac-v1",
                DataClassification.INTERNAL, "Isolated ephemeral branch only; no direct push to main",
                new BigDecimal("3.00"), 45, "human-maintainer-1", Role.DEVELOPER,
                "policy-rev-2026-12-01", Set.of(CheckType.AUTOMATED_TESTS, CheckType.SECURITY_CHECK), true
        );
        mockMvc.perform(post("/api/v1/tasks")
                        .header(ActorAuthenticationService.HEADER_ACTOR_ID, "orch-human-1")
                        .header(ActorAuthenticationService.HEADER_ACTOR_TOKEN, "pilot-orch-token-01")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(propose)))
                .andExpect(status().isCreated());

        // Running pipeline BEFORE human scope approval must fail closed (422)
        mockMvc.perform(post("/api/v1/tasks/" + taskId + "/run-pipeline")
                        .header(ActorAuthenticationService.HEADER_ACTOR_ID, "human-maintainer-1")
                        .header(ActorAuthenticationService.HEADER_ACTOR_TOKEN, "pilot-maint-token-01")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"producerProviderId\":\"mock-codex\",\"reviewerProviderId\":\"mock-gemini\",\"maxRounds\":3,\"simulateInitialTestFailure\":true}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode", is("INVALID_STATE_TRANSITION")));

        // Human approves scope
        mockMvc.perform(post("/api/v1/tasks/" + taskId + "/scope")
                        .header(ActorAuthenticationService.HEADER_ACTOR_ID, "human-maintainer-1")
                        .header(ActorAuthenticationService.HEADER_ACTOR_TOKEN, "pilot-maint-token-01")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ScopeApprovalRequest("evt-sc-pipe-1", "Approved for isolated factory run"))))
                .andExpect(status().isOk());

        // An authenticated human outside the project cannot mint pipeline worker grants.
        mockMvc.perform(post("/api/v1/tasks/" + taskId + "/run-pipeline")
                        .header(ActorAuthenticationService.HEADER_ACTOR_ID, "human-other-proj")
                        .header(ActorAuthenticationService.HEADER_ACTOR_TOKEN, "pilot-other-token-01")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode", is("WRONG_PROJECT")));

        // Run autonomous pipeline with simulateInitialTestFailure=true -> round 1 fails real test, round 2 fixes & passes!
        var pipelineResult = mockMvc.perform(post("/api/v1/tasks/" + taskId + "/run-pipeline")
                        .header(ActorAuthenticationService.HEADER_ACTOR_ID, "human-maintainer-1")
                        .header(ActorAuthenticationService.HEADER_ACTOR_TOKEN, "pilot-maint-token-01")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"producerProviderId\":\"mock-codex\",\"reviewerProviderId\":\"mock-gemini\",\"maxRounds\":3,\"simulateInitialTestFailure\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("READY_FOR_HUMAN_APPROVAL")))
                .andExpect(jsonPath("$.roundsExecuted", is(2)))
                .andExpect(jsonPath("$.unifiedDiff", containsString("src/status.sh")))
                .andExpect(jsonPath("$.testOutput", containsString("ALL FEATURE ACCEPTANCE CHECKS PASSED")))
                .andExpect(jsonPath("$.securityScanJson", containsString("\"passed\""))).andReturn();

        String runId = objectMapper.readTree(pipelineResult.getResponse().getContentAsString()).path("runId").asText();
        mockMvc.perform(get("/api/v1/tasks/" + taskId + "/runs/" + runId + "/bundle.zip"))
                .andExpect(status().isUnauthorized());
        var zipResult = mockMvc.perform(get("/api/v1/tasks/" + taskId + "/runs/" + runId + "/bundle.zip")
                        .header(ActorAuthenticationService.HEADER_ACTOR_ID, "human-maintainer-1")
                        .header(ActorAuthenticationService.HEADER_ACTOR_TOKEN, "pilot-maint-token-01"))
                .andExpect(status().isOk()).andReturn();
        try (var zip = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(
                zipResult.getResponse().getContentAsByteArray()))) {
            org.junit.jupiter.api.Assertions.assertNotNull(zip.getNextEntry());
        }

        // Task must be stopped cleanly at INDEPENDENT_REVIEW (NEVER auto-approved or auto-delivered!)
        mockMvc.perform(get("/api/v1/tasks/" + taskId)
                        .header(ActorAuthenticationService.HEADER_ACTOR_ID, "human-maintainer-1")
                        .header(ActorAuthenticationService.HEADER_ACTOR_TOKEN, "pilot-maint-token-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.task.state", is("INDEPENDENT_REVIEW")))
                .andExpect(jsonPath("$.pipelineRuns.length()", is(1)))
                .andExpect(jsonPath("$.contributionSummary.humanSegments", is(0)))
                .andExpect(jsonPath("$.contributionSummary.aiSegments", is(1)));
        mockMvc.perform(get("/api/v1/tasks/" + taskId)
                        .header(ActorAuthenticationService.HEADER_ACTOR_ID, "human-other-proj")
                        .header(ActorAuthenticationService.HEADER_ACTOR_TOKEN, "pilot-other-token-01"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/tasks/" + taskId + "/runs/" + runId + "/bundle.zip")
                        .header(ActorAuthenticationService.HEADER_ACTOR_ID, "human-other-proj")
                        .header(ActorAuthenticationService.HEADER_ACTOR_TOKEN, "pilot-other-token-01"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/tasks")
                        .header(ActorAuthenticationService.HEADER_ACTOR_ID, "nd-worker-producer")
                        .header(ActorAuthenticationService.HEADER_ACTOR_TOKEN, "internal-non-login-worker-nd-worker-producer"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/outbox")
                        .header(ActorAuthenticationService.HEADER_ACTOR_ID, "human-other-proj")
                        .header(ActorAuthenticationService.HEADER_ACTOR_TOKEN, "pilot-other-token-01"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()", is(0)));
        mockMvc.perform(get("/api/nextdeveloper/summary")
                        .header(ActorAuthenticationService.HEADER_ACTOR_ID, "human-other-proj")
                        .header(ActorAuthenticationService.HEADER_ACTOR_TOKEN, "pilot-other-token-01"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.taskCount", is(0)));

        // Tasks awaiting independent review cannot invoke further AI execution (422).
        mockMvc.perform(post("/api/v1/tasks/" + taskId + "/run-pipeline")
                        .header(ActorAuthenticationService.HEADER_ACTOR_ID, "human-maintainer-1")
                        .header(ActorAuthenticationService.HEADER_ACTOR_TOKEN, "pilot-maint-token-01")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"producerProviderId\":\"openai-codex\",\"reviewerProviderId\":\"mock-gemini\",\"maxRounds\":1,\"simulateInitialTestFailure\":false}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode", is("INVALID_STATE_TRANSITION")));
    }
}
