package org.hcc.nextdeveloper.core.engine;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.hcc.nextdeveloper.core.exception.DomainRuleException.ErrorCode;
import org.hcc.nextdeveloper.core.model.ActionType;
import org.hcc.nextdeveloper.core.model.ActorPrincipal;
import org.hcc.nextdeveloper.core.model.ArtifactRevision;
import org.hcc.nextdeveloper.core.model.AuditEvent;
import org.hcc.nextdeveloper.core.model.CheckOutcome;
import org.hcc.nextdeveloper.core.model.CheckType;
import org.hcc.nextdeveloper.core.model.ContributionEvidenceRecord;
import org.hcc.nextdeveloper.core.model.ContributionSegment;
import org.hcc.nextdeveloper.core.model.DecisionType;
import org.hcc.nextdeveloper.core.model.FactoryTask;
import org.hcc.nextdeveloper.core.model.HumanDecision;
import org.hcc.nextdeveloper.core.model.IndependentCheckEvidence;
import org.hcc.nextdeveloper.core.model.ParticipantSegment;
import org.hcc.nextdeveloper.core.model.PermissionGrant;
import org.hcc.nextdeveloper.core.model.TaskAssignment;
import org.hcc.nextdeveloper.core.model.TaskSpec;
import org.hcc.nextdeveloper.core.model.WorkflowState;

/**
 * Pure Java 21 domain workflow engine implementing TASK-ROLE-CONTRACT.md and ND-01.
 * Enforces distinct human/AI/hybrid principals, scoped grants, exact-revision independent checks,
 * stale-revision invalidation, idempotent replay handling, and human-only release decisions.
 */
public final class WorkflowEngine {

    private static final Set<WorkflowState> REVISION_SUBMITTABLE_STATES = Set.of(
            WorkflowState.IN_PROGRESS,
            WorkflowState.CHANGES_REQUESTED,
            WorkflowState.SUBMITTED,
            WorkflowState.INDEPENDENT_REVIEW,
            WorkflowState.HUMAN_APPROVED
    );

    private static final Set<WorkflowState> CHECKABLE_STATES = Set.of(
            WorkflowState.SUBMITTED,
            WorkflowState.INDEPENDENT_REVIEW,
            WorkflowState.BLOCKED,
            WorkflowState.CHANGES_REQUESTED
    );

    private final AuthorizationPolicy policy;

    public WorkflowEngine() {
        this(new AuthorizationPolicy());
    }

    public WorkflowEngine(AuthorizationPolicy policy) {
        this.policy = policy;
    }

    public FactoryTask proposeTask(
            String eventId,
            ActorPrincipal actor,
            Collection<PermissionGrant> grants,
            TaskSpec spec,
            Instant now
    ) {
        policy.authorize(actor, grants, spec.projectId(), ActionType.PROPOSE_TASK, spec.dataClassification(), null, now);
        FactoryTask task = new FactoryTask(spec, now);
        String digest = DigestUtils.sha256Hex("PROPOSE", spec.taskId(), spec.projectId(), spec.sourceRevision(), spec.title());
        task.recordProcessedEvent(eventId, digest);
        task.addAuditEvent(new AuditEvent(
                eventId, spec.taskId(), spec.projectId(), "TASK_PROPOSED",
                actor.actorId(), actor.actorType(), null, WorkflowState.PROPOSED,
                null, "Task proposed: " + spec.title(), digest, now
        ));
        return task;
    }

    public FactoryTask approveScope(
            String eventId,
            ActorPrincipal actor,
            Collection<PermissionGrant> grants,
            FactoryTask task,
            String rationale,
            Instant now
    ) {
        ensureNotTerminal(task);
        policy.authorize(actor, grants, task.getSpec().projectId(), ActionType.APPROVE_SCOPE,
                task.getSpec().dataClassification(), null, now);

        String digest = DigestUtils.sha256Hex("SCOPE", task.getSpec().taskId(), actor.actorId(), rationale);
        if (isDuplicateReplay(task, eventId, digest)) {
            return task;
        }
        if (task.getState() != WorkflowState.PROPOSED) {
            throw new DomainRuleException(
                    ErrorCode.INVALID_STATE_TRANSITION,
                    "Task must be PROPOSED to approve scope, but was " + task.getState()
            );
        }
        WorkflowState previous = task.getState();
        task.applyStateTransition(WorkflowState.SCOPED, rationale, now);
        task.recordProcessedEvent(eventId, digest);
        task.addAuditEvent(new AuditEvent(
                eventId, task.getSpec().taskId(), task.getSpec().projectId(), "SCOPE_APPROVED",
                actor.actorId(), actor.actorType(), previous, WorkflowState.SCOPED,
                task.getCurrentRevisionId(), rationale, digest, now
        ));
        return task;
    }

