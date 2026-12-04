package org.hcc.nextdeveloper.service.contracts;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.hcc.nextdeveloper.core.contracts.NextHumanOversightPort;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Contract seam adapter for independent NextHuman oversight (Phase B).
 * When NEXTHUMAN_API_URL is unset or unreachable, fails closed to UNAVAILABLE_DEFERRED
 * and NEVER fabricates a positive human-centeredness pass.
 * When NEXTHUMAN_API_URL is configured and reachable, forwards structured oversight requests
 * to NextHuman /api/v1/oversight/evaluate while preserving human approval as mandatory.
 */
@Component
public class DeferredNextHumanOversightAdapter implements NextHumanOversightPort {

    private final Clock clock;
    private final String nextHumanUrl;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public DeferredNextHumanOversightAdapter(Clock clock) {
        this(clock, "", new ObjectMapper());
    }

    @Autowired
    public DeferredNextHumanOversightAdapter(
            Clock clock,
            @Value("${nextdeveloper.integrations.nexthuman.url:}") String nextHumanUrl,
            ObjectMapper objectMapper
    ) {
        this.clock = clock;
        this.nextHumanUrl = nextHumanUrl == null ? "" : nextHumanUrl.trim().replaceAll("/+$", "");
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    public boolean isConfigured() {
        return !nextHumanUrl.isBlank();
    }

    private volatile ReviewResponse cachedStatus;
    private volatile java.time.Instant statusExpires=java.time.Instant.EPOCH;
    public synchronized ReviewResponse probeServiceStatus() {
        if(cachedStatus!=null && clock.instant().isBefore(statusExpires))return cachedStatus;
        cachedStatus=probeUncached();statusExpires=clock.instant().plusSeconds(15);return cachedStatus;
    }
    private ReviewResponse probeUncached() {
        if (!isConfigured()) {
            return deferredResponse(
                    new ReviewRequest("status-probe", "probe", "probe", null, "status", "status", "policy", clock.instant()),
                    "NextHuman Phase B independent oversight service is not configured."
            );
        }
        try {
            HttpRequest httpRequest = HttpRequest.newBuilder(URI.create(nextHumanUrl + "/api/v1/status"))
                    .timeout(Duration.ofSeconds(5))
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                return deferredResponse(
                        new ReviewRequest("status-probe", "probe", "probe", null, "status", "status", "policy", clock.instant()),
                        "NextHuman status endpoint returned HTTP " + response.statusCode()
                );
            }
            JsonNode root = objectMapper.readTree(response.body());
            String policyVersion = root.path("policyVersion").asText("unknown");
            String mode = root.path("mode").asText("DETERMINISTIC_RULES_ONLY_FALLBACK");
            String modelVersion = root.path("modelVersion").asText("none");
            return new ReviewResponse(
                    "status-probe",
                    CONTRACT_VERSION,
                    AvailabilityStatus.AVAILABLE,
                    false,
                    "NextHuman active [" + policyVersion + ", mode=" + mode + ", model=" + modelVersion + "]; human approval still required.",
                    "HUMAN_APPROVAL_STILL_REQUIRED_NEXTRESULT_PENDING",
                    clock.instant()
            );
        } catch (Exception ex) {
            return deferredResponse(
                    new ReviewRequest("status-probe", "probe", "probe", null, "status", "status", "policy", clock.instant()),
                    "NextHuman status endpoint unreachable (" + ex.getClass().getSimpleName() + ")."
            );
        }
    }

    @Override
    public ReviewResponse requestIndependentAssessment(ReviewRequest request) {
        if (!isConfigured()) {
            return deferredResponse(request,
                    "NextHuman Phase B independent oversight service is not active in Phase A; "
                            + "this response is NOT a positive human-centeredness evaluation.");
        }
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("requestId", request.requestId());
            payload.put("taskId", request.taskId());
            payload.put("projectId", request.projectId());
            payload.put("revisionId", request.revisionId());
            payload.put("purpose", request.purpose());
            payload.put("affectedPeople", "Institutional stakeholders for project " + request.projectId());
            payload.put("benefitHypothesis", request.benefitHypothesis());
            payload.put("benefitClaimStatus", "EXPECTED_ONLY");
            payload.put("securityPolicyRevision", request.securityPolicyRevision());
            payload.put("securityGatePassed", false);
            payload.put("accessibilityReviewed", false);
            payload.put("privacyReviewed", false);
            payload.put("evidenceRefs", request.revisionId() != null && !request.revisionId().isBlank()
                    ? List.of("nextdeveloper:revision:" + request.revisionId())
                    : List.of());

            HttpRequest httpRequest = HttpRequest.newBuilder(URI.create(nextHumanUrl + "/api/v1/oversight/evaluate"))
                    .timeout(Duration.ofSeconds(120))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload)))
                    .build();

            HttpResponse<String> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                return deferredResponse(request,
                        "NextHuman service returned HTTP " + response.statusCode()
                                + "; failed closed to UNAVAILABLE_DEFERRED.");
            }
            JsonNode root = objectMapper.readTree(response.body());
            String recommendation = root.path("recommendation").asText("DEFER_ESCALATE");
            String policyVersion = root.path("policyVersion").asText("unknown");
            String reportId = root.path("reportId").asText("unknown");
            String benefitSummary = root.path("benefitAndHarmSummary").asText("");
            String fallbackGate = "SUITABLE".equals(recommendation)
                    ? "HUMAN_APPROVAL_STILL_REQUIRED_NEXTRESULT_PENDING"
                    : "NEXTHUMAN_" + recommendation + "_REQUIRES_HUMAN_ESCALATION";

            return new ReviewResponse(
                    request.requestId(),
                    CONTRACT_VERSION,
                    AvailabilityStatus.AVAILABLE,
                    false, // Never claims verified human benefit prior to NextResult empirical outcomes
                    "NextHuman [" + policyVersion + ", report=" + reportId + "] recommendation="
                            + recommendation + ". " + benefitSummary,
                    fallbackGate,
                    clock.instant()
            );
        } catch (Exception ex) {
            return deferredResponse(request,
                    "NextHuman service unreachable (" + ex.getClass().getSimpleName()
                            + "); failed closed to UNAVAILABLE_DEFERRED.");
        }
    }

    private ReviewResponse deferredResponse(ReviewRequest request, String summary) {
        return new ReviewResponse(
                request.requestId(),
                CONTRACT_VERSION,
                AvailabilityStatus.UNAVAILABLE_DEFERRED,
                false,
                summary,
                "INDEPENDENT_HUMAN_REVIEW_AND_DETERMINISTIC_CHECKS_REQUIRED",
                clock.instant()
        );
    }
}
