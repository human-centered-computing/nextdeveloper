package org.hcc.nextdeveloper.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.hcc.nextdeveloper.core.engine.WorkflowEngine;
import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.hcc.nextdeveloper.core.exception.DomainRuleException.ErrorCode;
import org.hcc.nextdeveloper.core.model.ActionType;
import org.hcc.nextdeveloper.core.model.ActorPrincipal;
import org.hcc.nextdeveloper.core.model.ActorType;
import org.hcc.nextdeveloper.core.model.AssignmentMode;
import org.hcc.nextdeveloper.core.model.CheckOutcome;
import org.hcc.nextdeveloper.core.model.CheckType;
import org.hcc.nextdeveloper.core.model.ContributionEvidenceRecord;
import org.hcc.nextdeveloper.core.model.ContributionSegment;
import org.hcc.nextdeveloper.core.model.DataClassification;
import org.hcc.nextdeveloper.core.model.DecisionType;
import org.hcc.nextdeveloper.core.model.FactoryTask;
import org.hcc.nextdeveloper.core.model.ParticipantSegment;
import org.hcc.nextdeveloper.core.model.PermissionGrant;
import org.hcc.nextdeveloper.core.model.Role;
import org.hcc.nextdeveloper.core.model.TaskAssignment;
import org.hcc.nextdeveloper.core.model.TaskSpec;
import org.hcc.nextdeveloper.core.model.WorkflowState;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Acceptance test suite implementing all 12 scenarios from
 * nextroadmap/NextDeveloper/ND-01-java-task-role-pilot.md (ND-01-T01 through ND-01-T12)
 * using synthetic identities, projects, revisions, and evidence only.
 */
class Nd01AcceptanceTests {

    private static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");
    private static final Instant T1 = Instant.parse("2026-12-01T10:05:00Z");
    private static final Instant T2 = Instant.parse("2026-12-01T10:10:00Z");
    private static final Instant T3 = Instant.parse("2026-12-01T10:15:00Z");
    private static final Instant T4 = Instant.parse("2026-12-01T10:20:00Z");
    private static final Instant T5 = Instant.parse("2026-12-01T10:25:00Z");
    private static final Instant T6 = Instant.parse("2026-12-01T10:30:00Z");
    private static final Instant EXPIRY = Instant.parse("2026-12-01T12:00:00Z");
    private static final Instant AFTER_EXPIRY = Instant.parse("2026-12-01T12:01:00Z");

    private static final String PROJECT_SYNTHETIC = "proj-nextcode-synthetic";
    private static final String OTHER_PROJECT = "proj-other-synthetic";

    private WorkflowEngine engine;

    private ActorPrincipal maintainer;
    private ActorPrincipal orchestrator;
    private ActorPrincipal humanDev;
    private ActorPrincipal humanUploader;
    private ActorPrincipal aiWorker;
    private ActorPrincipal independentReviewer;
    private ActorPrincipal independentApprover;

    private List<PermissionGrant> grants;

