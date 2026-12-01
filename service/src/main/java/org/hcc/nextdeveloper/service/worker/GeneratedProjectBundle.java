package org.hcc.nextdeveloper.service.worker;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Validated structured multi-file software bundle parsed from an AI producer response.
 * Enforces relative path safety, file count/size ceilings, and a strict allowlist of test runners.
 */
public record GeneratedProjectBundle(
        String summary,
        String testCommand,
        List<GeneratedFile> files
) {

    public static final String CMD_PYTHON_UNITTEST = "python3 -m unittest discover -s tests -v";
    public static final String CMD_SH_TESTS = "sh tests/run_tests.sh";

    private static final int MAX_FILES = 20;
    private static final int MAX_SINGLE_FILE_BYTES = 64 * 1024;
    private static final int MAX_TOTAL_BYTES = 256 * 1024;
    private static final Pattern JSON_FENCE = Pattern.compile("```(?:json)?\\s*(\\{[\\s\\S]*?\\})\\s*```");
    private static final Set<String> ALLOWED_TEST_COMMANDS = Set.of(CMD_PYTHON_UNITTEST, CMD_SH_TESTS);

    public record GeneratedFile(String path, String content) {
    }

    public static Optional<GeneratedProjectBundle> tryParse(ObjectMapper mapper, String rawOutput) {
        if (rawOutput == null || rawOutput.isBlank()) {
            return Optional.empty();
        }
        String jsonCandidate = extractJsonObject(rawOutput);
        if (jsonCandidate == null) {
            return Optional.empty();
        }
        try {
            JsonNode root = mapper.readTree(jsonCandidate);
            if (!root.isObject() || !root.path("files").isArray()) {
                return Optional.empty();
            }
            JsonNode filesNode = root.path("files");
            if (filesNode.isEmpty() || filesNode.size() > MAX_FILES) {
                return Optional.empty();
            }

            Map<String, String> deduped = new LinkedHashMap<>();
            int totalBytes = 0;
            boolean hasPythonTest = false;
            boolean hasShellTest = false;

            for (JsonNode item : filesNode) {
                if (!item.isObject()) {
                    return Optional.empty();
                }
                String rawPath = item.path("path").asText("");
                String content = item.path("content").isTextual() ? item.path("content").textValue() : null;
                if (content == null) {
                    return Optional.empty();
                }
                String safePath = validateRelativePath(rawPath);
                if (safePath == null) {
                    throw new IllegalArgumentException("Rejected unsafe generated file path: " + rawPath);
                }
                int bytes = content.getBytes(StandardCharsets.UTF_8).length;
                if (bytes > MAX_SINGLE_FILE_BYTES || (totalBytes + bytes) > MAX_TOTAL_BYTES) {
                    throw new IllegalArgumentException("Generated file bundle exceeded size limits");
                }
                totalBytes += bytes;
                if (deduped.putIfAbsent(safePath, content) != null) {
                    throw new IllegalArgumentException("Duplicate generated file path: " + safePath);
                }
                if (safePath.startsWith("tests/test_") && safePath.endsWith(".py")) {
                    hasPythonTest = true;
                }
                if ("tests/run_tests.sh".equals(safePath)) {
                    hasShellTest = true;
                }
            }

            String summary = root.path("summary").asText("Multi-file software bundle generated").trim();
            if (summary.isBlank()) {
                summary = "Multi-file software bundle generated";
            }

            String requestedCmd = root.path("testCommand").asText("").trim();
            String resolvedCmd;
            if (ALLOWED_TEST_COMMANDS.contains(requestedCmd)
                    && ((CMD_PYTHON_UNITTEST.equals(requestedCmd) && hasPythonTest)
                        || (CMD_SH_TESTS.equals(requestedCmd) && hasShellTest))) {
                resolvedCmd = requestedCmd;
            } else if (!requestedCmd.isEmpty()) {
                throw new IllegalArgumentException("Unsupported test command or missing test suite");
            } else if (hasPythonTest) {
                resolvedCmd = CMD_PYTHON_UNITTEST;
            } else if (hasShellTest) {
                resolvedCmd = CMD_SH_TESTS;
            } else {
                // Require at least one allowlisted executable test suite in generated bundles.
                return Optional.empty();
            }

            List<GeneratedFile> files = new ArrayList<>();
            for (Map.Entry<String, String> e : deduped.entrySet()) {
                files.add(new GeneratedFile(e.getKey(), e.getValue()));
            }
            return Optional.of(new GeneratedProjectBundle(summary, resolvedCmd, List.copyOf(files)));
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (Exception ignored) {
            return Optional.empty();
        }
    }

    public static String validateRelativePath(String rawPath) {
        if (rawPath == null || rawPath.isBlank()) {
            return null;
        }
        String trimmed = rawPath.trim();
        if (trimmed.startsWith("/") || trimmed.contains("\\") || trimmed.contains("\0") || trimmed.contains(":")) {
            return null;
        }
        if (!trimmed.matches("[a-zA-Z0-9_./-]+")) {
            return null;
        }
        for (String segment : trimmed.split("/")) {
            if (segment.equals("..") || segment.equalsIgnoreCase(".git")) {
                return null;
            }
        }
        Path normalized = Path.of(trimmed).normalize();
        String normStr = normalized.toString();
        if (normStr.isBlank() || normStr.equals(".") || normStr.startsWith("..") || normStr.contains("/../")
                || normStr.equals(".git") || normStr.startsWith(".git/")) {
            return null;
        }
        for (Path part : normalized) {
            String seg = part.toString();
            if (seg.equals(".") || seg.equals("..") || seg.equals(".git")) {
                return null;
            }
        }
        return normStr;
    }

    public static String[] resolveAllowlistedCommand(String testCommand) {
        if (CMD_PYTHON_UNITTEST.equals(testCommand)) {
            return new String[]{"python3", "-m", "unittest", "discover", "-s", "tests", "-v"};
        }
        if (CMD_SH_TESTS.equals(testCommand)) {
            return new String[]{"sh", "tests/run_tests.sh"};
        }
        throw new IllegalArgumentException("Disallowed test command (only allowlisted runners permitted): " + testCommand);
    }

    private static String extractJsonObject(String raw) {
        String trimmed = raw.trim();
        if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
            return trimmed;
        }
        Matcher matcher = JSON_FENCE.matcher(raw);
        if (matcher.find()) {
            return matcher.group(1).trim();
        }
        int first = raw.indexOf('{');
        int last = raw.lastIndexOf('}');
        if (first >= 0 && last > first) {
            return raw.substring(first, last + 1).trim();
        }
        return null;
    }
}
