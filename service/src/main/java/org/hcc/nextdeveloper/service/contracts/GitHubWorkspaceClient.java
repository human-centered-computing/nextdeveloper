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
import java.util.Optional;
import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.hcc.nextdeveloper.core.exception.DomainRuleException.ErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Governed GitHub 12-Workspace client talking to the loopback-only host bridge.
 * Keeps SSH keys and gh CLI tokens completely outside hardened Docker containers.
 */
@Component
public class GitHubWorkspaceClient {

    public static final List<Map<String, Object>> CANONICAL_ROLE_FALLBACK = List.of(
            roleEntry("ORCHESTRATOR", "NextDeveloper", "human-centered-computing/nextdeveloper", false,
                    "Task assignment, coordination, bounded retries and escalation"),
            roleEntry("ANALYST", "NextRoadmap", "human-centered-computing/nextroadmap", false,
                    "Canonical project analysis, alternatives and acceptance criteria"),
            roleEntry("HUMAN_CENTERED_TRANSFORMATION_ARCHITECT", "NextHCTA",
                    "human-centered-computing/nexthumancenteredtransformationarchitect", false,
                    "Human needs, participatory transformation, rights and outcome criteria"),
            roleEntry("OPEN_SOURCE_SPECIALIST", "NextOpenSource", "human-centered-computing/nextopensource", false,
                    "Open-source code research, reuse/adapt vs. build assessment, upstream provenance and license compliance"),
            roleEntry("ARCHITECT", "NextArchitecture", "human-centered-computing/nextarchitecture", false,
                    "Technical ADRs, domain/API contracts and boundaries"),
            roleEntry("UX_UI_DESIGNER", "NextDesign", "human-centered-computing/nextdesign", false,
                    "Original product UX/UI, localization and accessibility"),
            roleEntry("DEVELOPER", "NextCode / Product Repo", "human-centered-computing/nextcode", false,
                    "Scoped implementation and tests in independent product repository"),
            roleEntry("TEST_SPECIALIST", "NextSecurity", "human-centered-computing/nextsecurity", false,
                    "Independent functional, regression and accessibility verification"),
            roleEntry("SECURITY_SPECIALIST", "NextSecurity", "human-centered-computing/nextsecurity", false,
                    "Threat modeling, snapshot security checks and remediation"),
            roleEntry("AUDITOR", "NextAudit", "human-centered-computing/nextaudit", false,
                    "Independent evidence review; never approves own work"),
            roleEntry("DEVOPS", "NextDevOps", "human-centered-computing/nextdevops", false,
                    "Reproducible builds, rollback and operational continuity"),
            roleEntry("HUMAN_APPROVER", "NextApproval", "human-centered-computing/nextapproval", true,
                    "Authorized human-only scope and release decision")
    );

    private final String bridgeBaseUrl;
    private final String bridgeToken;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public GitHubWorkspaceClient(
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

    public Map<String, Object> listCanonicalWorkspaces(boolean forceRefresh) {
        if (!isConfigured()) {
            return unconfiguredWorkspacePayload();
        }
        try {
            String path = forceRefresh ? "/v1/github/workspaces?refresh=1" : "/v1/github/workspaces";
            HttpRequest req = HttpRequest.newBuilder(URI.create(bridgeBaseUrl + path))
                    .timeout(Duration.ofSeconds(25))
                    .header("Authorization", "Bearer " + bridgeToken)
                    .GET()
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) {
                Map<String, Object> fallback = new LinkedHashMap<>(unconfiguredWorkspacePayload());
                fallback.put("status", "HTTP_" + resp.statusCode());
                return fallback;
            }
            return objectMapper.readValue(resp.body(), new TypeReference<>() {});
        } catch (Exception ex) {
            Map<String, Object> fallback = new LinkedHashMap<>(unconfiguredWorkspacePayload());
            fallback.put("status", "UNREACHABLE");
            fallback.put("error", ex.getClass().getSimpleName());
            return fallback;
        }
    }