    @BeforeEach
    void setUp() {
        engine = new WorkflowEngine();
        maintainer = new ActorPrincipal("human-maintainer-1", "Synthetic Maintainer", ActorType.HUMAN);
        orchestrator = new ActorPrincipal("orch-human-1", "Synthetic Orchestrator", ActorType.HUMAN);
        humanDev = new ActorPrincipal("human-dev-1", "Synthetic Developer", ActorType.HUMAN);
        humanUploader = new ActorPrincipal("human-uploader-1", "Synthetic Uploader", ActorType.HUMAN);
        aiWorker = new ActorPrincipal("ai-worker-codex-sim", "Synthetic AI Worker", ActorType.AI_WORKLOAD);
        independentReviewer = new ActorPrincipal("human-sec-reviewer-1", "Independent Reviewer", ActorType.HUMAN);
        independentApprover = new ActorPrincipal("human-approver-1", "Independent Human Approver", ActorType.HUMAN);

        grants = new ArrayList<>();
        grants.add(grant("grant-maint", maintainer.actorId(), PROJECT_SYNTHETIC, Role.HUMAN_APPROVER,
                Set.of(ActionType.PROPOSE_TASK, ActionType.APPROVE_SCOPE, ActionType.STOP_OR_BLOCK,
                        ActionType.CANCEL_TASK, ActionType.REQUEST_CHANGES)));
        grants.add(grant("grant-orch", orchestrator.actorId(), PROJECT_SYNTHETIC, Role.ORCHESTRATOR,
                Set.of(ActionType.PROPOSE_TASK, ActionType.ASSIGN_TASK)));
        grants.add(grant("grant-dev", humanDev.actorId(), PROJECT_SYNTHETIC, Role.DEVELOPER,
                Set.of(ActionType.START_WORK, ActionType.SUBMIT_REVISION)));
        grants.add(grant("grant-uploader", humanUploader.actorId(), PROJECT_SYNTHETIC, Role.DEVELOPER,
                Set.of(ActionType.START_WORK, ActionType.SUBMIT_REVISION)));
        grants.add(grant("grant-ai", aiWorker.actorId(), PROJECT_SYNTHETIC, Role.DEVELOPER,
                Set.of(ActionType.START_WORK, ActionType.EXECUTE_AI, ActionType.SUBMIT_REVISION)));
        grants.add(grant("grant-rev", independentReviewer.actorId(), PROJECT_SYNTHETIC, Role.SECURITY_SPECIALIST,
                Set.of(ActionType.RECORD_INDEPENDENT_CHECK)));
        grants.add(grant("grant-appr", independentApprover.actorId(), PROJECT_SYNTHETIC, Role.HUMAN_APPROVER,
                Set.of(ActionType.APPROVE_HUMAN_DECISION, ActionType.DELIVER_SIMULATED,
                        ActionType.REQUEST_CHANGES, ActionType.STOP_OR_BLOCK, ActionType.CANCEL_TASK)));
    }

    @Test
    @DisplayName("ND-01-T01: Human-only assignment succeeds and retains actual human contributor")
    void nd01T01_humanOnlyAssignment() {
        FactoryTask task = proposeAndScope("task-t01");
        TaskAssignment assignment = new TaskAssignment(
                "assign-t01", "task-t01", PROJECT_SYNTHETIC, AssignmentMode.HUMAN_ONLY,
                List.of(new ParticipantSegment(humanDev.actorId(), ActorType.HUMAN, Role.DEVELOPER,
                        "Implement synthetic greeting endpoint", "scoped-pr", null, null)),
                maintainer.actorId(), orchestrator.actorId(), T1, EXPIRY
        );

        engine.assignTask("evt-assign-1", orchestrator, grants, task, assignment, T1);
        engine.startWork("evt-start-1", humanDev, grants, task, T2);
        engine.submitRevision(
                "evt-sub-1", "contrib-ev-1", humanDev, grants, task,
                "art-nextcode-1", "rev-001", "sha256:aaa111",
                List.of(new ContributionSegment(humanDev.actorId(), ActorType.HUMAN, Role.DEVELOPER,
                        "Wrote implementation and tests", null, null, true)),
                "Synthetic human-only revision", T3
        );
        passRequiredChecks(task, "rev-001", "t01");
        engine.recordHumanDecision("evt-dec-1", "dec-1", independentApprover, grants, task,
                "rev-001", DecisionType.APPROVE, "Verified independent evidence", "Synthetic pilot only", T5);
        engine.deliverSimulated("evt-del-1", independentApprover, grants, task,
                "rev-001", "Simulated delivery complete", T6);

        assertEquals(WorkflowState.DELIVERED, task.getState());
        assertEquals(1, task.getContributionEvidence().size());
        ContributionEvidenceRecord ev = task.getContributionEvidence().get(0);
        assertEquals(humanDev.actorId(), ev.uploaderActorId());
        assertEquals(humanDev.actorId(), ev.contributorSegments().get(0).actorId());
        assertFalse(ev.aiAssisted());
        assertEquals(ContributionEvidenceRecord.LOCAL_PROTOTYPE_NOTE, ev.ledgerStatusNote());
    }

