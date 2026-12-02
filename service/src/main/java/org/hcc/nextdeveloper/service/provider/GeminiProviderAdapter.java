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
import java.util.List;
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
 * Live Google Gemini API adapter (activated only when NEXTAI_GEMINI_API_KEY is supplied).
 * Strictly limited to PUBLIC and INTERNAL data classifications.
 */
@Component
public class GeminiProviderAdapter implements AiProviderAdapter {
    @Value("${nextdeveloper.integrations.nextai.central-only:true}")
    private boolean centralOnly;

    private final String modelName;
    private final String apiKey;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final HttpClient httpClient;

    public GeminiProviderAdapter(
            @Value("${nextdeveloper.providers.gemini.model:gemini-2.5-flash}") String modelName,
            @Value("${nextdeveloper.providers.gemini.api-key:}") String apiKey,
            ObjectMapper objectMapper,
            Clock clock
    ) {
        this.modelName = (modelName == null || modelName.isBlank()) ? "gemini-2.5-flash" : modelName.trim();
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    }

    public boolean isConfigured() {
        return !apiKey.isBlank();
    }

    @Override
    public AiProviderDescriptor descriptor() {
        return new AiProviderDescriptor(
                "google-gemini",
                isConfigured()
                        ? "Google Gemini API Adapter (Configured)"
                        : "Google Gemini API Adapter (Unconfigured — set NEXTAI_GEMINI_API_KEY)",
                modelName,
                false,
                Set.of(AiCapability.REASONING, AiCapability.TECHNICAL_REVIEW,
                        AiCapability.DOCUMENTATION, AiCapability.CODE_GENERATION),
                Set.of(DataClassification.PUBLIC, DataClassification.INTERNAL),
                new BigDecimal("0.40"),
                2,
                "env://NEXTAI_GEMINI_API_KEY"
        );
    }

    @Override
    public AiExecutionResult execute(AiExecutionRequest request) {
        if(centralOnly) throw new DomainRuleException(ErrorCode.CAPABILITY_UNSUPPORTED, "Direct AI execution disabled; use NextAI");
        if (!isConfigured()) {
            throw new DomainRuleException(
                    ErrorCode.CAPABILITY_UNSUPPORTED,
                    "Provider 'google-gemini' is not configured (set NEXTAI_GEMINI_API_KEY to enable live API calls)"
            );
        }
        try {
            String url = "https://generativelanguage.googleapis.com/v1beta/models/"
                    + modelName + ":generateContent";
            Map<String, Object> payload = Map.of(
                    "contents", List.of(Map.of(
                            "parts", List.of(Map.of("text",
                                    "Role: " + request.role() + "\n" + request.promptSummary()))
                    ))
            );
            HttpRequest httpRequest = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(60))
                    .header("Content-Type", "application/json")
                    .header("x-goog-api-key", apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload)))
                    .build();
            HttpResponse<String> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 400) {
                throw new DomainRuleException(
                        ErrorCode.CAPABILITY_UNSUPPORTED,
                        "Gemini API returned HTTP " + response.statusCode()
                );
            }
            JsonNode root = objectMapper.readTree(response.body());
            String content = root.path("candidates").path(0).path("content").path("parts").path(0).path("text").asText("");
            String digest = "sha256:" + DigestUtils.sha256Hex("google-gemini", modelName, request.taskId(), content);
            return new AiExecutionResult(
                    request.requestId(),
                    "google-gemini",
                    modelName,
                    false,
                    1,
                    new BigDecimal("0.04"),
                    ProviderOutput.requireComplete(content),
                    digest,
                    "External Gemini API output; AI review is evidence only, never final release permission.",
                    clock.instant()
            );
        } catch (DomainRuleException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new DomainRuleException(
                    ErrorCode.CAPABILITY_UNSUPPORTED,
                    "Gemini API execution failed: " + ex.getMessage()
            );
        }
    }
}