    public FactoryTask assignTask(
            String eventId,
            ActorPrincipal actor,
            Collection<PermissionGrant> grants,
            FactoryTask task,
            TaskAssignment assignment,
            Instant now
    ) {
        ensureNotTerminal(task);
        if (!assignment.taskId().equals(task.getSpec().taskId())
                || !assignment.projectId().equals(task.getSpec().projectId())) {
            throw new DomainRuleException(
                    ErrorCode.WRONG_PROJECT,
                    "Assignment project/task does not match target task"
            );
        }
        policy.authorize(actor, grants, task.getSpec().projectId(), ActionType.ASSIGN_TASK,
                task.getSpec().dataClassification(), assignment.assignmentId(), now);

        String participantsFingerprint = assignment.participants().stream()
                .map(p -> p.actorId() + ":" + p.actorType() + ":" + p.role() + ":" + p.workSegment())
                .collect(Collectors.joining("|"));
        String digest = DigestUtils.sha256Hex("ASSIGN", task.getSpec().taskId(), assignment.assignmentId(),
                assignment.mode().name(), participantsFingerprint, assignment.accountableHumanId());
        if (isDuplicateReplay(task, eventId, digest)) {
            return task;
        }
        if (task.getState() != WorkflowState.SCOPED
                && task.getState() != WorkflowState.CHANGES_REQUESTED
                && task.getState() != WorkflowState.BLOCKED) {
            throw new DomainRuleException(
                    ErrorCode.INVALID_STATE_TRANSITION,
                    "Task cannot be assigned from state " + task.getState()
            );
        }
        WorkflowState previous = task.getState();
        task.addAssignment(assignment);
        task.applyStateTransition(WorkflowState.ASSIGNED,
                "Assigned in " + assignment.mode() + " mode (" + assignment.assignmentId() + ")", now);
        task.recordProcessedEvent(eventId, digest);
        task.addAuditEvent(new AuditEvent(
                eventId, task.getSpec().taskId(), task.getSpec().projectId(), "TASK_ASSIGNED",
                actor.actorId(), actor.actorType(), previous, WorkflowState.ASSIGNED,
                task.getCurrentRevisionId(), "Assigned " + assignment.assignmentId() + " (" + assignment.mode() + ")",
                digest, now
        ));
        return task;
    }

    public FactoryTask startWork(
            String eventId,
            ActorPrincipal actor,
            Collection<PermissionGrant> grants,
            FactoryTask task,
            Instant now
    ) {
        ensureNotTerminal(task);
        TaskAssignment assignment = requireActiveAssignment(task, actor, now);
        policy.authorize(actor, grants, task.getSpec().projectId(), ActionType.START_WORK,
                task.getSpec().dataClassification(), assignment.assignmentId(), now);

        String digest = DigestUtils.sha256Hex("START", task.getSpec().taskId(), assignment.assignmentId(), actor.actorId());
        if (isDuplicateReplay(task, eventId, digest)) {
            return task;
        }
        if (task.getState() != WorkflowState.ASSIGNED && task.getState() != WorkflowState.CHANGES_REQUESTED) {
            throw new DomainRuleException(
                    ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot start work from state " + task.getState()
            );
        }
        WorkflowState previous = task.getState();
        task.applyStateTransition(WorkflowState.IN_PROGRESS, "Work started by " + actor.actorId(), now);
        task.recordProcessedEvent(eventId, digest);
        task.addAuditEvent(new AuditEvent(
                eventId, task.getSpec().taskId(), task.getSpec().projectId(), "WORK_STARTED",
                actor.actorId(), actor.actorType(), previous, WorkflowState.IN_PROGRESS,
                task.getCurrentRevisionId(), "Work started by " + actor.actorId(), digest, now
        ));
        return task;
    }

