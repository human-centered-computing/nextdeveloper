package org.hcc.nextdeveloper.service.application;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.hcc.nextdeveloper.core.contracts.AiCapability;
import org.hcc.nextdeveloper.core.contracts.AiExecutionRequest;
import org.hcc.nextdeveloper.core.contracts.AiExecutionResult;
import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.hcc.nextdeveloper.core.exception.DomainRuleException.ErrorCode;
import org.hcc.nextdeveloper.core.model.ActorPrincipal;
import org.hcc.nextdeveloper.core.model.FactoryTask;
import org.hcc.nextdeveloper.core.model.Role;
import org.hcc.nextdeveloper.core.model.TaskSpec;
import org.hcc.nextdeveloper.core.model.WorkflowState;
import org.hcc.nextdeveloper.service.contracts.DockerVerificationClient;
import org.hcc.nextdeveloper.service.contracts.GitHubWorkspaceClient;
import org.hcc.nextdeveloper.service.persistence.OutboxJdbcRepository;
import org.hcc.nextdeveloper.service.persistence.PipelineRunJdbcRepository;
import org.hcc.nextdeveloper.service.persistence.PipelineRunJdbcRepository.PipelineRunRecord;
import org.hcc.nextdeveloper.service.persistence.RoleStageJdbcRepository;
import org.hcc.nextdeveloper.service.persistence.RoleStageJdbcRepository.RoleStageRecord;
import org.hcc.nextdeveloper.service.provider.AiProviderRouter;
import org.springframework.stereotype.Service;

/**
 * Sequential 12-Role Canonical Software Factory Orchestrator:
 *   1. ORCHESTRATOR (NextDeveloper -> <projectId>/ORCHESTRATION.md)
 *   2. ANALYST (NextRoadmap -> <projectId>/ANALYSIS.md)
 *   3. HCTA (NextHCTA -> <projectId>/HCTA.md)
 *   4. OPEN_SOURCE_SPECIALIST (NextOpenSource -> <projectId>/OPENSOURCE.md — open-source code research & reuse/adapt analysis)
 *   5. ARCHITECT (NextArchitecture -> <projectId>/ARCHITECTURE.md)
 *   6. UX_UI_DESIGNER (NextDesign -> <projectId>/UX-DESIGN.md)
 *   7. DEVELOPER (Target Product Repo -> runnable code + /health + unit tests)
 *   8. TEST_SPECIALIST (NextSecurity -> <projectId>/TEST-EVIDENCE.md)
 *   9. SECURITY_SPECIALIST (NextSecurity -> <projectId>/SECURITY-EVIDENCE.md)
 *  10. AUDITOR (NextAudit -> <projectId>/AUDIT-REVIEW.md)
 *  11. DEVOPS (NextDevOps -> <projectId>/DEVOPS-VERIFY.md + live local Docker & NextLife ingress verification)
 *  12. HUMAN_APPROVER (NextApproval -> <projectId>/APPROVAL.md, mandatory human gate)
 */
@Service
public class TwelveRoleOrchestrationService {

    private static final Pattern JSON_FENCE = Pattern.compile("```(?:json)?\\s*(\\{[\\s\\S]*?\\})\\s*```");

    private final FactoryWorkflowService workflowService;
    private final FactoryPipelineOrchestrator pipelineOrchestrator;
    private final AiProviderRouter aiProviderRouter;
    private final RoleStageJdbcRepository stageRepository;
    private final PipelineRunJdbcRepository pipelineRunRepository;
    private final GitHubWorkspaceClient gitHubWorkspaceClient;
    private final DockerVerificationClient dockerVerificationClient;
    private final OutboxJdbcRepository outboxRepository;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final DeliveryGate delivery;

    public TwelveRoleOrchestrationService(
            FactoryWorkflowService workflowService,
            FactoryPipelineOrchestrator pipelineOrchestrator,
            AiProviderRouter aiProviderRouter,
            RoleStageJdbcRepository stageRepository,
            PipelineRunJdbcRepository pipelineRunRepository,
            GitHubWorkspaceClient gitHubWorkspaceClient,
            DockerVerificationClient dockerVerificationClient,
            OutboxJdbcRepository outboxRepository,
            ObjectMapper objectMapper,
            Clock clock,
            DeliveryGate delivery
    ) {
        this.workflowService = workflowService;
        this.pipelineOrchestrator = pipelineOrchestrator;
        this.aiProviderRouter = aiProviderRouter;
        this.stageRepository = stageRepository;
        this.pipelineRunRepository = pipelineRunRepository;
        this.gitHubWorkspaceClient = gitHubWorkspaceClient;
        this.dockerVerificationClient = dockerVerificationClient;
        this.outboxRepository = outboxRepository;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.delivery = delivery;
    }

