package org.hcc.nextdeveloper.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.util.Map;
import java.util.Set;
import org.hcc.nextdeveloper.core.model.*;
import org.hcc.nextdeveloper.service.worker.IsolatedGitWorkspaceWorker;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WorkspaceWorkerTests {
    private final ObjectMapper mapper = new ObjectMapper();
    private TaskSpec spec() {
        return new TaskSpec("task-worker", "request", "project", "example/product", "a".repeat(40),
                "Test bundle", "A status function", "Verify bundle", "Unverified", "Tests pass", "v1",
                DataClassification.INTERNAL, "Temporary synthetic workspace", BigDecimal.TEN, 10,
                "maintainer", Role.DEVELOPER, "policy", Set.of(CheckType.AUTOMATED_TESTS), true);
    }
    private String bundle() throws Exception {
        return mapper.writeValueAsString(Map.of("files", new Object[]{
                Map.of("path", "tests/run_tests.sh", "content", "printf 'test executed\\n'\n")},
                "testCommand", "sh tests/run_tests.sh"));
    }
    @Test void generatedTestsAreDisabledByDefaultButArtifactIsRetained() throws Exception {
        var worker = new IsolatedGitWorkspaceWorker(mapper, false);
        var session = worker.openIsolatedBranch(spec(), "run");
        try {
            var result = worker.applyPatchAndVerify(session, spec(), 1, "gemini-cli", bundle(), false);
            assertTrue(result.multiFileBundle());
            assertFalse(result.testsPassed());
            assertTrue(result.testOutput().contains("disabled by default"));
            assertTrue(worker.buildZipArchive(result.generatedFilesJson()).length > 0);
        } finally { worker.cleanupQuietly(session); }
        assertFalse(Files.exists(session.workspaceDir()));
    }
    @Test void liveInvalidOutputCannotBecomeSyntheticSuccess() {
        var worker = new IsolatedGitWorkspaceWorker(mapper, false);
        var session = worker.openIsolatedBranch(spec(), "run");
        try {
            assertThrows(IllegalArgumentException.class,
                    () -> worker.applyPatchAndVerify(session, spec(), 1, "gemini-cli", "invalid output", false));
        } finally { worker.cleanupQuietly(session); }
    }
    @Test void explicitDisposableRunnerExecutesIdenticalCorrectionsWithoutCommitFailure() throws Exception {
        var worker = new IsolatedGitWorkspaceWorker(mapper, true);
        var session = worker.openIsolatedBranch(spec(), "run");
        try {
            assertTrue(worker.applyPatchAndVerify(session, spec(), 1, "gemini-cli", bundle(), false).testsPassed());
            assertTrue(worker.applyPatchAndVerify(session, spec(), 2, "gemini-cli", bundle(), false).testsPassed());
        } finally { worker.cleanupQuietly(session); }
    }
}
