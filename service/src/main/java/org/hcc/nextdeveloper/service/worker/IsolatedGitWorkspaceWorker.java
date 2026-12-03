package org.hcc.nextdeveloper.service.worker;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.hcc.nextdeveloper.core.model.TaskSpec;
import org.hcc.nextdeveloper.service.worker.GeneratedProjectBundle.GeneratedFile;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Temporary Git workspace worker executing isolated feature-branch commits,
 * structured multi-file code generation (Phase B) with synthetic fallback (Phase A),
 * real allowlisted unit/shell test verification, unified diff generation, exact-commit
 * repository security scanning, and downloadable ZIP artifact packaging.
 *
 * This directory and the runner allowlist are NOT an OS security boundary. Generated code
 * executes only by explicit operator opt-in in a disposable credential-free environment.
 * Never pushes to main. The original pilot has a synthetic baseline; real delivery imports the exact approved source Git bundle and requires the external runner.
 */
@Component
public class IsolatedGitWorkspaceWorker {

    private static final Path WORKSPACE_ROOT = Path.of("/tmp/nd-workspaces");
    private static final long MAX_BLOB_BYTES = 10L * 1024 * 1024;
    private static final Set<String> ALLOWED_ENV_TEMPLATES = Set.of(".env.example", ".env.sample", ".env.template");
    private static final Set<String> BLOCKED_FILENAMES = Set.of(
            "id_rsa", "id_ed25519", "id_ecdsa", "credentials.json", ".npmrc", ".netrc", ".pypirc"
    );
    private static final List<String> BLOCKED_SUFFIXES = List.of(".key", ".p12", ".pfx", ".jks", ".kdbx");
    private static final Map<String, Pattern> SECRET_PATTERNS = Map.of(
            "private-key-header", Pattern.compile("-----BEGIN (?:[A-Z0-9]+ )*PRIVATE KEY-----"),
            "github-token-pattern", Pattern.compile("(?:gh[pousr]_[A-Za-z0-9]{30,}|github_pat_[A-Za-z0-9_]{30,})"),
            "aws-access-key-pattern", Pattern.compile("\\b(?:AKIA|ASIA)[A-Z0-9]{16}\\b")
    );

    private final ObjectMapper objectMapper;
    private final boolean executeGeneratedTests;
    private final RemoteTestRunnerClient remoteTestRunnerClient;
    private org.hcc.nextdeveloper.service.contracts.DeliveryBridgeClient deliveryBridge;

    public IsolatedGitWorkspaceWorker(ObjectMapper objectMapper, boolean executeGeneratedTests) {
        this(objectMapper, executeGeneratedTests, null);
    }

    @Autowired
    public IsolatedGitWorkspaceWorker(
            ObjectMapper objectMapper,
            @Value("${nextdeveloper.worker.execute-generated-tests:false}") boolean executeGeneratedTests,
            RemoteTestRunnerClient remoteTestRunnerClient
    ) {
        this.objectMapper = objectMapper;
        this.executeGeneratedTests = executeGeneratedTests;
        this.remoteTestRunnerClient = remoteTestRunnerClient;
    }

    @Autowired
    public void setDeliveryBridge(org.hcc.nextdeveloper.service.contracts.DeliveryBridgeClient bridge) {this.deliveryBridge=bridge;}

    public WorkspaceSession openProductWorkspace(TaskSpec spec,String runId,Map<String,Object> source) {
        if(!"SCOPED_SNAPSHOT".equals(source.get("kind")))return openRealBranch(spec,runId,(String)source.get("bundleBase64"));
        if(!spec.sourceRevision().equals(source.get("sourceRevision")))throw new IllegalArgumentException("Scoped source revision mismatch");
        try {
            Files.createDirectories(WORKSPACE_ROOT);Path dir=Files.createTempDirectory(WORKSPACE_ROOT,"scope-");
            for(var file:objectMapper.valueToTree(source.get("files"))) {
                String path=GeneratedProjectBundle.validateRelativePath(file.path("path").asText());
                if(path==null)throw new IllegalArgumentException("Unsafe scoped file");
                Path target=dir.resolve(path);Files.createDirectories(target.getParent());Files.writeString(target,file.path("content").asText());
            }
            return new WorkspaceSession(dir,"nd/"+sanitizeId(spec.taskId())+"-"+sanitizeId(runId),spec.sourceRevision(),true,(String)source.get("workspacePath"));
        } catch(IOException error){throw new IllegalStateException(error);}
    }
    public boolean isRemoteTestRunnerConfigured() {
        return remoteTestRunnerClient != null && remoteTestRunnerClient.isConfigured();
    }

