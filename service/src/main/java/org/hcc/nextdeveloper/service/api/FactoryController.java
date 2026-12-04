package org.hcc.nextdeveloper.service.api;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.hcc.nextdeveloper.core.contracts.AiExecutionRequest;
import org.hcc.nextdeveloper.core.contracts.AiExecutionResult;
import org.hcc.nextdeveloper.core.model.ActorPrincipal;
import org.hcc.nextdeveloper.core.model.FactoryTask;
import org.hcc.nextdeveloper.core.model.TaskAssignment;
import org.hcc.nextdeveloper.core.model.TaskSpec;
import org.hcc.nextdeveloper.service.api.ApiDtos.AssignTaskRequest;
import org.hcc.nextdeveloper.service.api.ApiDtos.DeliverRequest;
import org.hcc.nextdeveloper.service.api.ApiDtos.ExecuteAiRequest;
import org.hcc.nextdeveloper.service.api.ApiDtos.HumanDecisionRequest;
import org.hcc.nextdeveloper.service.api.ApiDtos.IndependentCheckRequest;
import org.hcc.nextdeveloper.service.api.ApiDtos.ProposeTaskRequest;
import org.hcc.nextdeveloper.service.api.ApiDtos.RunPipelineRequest;
import org.hcc.nextdeveloper.service.api.ApiDtos.ScopeApprovalRequest;
import org.hcc.nextdeveloper.service.api.ApiDtos.StartWorkRequest;
import org.hcc.nextdeveloper.service.api.ApiDtos.SubmitRevisionRequest;
import org.hcc.nextdeveloper.service.application.FactoryPipelineOrchestrator;
import org.hcc.nextdeveloper.service.application.FactoryWorkflowService;
import org.hcc.nextdeveloper.service.application.TwelveRoleOrchestrationService;
import org.hcc.nextdeveloper.service.application.FactoryWorkflowService.RevisionSubmissionResult;
import org.hcc.nextdeveloper.service.application.FactoryWorkflowService.TaskInspectionView;
import org.hcc.nextdeveloper.service.config.PilotProperties;
import org.hcc.nextdeveloper.service.contracts.GitHubWorkspaceClient;
import org.hcc.nextdeveloper.service.persistence.PipelineRunJdbcRepository.PipelineRunRecord;
import org.hcc.nextdeveloper.service.persistence.TaskJdbcRepository.TaskSummaryRow;
import org.hcc.nextdeveloper.service.security.ActorAuthenticationService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Versioned operator/workflow REST API (ND-02 / ND-03 / ND-04 / ND-05 pipeline).
 */
@RestController
@RequestMapping("/api/v1/tasks")
public class FactoryController {

    private final FactoryWorkflowService workflowService;
    private final FactoryPipelineOrchestrator pipelineOrchestrator;
    private final TwelveRoleOrchestrationService twelveRoleService;
    private final GitHubWorkspaceClient gitHubWorkspaceClient;
    private final ActorAuthenticationService authService;
    private final PilotProperties pilotProperties;
    private final Clock clock;
    private final org.hcc.nextdeveloper.service.application.ProjectIntakeService projectIntake;

    public FactoryController(
            FactoryWorkflowService workflowService,
            FactoryPipelineOrchestrator pipelineOrchestrator,
            TwelveRoleOrchestrationService twelveRoleService,
            GitHubWorkspaceClient gitHubWorkspaceClient,
            ActorAuthenticationService authService,
            PilotProperties pilotProperties,
            Clock clock,
            org.hcc.nextdeveloper.service.application.ProjectIntakeService projectIntake
    ) {
        this.workflowService = workflowService;
        this.pipelineOrchestrator = pipelineOrchestrator;
        this.twelveRoleService = twelveRoleService;
        this.gitHubWorkspaceClient = gitHubWorkspaceClient;
        this.authService = authService;
        this.pilotProperties = pilotProperties;
        this.clock = clock;
        this.projectIntake=projectIntake;
    }

