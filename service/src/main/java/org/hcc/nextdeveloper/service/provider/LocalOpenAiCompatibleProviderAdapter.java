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
 * Local OpenAI-compatible LLM adapter (llama.cpp / Ollama / vLLM).
 * Permits all data classifications including CONFIDENTIAL/RESTRICTED because inference stays local.
 * Fails closed when NEXTAI_LOCAL_LLM_URL is not configured.
 */
@Component
public class LocalOpenAiCompatibleProviderAdapter implements AiProviderAdapter {
    @Value("${nextdeveloper.integrations.nextai.central-only:true}")
    private boolean centralOnly;

    private final String endpointUrl;
    private final String modelName;
    private final String apiKey;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final HttpClient httpClient;

    public LocalOpenAiCompatibleProviderAdapter(
            @Value("${nextdeveloper.providers.local-llm.url:}") String endpointUrl,
            @Value("${nextdeveloper.providers.local-llm.model:qwen3:8b}") String modelName,
            @Value("${nextdeveloper.providers.local-llm.api-key:}") String apiKey,
            ObjectMapper objectMapper,
            Clock clock
    ) {
        this.endpointUrl = endpointUrl == null ? "" : endpointUrl.trim();
        this.modelName = (modelName == null || modelName.isBlank()) ? "qwen3:8b" : modelName.trim();
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    }

    public boolean isConfigured() {
        return !endpointUrl.isBlank();
    }

    @Override
    public AiProviderDescriptor descriptor() {
        return new AiProviderDescriptor(
                "local-llm",
                isConfigured()
                        ? "Local Open-Model Adapter (llama.cpp / Ollama — Configured)"
                        : "Local Open-Model Adapter (Unconfigured — set NEXTAI_LOCAL_LLM_URL)",
                modelName,
                false,
                Set.of(AiCapability.REASONING, AiCapability.CODE_GENERATION,
                        AiCapability.TEST_GENERATION, AiCapability.TECHNICAL_REVIEW, AiCapability.DOCUMENTATION),
                Set.of(DataClassification.PUBLIC, DataClassification.INTERNAL,
                        DataClassification.CONFIDENTIAL, DataClassification.RESTRICTED),
                new BigDecimal("0.00"),
                2,
                "env://NEXTAI_LOCAL_LLM_URL"
        );
    }

    @Override
    public AiExecutionResult execute(AiExecutionRequest request) {
        if(centralOnly) throw new DomainRuleException(ErrorCode.CAPABILITY_UNSUPPORTED, "Direct AI execution disabled; use NextAI");
        if (!isConfigured()) {
            throw new DomainRuleException(
                    ErrorCode.CAPABILITY_UNSUPPORTED,
                    "Provider 'local-llm' is not configured (set NEXTAI_LOCAL_LLM_URL to enable local inference)"
            );
        }
        try {
            Map<String, Object> payload = Map.of(
                    "model", modelName,
                    "temperature", 0.2,
                    "max_tokens", request.role() == org.hcc.nextdeveloper.core.model.Role.DEVELOPER ? 8192 : 256,
                    "messages", List.of(
                            Map.of("role", "system", "content",
                                    ProviderOutput.instruction(request.role())),
                            Map.of("role", "user", "content", request.promptSummary())
                    )
            );
            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(URI.create(endpointUrl))
                    .timeout(Duration.ofSeconds(120))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload)));
            if (!apiKey.isBlank()) {
                builder.header("Authorization", "Bearer " + apiKey);
            }
            HttpResponse<String> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 400) {
                throw new DomainRuleException(
                        ErrorCode.CAPABILITY_UNSUPPORTED,
                        "Local LLM endpoint returned HTTP " + response.statusCode()
                );
            }
            JsonNode root = objectMapper.readTree(response.body());
            String content = root.path("choices").path(0).path("message").path("content").asText("");
            if (content.isBlank()) {
                throw new DomainRuleException(ErrorCode.CAPABILITY_UNSUPPORTED, "Local LLM returned empty completion");
            }
            String digest = "sha256:" + DigestUtils.sha256Hex("local-llm", modelName, request.taskId(), content);
            return new AiExecutionResult(
                    request.requestId(),
                    "local-llm",
                    modelName,
                    false,
                    1,
                    BigDecimal.ZERO,
                    ProviderOutput.requireComplete(content),
                    digest,
                    "Local LLM output; requires independent verification and human approval before merge.",
                    clock.instant()
            );
        } catch (DomainRuleException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new DomainRuleException(
                    ErrorCode.CAPABILITY_UNSUPPORTED,
                    "Local LLM execution failed: " + ex.getMessage()
            );
        }
    }
}
