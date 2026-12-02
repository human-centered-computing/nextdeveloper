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
 * Live OpenAI / Codex API adapter (activated only when NEXTAI_OPENAI_API_KEY is supplied).
 * Strictly limited to PUBLIC and INTERNAL data classifications (never transmits CONFIDENTIAL/RESTRICTED).
 */
@Component
public class OpenAiCodexProviderAdapter implements AiProviderAdapter {
    @Value("${nextdeveloper.integrations.nextai.central-only:true}")
    private boolean centralOnly;

    private final String baseUrl;
    private final String modelName;
    private final String apiKey;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final HttpClient httpClient;

    public OpenAiCodexProviderAdapter(
            @Value("${nextdeveloper.providers.openai.base-url:https://api.openai.com/v1/chat/completions}") String baseUrl,
            @Value("${nextdeveloper.providers.openai.model:gpt-4.1-mini}") String modelName,
            @Value("${nextdeveloper.providers.openai.api-key:}") String apiKey,
            ObjectMapper objectMapper,
            Clock clock
    ) {
        this.baseUrl = baseUrl == null ? "" : baseUrl.trim();
        this.modelName = (modelName == null || modelName.isBlank()) ? "gpt-4.1-mini" : modelName.trim();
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
                "openai-codex",
                isConfigured()
                        ? "OpenAI / Codex API Adapter (Configured)"
                        : "OpenAI / Codex API Adapter (Unconfigured — set NEXTAI_OPENAI_API_KEY)",
                modelName,
                false,
                Set.of(AiCapability.REASONING, AiCapability.CODE_GENERATION, AiCapability.TEST_GENERATION),
                Set.of(DataClassification.PUBLIC, DataClassification.INTERNAL),
                new BigDecimal("0.50"),
                2,
                "env://NEXTAI_OPENAI_API_KEY"
        );
    }

    @Override
    public AiExecutionResult execute(AiExecutionRequest request) {
        if(centralOnly) throw new DomainRuleException(ErrorCode.CAPABILITY_UNSUPPORTED, "Direct AI execution disabled; use NextAI");
        if (!isConfigured()) {
            throw new DomainRuleException(
                    ErrorCode.CAPABILITY_UNSUPPORTED,
                    "Provider 'openai-codex' is not configured (set NEXTAI_OPENAI_API_KEY to enable live API calls)"
            );
        }
        try {
            Map<String, Object> payload = Map.of(
                    "model", modelName,
                    "temperature", 0.2,
                    "max_tokens", request.role() == org.hcc.nextdeveloper.core.model.Role.DEVELOPER ? 8192 : 1024,
                    "messages", List.of(
                            Map.of("role", "system", "content",
                                    ProviderOutput.instruction(request.role())),
                            Map.of("role", "user", "content", request.promptSummary())
                    )
            );
            HttpRequest httpRequest = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl))
                    .timeout(Duration.ofSeconds(60))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload)))
                    .build();
            HttpResponse<String> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 400) {
                throw new DomainRuleException(
                        ErrorCode.CAPABILITY_UNSUPPORTED,
                        "OpenAI API returned HTTP " + response.statusCode()
                );
            }
            JsonNode root = objectMapper.readTree(response.body());
            String content = root.path("choices").path(0).path("message").path("content").asText("");
            String digest = "sha256:" + DigestUtils.sha256Hex("openai-codex", modelName, request.taskId(), content);
            return new AiExecutionResult(
                    request.requestId(),
                    "openai-codex",
                    modelName,
                    false,
                    1,
                    new BigDecimal("0.05"),
                    ProviderOutput.requireComplete(content),
                    digest,
                    "External OpenAI API output; requires independent verification and human decision.",
                    clock.instant()
            );
        } catch (DomainRuleException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new DomainRuleException(
                    ErrorCode.CAPABILITY_UNSUPPORTED,
                    "OpenAI API execution failed: " + ex.getMessage()
            );
        }
    }
}
