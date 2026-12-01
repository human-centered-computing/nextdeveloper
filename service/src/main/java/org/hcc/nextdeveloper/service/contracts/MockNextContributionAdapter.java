package org.hcc.nextdeveloper.service.contracts;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.hcc.nextdeveloper.core.contracts.NextContributionPort;
import org.hcc.nextdeveloper.core.model.ContributionEvidenceRecord;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Local Phase A mock adapter for NextContribution.
 * Deduplicates by eventId and explicitly discloses it is NOT a blockchain or verified attribution ledger.
 */
@Component
public class MockNextContributionAdapter implements NextContributionPort {

    public static final String MODE_DISCLOSURE =
            "LOCAL_MOCK_NOT_BLOCKCHAIN_NO_AUTHORSHIP_OR_BENEFIT_PROOF";

    private final JdbcClient jdbc;
    private final Clock clock;

    public MockNextContributionAdapter(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    public Receipt submitEvidence(ContributionEvidenceRecord record) {
        Optional<Receipt> existing = jdbc.sql("""
                SELECT receipt_id, evidence_id, event_id, status, mode_disclosure, recorded_at
                  FROM contribution_receipts
                 WHERE event_id = :eventId
                """)
                .param("eventId", record.eventId())
                .query((rs, rowNum) -> new Receipt(
                        rs.getString("receipt_id"),
                        rs.getString("evidence_id"),
                        rs.getString("event_id"),
                        rs.getString("status"),
                        rs.getString("mode_disclosure"),
                        true,
                        rs.getTimestamp("recorded_at").toInstant()
                ))
                .optional();

        if (existing.isPresent()) {
            return existing.get();
        }

        String receiptId = "rcpt-local-" + UUID.randomUUID();
        Instant now = clock.instant();
        jdbc.sql("""
                INSERT INTO contribution_receipts (receipt_id, evidence_id, event_id, status, mode_disclosure, recorded_at)
                VALUES (:receiptId, :evidenceId, :eventId, 'PENDING_LOCAL_MOCK', :disclosure, :recordedAt)
                """)
                .param("receiptId", receiptId)
                .param("evidenceId", record.evidenceId())
                .param("eventId", record.eventId())
                .param("disclosure", MODE_DISCLOSURE)
                .param("recordedAt", Timestamp.from(now))
                .update();

        return new Receipt(receiptId, record.evidenceId(), record.eventId(),
                "PENDING_LOCAL_MOCK", MODE_DISCLOSURE, false, now);
    }
}
