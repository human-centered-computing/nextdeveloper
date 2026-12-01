package org.hcc.nextdeveloper.core.model;

import java.time.Instant;
import java.util.List;
import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.hcc.nextdeveloper.core.exception.DomainRuleException.ErrorCode;

/**
 * Immutable artifact revision. Keeps uploader identity distinct from actual contributors
 * and AI assistance segments.
 */
public record ArtifactRevision(
        String artifactId,
        String revisionId,
        String contentDigest,
        String parentRevisionId,
        String submittedByUploaderId,
        ActorType uploaderActorType,
        List<ContributionSegment> contributors,
        String summary,
        Instant submittedAt
) {
    public ArtifactRevision {
        if (artifactId == null || artifactId.isBlank()) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "artifactId must not be blank");
        }
        if (revisionId == null || revisionId.isBlank()) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "revisionId must not be blank");
        }
        if (contentDigest == null || contentDigest.isBlank()) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "contentDigest must not be blank");
        }
        if (submittedByUploaderId == null || submittedByUploaderId.isBlank()) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "submittedByUploaderId must not be blank");
        }
        if (uploaderActorType == null) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "uploaderActorType must not be null");
        }
        if (contributors == null || contributors.isEmpty()) {
            throw new DomainRuleException(ErrorCode.INVALID_ATTRIBUTION, "contributors must not be empty");
        }
        if (summary == null || summary.isBlank()) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "summary must not be blank");
        }
        if (submittedAt == null) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "submittedAt must not be null");
        }
        contributors = List.copyOf(contributors);
    }

    public boolean involvesActor(String actorId) {
        if (submittedByUploaderId.equals(actorId)) {
            return true;
        }
        return contributors.stream().anyMatch(c -> c.actorId().equals(actorId));
    }

    public boolean isAiAssisted() {
        return uploaderActorType == ActorType.AI_WORKLOAD
                || contributors.stream().anyMatch(c -> c.actorType() == ActorType.AI_WORKLOAD);
    }
}
