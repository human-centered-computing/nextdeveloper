package org.hcc.nextdeveloper.core.model;

import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.hcc.nextdeveloper.core.exception.DomainRuleException.ErrorCode;

/**
 * Declared human contribution or AI assistance segment attached to an artifact revision.
 * Enforces ND-01-T12: an AI suggestion is never treated as human authorship proof.
 */
public record ContributionSegment(
        String actorId,
        ActorType actorType,
        Role role,
        String workSegment,
        String aiProvider,
        String aiModelVersion,
        boolean humanAuthorshipProof
) {
    public ContributionSegment {
        if (actorId == null || actorId.isBlank()) {
            throw new DomainRuleException(ErrorCode.INVALID_ATTRIBUTION, "actorId must not be blank");
        }
        if (actorType == null) {
            throw new DomainRuleException(ErrorCode.INVALID_ATTRIBUTION, "actorType must not be null");
        }
        if (role == null) {
            throw new DomainRuleException(ErrorCode.INVALID_ATTRIBUTION, "role must not be null");
        }
        if (workSegment == null || workSegment.isBlank()) {
            throw new DomainRuleException(ErrorCode.INVALID_ATTRIBUTION, "workSegment must not be blank");
        }
        if (actorType == ActorType.AI_WORKLOAD && humanAuthorshipProof) {
            throw new DomainRuleException(
                    ErrorCode.INVALID_ATTRIBUTION,
                    "An AI workload segment cannot establish human authorship proof"
            );
        }
    }
}