    @Test
    @DisplayName("ND-01-T02: AI-only execution can submit evidence within scope but cannot approve or release")
    void nd01T02_aiOnlyCannotApproveOrRelease() {
        FactoryTask task = proposeAndScope("task-t02");
        TaskAssignment assignment = new TaskAssignment(
                "assign-t02", "task-t02", PROJECT_SYNTHETIC, AssignmentMode.AI_ONLY,
                List.of(new ParticipantSegment(aiWorker.actorId(), ActorType.AI_WORKLOAD, Role.DEVELOPER,
                        "Generate synthetic patch", "scoped-branch-proposal", "mock-codex", "sim-1.0")),
                maintainer.actorId(), orchestrator.actorId(), T1, EXPIRY
        );

        engine.assignTask("evt-assign-2", orchestrator, grants, task, assignment, T1);
        engine.startWork("evt-start-2", aiWorker, grants, task, T2);
        engine.submitRevision(
                "evt-sub-2", "contrib-ev-2", aiWorker, grants, task,
                "art-nextcode-2", "rev-ai-001", "sha256:bbb222",
                List.of(new ContributionSegment(aiWorker.actorId(), ActorType.AI_WORKLOAD, Role.DEVELOPER,
                        "Generated code proposal", "mock-codex", "sim-1.0", false)),
                "AI proposed revision", T3
        );
        assertEquals(WorkflowState.SUBMITTED, task.getState());
        assertTrue(task.getContributionEvidence().get(0).aiAssisted());

        passRequiredChecks(task, "rev-ai-001", "t02");

        // Even if someone attempts to give AI approval/delivery grants, AI is unconditionally forbidden.
        List<PermissionGrant> inflatedGrants = new ArrayList<>(grants);
        inflatedGrants.add(grant("grant-ai-bad", aiWorker.actorId(), PROJECT_SYNTHETIC, Role.DEVELOPER,
                Set.of(ActionType.APPROVE_HUMAN_DECISION, ActionType.DELIVER_SIMULATED)));

        DomainRuleException approveEx = assertThrows(DomainRuleException.class, () ->
                engine.recordHumanDecision("evt-ai-appr", "dec-ai", aiWorker, inflatedGrants, task,
                        "rev-ai-001", DecisionType.APPROVE, "AI tries to approve", "none", T5));
        assertEquals(ErrorCode.AI_DECISION_FORBIDDEN, approveEx.getCode());
        assertEquals(WorkflowState.INDEPENDENT_REVIEW, task.getState());

        // Independent human approves, then AI tries to deliver/release -> must also be forbidden.
        engine.recordHumanDecision("evt-hum-appr", "dec-hum", independentApprover, grants, task,
                "rev-ai-001", DecisionType.APPROVE, "Human approved AI revision", "Simulated only", T5);
        DomainRuleException deliverEx = assertThrows(DomainRuleException.class, () ->
                engine.deliverSimulated("evt-ai-del", aiWorker, inflatedGrants, task,
                        "rev-ai-001", "AI tries to release", T6));
        assertEquals(ErrorCode.AI_DECISION_FORBIDDEN, deliverEx.getCode());
        assertEquals(WorkflowState.HUMAN_APPROVED, task.getState());
    }

    @Test
    @DisplayName("ND-01-T03: Hybrid assignment retains distinct named human and AI principals and work segments")
    void nd01T03_hybridAssignmentDistinctPrincipals() {
        FactoryTask task = proposeAndScope("task-t03");
        TaskAssignment hybrid = new TaskAssignment(
                "assign-t03", "task-t03", PROJECT_SYNTHETIC, AssignmentMode.HYBRID,
                List.of(
                        new ParticipantSegment(humanDev.actorId(), ActorType.HUMAN, Role.DEVELOPER,
                                "Architecture and acceptance review", "lead-author", null, null),
                        new ParticipantSegment(aiWorker.actorId(), ActorType.AI_WORKLOAD, Role.DEVELOPER,
                                "Boilerplate test scaffolding", "assistant", "mock-gemini", "sim-2.0")
                ),
                maintainer.actorId(), orchestrator.actorId(), T1, EXPIRY
        );

        engine.assignTask("evt-assign-3", orchestrator, grants, task, hybrid, T1);
        engine.startWork("evt-start-3", humanDev, grants, task, T2);
        engine.submitRevision(
                "evt-sub-3", "contrib-ev-3", humanDev, grants, task,
                "art-nextcode-3", "rev-hyb-001", "sha256:ccc333",
                List.of(
                        new ContributionSegment(humanDev.actorId(), ActorType.HUMAN, Role.DEVELOPER,
                                "Core domain logic", null, null, true),
                        new ContributionSegment(aiWorker.actorId(), ActorType.AI_WORKLOAD, Role.DEVELOPER,
                                "Unit test scaffolding", "mock-gemini", "sim-2.0", false)
                ),
                "Hybrid human+AI revision", T3
        );

        ContributionEvidenceRecord evidence = task.getContributionEvidence().get(0);
        assertEquals(2, evidence.contributorSegments().size());
        assertEquals(humanDev.actorId(), evidence.contributorSegments().get(0).actorId());
        assertEquals(ActorType.HUMAN, evidence.contributorSegments().get(0).actorType());
        assertEquals(aiWorker.actorId(), evidence.contributorSegments().get(1).actorId());
        assertEquals(ActorType.AI_WORKLOAD, evidence.contributorSegments().get(1).actorType());
        assertNotEquals(evidence.contributorSegments().get(0).actorId(),
                evidence.contributorSegments().get(1).actorId());
        assertTrue(evidence.aiAssisted());
    }