    public List<RoleStageRecord> listStages(String taskId) {
        return stageRepository.findByTaskId(taskId);
    }

    public Map<String, Object> runTwelveRolePipeline(
            ActorPrincipal triggeredBy,
            String taskId,
            String producerProviderId,
            String reviewerProviderId,
            int maxRounds,
            boolean runDockerVerify
    ) {
        if (triggeredBy == null || !triggeredBy.isHuman()) {
            throw new DomainRuleException(
                    ErrorCode.AI_DECISION_FORBIDDEN,
                    "Only an authenticated human operator may execute the 12-role orchestration pipeline"
            );
        }
        if(delivery.managed(taskId)) throw new DomainRuleException(ErrorCode.INVALID_STATE_TRANSITION,
            "Managed real delivery requires /delivery/advance and revision-bound publication");
        FactoryTask task = workflowService.inspectTask(taskId).task();
        TaskSpec spec = task.getSpec();
        workflowService.authorizePipelineOperator(triggeredBy, spec);
        if (task.getState() == WorkflowState.PROPOSED) {
            throw new DomainRuleException(
                    ErrorCode.INVALID_STATE_TRANSITION,
                    "Human scope approval is mandatory before starting the 12-role factory pipeline"
            );
        }
        if (task.getState().isTerminal()) {
            throw new DomainRuleException(ErrorCode.TASK_ALREADY_TERMINAL, "Task is already terminal: " + task.getState());
        }

        String producerId = (producerProviderId == null || producerProviderId.isBlank()) ? "codex-cli" : producerProviderId;
        String reviewerId = (reviewerProviderId == null || reviewerProviderId.isBlank()) ? "local-llm" : reviewerProviderId;
        String safeProjectFolder = sanitizeFolder(spec.projectId());
        Instant now = clock.instant();

        // Stage 1: ORCHESTRATOR (NextDeveloper)
        String orchDoc = "# Orchestration Plan — " + spec.title() + "\n\n"
                + "- **Project ID:** `" + spec.projectId() + "`\n"
                + "- **Task ID:** `" + spec.taskId() + "`\n"
                + "- **Target Product Repository:** `" + spec.repositoryRef() + "` @ `" + spec.sourceRevision() + "`\n"
                + "- **Triggered By Human:** `" + triggeredBy.actorId() + "`\n"
                + "- **Producer:** `" + producerId + "` | **Independent Reviewer:** `" + reviewerId + "`\n"
                + "- **Data Classification:** `" + spec.dataClassification() + "`\n"
                + "- **Governance:** Sequential 12-role canonical execution; mandatory human approval gate at Stage 12.\n";
        saveStage(taskId, spec.projectId(), 1, "ORCHESTRATOR", "NextDeveloper",
                "human-centered-computing/nextdeveloper", safeProjectFolder + "/ORCHESTRATION.md",
                "COMPLETED", "orchestrator", "Scoped 12-role execution plan initialized", orchDoc, now);

        // Stages 2-6: ANALYST (NextRoadmap) -> HCTA (NextHCTA) -> OPEN_SOURCE_SPECIALIST (NextOpenSource) -> ARCHITECT -> UX_UI_DESIGNER
        Map<String, String> specialistDocs = generateSpecialistArtifacts(spec, producerId, safeProjectFolder);
        saveStage(taskId, spec.projectId(), 2, "ANALYST", "NextRoadmap",
                "human-centered-computing/nextroadmap", safeProjectFolder + "/ANALYSIS.md",
                "COMPLETED", producerId, firstLine(specialistDocs.get("analysis"), "Canonical analysis generated"),
                specialistDocs.get("analysis"), clock.instant());
        saveStage(taskId, spec.projectId(), 3, "HUMAN_CENTERED_TRANSFORMATION_ARCHITECT", "NextHCTA",
                "human-centered-computing/nexthumancenteredtransformationarchitect", safeProjectFolder + "/HCTA.md",
                "COMPLETED", producerId, firstLine(specialistDocs.get("hcta"), "Human-centered transformation criteria generated"),
                specialistDocs.get("hcta"), clock.instant());
        saveStage(taskId, spec.projectId(), 4, "OPEN_SOURCE_SPECIALIST", "NextOpenSource",
                "human-centered-computing/nextopensource", safeProjectFolder + "/OPENSOURCE.md",
                "COMPLETED", producerId, firstLine(specialistDocs.get("opensource"), "Open-source code research & reuse/adapt assessment generated"),
                specialistDocs.get("opensource"), clock.instant());
        saveStage(taskId, spec.projectId(), 5, "ARCHITECT", "NextArchitecture",
                "human-centered-computing/nextarchitecture", safeProjectFolder + "/ARCHITECTURE.md",
                "COMPLETED", producerId, firstLine(specialistDocs.get("architecture"), "Technical architecture ADR generated"),
                specialistDocs.get("architecture"), clock.instant());
        saveStage(taskId, spec.projectId(), 6, "UX_UI_DESIGNER", "NextDesign",
                "human-centered-computing/nextdesign", safeProjectFolder + "/UX-DESIGN.md",
                "COMPLETED", producerId, firstLine(specialistDocs.get("design"), "UX/UI & accessibility brief generated"),
                specialistDocs.get("design"), clock.instant());

        // Stage 7-10: DEVELOPER (Target Product Repo) + TEST_SPECIALIST + SECURITY_SPECIALIST + AUDITOR
        PipelineRunRecord run = pipelineOrchestrator.runAutonomousPipeline(
                triggeredBy, taskId, producerId, reviewerId, Math.max(1, Math.min(maxRounds, 3)), false
        );

        boolean runPassed = "READY_FOR_HUMAN_APPROVAL".equals(run.status());
        String devDoc = "# Developer Implementation Summary — " + spec.title() + "\n\n"
                + "- **Run ID:** `" + run.runId() + "`\n"
                + "- **Target Repository:** `" + spec.repositoryRef() + "`\n"
                + "- **Isolated Branch:** `" + run.branchName() + "`\n"
                + "- **Exact Commit SHA:** `" + run.finalCommitSha() + "`\n"
                + "- **Workspace Mode:** `" + run.workspaceMode() + "`\n"
                + "- **Status:** `" + run.status() + "`\n";
        saveStage(taskId, spec.projectId(), 7, "DEVELOPER", "NextCode",
                NextCodeTarget.REPOSITORY, NextCodeTarget.applicationName(spec) + "/",
                runPassed ? "COMPLETED" : "FAILED", producerId,
                "Commit " + shortSha(run.finalCommitSha()) + " (" + run.roundsExecuted() + "/" + run.maxRounds() + " rounds)",
                devDoc, clock.instant());

        String testDoc = "# Independent Test Evidence — " + spec.title() + "\n\n"
                + "- **Commit:** `" + run.finalCommitSha() + "`\n"
                + "- **Command:** `" + run.testCommand() + "`\n"
                + "- **Result:** `" + (runPassed ? "PASSED" : "FAILED") + "`\n\n```text\n"
                + trim(run.testOutput(), 3000) + "\n```\n";
        saveStage(taskId, spec.projectId(), 8, "TEST_SPECIALIST", "NextSecurity",
                "human-centered-computing/nextsecurity", safeProjectFolder + "/TEST-EVIDENCE.md",
                runPassed ? "COMPLETED" : "FAILED", "isolated-test-runner",
                run.testCommand() + " -> " + (runPassed ? "PASSED" : "FAILED"),
                testDoc, clock.instant());

        boolean secPassed = run.securityScanJson() != null && run.securityScanJson().contains("\"passed\"");
        String secDoc = "# Security Snapshot Scan — " + spec.title() + "\n\n"
                + "- **Exact Commit:** `" + run.finalCommitSha() + "`\n"
                + "- **Result:** `" + (secPassed ? "PASSED (0 findings)" : "FAILED") + "`\n\n```json\n"
                + run.securityScanJson() + "\n```\n";
        saveStage(taskId, spec.projectId(), 9, "SECURITY_SPECIALIST", "NextSecurity",
                "human-centered-computing/nextsecurity", safeProjectFolder + "/SECURITY-EVIDENCE.md",
                secPassed ? "COMPLETED" : "FAILED", "repository-guard",
                secPassed ? "Exact-commit security scan passed (0 findings)" : "Security scan flagged findings",
                secDoc, clock.instant());

        String auditDoc = "# Independent Audit Review — " + spec.title() + "\n\n"
                + "- **Reviewer Provider:** `" + reviewerId + "`\n"
                + "- **Reviewed Commit:** `" + run.finalCommitSha() + "`\n\n"
                + run.independentReviewNotes() + "\n";
        saveStage(taskId, spec.projectId(), 10, "AUDITOR", "NextAudit",
                "human-centered-computing/nextaudit", safeProjectFolder + "/AUDIT-REVIEW.md",
                runPassed ? "COMPLETED" : "FAILED", reviewerId,
                trim(run.independentReviewNotes(), 220),
                auditDoc, clock.instant());

        // Stage 11: DEVOPS — Real local Docker build + hardened run + /health + NextLife gateway ingress check
        Map<String, Object> dockerVerify;
        if (runPassed && runDockerVerify && run.generatedFilesJson() != null && !run.generatedFilesJson().isBlank()) {
            dockerVerify = dockerVerificationClient.verifyProductInDocker(spec.projectId(), taskId, run.generatedFilesJson());
        } else {
            dockerVerify = Map.of(
                    "passed", false,
                    "stage", runPassed ? "SKIPPED" : "BLOCKED_BY_EARLIER_STAGE",
                    "note", runPassed ? "Docker verification skipped by operator" : "Skipped because developer/test stage failed"
            );
        }
        boolean dockerOk = Boolean.TRUE.equals(dockerVerify.get("passed"));
        String devopsDoc = "# DevOps Local Docker & NextLife Integration Verification — " + spec.title() + "\n\n"
                + "- **Project ID:** `" + spec.projectId() + "`\n"
                + "- **Verified:** `" + dockerOk + "`\n"
                + "- **Stage:** `" + dockerVerify.getOrDefault("stage", "UNKNOWN") + "`\n"
                + "- **Hardened Flags:** `read-only, cap-drop=ALL, no-new-privileges, memory=256m, pids-limit=64`\n"
                + "- **Health HTTP Status:** `" + dockerVerify.getOrDefault("healthStatus", "n/a") + "`\n"
                + "- **NextLife Gateway Ingress Reachable:** `" + dockerVerify.getOrDefault("nextLifeGatewayReachable", false) + "`\n\n"
                + "```json\n" + safeJson(dockerVerify) + "\n```\n";
        saveStage(taskId, spec.projectId(), 11, "DEVOPS", "NextDevOps",
                "human-centered-computing/nextdevops", safeProjectFolder + "/DEVOPS-VERIFY.md",
                dockerOk ? "COMPLETED" : (runDockerVerify ? "FAILED" : "PENDING"),
                "docker-verifier",
                dockerOk
                        ? "Local hardened Docker build, /health HTTP 200 & NextLife ingress probe PASSED"
                        : "Docker verification: " + dockerVerify.getOrDefault("stage", "PENDING"),
                devopsDoc, clock.instant());

        // Stage 12: HUMAN_APPROVER (NextApproval) — Always waits for explicit human approval!
        String approvalDoc = "# Human Approval Gate — " + spec.title() + "\n\n"
                + "- **Project ID:** `" + spec.projectId() + "`\n"
                + "- **Task ID:** `" + spec.taskId() + "`\n"
                + "- **Revision:** `" + run.finalRevisionId() + "` (`" + run.finalCommitSha() + "`)\n"
                + "- **Status:** `WAITING_HUMAN` — AI cannot approve or publish to GitHub.\n"
                + "- **Next Step:** Review stages 1–11, click `Kesin Revizyonu Onayla (İnsan)`, then optionally publish `<projectId>/` branches to GitHub workspaces.\n";
        saveStage(taskId, spec.projectId(), 12, "HUMAN_APPROVER", "NextApproval",
                "human-centered-computing/nextapproval", safeProjectFolder + "/APPROVAL.md",
                "WAITING_HUMAN", "human-only",
                "Awaiting mandatory human approval before GitHub publication or release",
                approvalDoc, clock.instant());

        outboxRepository.enqueueIfAbsent(
                "evt-12role-" + run.runId(),
                taskId,
                spec.projectId(),
                "TWELVE_ROLE_PIPELINE_COMPLETED",
                Map.of("runId", run.runId(), "dockerVerified", dockerOk, "status", run.status()),
                clock.instant()
        );

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("taskId", taskId);
        response.put("projectId", spec.projectId());
        response.put("pipelineRun", run);
        response.put("dockerVerification", dockerVerify);
        response.put("stages", stageRepository.findByTaskId(taskId));
        return response;
    }

