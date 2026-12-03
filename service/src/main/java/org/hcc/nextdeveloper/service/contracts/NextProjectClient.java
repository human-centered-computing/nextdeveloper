package org.hcc.nextdeveloper.service.contracts;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.hcc.nextdeveloper.core.exception.DomainRuleException.ErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Live NextProject integration client forwarding the authenticated user's NextID Bearer JWT
 * to NextProject (/api/nextproject/projects) so software factory intake draws directly from
 * institutionally tracked projects.
 */
@Component
public class NextProjectClient {

    private final String baseUrl;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public NextProjectClient(
            @Value("${nextdeveloper.integrations.nextproject.url:}") String baseUrl,
            ObjectMapper objectMapper
    ) {
        this.baseUrl = baseUrl == null ? "" : baseUrl.trim().replaceAll("/+$", "");
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    public boolean isConfigured() {
        return !baseUrl.isBlank();
    }

    public Map<String, Object> probeHealth() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("configured", isConfigured());
        if (!isConfigured()) {
            out.put("status", "UNCONFIGURED");
            return out;
        }
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + "/actuator/health"))
                    .timeout(Duration.ofSeconds(3))
                    .GET()
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            out.put("status", resp.statusCode() == 200 ? "LIVE_NEXTPROJECT_SERVICE" : "HTTP_" + resp.statusCode());
            return out;
        } catch (Exception ex) {
            out.put("status", "UNREACHABLE");
            out.put("error", ex.getClass().getSimpleName());
            return out;
        }
    }

    public List<Map<String, Object>> listProjects(String authorizationHeader) {
        if (!isConfigured()) {
            return List.of();
        }
        if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")) {
            return List.of();
        }
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + "/api/nextproject/projects"))
                    .timeout(Duration.ofSeconds(8))
                    .header("Authorization", authorizationHeader)
                    .GET()
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) {
                throw new DomainRuleException(
                        ErrorCode.CAPABILITY_UNSUPPORTED,
                        "NextProject returned HTTP " + resp.statusCode()
                );
            }
            return objectMapper.readValue(resp.body(), new TypeReference<>() {});
        } catch (DomainRuleException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new DomainRuleException(
                    ErrorCode.CAPABILITY_UNSUPPORTED,
                    "Failed loading projects from NextProject: " + ex.getMessage()
            );
        }
    }

    public Map<String,Object> exportProject(String authorization,String id) {
        return readProject(authorization,id,"/factory-export");
    }
    public Map<String,Object> getProjectDetail(String authorization,String id) {
        return readProject(authorization,id,"");
    }
    private Map<String, Object> readProject(String authorizationHeader, String projectId,String suffix) {
        if (!isConfigured()) {
            throw new DomainRuleException(
                    ErrorCode.CAPABILITY_UNSUPPORTED,
                    "NextProject integration URL is not configured (NEXTPROJECT_API_URL)"
            );
        }
        if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")) {
            throw new DomainRuleException(ErrorCode.UNAUTHORIZED, "NextID Bearer JWT required to load NextProject details");
        }
        String safeId = projectId == null ? "" : projectId.trim();
        if (!safeId.matches("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "Invalid NextProject UUID: " + projectId);
        }
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + "/api/nextproject/projects/" + safeId+suffix))
                    .timeout(Duration.ofSeconds(8))
                    .header("Authorization", authorizationHeader)
                    .GET()
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) {
                throw new DomainRuleException(
                        ErrorCode.CAPABILITY_UNSUPPORTED,
                        "NextProject detail returned HTTP " + resp.statusCode()
                );
            }
            return objectMapper.readValue(resp.body(), new TypeReference<>() {});
        } catch (DomainRuleException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new DomainRuleException(
                    ErrorCode.CAPABILITY_UNSUPPORTED,
                    "Failed loading NextProject detail: " + ex.getMessage()
            );
        }
    }
}