    @Test
    @DisplayName("ND-01-T04: Wrong project, expired assignment/grant, or unauthorized action denied without state change")
    void nd01T04_wrongProjectExpiredOrUnauthorizedDenied() {
        FactoryTask task = proposeAndScope("task-t04");
        TaskAssignment assignment = new TaskAssignment(
                "assign-t04", "task-t04", PROJECT_SYNTHETIC, AssignmentMode.HUMAN_ONLY,
                List.of(new ParticipantSegment(humanDev.actorId(), ActorType.HUMAN, Role.DEVELOPER,
                        "Implement fix", "scoped", null, null)),
                maintainer.actorId(), orchestrator.actorId(), T1, EXPIRY
        );
        engine.assignTask("evt-assign-4", orchestrator, grants, task, assignment, T1);
        int auditCountBefore = task.getAuditTrail().size();

        // 1. Wrong project actor
        ActorPrincipal otherProjectActor = new ActorPrincipal("human-other-proj", "Other Project Dev", ActorType.HUMAN);
        List<PermissionGrant> otherGrants = new ArrayList<>(grants);
        otherGrants.add(grant("grant-other", otherProjectActor.actorId(), OTHER_PROJECT, Role.DEVELOPER,
                Set.of(ActionType.START_WORK, ActionType.SUBMIT_REVISION)));

        // Even if trying to propose/scope on PROJECT_SYNTHETIC -> WRONG_PROJECT
        DomainRuleException wrongProject = assertThrows(DomainRuleException.class, () ->
                engine.approveScope("evt-bad-proj", otherProjectActor, otherGrants, task, "Cross-project attempt", T2));
        assertEquals(ErrorCode.WRONG_PROJECT, wrongProject.getCode());

        // 2. Expired assignment/grant
        DomainRuleException expired = assertThrows(DomainRuleException.class, () ->
                engine.startWork("evt-expired", humanDev, grants, task, AFTER_EXPIRY));
        assertEquals(ErrorCode.EXPIRED_GRANT, expired.getCode());

        // 3. Unauthorized action (developer tries to cancel task)
        DomainRuleException unauthorized = assertThrows(DomainRuleException.class, () ->
                engine.recordHumanDecision("evt-unauth", "dec-u", humanDev, grants, task,
                        null, DecisionType.REJECT_CANCEL, "Unauthorized cancel", "none", T2));
        assertEquals(ErrorCode.UNAUTHORIZED, unauthorized.getCode());

        // Verify state and prior evidence unchanged
        assertEquals(WorkflowState.ASSIGNED, task.getState());
        assertEquals(auditCountBefore, task.getAuditTrail().size());
        assertTrue(task.getContributionEvidence().isEmpty());
    }

