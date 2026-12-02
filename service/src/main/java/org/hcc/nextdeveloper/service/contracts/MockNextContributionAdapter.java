package org.hcc.nextdeveloper.service.contracts;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.hcc.nextdeveloper.core.contracts.NextContributionPort;
import org.hcc.nextdeveloper.core.model.ContributionEvidenceRecord;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Contribution seam adapter for NextContribution.
 * Deduplicates by eventId locally and, when NEXTCONTRIBUTION_API_URL is configured,
 * forwards attribution envelopes to the independent NextContribution registry service.
 */
@Component
public class MockNextContributionAdapter implements NextContributionPort {

    public static final String MODE_DISCLOSURE =
            "LOCAL_MOCK_NOT_BLOCKCHAIN_NO_AUTHORSHIP_OR_BENEFIT_PROOF";
    public static final String LIVE_MODE_DISCLOSURE =
            "LIVE_NEXTCONTRIBUTION_OFF_CHAIN_REGISTRY_VISIBILITY_BEFORE_SCORING";

    private final JdbcClient jdbc;
    private final Clock clock;
    private final String nextContributionUrl;
    @Value("${nextdeveloper.integrations.nextcontribution.token-file:}")
    private String factoryTokenFile = "";
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public MockNextContributionAdapter(JdbcClient jdbc, Clock clock) {
        this(jdbc, clock, "", new ObjectMapper());
    }

    @Autowired
    public MockNextContributionAdapter(
            JdbcClient jdbc,
            Clock clock,
            @Value("${nextdeveloper.integrations.nextcontribution.url:}") String nextContributionUrl,
            ObjectMapper objectMapper
    ) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.nextContributionUrl = nextContributionUrl == null ? "" : nextContributionUrl.trim().replaceAll("/+$", "");
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    public boolean isRemoteConfigured() {
        return !nextContributionUrl.isBlank();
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
        String status = "PENDING_LOCAL_MOCK";
        String disclosure = MODE_DISCLOSURE;
        Instant now = clock.instant();

        if (isRemoteConfigured()) {
            try {
                List<Map<String, Object>> segments = record.contributorSegments().stream()
                        .map(seg -> {
                            Map<String, Object> m = new LinkedHashMap<>();
                            m.put("actorId", seg.actorId());
                            m.put("actorType", seg.actorType().name());
                            m.put("role", seg.role().name());
                            m.put("workSegment", seg.workSegment());
                            m.put("humanAuthorshipDeclared", seg.humanAuthorshipProof());
                            m.put("aiProvider", seg.aiProvider());
                            m.put("aiModelVersion", seg.aiModelVersion());
                            return m;
                        })
                        .toList();

                Map<String, Object> payload = new LinkedHashMap<>();
                payload.put("evidenceId", record.evidenceId());
                payload.put("eventId", record.eventId());
                payload.put("taskId", record.taskId());
                payload.put("projectId", record.projectId());
                payload.put("artifactId", record.artifactId());
                payload.put("revisionId", record.revisionId());
                payload.put("uploaderActorId", record.uploaderActorId());
                payload.put("uploaderActorType", record.uploaderActorType().name());
                payload.put("contributorSegments", segments);
                payload.put("aiAssisted", record.aiAssisted());
                payload.put("classification", record.classification().name());
                payload.put("securityPolicyRevision", record.securityPolicyRevision());

                HttpRequest.Builder requestBuilder = HttpRequest.newBuilder(
                                URI.create(nextContributionUrl + "/api/v1/contributions/envelopes"))
                        .timeout(Duration.ofSeconds(10))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload)));
                if (!factoryTokenFile.isBlank()) {
                    String factoryToken = java.nio.file.Files.readString(java.nio.file.Path.of(factoryTokenFile)).trim();
                    if (factoryToken.length()<32) throw new IllegalStateException("Factory credential is missing or too short");
                    requestBuilder.header("X-NCT-Factory-Token", factoryToken);
                }
                HttpRequest httpRequest=requestBuilder.build();

                HttpResponse<String> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() >= 200 && response.statusCode() < 300) {
                    JsonNode root = objectMapper.readTree(response.body());
                    receiptId = root.path("receiptId").asText(receiptId);
                    status = root.path("status").asText("DECLARED_UNVERIFIED");
                    disclosure = LIVE_MODE_DISCLOSURE;
                } else {
                    disclosure = "FALLBACK_LOCAL_MOCK_REMOTE_HTTP_" + response.statusCode();
                }
            } catch (Exception ex) {
                disclosure = "FALLBACK_LOCAL_MOCK_REMOTE_UNREACHABLE";
            }
        }

        jdbc.sql("""
                INSERT INTO contribution_receipts (receipt_id, evidence_id, event_id, status, mode_disclosure, recorded_at)
                VALUES (:receiptId, :evidenceId, :eventId, :status, :disclosure, :recordedAt)
                """)
                .param("receiptId", receiptId)
                .param("evidenceId", record.evidenceId())
                .param("eventId", record.eventId())
                .param("status", status)
                .param("disclosure", disclosure)
                .param("recordedAt", Timestamp.from(now))
                .update();

        return new Receipt(receiptId, record.evidenceId(), record.eventId(),
                status, disclosure, false, now);
    }
}