    public WorkspaceSession openIsolatedBranch(TaskSpec spec, String runId) {
        try {
            String safeTask = sanitizeId(spec.taskId());
            String safeRun = sanitizeId(runId);
            Files.createDirectories(WORKSPACE_ROOT);
            Path dir = Files.createTempDirectory(WORKSPACE_ROOT, "run-");

            runCmd(dir, "git", "init", "-q", "-b", "main");
            runCmd(dir, "git", "config", "user.name", "NextDeveloper Isolated Worker");
            runCmd(dir, "git", "config", "user.email", "worker@nextdeveloper.local.invalid");

            // Seed baseline independent product repository snapshot
            Files.writeString(dir.resolve("README.md"),
                    "# " + spec.repositoryRef() + "\n\nBaseline independent product repository snapshot.\n",
                    StandardCharsets.UTF_8);
            Files.createDirectories(dir.resolve("src"));
            Files.createDirectories(dir.resolve("tests"));
            Files.writeString(dir.resolve("src/status.sh"),
                    "#!/usr/bin/env sh\nprintf '{\"status\":\"baseline\"}\\n'\n",
                    StandardCharsets.UTF_8);
            Files.writeString(dir.resolve("tests/run_tests.sh"),
                    "#!/usr/bin/env sh\nset -eu\nsh src/status.sh | grep -q '\"status\"'\n",
                    StandardCharsets.UTF_8);

            runCmd(dir, "git", "add", "-A");
            runCmd(dir, "git", "commit", "-qm", "chore: baseline product revision " + spec.sourceRevision());
            String baseSha = runCmd(dir, "git", "rev-parse", "HEAD").stdout().trim();

            String branchName = "nd/" + safeTask + "-" + safeRun.substring(0, Math.min(8, safeRun.length()));
            runCmd(dir, "git", "checkout", "-qb", branchName);

            return new WorkspaceSession(dir, branchName, baseSha);
        } catch (IOException e) {
            throw new IllegalStateException("Failed initializing isolated Git workspace", e);
        }
    }

    /** Import actual Git objects; no credentials, hooks or product commands are executed here. */
    public WorkspaceSession openRealBranch(TaskSpec spec, String runId, String bundleBase64) {
        Path dir = null;
        try {
            byte[] bundle = java.util.Base64.getDecoder().decode(bundleBase64);
            if (bundle.length > 8*1024*1024) throw new IllegalArgumentException("Source Git bundle exceeded limit");
            Files.createDirectories(WORKSPACE_ROOT);
            dir=Files.createTempDirectory(WORKSPACE_ROOT,"real-");
            runCmd(dir,"git","init","-q");
            runCmd(dir,"git","config","core.hooksPath","/dev/null");
            runCmd(dir,"git","config","core.autocrlf","false");
            runCmd(dir,"git","config","user.name","NextDeveloper Worker");
            runCmd(dir,"git","config","user.email","worker@nextdeveloper.local.invalid");
            Path bundleFile=dir.resolve("source.bundle");
            Files.write(bundleFile,bundle);
            runCmd(dir,"git","bundle","verify",bundleFile.toString());
            runCmd(dir,"git","fetch",bundleFile.toString(),"refs/heads/nd-source");
            Files.delete(bundleFile);
            if (!spec.sourceRevision().equals(runCmd(dir,"git","rev-parse","FETCH_HEAD").stdout().trim()))
                throw new IllegalArgumentException("Source commit does not match approved task revision");
            String branch="nd/"+sanitizeId(spec.taskId())+"-"+sanitizeId(runId);
            // Scan before checkout: symlinks/submodules/secrets cannot enter a real workspace.
            if (!scanCommittedSnapshot(dir,spec.sourceRevision()).status().equals("passed"))
                throw new IllegalArgumentException("Source revision failed security scan");
            runCmd(dir,"git","checkout","-qb",branch,spec.sourceRevision());
            readSnapshot(dir,spec.sourceRevision()); // Fail on unsupported paths, binary content or size; never truncate.
            return new WorkspaceSession(dir,branch,spec.sourceRevision(),true);
        } catch (Exception e) {
            if (dir!=null) cleanupQuietly(new WorkspaceSession(dir,"",""));
            throw new IllegalStateException("Real source checkout failed closed",e);
        }
    }