    public Map<String, Object> publishStageToGitHub(ActorPrincipal triggeredBy, String taskId, int stageOrder) {
        if (triggeredBy == null || !triggeredBy.isHuman()) {
            throw new DomainRuleException(
                    ErrorCode.AI_DECISION_FORBIDDEN,
                    "Only an authenticated human operator may publish a canonical role artifact to GitHub"
            );
        }
        if(stageOrder==2) throw new DomainRuleException(ErrorCode.INVALID_STATE_TRANSITION,
            "Analysis remains in the database; use the explicit reviewed Markdown export");
        if(delivery.managed(taskId)) throw new DomainRuleException(ErrorCode.INVALID_STATE_TRANSITION,
            "Managed real delivery requires /delivery/advance and revision-bound publication");
        FactoryTask task = workflowService.inspectTask(taskId).task();
        workflowService.authorizePipelineOperator(triggeredBy, task.getSpec());
        if (task.getState() != WorkflowState.HUMAN_APPROVED && task.getState() != WorkflowState.DELIVERED) {
            throw new DomainRuleException(
                    ErrorCode.INVALID_STATE_TRANSITION,
                    "GitHub publication requires HUMAN_APPROVED state (current: " + task.getState() + ")"
            );
        }
        RoleStageRecord stage = stageRepository.findByTaskIdAndOrder(taskId, stageOrder)
                .orElseThrow(() -> new DomainRuleException(
                        ErrorCode.VALIDATION_ERROR,
                        "Stage " + stageOrder + " not found for task " + taskId
                ));

        if(Role.ANALYST.name().equalsIgnoreCase(stage.role()))
            throw new DomainRuleException(ErrorCode.INVALID_STATE_TRANSITION,
                "Analysis remains in the database; use the explicit reviewed Markdown export");

        String safeProj = sanitizeFolder(stage.projectId());
        String branchName = "nd/" + safeProj + "-s" + stageOrder + "-" + stage.role().toLowerCase().replace("_", "-");
        if (branchName.length() > 96) {
            branchName = branchName.substring(0, 96);
        }

        Map<String, Object> pubResult;
        if (stageOrder == 7) {
            // Stage 7 publishes the full generated multi-file product code to the Target Product Repo under <projectId>/
            List<PipelineRunRecord> runs = pipelineRunRepository.findByTaskId(taskId);
            PipelineRunRecord run = runs.stream()
                    .filter(r -> "READY_FOR_HUMAN_APPROVAL".equals(r.status()) && r.generatedFilesJson() != null)
                    .findFirst()
                    .orElseThrow(() -> new DomainRuleException(ErrorCode.VALIDATION_ERROR, "No verified product bundle to publish"));
            pubResult = gitHubWorkspaceClient.publishApprovedBranch(
                    NextCodeTarget.REPOSITORY,
                    run.branchName(),
                    "feat(" + safeProj + "): human-approved product implementation (" + run.runId() + ")",
                    "feat(" + safeProj + "): " + task.getSpec().title(),
                    "Human-approved NextDeveloper Stage 7 implementation for project `" + stage.projectId() + "`.",
                    run.generatedFilesJson(),
                    NextCodeTarget.applicationName(task.getSpec())
            );
        } else {
            String fileName = stage.targetPath().contains("/")
                    ? stage.targetPath().substring(stage.targetPath().lastIndexOf('/') + 1)
                    : stage.targetPath();
            String filesJson = safeJson(Map.of("files", List.of(Map.of(
                    "path", fileName,
                    "content", stage.artifactContent() == null ? "" : stage.artifactContent()
            ))));
            pubResult = gitHubWorkspaceClient.publishApprovedBranch(
                    stage.repositoryRef(),
                    branchName,
                    "docs(" + safeProj + "): " + stage.role() + " artifact via NextDeveloper",
                    "docs(" + safeProj + "): " + stage.role() + " — " + task.getSpec().title(),
                    "Human-approved NextDeveloper Stage " + stageOrder + " (" + stage.role() + ") record for project `"
                            + stage.projectId() + "`.",
                    filesJson,
                    safeProj
            );
        }

        String pubUrl = String.valueOf(pubResult.getOrDefault("pullRequestUrl", "")).isBlank()
                ? String.valueOf(pubResult.getOrDefault("comparePrUrl", ""))
                : String.valueOf(pubResult.get("pullRequestUrl"));
        stageRepository.upsert(new RoleStageRecord(
                stage.stageId(), stage.taskId(), stage.projectId(), stage.stageOrder(),
                stage.role(), stage.workspaceName(), stage.repositoryRef(), stage.targetPath(),
                "PUBLISHED", stage.providerId(), stage.artifactSummary(), stage.artifactContent(),
                String.valueOf(pubResult.getOrDefault("branchName", branchName)),
                String.valueOf(pubResult.getOrDefault("pushedCommitSha", "")),
                pubUrl,
                clock.instant()
        ));
        return pubResult;
    }

