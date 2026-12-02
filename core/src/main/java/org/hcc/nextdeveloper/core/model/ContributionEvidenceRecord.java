package org.hcc.nextdeveloper.core.model;

import java.time.Instant;
import java.util.List;

/**
 * Portable contribution evidence envelope captured by NextDeveloper for later verification
 * by NextContribution. Explicitly distinguishes uploader, actual contributors, and AI assistance.
 * Not a blockchain receipt and does not establish authorship or human benefit.
 */
public record ContributionEvidenceRecord(
        String evidenceId,
        String eventId,
        String taskId,
        String projectId,
        String artifactId,
        String revisionId,
        String uploaderActorId,
        ActorType uploaderActorType,
        List<ContributionSegment> contributorSegments,
        boolean aiAssisted,
        DataClassification classification,
        String securityPolicyRevision,
        Instant recordedAt,
        String ledgerStatusNote
) {
    public static final String LOCAL_PROTOTYPE_NOTE = "SYNTHETIC_OFF_CHAIN_NOT_BLOCKCHAIN";

    public ContributionEvidenceRecord {
        contributorSegments = List.copyOf(contributorSegments);
    }
}