    public String sourceContext(WorkspaceSession session) {
        try { return serializeArtifacts(session.workspacePath().isEmpty()?readSnapshot(session.workspaceDir(),session.baseCommitSha()):scopedTextFiles(session.workspaceDir())); }
        catch (IOException e) { throw new IllegalStateException(e); }
    }

    private Map<String,String> readSnapshot(Path dir, String sha) throws IOException {
        Map<String,String> files=new LinkedHashMap<>();
        int total=0;
        String tree=runCmd(dir,"git","ls-tree","-r","--name-only",sha).stdout();
        for (String path:tree.split("\n")) {
            if(path.isBlank()) continue;
            if(GeneratedProjectBundle.validateRelativePath(path)==null) throw new IllegalArgumentException("Unsupported source path");
            String value=Files.readString(dir.resolve(path),StandardCharsets.UTF_8);
            int bytes=value.getBytes(StandardCharsets.UTF_8).length;
            if(value.indexOf('\0')>=0 || bytes>65536 || (total+=bytes)>256*1024 || files.size()>=200)
                throw new IllegalArgumentException("Real snapshot exceeds supported text-source bounds; no partial checkout permitted");
            files.put(path,value);
        }
        return files;
    }

    public RoundExecutionResult applyPatchAndVerify(
            WorkspaceSession session,
            TaskSpec spec,
            int round,
            String producerProviderId,
            String producerSummary,
            boolean simulateDefectThisRound
    ) {
        if(!session.workspacePath().isEmpty())return applyScoped(session,spec,round,producerSummary);
        try {
            Path dir = session.workspaceDir();
            String safeTask = sanitizeId(spec.taskId());

            Optional<GeneratedProjectBundle> parsedBundle = Optional.empty();
            if (!simulateDefectThisRound) {
                parsedBundle = GeneratedProjectBundle.tryParse(objectMapper, producerSummary);
            }

            if (session.realRepository() && (simulateDefectThisRound || parsedBundle.isEmpty()))
                throw new IllegalArgumentException("Real repository mode requires an explicit validated change bundle");
            if (parsedBundle.isEmpty() && !Set.of("mock-codex", "mock-gemini").contains(producerProviderId)) {
                throw new IllegalArgumentException("Live provider must return a valid project bundle; synthetic fallback is mock-only");
            }
            boolean multiFile = parsedBundle.isPresent();
            String testCommandDisplay;
            String[] testArgv;
            Map<String, String> writtenFiles = new LinkedHashMap<>();

            if (multiFile) {
                GeneratedProjectBundle bundle = parsedBundle.get();
                // Replace baseline synthetic scaffolding with real generated product files
                if (!session.realRepository()) clearWorkspaceExceptGit(dir);
                Path canonicalRoot = dir.toAbsolutePath().normalize();
                for (GeneratedFile file : bundle.files()) {
                    Path target = canonicalRoot.resolve(file.path()).normalize();
                    if (!target.startsWith(canonicalRoot)) {
                        throw new IllegalArgumentException("Resolved path escaped isolated workspace: " + file.path());
                    }
                    if (target.getParent() != null) {
                        Files.createDirectories(target.getParent());
                    }
                    Files.writeString(target, file.content(), StandardCharsets.UTF_8);
                    writtenFiles.put(file.path(), file.content());
                }
                testCommandDisplay = bundle.testCommand();
                testArgv = GeneratedProjectBundle.resolveAllowlistedCommand(testCommandDisplay);
            } else {
                // Phase A synthetic single-script fallback (used by mock providers & defect-loop simulations)
                String featureStatus = simulateDefectThisRound ? "defect_missing_field" : "ok";
                String implScript = "#!/usr/bin/env sh\n"
                        + "# Task: " + safeTask + " (round " + round + ", producer: " + producerProviderId + ")\n"
                        + "# Need: " + oneLine(spec.naturalLanguageNeed()) + "\n"
                        + "printf '{\"status\":\"" + featureStatus + "\",\"task\":\"" + safeTask
                        + "\",\"round\":" + round + ",\"accessible\":true}\\n'\n";
                Files.createDirectories(dir.resolve("src"));
                Files.createDirectories(dir.resolve("tests"));
                Files.writeString(dir.resolve("src/status.sh"), implScript, StandardCharsets.UTF_8);

                String docNote = "# " + spec.repositoryRef() + "\n\n"
                        + "## Proposed Feature (" + spec.taskId() + " — Round " + round + ")\n"
                        + "- **Need:** " + oneLine(spec.naturalLanguageNeed()) + "\n"
                        + "- **Purpose:** " + oneLine(spec.purpose()) + "\n"
                        + "- **Producer:** `" + producerProviderId + "`\n"
                        + "- **Summary:** " + oneLine(producerSummary) + "\n"
                        + "- **Acceptance criteria (" + spec.acceptanceCriteriaVersion() + "):** "
                        + oneLine(spec.acceptanceCriteria()) + "\n";
                Files.writeString(dir.resolve("README.md"), docNote, StandardCharsets.UTF_8);

                String testScript = "#!/usr/bin/env sh\n"
                        + "set -eu\n"
                        + "OUT=$(sh src/status.sh)\n"
                        + "echo \"Observed output: $OUT\"\n"
                        + "echo \"$OUT\" | grep -q '\"status\":\"ok\"'\n"
                        + "echo \"$OUT\" | grep -q '\"accessible\":true'\n"
                        + "echo \"ALL FEATURE ACCEPTANCE CHECKS PASSED\"\n";
                Files.writeString(dir.resolve("tests/run_tests.sh"), testScript, StandardCharsets.UTF_8);

                writtenFiles.put("README.md", docNote);
                writtenFiles.put("src/status.sh", implScript);
                writtenFiles.put("tests/run_tests.sh", testScript);
                testCommandDisplay = GeneratedProjectBundle.CMD_SH_TESTS;
                testArgv = GeneratedProjectBundle.resolveAllowlistedCommand(testCommandDisplay);
            }

            runCmd(dir, "git", "add", "-A");
            runCmd(dir, "git", "commit", "--allow-empty", "-qm",
                    "feat(" + safeTask + "): round " + round + " proposal via " + producerProviderId);
            String commitSha = runCmd(dir, "git", "rev-parse", "HEAD").stdout().trim();
            String diff = runCmd(dir, "git", "diff", session.baseCommitSha() + ".." + commitSha).stdout();

            if (session.realRepository()) {
                // Tests receive the entire candidate, including unchanged regression tests.
                writtenFiles = readSnapshot(dir,commitSha);
            }
            // Scan the committed candidate before permitting any test execution.
            SecurityScanResult scan = scanCommittedSnapshot(dir, commitSha);
            // Execute multi-file generated tests ONLY in the dedicated credential-free isolated runner
            // (or explicit local opt-in); never inside the credential-bearing API container by default.
            CmdOutput testRes;
            if (!scan.status().equals("passed")) {
                testRes = new CmdOutput(126, "", "Tests blocked by snapshot security findings");
            } else if (multiFile && isRemoteTestRunnerConfigured()) {
                RemoteTestRunnerClient.RunnerExecutionOutcome remote =
                        remoteTestRunnerClient.runTests(testCommandDisplay, writtenFiles);
                testRes = new CmdOutput(remote.exitCode(), remote.stdout(), remote.stderr());
            } else if (session.realRepository() || (multiFile && !executeGeneratedTests)) {
                testRes = new CmdOutput(126, "",
                        "Generated tests require a disposable credential-free runner; execution disabled by default");
            } else {
                testRes = runCmdAllowFailure(dir, testArgv);
            }
            boolean testsPassed = testRes.exitCode() == 0;
            if (!runCmd(dir, "git", "status", "--porcelain").stdout().isBlank()
                    || !commitSha.equals(runCmd(dir, "git", "rev-parse", "HEAD").stdout().trim())) {
                testsPassed = false;
            }
            String testOutput = (testRes.stdout() + "\n" + testRes.stderr()).trim();

            // Execute exact-commit security snapshot scan (repository_guard.py parity)
            String scanJson = objectMapper.writeValueAsString(scan);
            String generatedFilesJson = serializeArtifacts(writtenFiles);
            if (session.realRepository()) {
                Path bundleFile=dir.resolve(".git/candidate.bundle");
                runCmd(dir,"git","bundle","create",bundleFile.toString(),"HEAD","^"+session.baseCommitSha());
                byte[] bundle=Files.readAllBytes(bundleFile);
                if (bundle.length>8*1024*1024) throw new IllegalArgumentException("Candidate bundle exceeded limit");
                var envelope=objectMapper.readValue(generatedFilesJson,new com.fasterxml.jackson.core.type.TypeReference<Map<String,Object>>(){});
                envelope.put("candidateBundleBase64",java.util.Base64.getEncoder().encodeToString(bundle));
                envelope.put("baseCommitSha",session.baseCommitSha());
                envelope.put("finalCommitSha",commitSha);
                generatedFilesJson=objectMapper.writeValueAsString(envelope);
            }

            return new RoundExecutionResult(
                    round,
                    commitSha,
                    diff,
                    testCommandDisplay,
                    testsPassed,
                    testOutput,
                    scan.status().equals("passed"),
                    scanJson,
                    multiFile,
                    generatedFilesJson
            );
        } catch (IOException e) {
            throw new IllegalStateException("Failed applying patch or running tests in isolated workspace", e);
        }
    }

