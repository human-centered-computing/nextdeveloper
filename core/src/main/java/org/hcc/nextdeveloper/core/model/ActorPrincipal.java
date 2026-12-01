package org.hcc.nextdeveloper.core.model;

import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.hcc.nextdeveloper.core.exception.DomainRuleException.ErrorCode;

/**
 * Distinct human or AI workload principal.
 */
public record ActorPrincipal(String actorId, String displayName, ActorType actorType) {
    public ActorPrincipal {
        if (actorId == null || actorId.isBlank()) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "actorId must not be blank");
        }
        if (displayName == null || displayName.isBlank()) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "displayName must not be blank");
        }
        if (actorType == null) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "actorType must not be null");
        }
    }

    public boolean isHuman() {
        return actorType == ActorType.HUMAN;
    }

    public boolean isAiWorkload() {
        return actorType == ActorType.AI_WORKLOAD;
    }
}