    @Test
    @DisplayName("ND-01-T05: Author cannot review or approve own output, even when holding multiple roles")
    void nd01T05_selfReviewAndSelfApprovalRejected() {
        FactoryTask task = proposeAndScope("task-t05");
        // Give humanDev MULTIPLE roles: DEVELOPER + SECURITY_SPECIALIST + HUMAN_APPROVER
        List<PermissionGrant> multiRoleGrants = new ArrayList<>(grants);
        multiRoleGrants.add(grant("grant-dev-sec", humanDev.actorId(), PROJECT_SYNTHETIC, Role.SECURITY_SPECIALIST,
                Set.of(ActionType.RECORD_INDEPENDENT_CHECK)));
        multiRoleGrants.add(grant("grant-dev-appr", humanDev.actorId(), PROJECT_SYNTHETIC, Role.HUMAN_APPROVER,
                Set.of(ActionType.APPROVE_HUMAN_DECISION, ActionType.DELIVER_SIMULATED)));

        assignStartAndSubmitHuman(task, "t05", "rev-005");

        // Author tries to record independent check on own output -> SELF_APPROVAL_FORBIDDEN
        DomainRuleException selfCheck = assertThrows(DomainRuleException.class, () ->
                engine.recordIndependentCheck("evt-self-chk", "ev-self", humanDev, multiRoleGrants, task,
                        "rev-005", CheckType.AUTOMATED_TESTS, CheckOutcome.PASSED, "Self check", "mvn test", T4));
        assertEquals(ErrorCode.SELF_APPROVAL_FORBIDDEN, selfCheck.getCode());

        // Pass checks using genuine independent reviewer
        passRequiredChecks(task, "rev-005", "t05");

        // Author tries to approve own output using their HUMAN_APPROVER role -> SELF_APPROVAL_FORBIDDEN
        DomainRuleException selfApprove = assertThrows(DomainRuleException.class, () ->
                engine.recordHumanDecision("evt-self-appr", "dec-self", humanDev, multiRoleGrants, task,
                        "rev-005", DecisionType.APPROVE, "Self approval attempt", "none", T5));
        assertEquals(ErrorCode.SELF_APPROVAL_FORBIDDEN, selfApprove.getCode());
        assertEquals(WorkflowState.INDEPENDENT_REVIEW, task.getState());
    }

    @Test
    @DisplayName("ND-01-T06: Required independent reviewer or check unavailable yields BLOCKED and prevents delivery")
    void nd01T06_unavailableCheckBlocksDelivery() {
        FactoryTask task = proposeAndScope("task-t06");
        assignStartAndSubmitHuman(task, "t06", "rev-006");

        engine.recordIndependentCheck("evt-unavail", "ev-unavail", independentReviewer, grants, task,
                "rev-006", CheckType.SECURITY_CHECK, CheckOutcome.UNAVAILABLE,
                "Qualified security reviewer unavailable", "manual-review", T4);

        assertEquals(WorkflowState.BLOCKED, task.getState());

        DomainRuleException approveEx = assertThrows(DomainRuleException.class, () ->
                engine.recordHumanDecision("evt-appr-blocked", "dec-b", independentApprover, grants, task,
                        "rev-006", DecisionType.APPROVE, "Try approve while blocked", "none", T5));
        assertEquals(ErrorCode.INVALID_STATE_TRANSITION, approveEx.getCode());

        DomainRuleException deliverEx = assertThrows(DomainRuleException.class, () ->
                engine.deliverSimulated("evt-del-blocked", independentApprover, grants, task,
                        "rev-006", "Try deliver while blocked", T6));
        assertEquals(ErrorCode.INVALID_STATE_TRANSITION, deliverEx.getCode());
    }

    @Test
    @DisplayName("ND-01-T07: Failed independent check requires correction and blocks approval/delivery")
    void nd01T07_failedCheckRequiresCorrection() {
        FactoryTask task = proposeAndScope("task-t07");
        assignStartAndSubmitHuman(task, "t07", "rev-007");

        engine.recordIndependentCheck("evt-fail", "ev-fail", independentReviewer, grants, task,
                "rev-007", CheckType.AUTOMATED_TESTS, CheckOutcome.FAILED,
                "Regression test failed on edge case", "mvn test", T4);

        assertEquals(WorkflowState.CHANGES_REQUESTED, task.getState());

        DomainRuleException approveEx = assertThrows(DomainRuleException.class, () ->
                engine.recordHumanDecision("evt-appr-fail", "dec-f", independentApprover, grants, task,
                        "rev-007", DecisionType.APPROVE, "Try approve after failure", "none", T5));
        assertEquals(ErrorCode.INVALID_STATE_TRANSITION, approveEx.getCode());
    }