    private Map<String,String> scopedTextFiles(Path dir) throws IOException {
        var result=new LinkedHashMap<String,String>();
        try(var paths=Files.walk(dir)){for(Path path:paths.filter(Files::isRegularFile).sorted().toList())
            result.put(dir.relativize(path).toString(),Files.readString(path));}
        return result;
    }
    private RoundExecutionResult applyScoped(WorkspaceSession session,TaskSpec spec,int round,String output) {
        if(deliveryBridge==null)throw new IllegalStateException("Scoped Git broker not configured");
        var patch=GeneratedProjectBundle.tryParse(objectMapper,output).orElseThrow(()->new IllegalArgumentException("Return complete JSON changed files and tests"));
        try {
            for(var file:patch.files()){
                Path target=session.workspaceDir().resolve(file.path());Files.createDirectories(target.getParent());Files.writeString(target,file.content());
            }
            var text=scopedTextFiles(session.workspaceDir());
            var files=text.entrySet().stream().map(e->Map.of("path",e.getKey(),"content",e.getValue())).toList();
            var result=deliveryBridge.call("candidate",Map.of("repositoryRef",spec.repositoryRef(),"baseCommitSha",spec.sourceRevision(),
                "workspacePath",session.workspacePath(),"branchName",session.branchName(),"files",files));
            String commit=(String)result.get("finalCommitSha");
            var scan=objectMapper.valueToTree(result.get("securityScan"));
            if(commit==null || !commit.matches("[0-9a-f]{40}") || !spec.sourceRevision().equals(result.get("baseCommitSha"))
                || !session.workspacePath().equals(result.get("workspacePath")) || !"passed".equals(scan.path("status").asText())
                || !commit.equals(scan.path("revision").asText()) || !scan.path("findings").isArray() || !scan.path("findings").isEmpty())
                throw new IllegalArgumentException("Git broker returned unverified or mismatched candidate evidence");
            var complete=new LinkedHashMap<String,String>();
            for(var file:objectMapper.valueToTree(result.get("files")))complete.put(file.path("path").asText(),file.path("content").asText());
            var test=remoteTestRunnerClient==null?new RemoteTestRunnerClient.RunnerExecutionOutcome(126,"","Dedicated test runner is required")
                :remoteTestRunnerClient.runTests(patch.testCommand(),complete);
            String bundle=objectMapper.writeValueAsString(result);
            return new RoundExecutionResult(round,commit,(String)result.get("unifiedDiff"),patch.testCommand(),test.exitCode()==0,
                test.stdout()+"\n"+test.stderr(),true,objectMapper.writeValueAsString(result.get("securityScan")),true,bundle);
        } catch(IOException error){throw new IllegalStateException(error);}
    }
    public byte[] buildZipArchive(String generatedFilesJson) {
        if (generatedFilesJson == null || generatedFilesJson.isBlank()) {
            return new byte[0];
        }
        try {
            JsonNode root = objectMapper.readTree(generatedFilesJson);
            JsonNode filesNode = root.isArray() ? root : root.path("files");
            if (!filesNode.isArray() || filesNode.isEmpty()) {
                return new byte[0];
            }
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            try (ZipOutputStream zos = new ZipOutputStream(baos, StandardCharsets.UTF_8)) {
                for (JsonNode item : filesNode) {
                    String safePath = GeneratedProjectBundle.validateRelativePath(item.path("path").asText(""));
                    String content = item.path("content").asText(null);
                    if (safePath == null || content == null) {
                        continue;
                    }
                    zos.putNextEntry(new ZipEntry(safePath));
                    zos.write(content.getBytes(StandardCharsets.UTF_8));
                    zos.closeEntry();
                }
            }
            return baos.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Failed packaging ZIP archive for generated files", e);
        }
    }