    @GetMapping
    public List<TaskSummaryRow> listTasks(
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_ID, required = false) String actorId,
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_TOKEN, required = false) String token
    ) {
        ActorPrincipal actor = authService.authenticate(actorId, token);
        return workflowService.listTasksForActor(actor);
    }

    @GetMapping("/{taskId}")
    public TaskInspectionView inspectTask(
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_ID, required = false) String actorId,
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_TOKEN, required = false) String token,
            @PathVariable String taskId
    ) {
        ActorPrincipal actor = authService.authenticate(actorId, token);
        workflowService.authorizeTaskRead(actor, taskId);
        return workflowService.inspectTask(taskId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public FactoryTask proposeTask(
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_ID, required = false) String actorId,
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_TOKEN, required = false) String token,
            @RequestBody ProposeTaskRequest req
    ) {
        ActorPrincipal actor = authService.authenticate(actorId, token);
        if(authService.isOidcEnabled())throw new org.hcc.nextdeveloper.core.exception.DomainRuleException(
            org.hcc.nextdeveloper.core.exception.DomainRuleException.ErrorCode.VALIDATION_ERROR,"Select an authorized NextProject source and use project intake; manual IDs and synthetic baselines are not enabled in institution mode");
        String taskId = nonBlankOrDefault(req.taskId(), "task-" + UUID.randomUUID());
        String requestId = nonBlankOrDefault(req.requestId(), "req-" + UUID.randomUUID());
        String eventId = nonBlankOrDefault(req.eventId(), "evt-propose-" + taskId);
        String policyRev = nonBlankOrDefault(req.securityPolicyRevision(), pilotProperties.getPolicyRevision());
        boolean approvalReq = req.humanApprovalRequired() == null || req.humanApprovalRequired();
        String sourceRev = req.sourceRevision();
        if (sourceRev == null || sourceRev.isBlank() || "1111111111111111111111111111111111111111".equals(sourceRev)) {
            sourceRev = gitHubWorkspaceClient.resolveRepositoryHead(req.repositoryRef())
                    .map(GitHubWorkspaceClient.HeadResolution::headSha)
                    .orElse(nonBlankOrDefault(sourceRev, "1111111111111111111111111111111111111111"));
        }

        TaskSpec spec = new TaskSpec(
                taskId, requestId, req.projectId(), req.repositoryRef(), sourceRev,
                req.title(), req.naturalLanguageNeed(), req.purpose(), req.benefitHypothesis(),
                req.acceptanceCriteria(), req.acceptanceCriteriaVersion(), req.dataClassification(),
                req.approvedScope(), req.budgetLimitUsd(), req.timeLimitMinutes(),
                req.accountableHumanId(), req.requiredRole(), policyRev,
                req.requiredChecks(), approvalReq
        );
        return workflowService.proposeTask(actor, eventId, spec);
    }

    @PostMapping("/{taskId}/scope")
    public FactoryTask approveScope(
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_ID, required = false) String actorId,
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_TOKEN, required = false) String token,
            @PathVariable String taskId,
            @RequestBody ScopeApprovalRequest req,
            @RequestHeader(value="Authorization",required=false)String authorization
    ) {
        ActorPrincipal actor = authService.authenticate(actorId, token);
        projectIntake.requireFresh(authorization,taskId);
        String eventId = nonBlankOrDefault(req.eventId(), "evt-scope-" + UUID.randomUUID());
        return workflowService.approveScope(actor, taskId, eventId, req.rationale());
    }

    @PostMapping("/{taskId}/assign")
    public FactoryTask assignTask(
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_ID, required = false) String actorId,
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_TOKEN, required = false) String token,
            @PathVariable String taskId,
            @RequestHeader(value="Authorization",required=false) String authorization,
            @RequestBody AssignTaskRequest req
    ) {
        ActorPrincipal actor = authService.authenticate(actorId, token);
        projectIntake.requireFresh(authorization,taskId);
        TaskInspectionView current = workflowService.inspectTask(taskId);
        Instant now = clock.instant();
        Instant expiresAt = req.expiresAt() != null ? req.expiresAt() : now.plus(Duration.ofHours(4));
        String assignmentId = nonBlankOrDefault(req.assignmentId(), "assign-" + UUID.randomUUID());
        String eventId = nonBlankOrDefault(req.eventId(), "evt-assign-" + UUID.randomUUID());

        TaskAssignment assignment = new TaskAssignment(
                assignmentId,
                taskId,
                current.task().getSpec().projectId(),
                req.mode(),
                req.participants(),
                req.accountableHumanId(),
                actor.actorId(),
                now,
                expiresAt
        );
        return workflowService.assignTask(actor, taskId, eventId, assignment);
    }

    @PostMapping("/{taskId}/start")
    public FactoryTask startWork(
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_ID, required = false) String actorId,
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_TOKEN, required = false) String token,
            @PathVariable String taskId,
            @RequestHeader(value="Authorization",required=false) String authorization,
            @RequestBody(required = false) StartWorkRequest req
    ) {
        ActorPrincipal actor = authService.authenticate(actorId, token);
        projectIntake.requireFresh(authorization,taskId);
        String eventId = req != null ? nonBlankOrDefault(req.eventId(), "evt-start-" + UUID.randomUUID())
                : "evt-start-" + UUID.randomUUID();
        return workflowService.startWork(actor, taskId, eventId);
    }

    @PostMapping("/{taskId}/execute-ai")
    public AiExecutionResult executeAi(
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_ID, required = false) String actorId,
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_TOKEN, required = false) String token,
            @PathVariable String taskId,
            @RequestHeader(value="Authorization",required=false) String authorization,
            @RequestBody ExecuteAiRequest req
    ) {
        ActorPrincipal actor = authService.authenticate(actorId, token);
        projectIntake.requireFresh(authorization,taskId);
        FactoryTask task = workflowService.inspectTask(taskId).task();
        String requestId = nonBlankOrDefault(req.requestId(), "aireq-" + UUID.randomUUID());
        int maxAttempts = req.maxAttempts() == null ? 2 : req.maxAttempts();
        AiExecutionRequest execReq = new AiExecutionRequest(
                requestId,
                taskId,
                task.getSpec().projectId(),
                task.getSpec().sourceRevision(),
                req.role() != null ? req.role() : task.getSpec().requiredRole(),
                req.promptSummary(),
                req.requiredCapabilities(),
                task.getSpec().dataClassification(),
                task.getSpec().budgetLimitUsd(),
                maxAttempts
        );
        return workflowService.executeAiProvider(actor, taskId, req.providerId(), execReq);
    }

    @PostMapping("/{taskId}/revisions")
    public RevisionSubmissionResult submitRevision(
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_ID, required = false) String actorId,
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_TOKEN, required = false) String token,
            @PathVariable String taskId,
            @RequestHeader(value="Authorization",required=false) String authorization,
            @RequestBody SubmitRevisionRequest req
    ) {
        ActorPrincipal uploader = authService.authenticate(actorId, token);
        projectIntake.requireFresh(authorization,taskId);
        String eventId = nonBlankOrDefault(req.eventId(), "evt-rev-" + UUID.randomUUID());
        return workflowService.submitRevision(
                uploader, taskId, eventId, req.artifactId(), req.revisionId(),
                req.contentDigest(), req.contributors(), req.summary()
        );
    }

    @PostMapping("/{taskId}/checks")
    public FactoryTask recordCheck(
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_ID, required = false) String actorId,
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_TOKEN, required = false) String token,
            @PathVariable String taskId,
            @RequestHeader(value="Authorization",required=false) String authorization,
            @RequestBody IndependentCheckRequest req
    ) {
        ActorPrincipal reviewer = authService.authenticate(actorId, token);
        projectIntake.requireFresh(authorization,taskId);
        String eventId = nonBlankOrDefault(req.eventId(), "evt-chk-" + UUID.randomUUID());
        return workflowService.recordIndependentCheck(
                reviewer, taskId, eventId, req.revisionId(), req.checkType(),
                req.outcome(), req.summary(), req.reproducibleCommand()
        );
    }

    @PostMapping("/{taskId}/decisions")
    public FactoryTask recordDecision(
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_ID, required = false) String actorId,
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_TOKEN, required = false) String token,
            @PathVariable String taskId,
            @RequestBody HumanDecisionRequest req,
            @RequestHeader(value="Authorization",required=false)String authorization
    ) {
        ActorPrincipal approver = authService.authenticate(actorId, token);
        if(req.decisionType()==org.hcc.nextdeveloper.core.model.DecisionType.APPROVE)projectIntake.requireFresh(authorization,taskId);
        String eventId = nonBlankOrDefault(req.eventId(), "evt-dec-" + UUID.randomUUID());
        return workflowService.recordHumanDecision(
                approver, taskId, eventId, req.revisionId(), req.decisionType(),
                req.rationale(), req.limitations()
        );
    }

    @PostMapping("/{taskId}/deliver")
    public FactoryTask deliverSimulated(
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_ID, required = false) String actorId,
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_TOKEN, required = false) String token,
            @PathVariable String taskId,
            @RequestHeader(value="Authorization",required=false) String authorization,
            @RequestBody DeliverRequest req
    ) {
        ActorPrincipal actor = authService.authenticate(actorId, token);
        projectIntake.requireFresh(authorization,taskId);
        String eventId = nonBlankOrDefault(req.eventId(), "evt-del-" + UUID.randomUUID());
        return workflowService.deliverSimulated(actor, taskId, eventId, req.revisionId(), req.deliveryNote());
    }

    @PostMapping("/{taskId}/run-pipeline")
    public PipelineRunRecord runPipeline(
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_ID, required = false) String actorId,
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_TOKEN, required = false) String token,
            @PathVariable String taskId,
            @RequestHeader(value="Authorization",required=false) String authorization,
            @RequestBody(required = false) RunPipelineRequest req
    ) {
        ActorPrincipal actor = authService.authenticate(actorId, token);
        projectIntake.requireFresh(authorization,taskId);
        String producer = req != null ? req.producerProviderId() : "mock-codex";
        String reviewer = req != null ? req.reviewerProviderId() : "mock-gemini";
        int maxRounds = (req != null && req.maxRounds() != null) ? req.maxRounds() : 3;
        boolean simFail = req != null && Boolean.TRUE.equals(req.simulateInitialTestFailure());
        return pipelineOrchestrator.runAutonomousPipeline(actor, taskId, producer, reviewer, maxRounds, simFail);
    }

    @GetMapping("/{taskId}/runs")
    public List<PipelineRunRecord> listPipelineRuns(
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_ID, required = false) String actorId,
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_TOKEN, required = false) String token,
            @PathVariable String taskId
    ) {
        ActorPrincipal actor = authService.authenticate(actorId, token);
        workflowService.authorizeTaskRead(actor, taskId);
        return pipelineOrchestrator.listRunsForTask(taskId);
    }

    @GetMapping(value = "/{taskId}/runs/{runId}/bundle.zip", produces = "application/zip")
    public org.springframework.http.ResponseEntity<byte[]> downloadRunBundle(
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_ID, required = false) String actorId,
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_TOKEN, required = false) String token,
            @PathVariable String taskId,
            @PathVariable String runId
    ) {
        ActorPrincipal actor = authService.authenticate(actorId, token);
        workflowService.authorizeTaskRead(actor, taskId);
        byte[] zipBytes = pipelineOrchestrator.exportRunBundleZip(taskId, runId);
        String safeName = (taskId + "-" + runId).replaceAll("[^a-zA-Z0-9._-]", "-") + ".zip";
        return org.springframework.http.ResponseEntity.ok()
                .header("Content-Disposition", "attachment; filename=\"" + safeName + "\"")
                .header("Cache-Control", "no-store")
                .body(zipBytes);
    }

    @PostMapping("/{taskId}/publish-github")
    public java.util.Map<String, Object> publishToGitHub(
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_ID, required = false) String actorId,
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_TOKEN, required = false) String token,
            @PathVariable String taskId,
            @RequestHeader(value="Authorization",required=false) String authorization,
            @RequestBody(required = false) java.util.Map<String, String> req
    ) {
        ActorPrincipal actor = authService.authenticate(actorId, token);
        projectIntake.requireFresh(authorization,taskId);
        String runId = req != null ? req.get("runId") : null;
        String targetSubdir = req != null ? req.get("targetSubdir") : null;
        return pipelineOrchestrator.publishApprovedRunToGitHub(actor, taskId, runId, targetSubdir);
    }

    @GetMapping("/{taskId}/role-stages")
    public List<org.hcc.nextdeveloper.service.persistence.RoleStageJdbcRepository.RoleStageRecord> listRoleStages(
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_ID, required = false) String actorId,
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_TOKEN, required = false) String token,
            @PathVariable String taskId
    ) {
        ActorPrincipal actor = authService.authenticate(actorId, token);
        workflowService.authorizeTaskRead(actor, taskId);
        return twelveRoleService.listStages(taskId);
    }

    @PostMapping("/{taskId}/run-12-role-pipeline")
    public java.util.Map<String, Object> runTwelveRolePipeline(
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_ID, required = false) String actorId,
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_TOKEN, required = false) String token,
            @PathVariable String taskId,
            @RequestHeader(value="Authorization",required=false) String authorization,
            @RequestBody(required = false) java.util.Map<String, Object> req
    ) {
        ActorPrincipal actor = authService.authenticate(actorId, token);
        projectIntake.requireFresh(authorization,taskId);
        String producer = req != null && req.get("producerProviderId") != null ? String.valueOf(req.get("producerProviderId")) : "codex-cli";
        String reviewer = req != null && req.get("reviewerProviderId") != null ? String.valueOf(req.get("reviewerProviderId")) : "local-llm";
        int maxRounds = req != null && req.get("maxRounds") instanceof Number n ? n.intValue() : 2;
        boolean runDocker = req == null || !Boolean.FALSE.equals(req.get("runDockerVerify"));
        return twelveRoleService.runTwelveRolePipeline(actor, taskId, producer, reviewer, maxRounds, runDocker);
    }

    @PostMapping("/{taskId}/role-stages/{stageOrder}/publish-github")
    public java.util.Map<String, Object> publishRoleStageToGitHub(
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_ID, required = false) String actorId,
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_TOKEN, required = false) String token,
            @PathVariable String taskId,
            @RequestHeader(value="Authorization",required=false) String authorization,
            @PathVariable int stageOrder
    ) {
        ActorPrincipal actor = authService.authenticate(actorId, token);
        projectIntake.requireFresh(authorization,taskId);
        return twelveRoleService.publishStageToGitHub(actor, taskId, stageOrder);
    }

    private String nonBlankOrDefault(String value, String fallback) {
        return (value == null || value.isBlank()) ? fallback : value;
    }
}