    @Test
    @DisplayName("ND-01-T08: Changing artifact revision after approval invalidates prior approval")
    void nd01T08_revisionChangeInvalidatesPriorApproval() {
        FactoryTask task = proposeAndScope("task-t08");
        assignStartAndSubmitHuman(task, "t08", "rev-008-v1");
        passRequiredChecks(task, "rev-008-v1", "t08");
        engine.recordHumanDecision("evt-appr-v1", "dec-v1", independentApprover, grants, task,
                "rev-008-v1", DecisionType.APPROVE, "Approved v1", "none", T5);
        assertEquals(WorkflowState.HUMAN_APPROVED, task.getState());

        // Submit a new revision v2 after v1 was approved!
        engine.submitRevision(
                "evt-sub-v2", "contrib-ev-v2", humanDev, grants, task,
                "art-t08", "rev-008-v2", "sha256:newdigest222",
                List.of(new ContributionSegment(humanDev.actorId(), ActorType.HUMAN, Role.DEVELOPER,
                        "Post-approval change", null, null, true)),
                "Updated revision v2", T6
        );

        // Prior approval is invalidated: state returns to SUBMITTED
        assertEquals(WorkflowState.SUBMITTED, task.getState());
        assertEquals("rev-008-v2", task.getCurrentRevisionId());
        assertFalse(task.hasValidHumanApprovalForRevision("rev-008-v2"));

        // Attempting to deliver old v1 -> STALE_REVISION
        DomainRuleException staleOld = assertThrows(DomainRuleException.class, () ->
                engine.deliverSimulated("evt-del-old", independentApprover, grants, task,
                        "rev-008-v1", "Try delivering old rev", T6.plusSeconds(10)));
        assertEquals(ErrorCode.STALE_REVISION, staleOld.getCode());

        // Attempting to deliver new v2 without fresh checks & approval -> INVALID_STATE_TRANSITION
        DomainRuleException unapprovedNew = assertThrows(DomainRuleException.class, () ->
                engine.deliverSimulated("evt-del-new", independentApprover, grants, task,
                        "rev-008-v2", "Try delivering unapproved new rev", T6.plusSeconds(20)));
        assertEquals(ErrorCode.INVALID_STATE_TRANSITION, unapprovedNew.getCode());
    }

    @Test
    @DisplayName("ND-01-T09: Independent evidence passes and eligible human approves -> simulated delivered state")
    void nd01T09_passingChecksAndHumanApprovalAllowSimulatedDelivery() {
        FactoryTask task = proposeAndScope("task-t09");
        assignStartAndSubmitHuman(task, "t09", "rev-009");
        passRequiredChecks(task, "rev-009", "t09");

        assertTrue(task.hasAllRequiredChecksPassedForRevision("rev-009"));
        engine.recordHumanDecision("evt-appr-09", "dec-09", independentApprover, grants, task,
                "rev-009", DecisionType.APPROVE, "All independent checks passed", "Simulated pilot", T5);
        assertEquals(WorkflowState.HUMAN_APPROVED, task.getState());

        engine.deliverSimulated("evt-del-09", independentApprover, grants, task,
                "rev-009", "Exact revision delivered (simulated)", T6);
        assertEquals(WorkflowState.DELIVERED, task.getState());
        assertEquals("rev-009", task.getCurrentRevisionId());
    }

    @Test
    @DisplayName("ND-01-T10: Exact event replay is idempotent; conflicting replay is denied")
    void nd01T10_idempotentAndConflictingReplay() {
        FactoryTask task = proposeAndScope("task-t10");
        assignStartAndSubmitHuman(task, "t10", "rev-010");

        int evidenceBefore = task.getContributionEvidence().size();
        // Exact replay of revision submission event -> no duplicate credit
        engine.submitRevision(
                "evt-sub-t10", "contrib-ev-t10", humanDev, grants, task,
                "art-t10", "rev-010", "sha256:digest-t10",
                List.of(new ContributionSegment(humanDev.actorId(), ActorType.HUMAN, Role.DEVELOPER,
                        "Synthetic implementation", null, null, true)),
                "Submitted revision rev-010", T3
        );
        assertEquals(evidenceBefore, task.getContributionEvidence().size());

        // Exact replay of check event -> no duplicate check record
        engine.recordIndependentCheck("evt-chk-10", "ev-chk-10", independentReviewer, grants, task,
                "rev-010", CheckType.AUTOMATED_TESTS, CheckOutcome.PASSED, "Tests passed", "mvn test", T4);
        int checkCount = task.getCheckEvidence().size();
        engine.recordIndependentCheck("evt-chk-10", "ev-chk-10", independentReviewer, grants, task,
                "rev-010", CheckType.AUTOMATED_TESTS, CheckOutcome.PASSED, "Tests passed", "mvn test", T4);
        assertEquals(checkCount, task.getCheckEvidence().size());

        // Conflicting replay with same eventId but altered outcome -> CONFLICTING_REPLAY
        DomainRuleException conflict = assertThrows(DomainRuleException.class, () ->
                engine.recordIndependentCheck("evt-chk-10", "ev-chk-10", independentReviewer, grants, task,
                        "rev-010", CheckType.AUTOMATED_TESTS, CheckOutcome.FAILED, "Tampered replay", "mvn test", T4));
        assertEquals(ErrorCode.CONFLICTING_REPLAY, conflict.getCode());
        assertEquals(checkCount, task.getCheckEvidence().size());
    }