    public void cleanupQuietly(WorkspaceSession session) {
        if (session == null || session.workspaceDir() == null) {
            return;
        }
        try (Stream<Path> walk = Files.walk(session.workspaceDir())) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                }
            });
        } catch (IOException ignored) {
        }
    }

    private void clearWorkspaceExceptGit(Path dir) throws IOException {
        try (Stream<Path> children = Files.list(dir)) {
            for (Path child : children.toList()) {
                if (".git".equals(child.getFileName().toString())) {
                    continue;
                }
                try (Stream<Path> walk = Files.walk(child)) {
                    walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                        try {
                            Files.deleteIfExists(p);
                        } catch (IOException ignored) {
                        }
                    });
                }
            }
        }
    }

    private String serializeArtifacts(Map<String, String> writtenFiles) throws IOException {
        List<Map<String, String>> list = new ArrayList<>();
        for (Map.Entry<String, String> entry : writtenFiles.entrySet()) {
            list.add(Map.of("path", entry.getKey(), "content", entry.getValue()));
        }
        return objectMapper.writeValueAsString(Map.of("files", list));
    }

    private SecurityScanResult scanCommittedSnapshot(Path repoDir, String commitSha) {
        List<Map<String, String>> findings = new ArrayList<>();
        CmdOutput tree = runCmd(repoDir, "git", "--no-replace-objects", "ls-tree", "-r", commitSha);
        for (String line : tree.stdout().split("\n")) {
            if (line.isBlank()) {
                continue;
            }
            String[] tabParts = line.split("\t", 2);
            if (tabParts.length != 2) {
                continue;
            }
            String[] meta = tabParts[0].split(" ");
            if (meta.length < 3) {
                continue;
            }
            String mode = meta[0];
            String type = meta[1];
            String oid = meta[2];
            String path = tabParts[1];
            String lowerName = path.contains("/") ? path.substring(path.lastIndexOf('/') + 1).toLowerCase() : path.toLowerCase();

            if (isBlockedPath(lowerName)) {
                findings.add(Map.of("rule", "restricted-filename", "path", path));
            }
            if ("120000".equals(mode) || "160000".equals(mode) || !"blob".equals(type)) {
                findings.add(Map.of("rule", "manual-review-special-entry", "path", path));
                continue;
            }
            long size = Long.parseLong(runCmd(repoDir, "git", "cat-file", "-s", oid).stdout().trim());
            if (size > MAX_BLOB_BYTES) {
                findings.add(Map.of("rule", "manual-review-large-blob", "path", path));
                continue;
            }
            String content = runCmd(repoDir, "git", "cat-file", "blob", oid).stdout();
            for (Map.Entry<String, Pattern> entry : SECRET_PATTERNS.entrySet()) {
                if (entry.getValue().matcher(content).find() || entry.getValue().matcher(path).find()) {
                    findings.add(Map.of("rule", entry.getKey(), "path", "[REDACTED_IF_MATCHED] " + lowerName));
                }
            }
        }
        return new SecurityScanResult(commitSha, findings, findings.isEmpty() ? "passed" : "failed");
    }

    private boolean isBlockedPath(String lowerName) {
        if (ALLOWED_ENV_TEMPLATES.contains(lowerName)) {
            return false;
        }
        if (lowerName.equals(".env") || lowerName.startsWith(".env.") || BLOCKED_FILENAMES.contains(lowerName)) {
            return true;
        }
        return BLOCKED_SUFFIXES.stream().anyMatch(lowerName::endsWith);
    }

    private CmdOutput runCmd(Path dir, String... cmd) {
        CmdOutput out = runCmdAllowFailure(dir, cmd);
        if (out.exitCode() != 0) {
            throw new IllegalStateException("Command failed (" + String.join(" ", cmd) + "): " + out.stderr());
        }
        return out;
    }

    private CmdOutput runCmdAllowFailure(Path dir, String... cmd) {
        try {
            ProcessBuilder pb = new ProcessBuilder(cmd).directory(dir.toFile());
            String path = System.getenv("PATH");
            pb.environment().clear();
            pb.environment().put("PATH", path == null ? "/usr/bin:/bin" : path);
            pb.environment().put("HOME", dir.toAbsolutePath().toString());
            pb.environment().put("GIT_CONFIG_NOSYSTEM", "1");
            pb.environment().put("GIT_CONFIG_GLOBAL", "/dev/null");
            pb.environment().put("PYTHONDONTWRITEBYTECODE", "1");
            pb.environment().put("PYTHONPATH", dir.toAbsolutePath().toString());
            Process proc = pb.start();
            var stdoutBuffer = new ByteArrayOutputStream();
            var stderrBuffer = new ByteArrayOutputStream();
            Thread stdoutReader = Thread.ofVirtual().start(() -> drain(proc.getInputStream(), stdoutBuffer));
            Thread stderrReader = Thread.ofVirtual().start(() -> drain(proc.getErrorStream(), stderrBuffer));
            boolean finished = proc.waitFor(20, TimeUnit.SECONDS);
            if (!finished) {
                proc.descendants().forEach(ProcessHandle::destroyForcibly);
                proc.destroyForcibly();
                return new CmdOutput(124, "", "Command timed out after 20s");
            }
            stdoutReader.join(1000);
            stderrReader.join(1000);
            if (stdoutReader.isAlive() || stderrReader.isAlive()) {
                proc.descendants().forEach(ProcessHandle::destroyForcibly);
                return new CmdOutput(124, "", "Command streams did not close");
            }
            String stdout = stdoutBuffer.toString(StandardCharsets.UTF_8);
            String stderr = stderrBuffer.toString(StandardCharsets.UTF_8);
            return new CmdOutput(proc.exitValue(), stdout, stderr);
        } catch (Exception e) {
            throw new IllegalStateException("Process execution failed: " + String.join(" ", cmd), e);
        }
    }

    private static void drain(java.io.InputStream input, ByteArrayOutputStream output) {
        try (input) {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) != -1) {
                int remaining = 1024 * 1024 - output.size();
                if (remaining > 0) output.write(buffer, 0, Math.min(count, remaining));
            }
        } catch (IOException ignored) {
            // Process termination closes streams.
        }
    }

    private String sanitizeId(String raw) {
        return raw.replaceAll("[^a-zA-Z0-9._-]", "-");
    }

    private String oneLine(String raw) {
        return raw == null ? "" : raw.replaceAll("[\\r\\n]+", " ").trim();
    }

    private record CmdOutput(int exitCode, String stdout, String stderr) {
    }

    public record WorkspaceSession(Path workspaceDir, String branchName, String baseCommitSha, boolean realRepository,String workspacePath) {
        public WorkspaceSession(Path dir,String branch,String base,boolean real){this(dir,branch,base,real,"");}
        public WorkspaceSession(Path dir, String branch, String base) { this(dir,branch,base,false); }
    }

    public record SecurityScanResult(String revision, List<Map<String, String>> findings, String status) {
    }

    public record RoundExecutionResult(
            int round,
            String commitSha,
            String unifiedDiff,
            String testCommand,
            boolean testsPassed,
            String testOutput,
            boolean securityPassed,
            String securityScanJson,
            boolean multiFileBundle,
            String generatedFilesJson
    ) {
    }
}
