package org.hcc.nextdeveloper.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipInputStream;
import java.io.ByteArrayInputStream;
import org.hcc.nextdeveloper.service.worker.GeneratedProjectBundle;
import org.hcc.nextdeveloper.service.worker.IsolatedGitWorkspaceWorker;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GeneratedProjectBundleTests {
    private final ObjectMapper mapper = new ObjectMapper();

    @SafeVarargs
    private final String bundle(String command, Map<String, String>... files) throws Exception {
        return mapper.writeValueAsString(Map.of("testCommand", command, "files", files));
    }

    @Test void parsesFencedProjectAndKeepsUnicode() throws Exception {
        String json = bundle(GeneratedProjectBundle.CMD_PYTHON_UNITTEST,
                Map.of("path", "README.md", "content", "English · Türkçe · Deutsch · العربية"),
                Map.of("path", "tests/test_app.py", "content", "import unittest\n"));
        var project = GeneratedProjectBundle.tryParse(mapper, "```json\n" + json + "\n```").orElseThrow();
        assertEquals(2, project.files().size());
        assertTrue(project.files().getFirst().content().contains("العربية"));
    }

    @Test void rejectsTraversalGitMetadataAndAmbiguousPaths() {
        for (String path : List.of("../outside", "/tmp/outside", "src/../outside", ".git/config",
                ".GIT/hooks/test", "src/.git/config", "C:\\outside", "a\nb", "")) {
            assertNull(GeneratedProjectBundle.validateRelativePath(path), path);
        }
    }

    @Test void rejectsDuplicateNormalizedPaths() throws Exception {
        String json = bundle(GeneratedProjectBundle.CMD_SH_TESTS,
                Map.of("path", "tests/run_tests.sh", "content", "exit 0"),
                Map.of("path", "tests/./run_tests.sh", "content", "exit 1"));
        assertThrows(IllegalArgumentException.class, () -> GeneratedProjectBundle.tryParse(mapper, json));
    }

    @Test void rejectsMissingTestsAndArbitraryCommands() throws Exception {
        String missing = bundle(GeneratedProjectBundle.CMD_PYTHON_UNITTEST,
                Map.of("path", "README.md", "content", "no tests"));
        assertThrows(IllegalArgumentException.class, () -> GeneratedProjectBundle.tryParse(mapper, missing));
        String injected = bundle("sh tests/run_tests.sh; echo bypass",
                Map.of("path", "tests/run_tests.sh", "content", "exit 0"));
        assertThrows(IllegalArgumentException.class, () -> GeneratedProjectBundle.tryParse(mapper, injected));
        assertThrows(IllegalArgumentException.class, () -> GeneratedProjectBundle.resolveAllowlistedCommand("bash -c anything"));
    }

    @Test void rejectsOversizedAndNonTextFiles() throws Exception {
        String json = bundle(GeneratedProjectBundle.CMD_SH_TESTS,
                Map.of("path", "tests/run_tests.sh", "content", "x".repeat(65537)));
        assertThrows(IllegalArgumentException.class, () -> GeneratedProjectBundle.tryParse(mapper, json));
        assertTrue(GeneratedProjectBundle.tryParse(mapper,
                "{\"files\":[{\"path\":\"tests/run_tests.sh\",\"content\":123}]}").isEmpty());
        assertTrue(GeneratedProjectBundle.tryParse(mapper, "truncated { invalid").isEmpty());
    }

    @Test void zipPreservesPersistedFilesWithoutUnsafeEntries() throws Exception {
        var worker = new IsolatedGitWorkspaceWorker(mapper, false);
        String persisted = mapper.writeValueAsString(Map.of("files", List.of(
                Map.of("path", "README.md", "content", "Merhaba العربية"),
                Map.of("path", "../outside", "content", "blocked"))));
        try (var zip = new ZipInputStream(new ByteArrayInputStream(worker.buildZipArchive(persisted)))) {
            assertEquals("README.md", zip.getNextEntry().getName());
            assertEquals("Merhaba العربية", new String(zip.readAllBytes(), StandardCharsets.UTF_8));
            assertNull(zip.getNextEntry());
        }
    }
}
