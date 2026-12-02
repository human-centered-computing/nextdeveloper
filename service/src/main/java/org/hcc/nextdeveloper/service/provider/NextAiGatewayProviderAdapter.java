package org.hcc.nextdeveloper.service.provider;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import org.hcc.nextdeveloper.core.contracts.AiCapability;
import org.hcc.nextdeveloper.core.contracts.AiExecutionRequest;
import org.hcc.nextdeveloper.core.contracts.AiExecutionResult;
import org.hcc.nextdeveloper.core.contracts.AiProviderAdapter;
import org.hcc.nextdeveloper.core.contracts.AiProviderDescriptor;
import org.hcc.nextdeveloper.core.engine.DigestUtils;
import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.hcc.nextdeveloper.core.exception.DomainRuleException.ErrorCode;
import org.hcc.nextdeveloper.core.model.DataClassification;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Governed NextAI shared-gateway adapter (NAI-A01 / NH-P01).
 * Routes requests through the institutional NextAI ASSIST service (/api/nextai/assist).
 * Fails closed when NEXTAI_API_URL is unset or when NextAI has no approved provider (HTTP 503).
 */
@Component
public class NextAiGatewayProviderAdapter implements AiProviderAdapter {

    private final String nextAiBaseUrl;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final HttpClient httpClient;

    public NextAiGatewayProviderAdapter(
            @Value("${nextdeveloper.integrations.nextai.url:}") String nextAiBaseUrl,
            ObjectMapper objectMapper,
            Clock clock
    ) {
        this.nextAiBaseUrl = nextAiBaseUrl == null ? "" : nextAiBaseUrl.trim().replaceAll("/+$", "");
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    public boolean isConfigured() {
        return !nextAiBaseUrl.isBlank();
    }

    @Override
    public AiProviderDescriptor descriptor() {
        return new AiProviderDescriptor(
                "nextai-gateway",
                isConfigured()
                        ? "NextAI Shared Governed Gateway (ASSIST-only — Configured)"
                        : "NextAI Shared Governed Gateway (Unconfigured — set NEXTAI_API_URL)",
                "nextai-governed-assist",
                false,
                Set.of(AiCapability.REASONING, AiCapability.TECHNICAL_REVIEW, AiCapability.DOCUMENTATION),
                Set.of(DataClassification.PUBLIC, DataClassification.INTERNAL),
                new BigDecimal("0.00"),
                1,
                "env://NEXTAI_API_URL"
        );
    }

    @Override
    public AiExecutionResult execute(AiExecutionRequest request) {
        if (!isConfigured()) {
            throw new DomainRuleException(
                    ErrorCode.CAPABILITY_UNSUPPORTED,
                    "Provider 'nextai-gateway' is not configured (set NEXTAI_API_URL)"
            );
        }
        try {
            Map<String, Object> payload = Map.of(
                    "module", "NextDeveloper",
                    "purpose", request.role().name().toLowerCase() + "_assist",
                    "dataClassification", request.dataClassification().name(),
                    "text", request.promptSummary(),
                    "language", "en"
            );
            HttpRequest httpRequest = HttpRequest.newBuilder(URI.create(nextAiBaseUrl + "/api/nextai/assist"))
                    .timeout(Duration.ofSeconds(20))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload)))
                    .build();
            HttpResponse<String> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new DomainRuleException(
                        ErrorCode.CAPABILITY_UNSUPPORTED,
                        "NextAI gateway failed closed with HTTP " + response.statusCode()
                                + " (approved provider & scoped JWT required)"
                );
            }
            JsonNode root = objectMapper.readTree(response.body());
            String draft = root.path("draft").asText("");
            String model = root.path("model").asText("nextai-governed-assist");
            if (draft.isBlank()) {
                throw new DomainRuleException(ErrorCode.CAPABILITY_UNSUPPORTED, "NextAI returned empty draft");
            }
            String digest = "sha256:" + DigestUtils.sha256Hex("nextai-gateway", model, request.taskId(), draft);
            return new AiExecutionResult(
                    request.requestId(),
                    "nextai-gateway",
                    model,
                    false,
                    1,
                    BigDecimal.ZERO,
                    draft,
                    digest,
                    "NextAI ASSIST draft; requires human review and independent verification.",
                    clock.instant()
            );
        } catch (DomainRuleException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new DomainRuleException(
                    ErrorCode.CAPABILITY_UNSUPPORTED,
                    "NextAI gateway execution failed closed: " + ex.getMessage()
            );
        }
    }
}
