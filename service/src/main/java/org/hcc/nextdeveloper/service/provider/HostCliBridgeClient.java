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
import java.util.LinkedHashMap;
import java.util.Map;
import org.hcc.nextdeveloper.core.contracts.AiExecutionRequest;
import org.hcc.nextdeveloper.core.contracts.AiExecutionResult;
import org.hcc.nextdeveloper.core.engine.DigestUtils;
import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.hcc.nextdeveloper.core.exception.DomainRuleException.ErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * HTTP client for the loopback-only host CLI bridge (codex-cli & gemini-cli).
 * Keeps host CLI credentials outside the hardened container while authenticating
 * requests with a per-deployment Bearer token and failing closed on any error.
 */
@Component
public class HostCliBridgeClient {
    @Value("${nextdeveloper.integrations.nextai.central-only:true}")
    private boolean centralOnly;

    private final String bridgeBaseUrl;
    private final String bridgeToken;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final HttpClient httpClient;

    public HostCliBridgeClient(
            @Value("${nextdeveloper.providers.cli-bridge.url:}") String bridgeBaseUrl,
            @Value("${nextdeveloper.providers.cli-bridge.token:}") String bridgeToken,
            ObjectMapper objectMapper,
            Clock clock
    ) {
        this.bridgeBaseUrl = bridgeBaseUrl == null ? "" : bridgeBaseUrl.trim().replaceAll("/+$", "");
        this.bridgeToken = bridgeToken == null ? "" : bridgeToken.trim();
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    public boolean isConfigured() {
        return !bridgeBaseUrl.isBlank() && !bridgeToken.isBlank();
    }

    public Map<String, Object> probeHealth() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("configured", isConfigured());
        if (!isConfigured()) {
            result.put("status", "UNCONFIGURED");
            result.put("providers", Map.of());
            return result;
        }
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(bridgeBaseUrl + "/health"))
                    .timeout(Duration.ofSeconds(5))
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                result.put("status", "HTTP_" + response.statusCode());
                result.put("providers", Map.of());
                return result;
            }
            JsonNode root = objectMapper.readTree(response.body());
            result.put("status", root.path("status").asText("UP"));
            JsonNode providersNode = root.path("providers");
            if (providersNode.isObject()) {
                @SuppressWarnings("unchecked")
                Map<String, Object> providers = objectMapper.convertValue(providersNode, Map.class);
                result.put("providers", providers);
            } else {
                result.put("providers", Map.of());
            }
            JsonNode githubNode = root.path("github");
            if (githubNode.isObject()) {
                @SuppressWarnings("unchecked")
                Map<String, Object> github = objectMapper.convertValue(githubNode, Map.class);
                result.put("github", github);
            }
            return result;
        } catch (Exception ex) {
            result.put("status", "UNREACHABLE");
            result.put("error", ex.getClass().getSimpleName() + ": " + (ex.getMessage() == null ? "connection failed" : ex.getMessage()));
            result.put("providers", Map.of());
            return result;
        }
    }

    public AiExecutionResult execute(String providerId, AiExecutionRequest request, String fallbackModelVersion) {
        if(centralOnly) throw new DomainRuleException(ErrorCode.CAPABILITY_UNSUPPORTED, "Direct AI execution disabled; use NextAI");
        if (!isConfigured()) {
            throw new DomainRuleException(
                    ErrorCode.CAPABILITY_UNSUPPORTED,
                    "Provider '" + providerId + "' is not configured (set NEXTDEVELOPER_CLI_BRIDGE_URL and NEXTDEVELOPER_CLI_BRIDGE_TOKEN)"
            );
        }
        try {
            Map<String, Object> payload = Map.of(
                    "providerId", providerId,
                    "role", request.role().name(),
                    "prompt", request.promptSummary(),
                    "timeoutSeconds", 150
            );
            HttpRequest httpRequest = HttpRequest.newBuilder(URI.create(bridgeBaseUrl + "/v1/execute"))
                    .timeout(Duration.ofSeconds(175))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + bridgeToken)
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload)))
                    .build();
            HttpResponse<String> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 400) {
                String detail = extractError(response.body());
                throw new DomainRuleException(
                        ErrorCode.CAPABILITY_UNSUPPORTED,
                        "Host CLI bridge rejected '" + providerId + "' with HTTP " + response.statusCode()
                                + (detail.isBlank() ? "" : ": " + detail)
                );
            }
            JsonNode root = objectMapper.readTree(response.body());
            String output = root.path("output").asText("").trim();
            String modelVersion = root.path("modelVersion").asText(fallbackModelVersion);
            if (output.isBlank()) {
                throw new DomainRuleException(
                        ErrorCode.CAPABILITY_UNSUPPORTED,
                        "Host CLI bridge returned empty output for '" + providerId + "'"
                );
            }
            String bounded = ProviderOutput.requireComplete(output);
            String digest = "sha256:" + DigestUtils.sha256Hex(providerId, modelVersion, request.taskId(), bounded);
            return new AiExecutionResult(
                    request.requestId(),
                    providerId,
                    modelVersion,
                    false,
                    1,
                    BigDecimal.ZERO,
                    bounded,
                    digest,
                    "Host CLI subscription output (" + providerId
                            + "); requires independent verification and human approval before merge.",
                    clock.instant()
            );
        } catch (DomainRuleException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new DomainRuleException(
                    ErrorCode.CAPABILITY_UNSUPPORTED,
                    "Host CLI bridge execution failed closed for '" + providerId + "': " + ex.getMessage()
            );
        }
    }

    private String extractError(String body) {
        if (body == null || body.isBlank()) {
            return "";
        }
        try {
            JsonNode node = objectMapper.readTree(body);
            return node.path("error").asText("").trim();
        } catch (Exception ignored) {
            return body.length() > 200 ? body.substring(0, 200) : body.trim();
        }
    }
}