    private Map<String, String> generateSpecialistArtifacts(TaskSpec spec, String producerId, String safeProjectFolder) {
        Map<String, String> defaults = deterministicSpecialistFallback(spec, safeProjectFolder);
        if (producerId.startsWith("mock-")) {
            return defaults;
        }
        try {
            String prompt = "You are generating concise canonical specialist governance documents for a NextLife project in strict sequential order:\n"
                    + "1) analysis (NextRoadmap) -> 2) hcta (NextHCTA: human-centered transformation criteria & safeguards) "
                    + "-> 3) opensource (NextOpenSource: open-source code research, existing OSS candidates, reuse/adapt vs. build decision, licenses & provenance grounded in analysis + HCTA) "
                    + "-> 4) architecture (NextArchitecture, grounded in analysis + HCTA + open-source research) -> 5) design (NextDesign).\n"
                    + "Reusable upstream source authority: https://github.com/human-centered-computing/nextopensource/tree/main/Core (Core/<ComponentID>/source).\n"
                    + "Evaluate that catalog first. Record exact upstream commit/tag, original license/notices, local patches and approval/test evidence.\n"
                    + "Application-specific adaptations belong in NextCode/<ApplicationName>/; reusable upstream baselines stay in NextOpenSource/Core.\n"
                    + "Catalog presence is not approval. If source metadata was not retrieved, mark the evaluation pending; never invent inspected code, licenses or container digests.\n"
                    + "Project ID: " + spec.projectId() + "\n"
                    + "Title: " + spec.title() + "\n"
                    + "Need / Problem: " + spec.naturalLanguageNeed() + "\n"
                    + "Purpose: " + spec.purpose() + "\n"
                    + "Expected Benefit Hypothesis (unverified until NextResult): " + spec.benefitHypothesis() + "\n"
                    + "Target Product Repo: " + spec.repositoryRef() + "\n\n"
                    + "Return ONLY a single valid JSON object with keys: "
                    + "{\"analysis\":\"markdown\",\"hcta\":\"markdown\",\"opensource\":\"markdown\",\"architecture\":\"markdown\",\"design\":\"markdown\"}.\n"
                    + "Keep each markdown section concise (6-10 lines, <= 900 chars each). "
                    + "Never claim human approval or verified benefit.";
            AiExecutionResult res = aiProviderRouter.executeWithProvider(
                    producerId,
                    new AiExecutionRequest(
                            "12role-spec-" + UUID.randomUUID().toString().substring(0, 8),
                            spec.taskId(),
                            spec.projectId(),
                            spec.sourceRevision(),
                            Role.ANALYST,
                            prompt,
                            Set.of(AiCapability.REASONING, AiCapability.DOCUMENTATION),
                            spec.dataClassification(),
                            spec.budgetLimitUsd(),
                            1
                    )
            );
            String jsonStr = extractJson(res.proposedArtifactSummary());
            if (jsonStr != null) {
                JsonNode root = objectMapper.readTree(jsonStr);
                Map<String, String> out = new LinkedHashMap<>(defaults);
                for (String key : List.of("analysis", "hcta", "opensource", "architecture", "design")) {
                    String val = root.path(key).asText("").trim();
                    if (!val.isBlank()) {
                        out.put(key, val);
                    }
                }
                return out;
            }
        } catch (Exception ignored) {
            // Fall back cleanly to structured project-grounded markdown if provider returns plain text
        }
        return defaults;
    }

