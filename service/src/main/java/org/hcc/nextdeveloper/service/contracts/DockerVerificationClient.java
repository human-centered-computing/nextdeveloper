package org.hcc.nextdeveloper.service.contracts;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Governed DEVOPS client calling the loopback host bridge (/v1/docker/verify-product)
 * to build a generated product in a pinned hardened container, probe /health, and verify
 * live NextLife ingress gateway connectivity.
 */
@Component
public class DockerVerificationClient {

    private final String bridgeBaseUrl;
    private final String bridgeToken;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public DockerVerificationClient(
            @Value("${nextdeveloper.providers.cli-bridge.url:}") String bridgeBaseUrl,
            @Value("${nextdeveloper.providers.cli-bridge.token:}") String bridgeToken,
            ObjectMapper objectMapper
    ) {
        this.bridgeBaseUrl = bridgeBaseUrl == null ? "" : bridgeBaseUrl.trim().replaceAll("/+$", "");
        this.bridgeToken = bridgeToken == null ? "" : bridgeToken.trim();
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    public boolean isConfigured() {
        return !bridgeBaseUrl.isBlank() && !bridgeToken.isBlank();
    }

    public Map<String, Object> verifyProductInDocker(String projectId, String taskId, String generatedFilesJson) {
        if (!isConfigured()) {
            return Map.of(
                    "passed", false,
                    "stage", "UNCONFIGURED",
                    "error", "Host bridge not configured for local Docker verification"
            );
        }
        try {
            JsonNode root = objectMapper.readTree(generatedFilesJson == null ? "{}" : generatedFilesJson);
            JsonNode filesNode = root.isArray() ? root : root.path("files");
            List<Map<String, String>> files = new ArrayList<>();
            if (filesNode.isArray()) {
                for (JsonNode item : filesNode) {
                    String path = item.path("path").asText("");
                    String content = item.path("content").asText(null);
                    if (!path.isBlank() && content != null) {
                        files.add(Map.of("path", path, "content", content));
                    }
                }
            }
            if (files.isEmpty()) {
                return Map.of("passed", false, "stage", "NO_FILES", "error", "No generated files to verify in Docker");
            }
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("projectId", projectId);
            payload.put("taskId", taskId);
            payload.put("files", files);

            HttpRequest req = HttpRequest.newBuilder(URI.create(bridgeBaseUrl + "/v1/docker/verify-product"))
                    .timeout(Duration.ofSeconds(120))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + bridgeToken)
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload)))
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) {
                return Map.of(
                        "passed", false,
                        "stage", "HTTP_" + resp.statusCode(),
                        "error", resp.body() == null ? "bridge error" : resp.body()
                );
            }
            return objectMapper.readValue(resp.body(), new TypeReference<>() {});
        } catch (Exception ex) {
            return Map.of(
                    "passed", false,
                    "stage", "CLIENT_ERROR",
                    "error", ex.getClass().getSimpleName() + ": " + (ex.getMessage() == null ? "" : ex.getMessage())
            );
        }
    }
}