    public FactoryTask submitRevision(
            String eventId,
            String contributionEvidenceId,
            ActorPrincipal uploader,
            Collection<PermissionGrant> grants,
            FactoryTask task,
            String artifactId,
            String revisionId,
            String contentDigest,
            List<ContributionSegment> contributors,
            String summary,
            Instant now
    ) {
        ensureNotTerminal(task);
        TaskAssignment assignment = requireActiveAssignment(task, uploader, now);
        policy.authorize(uploader, grants, task.getSpec().projectId(), ActionType.SUBMIT_REVISION,
                task.getSpec().dataClassification(), assignment.assignmentId(), now);

        if (contributors == null || contributors.isEmpty()) {
            throw new DomainRuleException(ErrorCode.INVALID_ATTRIBUTION, "At least one contributor segment is required");
        }
        String contributorsFingerprint = contributors.stream()
                .map(c -> c.actorId() + ":" + c.actorType() + ":" + c.role() + ":" + c.workSegment()
                        + ":" + c.humanAuthorshipProof())
                .collect(Collectors.joining("|"));
        String digest = DigestUtils.sha256Hex("SUBMIT_REVISION", task.getSpec().taskId(), artifactId,
                revisionId, contentDigest, uploader.actorId(), contributorsFingerprint, summary);

        if (isDuplicateReplay(task, eventId, digest)) {
            return task;
        }

        if (!REVISION_SUBMITTABLE_STATES.contains(task.getState())) {
            throw new DomainRuleException(
                    ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot submit revision from state " + task.getState()
            );
        }

        boolean revisionAlreadyExists = task.getRevisions().stream()
                .anyMatch(r -> r.revisionId().equals(revisionId));
        if (revisionAlreadyExists) {
            throw new DomainRuleException(
                    ErrorCode.CONFLICTING_REPLAY,
                    "Artifact revision '" + revisionId + "' is immutable and already exists"
            );
        }

        String parentRevisionId = task.getCurrentRevisionId();
        ArtifactRevision revision = new ArtifactRevision(
                artifactId, revisionId, contentDigest, parentRevisionId,
                uploader.actorId(), uploader.actorType(), contributors, summary, now
        );

        WorkflowState previous = task.getState();
        String transitionReason = (previous == WorkflowState.HUMAN_APPROVED || previous == WorkflowState.INDEPENDENT_REVIEW)
                ? "New revision '" + revisionId + "' submitted; prior revision review/approval invalidated"
                : "Revision '" + revisionId + "' submitted for independent verification";

        task.addRevision(revision);
        task.applyStateTransition(WorkflowState.SUBMITTED, transitionReason, now);
        task.recordProcessedEvent(eventId, digest);

        ContributionEvidenceRecord contributionRecord = new ContributionEvidenceRecord(
                contributionEvidenceId,
                eventId,
                task.getSpec().taskId(),
                task.getSpec().projectId(),
                artifactId,
                revisionId,
                uploader.actorId(),
                uploader.actorType(),
                contributors,
                revision.isAiAssisted(),
                task.getSpec().dataClassification(),
                task.getSpec().securityPolicyRevision(),
                now,
                ContributionEvidenceRecord.LOCAL_PROTOTYPE_NOTE
        );
        task.addContributionEvidence(contributionRecord);

        task.addAuditEvent(new AuditEvent(
                eventId, task.getSpec().taskId(), task.getSpec().projectId(), "REVISION_SUBMITTED",
                uploader.actorId(), uploader.actorType(), previous, WorkflowState.SUBMITTED,
                revisionId, transitionReason, digest, now
        ));
        return task;
    }