    @Test
    @DisplayName("ND-01-T11: Human stops or rejects execution with retained controlled state and reason")
    void nd01T11_humanStopsOrCancelsExecution() {
        // Case A: Stop / block
        FactoryTask blockedTask = proposeAndScope("task-t11a");
        assignStartAndSubmitHuman(blockedTask, "t11a", "rev-011a");
        engine.recordHumanDecision("evt-stop-11a", "dec-stop", maintainer, grants, blockedTask,
                "rev-011a", DecisionType.STOP_BLOCK, "Paused pending privacy review", "Human hold", T4);
        assertEquals(WorkflowState.BLOCKED, blockedTask.getState());
        assertEquals("Paused pending privacy review", blockedTask.getStateReason());

        // Case B: Reject / cancel
        FactoryTask cancelledTask = proposeAndScope("task-t11b");
        assignStartAndSubmitHuman(cancelledTask, "t11b", "rev-011b");
        engine.recordHumanDecision("evt-cancel-11b", "dec-cancel", maintainer, grants, cancelledTask,
                "rev-011b", DecisionType.REJECT_CANCEL, "Scope no longer aligns with human need", "Cancelled by human", T4);
        assertEquals(WorkflowState.CANCELLED, cancelledTask.getState());
        assertEquals("Scope no longer aligns with human need", cancelledTask.getStateReason());
    }

    @Test
    @DisplayName("ND-01-T12: Uploader differs from actual contributor; AI suggestion cannot be human authorship proof")
    void nd01T12_uploaderDistinctFromContributorAndAiNotAuthorshipProof() {
        // Attempting to mark AI contribution as human authorship proof fails immediately
        DomainRuleException aiAuthorshipEx = assertThrows(DomainRuleException.class, () ->
                new ContributionSegment(aiWorker.actorId(), ActorType.AI_WORKLOAD, Role.DEVELOPER,
                        "AI suggested code", "mock-codex", "sim-1.0", true));
        assertEquals(ErrorCode.INVALID_ATTRIBUTION, aiAuthorshipEx.getCode());

        FactoryTask task = proposeAndScope("task-t12");
        TaskAssignment assignment = new TaskAssignment(
                "assign-t12", "task-t12", PROJECT_SYNTHETIC, AssignmentMode.HYBRID,
                List.of(
                        new ParticipantSegment(humanDev.actorId(), ActorType.HUMAN, Role.DEVELOPER,
                                "Original algorithm author", "author", null, null),
                        new ParticipantSegment(humanUploader.actorId(), ActorType.HUMAN, Role.DEVELOPER,
                                "Commit uploader", "uploader", null, null),
                        new ParticipantSegment(aiWorker.actorId(), ActorType.AI_WORKLOAD, Role.DEVELOPER,
                                "Formatting suggestion", "assistant", "mock-codex", "sim-1.0")
                ),
                maintainer.actorId(), orchestrator.actorId(), T1, EXPIRY
        );
        engine.assignTask("evt-assign-12", orchestrator, grants, task, assignment, T1);
        engine.startWork("evt-start-12", humanUploader, grants, task, T2);

        // Uploader submits work authored by humanDev with AI suggestion
        engine.submitRevision(
                "evt-sub-12", "contrib-ev-12", humanUploader, grants, task,
                "art-t12", "rev-012", "sha256:ddd444",
                List.of(
                        new ContributionSegment(humanDev.actorId(), ActorType.HUMAN, Role.DEVELOPER,
                                "Authored core feature", null, null, true),
                        new ContributionSegment(aiWorker.actorId(), ActorType.AI_WORKLOAD, Role.DEVELOPER,
                                "Suggested formatting", "mock-codex", "sim-1.0", false)
                ),
                "Uploaded by proxy; distinct contributor retained", T3
        );

        ContributionEvidenceRecord record = task.getContributionEvidence().get(0);
        assertEquals(humanUploader.actorId(), record.uploaderActorId());
        assertNotEquals(record.uploaderActorId(), record.contributorSegments().get(0).actorId());
        assertEquals(humanDev.actorId(), record.contributorSegments().get(0).actorId());
        assertTrue(record.contributorSegments().get(0).humanAuthorshipProof());
        assertFalse(record.contributorSegments().get(1).humanAuthorshipProof());
    }

