package org.hcc.nextdeveloper.core.model;

import java.time.Instant;
import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.hcc.nextdeveloper.core.exception.DomainRuleException.ErrorCode;

/**
 * Explicit human-only governance decision bound to an exact revision (when applicable).
 */
public record HumanDecision(
        String eventId,
        String decisionId,
        String taskId,
        String projectId,
        String revisionId,
        DecisionType decisionType,
        String approverActorId,
        String rationale,
        String limitations,
        String payloadDigest,
        Instant decidedAt
) {
    public HumanDecision {
        if (eventId == null || eventId.isBlank() || decisionId == null || decisionId.isBlank()) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "eventId and decisionId are required");
        }
        if (taskId == null || taskId.isBlank() || projectId == null || projectId.isBlank()) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "taskId and projectId are required");
        }
        if (decisionType == null) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "decisionType is required");
        }
        if (approverActorId == null || approverActorId.isBlank()) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "approverActorId is required");
        }
        if (rationale == null || rationale.isBlank()) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "rationale is required");
        }
        if (payloadDigest == null || payloadDigest.isBlank() || decidedAt == null) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "payloadDigest and decidedAt are required");
        }
    }
}