    public FactoryTask recordIndependentCheck(
            String eventId,
            String evidenceId,
            ActorPrincipal reviewer,
            Collection<PermissionGrant> grants,
            FactoryTask task,
            String revisionId,
            CheckType checkType,
            CheckOutcome outcome,
            String summary,
            String reproducibleCommand,
            Instant now
    ) {
        ensureNotTerminal(task);
        PermissionGrant matchedGrant = policy.authorize(
                reviewer, grants, task.getSpec().projectId(), ActionType.RECORD_INDEPENDENT_CHECK,
                task.getSpec().dataClassification(), null, now
        );
        policy.assertIndependentReviewerRole(matchedGrant.role());

        ArtifactRevision currentRevision = task.getCurrentRevision().orElseThrow(() ->
                new DomainRuleException(ErrorCode.INVALID_STATE_TRANSITION, "No artifact revision has been submitted"));

        String digest = DigestUtils.sha256Hex("CHECK", task.getSpec().taskId(), revisionId,
                checkType.name(), outcome.name(), reviewer.actorId(), summary, reproducibleCommand);
        if (isDuplicateReplay(task, eventId, digest)) {
            return task;
        }

        if (!currentRevision.revisionId().equals(revisionId)) {
            throw new DomainRuleException(
                    ErrorCode.STALE_REVISION,
                    "Check targets revision '" + revisionId + "', but current revision is '" + currentRevision.revisionId() + "'"
            );
        }

        policy.assertNotAuthorOrConflict(reviewer, task, revisionId, "independent check/review");

        if (!CHECKABLE_STATES.contains(task.getState())) {
            throw new DomainRuleException(
                    ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot record independent check from state " + task.getState()
            );
        }

        IndependentCheckEvidence evidence = new IndependentCheckEvidence(
                eventId, evidenceId, task.getSpec().taskId(), task.getSpec().projectId(),
                currentRevision.artifactId(), revisionId, checkType, outcome,
                reviewer.actorId(), reviewer.actorType(), matchedGrant.role(),
                summary, reproducibleCommand, digest, now
        );
        task.addCheckEvidence(evidence);

        WorkflowState previous = task.getState();
        WorkflowState nextState;
        String reason;
        if (outcome == CheckOutcome.UNAVAILABLE) {
            nextState = WorkflowState.BLOCKED;
            reason = "Required independent check " + checkType + " unavailable: " + summary;
        } else if (outcome == CheckOutcome.FAILED) {
            nextState = WorkflowState.CHANGES_REQUESTED;
            reason = "Independent check " + checkType + " failed; correction required: " + summary;
        } else {
            boolean anyUnavailableOnRevision = task.getCheckEvidence().stream()
                    .filter(e -> revisionId.equals(e.revisionId()))
                    .collect(Collectors.toMap(IndependentCheckEvidence::checkType, IndependentCheckEvidence::outcome, (a, b) -> b))
                    .values().contains(CheckOutcome.UNAVAILABLE);
            boolean anyFailedOnRevision = task.getCheckEvidence().stream()
                    .filter(e -> revisionId.equals(e.revisionId()))
                    .collect(Collectors.toMap(IndependentCheckEvidence::checkType, IndependentCheckEvidence::outcome, (a, b) -> b))
                    .values().contains(CheckOutcome.FAILED);
            if (anyUnavailableOnRevision) {
                nextState = WorkflowState.BLOCKED;
                reason = "Independent check " + checkType + " passed, but another check on revision " + revisionId + " is unavailable";
            } else if (anyFailedOnRevision) {
                nextState = WorkflowState.CHANGES_REQUESTED;
                reason = "Independent check " + checkType + " passed, but another check on revision " + revisionId + " failed; correction required";
            } else {
                nextState = WorkflowState.INDEPENDENT_REVIEW;
                reason = "Independent check " + checkType + " passed for revision " + revisionId;
            }
        }

        task.applyStateTransition(nextState, reason, now);
        task.recordProcessedEvent(eventId, digest);
        task.addAuditEvent(new AuditEvent(
                eventId, task.getSpec().taskId(), task.getSpec().projectId(), "INDEPENDENT_CHECK_" + outcome.name(),
                reviewer.actorId(), reviewer.actorType(), previous, nextState,
                revisionId, reason, digest, now
        ));
        return task;
    }