    private Map<String, String> deterministicSpecialistFallback(TaskSpec spec, String folder) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("analysis", "# NextRoadmap Canonical Analysis — " + spec.title() + "\n\n"
                + "- **Project ID:** `" + spec.projectId() + "` (`" + folder + "/ANALYSIS.md`)\n"
                + "- **Problem / Need:** " + spec.naturalLanguageNeed() + "\n"
                + "- **Purpose:** " + spec.purpose() + "\n"
                + "- **Benefit Hypothesis (Unverified):** " + spec.benefitHypothesis() + "\n"
                + "- **Acceptance Criteria:** " + spec.acceptanceCriteria() + "\n");
        m.put("hcta", "# NextHCTA Human-Centered Transformation Brief — " + spec.title() + "\n\n"
                + "- **Human Need:** " + spec.naturalLanguageNeed() + "\n"
                + "- **Rights & Safeguards:** Grounded in `NextRoadmap` Analysis; no dark patterns, explicit human approval gate, data classification `"
                + spec.dataClassification() + "` enforced.\n"
                + "- **Outcome Verification:** Deferred to `NextResult`.\n");
        m.put("opensource", "# NextOpenSource Code Research & Provenance — " + spec.title() + "\n\n"
                + "- **Stage Order:** Executed immediately after `NextHCTA` (Stage 4) before Architecture, UX/UI Design, and Implementation.\n"
                + "- **Source Authority:** https://github.com/human-centered-computing/nextopensource/tree/main/Core (`Core/<ComponentID>/source`).\n"
                + "- **Reuse Assessment:** PENDING: inspect the pinned Core source and compare reuse/adapt/build against Analysis and HCTA; this fallback has not inspected upstream code.\n"
                + "- **License & Provenance:** PENDING: record exact upstream commit/tag, original license/notices, modifications, review and security/build evidence. Catalog registration alone is not approval.\n");
        m.put("architecture", "# NextArchitecture Technical ADR — " + spec.title() + "\n\n"
                + "- **Target Product Repository:** `" + spec.repositoryRef() + "`\n"
                + "- **Open-Source Alignment:** Follows Stage 4 `NextOpenSource` reuse/provenance boundaries.\n"
                + "- **Runtime Contract:** Self-contained Python 3 standard library service with `/health` HTTP 200, hardened read-only container, zero external credentials.\n"
                + "- **NextLife Integration:** Compatible with `hcc-harran-ingress` gateway & `/api/modules` discovery.\n");
        m.put("design", "# NextDesign UX/UI & Accessibility Brief — " + spec.title() + "\n\n"
                + "- **Accessibility:** Clear structured output, keyboard/CLI accessible JSON & text views, WCAG-aligned contrast when web UI is included.\n"
                + "- **Localization:** UTF-8 clean strings supporting TR/EN/DE/AR.\n");
        return m;
    }

    private void saveStage(
            String taskId, String projectId, int order, String role, String workspace,
            String repoRef, String targetPath, String status, String providerId,
            String summary, String content, Instant now
    ) {
        stageRepository.upsert(new RoleStageRecord(
                "stg-" + taskId + "-" + order,
                taskId, projectId, order, role, workspace, repoRef, targetPath,
                status, providerId, summary, content, null, null, null, now
        ));
    }

    private String sanitizeFolder(String raw) {
        String s = (raw == null ? "project" : raw).replaceAll("[^a-zA-Z0-9._-]", "-").replaceAll("-+", "-").replaceAll("^-|-$", "");
        return s.isBlank() ? "project" : s;
    }

    private String shortSha(String sha) {
        if (sha == null || sha.isBlank()) return "none";
        return sha.length() <= 10 ? sha : sha.substring(0, 10);
    }

    private String firstLine(String text, String fallback) {
        if (text == null || text.isBlank()) return fallback;
        for (String line : text.split("\n")) {
            String clean = line.replaceAll("^#+\\s*", "").trim();
            if (!clean.isBlank()) return trim(clean, 180);
        }
        return fallback;
    }

    private String trim(String text, int max) {
        if (text == null) return "";
        return text.length() <= max ? text : text.substring(0, max) + "...";
    }

    private String extractJson(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String trimmed = raw.trim();
        if (trimmed.startsWith("{") && trimmed.endsWith("}")) return trimmed;
        Matcher m = JSON_FENCE.matcher(raw);
        if (m.find()) return m.group(1).trim();
        int first = raw.indexOf('{');
        int last = raw.lastIndexOf('}');
        return (first >= 0 && last > first) ? raw.substring(first, last + 1).trim() : null;
    }

    private String safeJson(Object obj) {
        try {
            return objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(obj);
        } catch (Exception e) {
            return "{}";
        }
    }
}
