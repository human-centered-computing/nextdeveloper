package org.hcc.nextdeveloper.core.model;

import java.time.Instant;
import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.hcc.nextdeveloper.core.exception.DomainRuleException.ErrorCode;

/**
 * Independent verification or review evidence bound to an exact artifact revision.
 */
public record IndependentCheckEvidence(
        String eventId,
        String evidenceId,
        String taskId,
        String projectId,
        String artifactId,
        String revisionId,
        CheckType checkType,
        CheckOutcome outcome,
        String reviewerActorId,
        ActorType reviewerActorType,
        Role reviewerRole,
        String summary,
        String reproducibleCommand,
        String payloadDigest,
        Instant recordedAt
) {
    public IndependentCheckEvidence {
        if (eventId == null || eventId.isBlank()) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "eventId must not be blank");
        }
        if (evidenceId == null || evidenceId.isBlank()) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "evidenceId must not be blank");
        }
        if (taskId == null || taskId.isBlank() || projectId == null || projectId.isBlank()) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "taskId and projectId are required");
        }
        if (artifactId == null || artifactId.isBlank() || revisionId == null || revisionId.isBlank()) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "artifactId and revisionId are required");
        }
        if (checkType == null || outcome == null || reviewerRole == null || reviewerActorType == null) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "checkType, outcome, reviewerRole, reviewerActorType are required");
        }
        if (reviewerActorId == null || reviewerActorId.isBlank()) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "reviewerActorId must not be blank");
        }
        if (summary == null || summary.isBlank()) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "summary must not be blank");
        }
        if (payloadDigest == null || payloadDigest.isBlank() || recordedAt == null) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "payloadDigest and recordedAt are required");
        }
    }
}