    public FactoryTask recordHumanDecision(
            String eventId,
            String decisionId,
            ActorPrincipal approver,
            Collection<PermissionGrant> grants,
            FactoryTask task,
            String revisionId,
            DecisionType decisionType,
            String rationale,
            String limitations,
            Instant now
    ) {
        ensureNotTerminal(task);

        ActionType requiredAction = switch (decisionType) {
            case APPROVE -> ActionType.APPROVE_HUMAN_DECISION;
            case REQUEST_CHANGES -> ActionType.REQUEST_CHANGES;
            case STOP_BLOCK -> ActionType.STOP_OR_BLOCK;
            case REJECT_CANCEL -> ActionType.CANCEL_TASK;
        };

        if (approver == null || !approver.isHuman()) {
            throw new DomainRuleException(
                    ErrorCode.AI_DECISION_FORBIDDEN,
                    "Only an authenticated human actor can record decision " + decisionType
            );
        }

        policy.authorize(approver, grants, task.getSpec().projectId(), requiredAction,
                task.getSpec().dataClassification(), null, now);

        String digest = DigestUtils.sha256Hex("DECISION", task.getSpec().taskId(), revisionId,
                decisionType.name(), approver.actorId(), rationale, limitations);
        if (isDuplicateReplay(task, eventId, digest)) {
            return task;
        }

        WorkflowState previous = task.getState();
        WorkflowState nextState;

        switch (decisionType) {
            case APPROVE -> {
                String currentRev = task.getCurrentRevisionId();
                if (currentRev == null || !currentRev.equals(revisionId)) {
                    throw new DomainRuleException(
                            ErrorCode.STALE_REVISION,
                            "Human approval targets revision '" + revisionId + "', but current revision is '" + currentRev + "'"
                    );
                }
                policy.assertNotAuthorOrConflict(approver, task, revisionId, "human approval");
                if (task.getState() != WorkflowState.INDEPENDENT_REVIEW) {
                    throw new DomainRuleException(
                            ErrorCode.INVALID_STATE_TRANSITION,
                            "Task must be in INDEPENDENT_REVIEW to approve, but was " + task.getState()
                    );
                }
                verifyAllRequiredChecksPassed(task, revisionId);
                nextState = WorkflowState.HUMAN_APPROVED;
            }
            case REQUEST_CHANGES -> {
                nextState = WorkflowState.CHANGES_REQUESTED;
            }
            case STOP_BLOCK -> {
                nextState = WorkflowState.BLOCKED;
            }
            case REJECT_CANCEL -> {
                nextState = WorkflowState.CANCELLED;
            }
            default -> throw new IllegalStateException("Unhandled decision type: " + decisionType);
        }

        HumanDecision decision = new HumanDecision(
                eventId, decisionId, task.getSpec().taskId(), task.getSpec().projectId(),
                revisionId, decisionType, approver.actorId(), rationale, limitations, digest, now
        );
        task.addDecision(decision);
        task.applyStateTransition(nextState, rationale, now);
        task.recordProcessedEvent(eventId, digest);
        task.addAuditEvent(new AuditEvent(
                eventId, task.getSpec().taskId(), task.getSpec().projectId(), "HUMAN_DECISION_" + decisionType.name(),
                approver.actorId(), approver.actorType(), previous, nextState,
                revisionId, rationale, digest, now
        ));
        return task;
    }

    public FactoryTask deliverSimulated(
            String eventId,
            ActorPrincipal actor,
            Collection<PermissionGrant> grants,
            FactoryTask task,
            String revisionId,
            String deliveryNote,
            Instant now
    ) {
        ensureNotTerminal(task);
        policy.authorize(actor, grants, task.getSpec().projectId(), ActionType.DELIVER_SIMULATED,
                task.getSpec().dataClassification(), null, now);

        String digest = DigestUtils.sha256Hex("DELIVER", task.getSpec().taskId(), revisionId, actor.actorId(), deliveryNote);
        if (isDuplicateReplay(task, eventId, digest)) {
            return task;
        }

        String currentRev = task.getCurrentRevisionId();
        if (currentRev == null || !currentRev.equals(revisionId)) {
            throw new DomainRuleException(
                    ErrorCode.STALE_REVISION,
                    "Delivery targets revision '" + revisionId + "', but current revision is '" + currentRev + "'"
            );
        }
        policy.assertNotAuthorOrConflict(actor, task, revisionId, "delivery");

        if (task.getState() != WorkflowState.HUMAN_APPROVED) {
            throw new DomainRuleException(
                    ErrorCode.INVALID_STATE_TRANSITION,
                    "Task must be HUMAN_APPROVED before simulated delivery, but was " + task.getState()
            );
        }
        verifyAllRequiredChecksPassed(task, revisionId);
        if (task.getSpec().humanApprovalRequired() && !task.hasValidHumanApprovalForRevision(revisionId)) {
            throw new DomainRuleException(
                    ErrorCode.STALE_REVISION,
                    "No valid human approval exists for exact revision '" + revisionId + "'"
            );
        }

        WorkflowState previous = task.getState();
        String summary = "SIMULATED_DELIVERY: " + (deliveryNote == null || deliveryNote.isBlank()
                ? "Delivered revision " + revisionId : deliveryNote);
        task.applyStateTransition(WorkflowState.DELIVERED, summary, now);
        task.recordProcessedEvent(eventId, digest);
        task.addAuditEvent(new AuditEvent(
                eventId, task.getSpec().taskId(), task.getSpec().projectId(), "SIMULATED_DELIVERED",
                actor.actorId(), actor.actorType(), previous, WorkflowState.DELIVERED,
                revisionId, summary, digest, now
        ));
        return task;
    }