    // --- Helper methods ---

    private FactoryTask proposeAndScope(String taskId) {
        TaskSpec spec = new TaskSpec(
                taskId,
                "req-" + taskId,
                PROJECT_SYNTHETIC,
                "human-centered-computing/nextcode-synthetic",
                "0123456789abcdef0123456789abcdef01234567",
                "Synthetic feature " + taskId,
                "Add accessible synthetic status endpoint for pilot validation",
                "Validate accountable human-AI task workflow",
                "Expected improved review clarity (not yet measured by NextResult)",
                "All unit and independent review gates pass on exact revision",
                "ac-v1",
                DataClassification.INTERNAL,
                "Isolated synthetic branch only; no product deployment",
                new BigDecimal("5.00"),
                60,
                maintainer.actorId(),
                Role.DEVELOPER,
                "policy-rev-2026-12-01",
                Set.of(CheckType.AUTOMATED_TESTS, CheckType.SECURITY_CHECK),
                true
        );
        FactoryTask task = engine.proposeTask("evt-prop-" + taskId, orchestrator, grants, spec, T0);
        return engine.approveScope("evt-scope-" + taskId, maintainer, grants, task, "Approved synthetic scope", T0);
    }

    private void assignStartAndSubmitHuman(FactoryTask task, String suffix, String revisionId) {
        TaskAssignment assignment = new TaskAssignment(
                "assign-" + suffix, task.getSpec().taskId(), PROJECT_SYNTHETIC, AssignmentMode.HUMAN_ONLY,
                List.of(new ParticipantSegment(humanDev.actorId(), ActorType.HUMAN, Role.DEVELOPER,
                        "Implement synthetic task", "scoped", null, null)),
                maintainer.actorId(), orchestrator.actorId(), T1, EXPIRY
        );
        engine.assignTask("evt-assign-" + suffix, orchestrator, grants, task, assignment, T1);
        engine.startWork("evt-start-" + suffix, humanDev, grants, task, T2);
        engine.submitRevision(
                "evt-sub-" + suffix, "contrib-ev-" + suffix, humanDev, grants, task,
                "art-" + suffix, revisionId, "sha256:digest-" + suffix,
                List.of(new ContributionSegment(humanDev.actorId(), ActorType.HUMAN, Role.DEVELOPER,
                        "Synthetic implementation", null, null, true)),
                "Submitted revision " + revisionId, T3
        );
    }

    private void passRequiredChecks(FactoryTask task, String revisionId, String suffix) {
        engine.recordIndependentCheck("evt-chk-test-" + suffix, "ev-test-" + suffix, independentReviewer, grants, task,
                revisionId, CheckType.AUTOMATED_TESTS, CheckOutcome.PASSED, "Unit tests passed", "mvn test", T4);
        engine.recordIndependentCheck("evt-chk-sec-" + suffix, "ev-sec-" + suffix, independentReviewer, grants, task,
                revisionId, CheckType.SECURITY_CHECK, CheckOutcome.PASSED, "Security check passed", "repository_guard.py", T4);
    }

    private PermissionGrant grant(String id, String actorId, String projectId, Role role, Set<ActionType> actions) {
        return new PermissionGrant(
                id, actorId, projectId, role, actions,
                Set.of(DataClassification.PUBLIC, DataClassification.INTERNAL),
                null, T0, EXPIRY, false, maintainer.actorId()
        );
    }
}
