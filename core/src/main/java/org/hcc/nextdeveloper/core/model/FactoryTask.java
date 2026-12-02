package org.hcc.nextdeveloper.core.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Domain aggregate representing a NextDeveloper factory task and its immutable revision,
 * check evidence, human decisions, contribution evidence, and idempotent event history.
 */
public final class FactoryTask {

    private final TaskSpec spec;
    private final Instant createdAt;
    private WorkflowState state;
    private String stateReason;
    private String currentRevisionId;
    private Instant updatedAt;

    private final List<TaskAssignment> assignments = new ArrayList<>();
    private final List<ArtifactRevision> revisions = new ArrayList<>();
    private final List<IndependentCheckEvidence> checkEvidence = new ArrayList<>();
    private final List<HumanDecision> decisions = new ArrayList<>();
    private final List<ContributionEvidenceRecord> contributionEvidence = new ArrayList<>();
    private final List<AuditEvent> auditTrail = new ArrayList<>();
    private final Map<String, String> processedEventDigests = new LinkedHashMap<>();

    public FactoryTask(TaskSpec spec, Instant createdAt) {
        this.spec = spec;
        this.createdAt = createdAt;
        this.updatedAt = createdAt;
        this.state = WorkflowState.PROPOSED;
        this.stateReason = "Task proposed";
    }

    public TaskSpec getSpec() {
        return spec;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public WorkflowState getState() {
        return state;
    }

    public String getStateReason() {
        return stateReason;
    }

    public String getCurrentRevisionId() {
        return currentRevisionId;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public List<TaskAssignment> getAssignments() {
        return Collections.unmodifiableList(assignments);
    }

    public Optional<TaskAssignment> getLatestAssignment() {
        if (assignments.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(assignments.get(assignments.size() - 1));
    }

    public List<ArtifactRevision> getRevisions() {
        return Collections.unmodifiableList(revisions);
    }

    public Optional<ArtifactRevision> getCurrentRevision() {
        if (currentRevisionId == null) {
            return Optional.empty();
        }
        return revisions.stream()
                .filter(r -> r.revisionId().equals(currentRevisionId))
                .findFirst();
    }

    public List<IndependentCheckEvidence> getCheckEvidence() {
        return Collections.unmodifiableList(checkEvidence);
    }

    public List<HumanDecision> getDecisions() {
        return Collections.unmodifiableList(decisions);
    }

    public List<ContributionEvidenceRecord> getContributionEvidence() {
        return Collections.unmodifiableList(contributionEvidence);
    }

    public List<AuditEvent> getAuditTrail() {
        return Collections.unmodifiableList(auditTrail);
    }

    public Map<String, String> getProcessedEventDigests() {
        return Collections.unmodifiableMap(processedEventDigests);
    }

    public boolean hasAllRequiredChecksPassedForRevision(String revisionId) {
        if (revisionId == null) {
            return false;
        }
        // Only the latest check result per checkType for this exact revision counts;
        // any FAILED or UNAVAILABLE latest result blocks completion.
        Map<CheckType, CheckOutcome> latestByType = new LinkedHashMap<>();
        for (IndependentCheckEvidence evidence : checkEvidence) {
            if (revisionId.equals(evidence.revisionId())) {
                latestByType.put(evidence.checkType(), evidence.outcome());
            }
        }
        for (CheckType required : spec.requiredChecks()) {
            if (latestByType.get(required) != CheckOutcome.PASSED) {
                return false;
            }
        }
        return true;
    }

    public boolean hasValidHumanApprovalForRevision(String revisionId) {
        if (revisionId == null) {
            return false;
        }
        // Ensure there is an APPROVE decision for this exact revision and no later superseding
        // rejection/change request for the same revision.
        DecisionType latestForRevision = null;
        for (HumanDecision decision : decisions) {
            if (revisionId.equals(decision.revisionId())) {
                latestForRevision = decision.decisionType();
            }
        }
        return latestForRevision == DecisionType.APPROVE;
    }

    public Set<String> getInvolvedAuthorIdsForRevision(String revisionId) {
        Set<String> actors = assignments.stream()
                .flatMap(a -> a.participants().stream())
                .map(ParticipantSegment::actorId)
                .collect(Collectors.toSet());
        revisions.stream()
                .filter(r -> revisionId == null || revisionId.equals(r.revisionId()))
                .forEach(r -> {
                    actors.add(r.submittedByUploaderId());
                    r.contributors().forEach(c -> actors.add(c.actorId()));
                });
        return Collections.unmodifiableSet(actors);
    }

    // Controlled mutation methods invoked by WorkflowEngine (and persistence rehydration).

    public void applyStateTransition(WorkflowState nextState, String reason, Instant timestamp) {
        this.state = nextState;
        this.stateReason = reason;
        this.updatedAt = timestamp;
    }

    public void setCurrentRevisionId(String revisionId) {
        this.currentRevisionId = revisionId;
    }

    public void addAssignment(TaskAssignment assignment) {
        this.assignments.add(assignment);
    }

    public void addRevision(ArtifactRevision revision) {
        this.revisions.add(revision);
        this.currentRevisionId = revision.revisionId();
    }

    public void addCheckEvidence(IndependentCheckEvidence evidence) {
        this.checkEvidence.add(evidence);
    }

    public void addDecision(HumanDecision decision) {
        this.decisions.add(decision);
    }

    public void addContributionEvidence(ContributionEvidenceRecord record) {
        this.contributionEvidence.add(record);
    }

    public void addAuditEvent(AuditEvent event) {
        this.auditTrail.add(event);
    }

    public void recordProcessedEvent(String eventId, String payloadDigest) {
        this.processedEventDigests.put(eventId, payloadDigest);
    }
}