    private void verifyAllRequiredChecksPassed(FactoryTask task, String revisionId) {
        Map<CheckType, CheckOutcome> latestByType = task.getCheckEvidence().stream()
                .filter(e -> revisionId.equals(e.revisionId()))
                .collect(Collectors.toMap(
                        IndependentCheckEvidence::checkType,
                        IndependentCheckEvidence::outcome,
                        (first, second) -> second
                ));

        for (CheckType required : task.getSpec().requiredChecks()) {
            CheckOutcome outcome = latestByType.get(required);
            if (outcome == CheckOutcome.UNAVAILABLE) {
                throw new DomainRuleException(
                        ErrorCode.CHECK_UNAVAILABLE,
                        "Required independent check " + required + " is unavailable for revision '" + revisionId + "'"
                );
            }
            if (outcome == CheckOutcome.FAILED) {
                throw new DomainRuleException(
                        ErrorCode.CHECK_FAILED,
                        "Required independent check " + required + " failed for revision '" + revisionId + "'"
                );
            }
            if (outcome != CheckOutcome.PASSED) {
                throw new DomainRuleException(
                        ErrorCode.REQUIRED_CHECKS_INCOMPLETE,
                        "Required independent check " + required + " has not passed for revision '" + revisionId + "'"
                );
            }
        }
    }

    private TaskAssignment requireActiveAssignment(FactoryTask task, ActorPrincipal actor, Instant now) {
        TaskAssignment assignment = task.getLatestAssignment().orElseThrow(() ->
                new DomainRuleException(ErrorCode.UNAUTHORIZED, "Task has no active assignment"));

        if (assignment.isExpiredAt(now)) {
            throw new DomainRuleException(
                    ErrorCode.EXPIRED_GRANT,
                    "Assignment '" + assignment.assignmentId() + "' expired at " + assignment.expiresAt()
            );
        }
        boolean isAssignedParticipant = assignment.includesActor(actor.actorId())
                || assignment.accountableHumanId().equals(actor.actorId());
        if (!isAssignedParticipant) {
            throw new DomainRuleException(
                    ErrorCode.UNAUTHORIZED,
                    "Actor '" + actor.actorId() + "' is not a participant or accountable human on assignment '"
                            + assignment.assignmentId() + "'"
            );
        }
        return assignment;
    }

    private boolean isDuplicateReplay(FactoryTask task, String eventId, String incomingDigest) {
        if (eventId == null || eventId.isBlank()) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "eventId must not be blank");
        }
        String existingDigest = task.getProcessedEventDigests().get(eventId);
        if (existingDigest == null) {
            return false;
        }
        if (existingDigest.equals(incomingDigest)) {
            return true;
        }
        throw new DomainRuleException(
                ErrorCode.CONFLICTING_REPLAY,
                "Event '" + eventId + "' was already processed with a conflicting payload"
        );
    }

    private void ensureNotTerminal(FactoryTask task) {
        if (task.getState().isTerminal()) {
            throw new DomainRuleException(
                    ErrorCode.TASK_ALREADY_TERMINAL,
                    "Task '" + task.getSpec().taskId() + "' is already in terminal state " + task.getState()
            );
        }
    }
}
