package org.hcc.nextdeveloper.core.contracts;

import java.time.Instant;
import org.hcc.nextdeveloper.core.model.ContributionEvidenceRecord;

/**
 * Versioned Phase A contract seam for NextContribution.
 * NextDeveloper submits evidence envelopes and stores receipts only;
 * NextContribution owns authoritative attribution verification and any future blockchain layer.
 */
public interface NextContributionPort {

    String CONTRACT_VERSION = "v1-phase-a-seam";

    Receipt submitEvidence(ContributionEvidenceRecord record);

    record Receipt(
            String receiptId,
            String evidenceId,
            String eventId,
            String status,
            String modeDisclosure,
            boolean duplicateSuppressed,
            Instant recordedAt
    ) {
    }
}
