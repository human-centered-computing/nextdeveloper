package org.hcc.nextdeveloper.core.contracts;

import java.time.Instant;

/**
 * Versioned Phase A contract seam for independent NextHuman oversight (Phase B).
 * Per ND-P01, a missing future NextHuman service MUST report UNAVAILABLE_DEFERRED
 * and NEVER fabricate a positive human-centered evaluation.
 */
public interface NextHumanOversightPort {

    String CONTRACT_VERSION = "v1-phase-a-seam";

    ReviewResponse requestIndependentAssessment(ReviewRequest request);

    enum AvailabilityStatus {
        UNAVAILABLE_DEFERRED,
        AVAILABLE
    }

    record ReviewRequest(
            String requestId,
            String taskId,
            String projectId,
            String revisionId,
            String purpose,
            String benefitHypothesis,
            String securityPolicyRevision,
            Instant requestedAt
    ) {
    }

    record ReviewResponse(
            String requestId,
            String contractVersion,
            AvailabilityStatus availabilityStatus,
            boolean humanCenterednessVerified,
            String summary,
            String requiredFallbackGate,
            Instant respondedAt
    ) {
    }
}
