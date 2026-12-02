package org.hcc.nextdeveloper.service.worker;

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
 * HTTP client for the dedicated credential-free, network-isolated NextDeveloper test runner.
 * Fails closed whenever the runner is unconfigured, unreachable, or returns a non-200 status.
 */
@Component
public class RemoteTestRunnerClient {

    private final String runnerBaseUrl;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public RemoteTestRunnerClient(
            @Value("${nextdeveloper.worker.test-runner-url:}") String runnerBaseUrl,
            ObjectMapper objectMapper
    ) {
        this.runnerBaseUrl = runnerBaseUrl == null ? "" : runnerBaseUrl.trim().replaceAll("/+$", "");
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    public boolean isConfigured() {
        return !runnerBaseUrl.isBlank();
    }

    public Map<String, Object> probeHealth() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("configured", isConfigured());
        result.put("credentialFree", true);
        if (!isConfigured()) {
            result.put("status", "UNCONFIGURED");
            return result;
        }
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(runnerBaseUrl + "/health"))
                    .timeout(Duration.ofSeconds(3))
                    .GET()
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) {
                result.put("status", "HTTP_" + resp.statusCode());
                return result;
            }
            JsonNode root = objectMapper.readTree(resp.body());
            result.put("status", root.path("status").asText("UP"));
            result.put("credentialFree", root.path("credentialFree").asBoolean(true));
            return result;
        } catch (Exception ex) {
            result.put("status", "UNREACHABLE");
            result.put("error", ex.getClass().getSimpleName());
            return result;
        }
    }

    public RunnerExecutionOutcome runTests(String testCommand, Map<String, String> files) {
        if (!isConfigured()) {
            return new RunnerExecutionOutcome(126, "", "Isolated test runner is not configured");
        }
        try {
            List<Map<String, String>> fileList = new ArrayList<>();
            for (Map.Entry<String, String> entry : files.entrySet()) {
                fileList.add(Map.of("path", entry.getKey(), "content", entry.getValue()));
            }
            Map<String, Object> payload = Map.of(
                    "testCommand", testCommand,
                    "files", fileList,
                    "timeoutSeconds", 20
            );
            HttpRequest req = HttpRequest.newBuilder(URI.create(runnerBaseUrl + "/v1/run-tests"))
                    .timeout(Duration.ofSeconds(30))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload)))
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) {
                return new RunnerExecutionOutcome(
                        126,
                        "",
                        "Isolated test runner failed closed with HTTP " + resp.statusCode() + ": " + trim(resp.body(), 300)
                );
            }
            JsonNode root = objectMapper.readTree(resp.body());
            int exitCode = root.path("exitCode").asInt(1);
            String output = root.path("output").asText("");
            return new RunnerExecutionOutcome(exitCode, output, "");
        } catch (Exception ex) {
            return new RunnerExecutionOutcome(
                    126,
                    "",
                    "Isolated test runner invocation failed closed: " + ex.getClass().getSimpleName()
                            + (ex.getMessage() == null ? "" : ": " + ex.getMessage())
            );
        }
    }

    private String trim(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.length() <= max ? text : text.substring(0, max) + "...";
    }

    public record RunnerExecutionOutcome(int exitCode, String stdout, String stderr) {
    }
}
