package org.hcc.nextdeveloper.core.model;

import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.hcc.nextdeveloper.core.exception.DomainRuleException.ErrorCode;

/**
 * Named participant and declared work segment within a task assignment.
 */
public record ParticipantSegment(
        String actorId,
        ActorType actorType,
        Role role,
        String workSegment,
        String authority,
        String aiProvider,
        String aiModelVersion
) {
    public ParticipantSegment {
        if (actorId == null || actorId.isBlank()) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "actorId must not be blank");
        }
        if (actorType == null) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "actorType must not be null");
        }
        if (role == null) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "role must not be null");
        }
        if (actorType == ActorType.AI_WORKLOAD && role.isHumanOnly()) {
            throw new DomainRuleException(
                    ErrorCode.AI_DECISION_FORBIDDEN,
                    "AI workload cannot hold human-only role: " + role
            );
        }
        if (workSegment == null || workSegment.isBlank()) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "workSegment must not be blank");
        }
        if (authority == null || authority.isBlank()) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "authority must not be blank");
        }
    }
}