    public Optional<HeadResolution> resolveRepositoryHead(String repositoryRef) {
        if (!isConfigured() || repositoryRef == null || !repositoryRef.contains("/")
                || repositoryRef.endsWith("-synthetic")) {
            return Optional.empty();
        }
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(bridgeBaseUrl + "/v1/github/resolve-head"))
                    .timeout(Duration.ofSeconds(15))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + bridgeToken)
                    .POST(HttpRequest.BodyPublishers.ofString(
                            objectMapper.writeValueAsString(Map.of("repositoryRef", repositoryRef.trim()))
                    ))
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) {
                return Optional.empty();
            }
            JsonNode root = objectMapper.readTree(resp.body());
            String sha = root.path("headSha").asText("");
            if (sha.isBlank()) {
                return Optional.empty();
            }
            return Optional.of(new HeadResolution(
                    root.path("repositoryRef").asText(repositoryRef),
                    root.path("defaultBranch").asText("main"),
                    sha,
                    root.path("githubUrl").asText("https://github.com/" + repositoryRef)
            ));
        } catch (Exception ignored) {
            return Optional.empty();
        }
    }

    public Optional<RepoSnapshot> fetchRepositorySnapshot(String repositoryRef) {
        if (!isConfigured() || repositoryRef == null || !repositoryRef.contains("/")
                || repositoryRef.endsWith("-synthetic")) {
            return Optional.empty();
        }
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(bridgeBaseUrl + "/v1/github/snapshot"))
                    .timeout(Duration.ofSeconds(30))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + bridgeToken)
                    .POST(HttpRequest.BodyPublishers.ofString(
                            objectMapper.writeValueAsString(Map.of("repositoryRef", repositoryRef.trim()))
                    ))
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) {
                return Optional.empty();
            }
            JsonNode root = objectMapper.readTree(resp.body());
            List<String> files = new ArrayList<>();
            for (JsonNode n : root.path("fileTree")) {
                files.add(n.asText(""));
            }
            return Optional.of(new RepoSnapshot(
                    root.path("repositoryRef").asText(repositoryRef),
                    root.path("defaultBranch").asText("main"),
                    root.path("headSha").asText(""),
                    List.copyOf(files),
                    root.path("readmeExcerpt").asText("")
            ));
        } catch (Exception ignored) {
            return Optional.empty();
        }
    }

    public Map<String, Object> publishApprovedBranch(
            String repositoryRef,
            String branchName,
            String commitMessage,
            String prTitle,
            String prBody,
            String generatedFilesJson,
            String targetSubdir
    ) {
        if (!isConfigured()) {
            throw new DomainRuleException(
                    ErrorCode.CAPABILITY_UNSUPPORTED,
                    "GitHub host bridge is not configured (set NEXTDEVELOPER_CLI_BRIDGE_URL and TOKEN)"
            );
        }
        try {
            JsonNode root = objectMapper.readTree(generatedFilesJson == null ? "{}" : generatedFilesJson);
            JsonNode filesNode = root.isArray() ? root : root.path("files");
            if (!filesNode.isArray() || filesNode.isEmpty()) {
                throw new DomainRuleException(
                        ErrorCode.VALIDATION_ERROR,
                        "No generated files available to publish for this task"
                );
            }
            List<Map<String, String>> files = new ArrayList<>();
            for (JsonNode item : filesNode) {
                String path = item.path("path").asText("");
                String content = item.path("content").asText(null);
                if (!path.isBlank() && content != null) {
                    files.add(Map.of("path", path, "content", content));
                }
            }
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("repositoryRef", repositoryRef);
            payload.put("branchName", branchName);
            payload.put("commitMessage", commitMessage);
            payload.put("prTitle", prTitle);
            payload.put("prBody", prBody);
            payload.put("targetSubdir", targetSubdir == null ? "" : targetSubdir);
            payload.put("files", files);

            HttpRequest req = HttpRequest.newBuilder(URI.create(bridgeBaseUrl + "/v1/github/publish-branch"))
                    .timeout(Duration.ofSeconds(60))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + bridgeToken)
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload)))
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() >= 400) {
                String detail = "";
                try {
                    detail = objectMapper.readTree(resp.body()).path("error").asText("");
                } catch (Exception ignored) {
                    detail = resp.body();
                }
                throw new DomainRuleException(
                        ErrorCode.CAPABILITY_UNSUPPORTED,
                        "GitHub publish rejected (HTTP " + resp.statusCode() + "): " + detail
                );
            }
            return objectMapper.readValue(resp.body(), new TypeReference<>() {});
        } catch (DomainRuleException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new DomainRuleException(
                    ErrorCode.CAPABILITY_UNSUPPORTED,
                    "GitHub publish failed closed: " + ex.getMessage()
            );
        }
    }

    private Map<String, Object> unconfiguredWorkspacePayload() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("status", "UNCONFIGURED");
        map.put("allowedOwners", List.of("human-centered-computing"));
        map.put("transport", "SSH_HOST_BRIDGE");
        map.put("ghCliAuthenticated", false);
        map.put("reachableCanonicalRoles", 0);
        map.put("totalCanonicalRoles", CANONICAL_ROLE_FALLBACK.size());
        map.put("roleWorkspaces", CANONICAL_ROLE_FALLBACK);
        map.put("platformRepositories", List.of());
        return map;
    }

    private static Map<String, Object> roleEntry(
            String role, String workspace, String repoRef, boolean humanOnly, String responsibility
    ) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("role", role);
        m.put("workspace", workspace);
        m.put("repositoryRef", repoRef);
        m.put("githubUrl", "https://github.com/" + repoRef);
        m.put("humanOnly", humanOnly);
        m.put("responsibility", responsibility);
        m.put("reachable", false);
        m.put("headSha", "");
        m.put("defaultBranch", "main");
        return m;
    }

    public record HeadResolution(String repositoryRef, String defaultBranch, String headSha, String githubUrl) {
    }

    public record RepoSnapshot(
            String repositoryRef,
            String defaultBranch,
            String headSha,
            List<String> fileTree,
            String readmeExcerpt
    ) {
    }
}
