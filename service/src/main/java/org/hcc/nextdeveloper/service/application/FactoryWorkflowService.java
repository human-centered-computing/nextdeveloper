package org.hcc.nextdeveloper.service.application;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.hcc.nextdeveloper.core.contracts.AiExecutionRequest;
import org.hcc.nextdeveloper.core.contracts.AiExecutionResult;
import org.hcc.nextdeveloper.core.contracts.NextContributionPort;
import org.hcc.nextdeveloper.core.contracts.NextHumanOversightPort;
import org.hcc.nextdeveloper.core.contracts.NextRoadmapPort;
import org.hcc.nextdeveloper.core.engine.AuthorizationPolicy;
import org.hcc.nextdeveloper.core.engine.WorkflowEngine;
import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.hcc.nextdeveloper.core.exception.DomainRuleException.ErrorCode;
import org.hcc.nextdeveloper.core.model.ActionType;
import org.hcc.nextdeveloper.core.model.ActorPrincipal;
import org.hcc.nextdeveloper.core.model.AuditEvent;
import org.hcc.nextdeveloper.core.model.CheckOutcome;
import org.hcc.nextdeveloper.core.model.CheckType;
import org.hcc.nextdeveloper.core.model.ContributionEvidenceRecord;
import org.hcc.nextdeveloper.core.model.ContributionSegment;
import org.hcc.nextdeveloper.core.model.DecisionType;
import org.hcc.nextdeveloper.core.model.FactoryTask;
import org.hcc.nextdeveloper.core.model.PermissionGrant;
import org.hcc.nextdeveloper.core.model.TaskAssignment;
import org.hcc.nextdeveloper.core.model.TaskSpec;
import org.hcc.nextdeveloper.service.contracts.NextLogAuditForwarder;
import org.hcc.nextdeveloper.service.persistence.GrantJdbcRepository;
import org.hcc.nextdeveloper.service.persistence.OutboxJdbcRepository;
import org.hcc.nextdeveloper.service.persistence.PipelineRunJdbcRepository;
import org.hcc.nextdeveloper.service.persistence.TaskJdbcRepository;
import org.hcc.nextdeveloper.service.provider.AiProviderRouter;
import org.hcc.nextdeveloper.service.security.ActorAuthenticationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Transactional orchestration service uniting the dependency-free ND-01 domain core
 * with PostgreSQL persistence, transactional outbox, provider-neutral mock AI routing,
 * and Phase A integration seams.
 */
@Service
public class FactoryWorkflowService {

    private final WorkflowEngine engine;
    private final AuthorizationPolicy authorizationPolicy;
    private final TaskJdbcRepository taskRepository;
    private final GrantJdbcRepository grantRepository;
    private final OutboxJdbcRepository outboxRepository;
    private final ActorAuthenticationService authService;
    private final AiProviderRouter aiProviderRouter;
    private final NextContributionPort nextContributionPort;
    private final NextHumanOversightPort nextHumanOversightPort;
    private final NextRoadmapPort nextRoadmapPort;
    private final NextLogAuditForwarder nextLogAuditForwarder;
    private final PipelineRunJdbcRepository pipelineRunRepository;
    private final Clock clock;
    private final DeliveryGate delivery;

    public FactoryWorkflowService(
            WorkflowEngine engine,
            AuthorizationPolicy authorizationPolicy,
            TaskJdbcRepository taskRepository,
            GrantJdbcRepository grantRepository,
            OutboxJdbcRepository outboxRepository,
            ActorAuthenticationService authService,
            AiProviderRouter aiProviderRouter,
            NextContributionPort nextContributionPort,
            NextHumanOversightPort nextHumanOversightPort,
            NextRoadmapPort nextRoadmapPort,
            NextLogAuditForwarder nextLogAuditForwarder,
            PipelineRunJdbcRepository pipelineRunRepository,
            Clock clock,
            DeliveryGate delivery
    ) {
        this.engine = engine;
        this.authorizationPolicy = authorizationPolicy;
        this.taskRepository = taskRepository;
        this.grantRepository = grantRepository;
        this.outboxRepository = outboxRepository;
        this.authService = authService;
        this.aiProviderRouter = aiProviderRouter;
        this.nextContributionPort = nextContributionPort;
        this.nextHumanOversightPort = nextHumanOversightPort;
        this.nextRoadmapPort = nextRoadmapPort;
        this.nextLogAuditForwarder = nextLogAuditForwarder;
        this.pipelineRunRepository = pipelineRunRepository;
        this.clock = clock;
        this.delivery = delivery;
    }

    @Transactional
    public FactoryTask proposeTask(ActorPrincipal actor, String eventId, TaskSpec spec) {
        if (taskRepository.exists(spec.taskId())) {
            throw new DomainRuleException(ErrorCode.CONFLICTING_REPLAY, "Task already exists: " + spec.taskId());
        }
        Instant now = clock.instant();
        List<PermissionGrant> grants = effectiveGrants(actor, spec.projectId(), now);
        FactoryTask task = engine.proposeTask(eventId, actor, grants, spec, now);
        taskRepository.insertNew(task);
        emitLatestAuditToOutbox(task, now);
        return task;
    }

    @Transactional
    public FactoryTask approveScope(ActorPrincipal actor, String taskId, String eventId, String rationale) {
        taskRepository.lockForMutation(taskId);
        FactoryTask task = loadTaskOrThrow(taskId);
        Instant now = clock.instant();
        List<PermissionGrant> grants = effectiveGrants(actor, task.getSpec().projectId(), now);
        engine.approveScope(eventId, actor, grants, task, rationale, now);
        taskRepository.update(task);
        emitLatestAuditToOutbox(task, now);
        return task;
    }

    @Transactional
    public FactoryTask assignTask(ActorPrincipal actor, String taskId, String eventId, TaskAssignment assignment) {
        taskRepository.lockForMutation(taskId);
        FactoryTask task = loadTaskOrThrow(taskId);
        Instant now = clock.instant();
        List<PermissionGrant> grants = effectiveGrants(actor, task.getSpec().projectId(), now);
        engine.assignTask(eventId, actor, grants, task, assignment, now);
        taskRepository.update(task);
        emitLatestAuditToOutbox(task, now);
        return task;
    }

    @Transactional
    public FactoryTask startWork(ActorPrincipal actor, String taskId, String eventId) {
        taskRepository.lockForMutation(taskId);
        FactoryTask task = loadTaskOrThrow(taskId);
        Instant now = clock.instant();
        List<PermissionGrant> grants = effectiveGrants(actor, task.getSpec().projectId(), now);
        engine.startWork(eventId, actor, grants, task, now);
        taskRepository.update(task);
        emitLatestAuditToOutbox(task, now);
        return task;
    }

    @Transactional
    public AiExecutionResult executeAiProvider(
            ActorPrincipal actor,
            String taskId,
            String providerId,
            AiExecutionRequest request
    ) {
        taskRepository.lockForMutation(taskId);
        FactoryTask task = loadTaskOrThrow(taskId);
        Instant now = clock.instant();
        if (task.getState() != org.hcc.nextdeveloper.core.model.WorkflowState.IN_PROGRESS
                && task.getState() != org.hcc.nextdeveloper.core.model.WorkflowState.ASSIGNED) {
            throw new DomainRuleException(ErrorCode.INVALID_STATE_TRANSITION,
                    "AI execution is not allowed in state " + task.getState());
        }
        TaskAssignment assignment = task.getLatestAssignment().orElseThrow(() ->
                new DomainRuleException(ErrorCode.UNAUTHORIZED, "Task must be assigned before AI execution"));
        if (assignment.isExpiredAt(now)) {
            throw new DomainRuleException(ErrorCode.EXPIRED_GRANT, "Task assignment has expired");
        }
        List<PermissionGrant> grants = effectiveGrants(actor, task.getSpec().projectId(), now);
        authorizationPolicy.authorize(
                actor, grants.stream().filter(g -> g.role() == request.role()).toList(), task.getSpec().projectId(), ActionType.EXECUTE_AI,
                task.getSpec().dataClassification(), assignment.assignmentId(), now
        );

        AiExecutionResult result = aiProviderRouter.executeWithProvider(providerId, request);
        taskRepository.saveAiExecution("aiexec-" + UUID.randomUUID(), taskId,
                task.getSpec().projectId(), actor.actorId(), result);
        outboxRepository.enqueueIfAbsent(
                "aiexec-evt-" + request.requestId(), taskId, task.getSpec().projectId(),
                "AI_EXECUTION_COMPLETED_MOCK", result, now
        );
        return result;
    }

    @Transactional
    public RevisionSubmissionResult submitRevision(
            ActorPrincipal uploader,
            String taskId,
            String eventId,
            String artifactId,
            String revisionId,
            String contentDigest,
            List<ContributionSegment> contributors,
            String summary
    ) {
        taskRepository.lockForMutation(taskId);
        FactoryTask task = loadTaskOrThrow(taskId);
        Instant now = clock.instant();
        List<PermissionGrant> grants = effectiveGrants(uploader, task.getSpec().projectId(), now);
        String evidenceId = "contrib-" + UUID.randomUUID();
        engine.submitRevision(eventId, evidenceId, uploader, grants, task,
                artifactId, revisionId, contentDigest, contributors, summary, now);
        taskRepository.update(task);
        emitLatestAuditToOutbox(task, now);

        ContributionEvidenceRecord matchingEvidence = task.getContributionEvidence().stream()
                .filter(e -> e.eventId().equals(eventId))
                .findFirst()
                .orElseThrow();
        NextContributionPort.Receipt receipt = nextContributionPort.submitEvidence(matchingEvidence);
        return new RevisionSubmissionResult(task, receipt);
    }

    @Transactional
    public FactoryTask recordIndependentCheck(
            ActorPrincipal reviewer,
            String taskId,
            String eventId,
            String revisionId,
            CheckType checkType,
            CheckOutcome outcome,
            String summary,
            String reproducibleCommand
    ) {
        taskRepository.lockForMutation(taskId);
        FactoryTask task = loadTaskOrThrow(taskId);
        Instant now = clock.instant();
        List<PermissionGrant> grants = effectiveGrants(reviewer, task.getSpec().projectId(), now);
        String evidenceId = "chk-" + UUID.randomUUID();
        engine.recordIndependentCheck(eventId, evidenceId, reviewer, grants, task,
                revisionId, checkType, outcome, summary, reproducibleCommand, now);
        taskRepository.update(task);
        emitLatestAuditToOutbox(task, now);
        return task;
    }

    @Transactional
    public FactoryTask recordHumanDecision(
            ActorPrincipal approver,
            String taskId,
            String eventId,
            String revisionId,
            DecisionType decisionType,
            String rationale,
            String limitations
    ) {
        taskRepository.lockForMutation(taskId);
        FactoryTask task = loadTaskOrThrow(taskId);
        Instant now = clock.instant();
        List<PermissionGrant> grants = effectiveGrants(approver, task.getSpec().projectId(), now);
        delivery.assertDecisionAllowed(taskId);
        String decisionId = "dec-" + UUID.randomUUID();
        if (decisionType == DecisionType.APPROVE) delivery.release(taskId,revisionId);
        engine.recordHumanDecision(eventId, decisionId, approver, grants, task,
                revisionId, decisionType, rationale, limitations, now);
        taskRepository.update(task);
        emitLatestAuditToOutbox(task, now);
        return task;
    }

    @Transactional
    public FactoryTask deliverSimulated(
            ActorPrincipal actor,
            String taskId,
            String eventId,
            String revisionId,
            String deliveryNote
    ) {
        taskRepository.lockForMutation(taskId);
        FactoryTask task = loadTaskOrThrow(taskId);
        Instant now = clock.instant();
        List<PermissionGrant> grants = effectiveGrants(actor, task.getSpec().projectId(), now);
        if(delivery.managed(taskId)) throw new DomainRuleException(ErrorCode.INVALID_STATE_TRANSITION,
                "Real delivery requires /delivery/deploy; simulated delivery is unavailable for this task");
        engine.deliverSimulated(eventId, actor, grants, task, revisionId, deliveryNote, now);
        taskRepository.update(task);
        emitLatestAuditToOutbox(task, now);
        return task;
    }

    @Transactional
    public PermissionGrant issueGrant(ActorPrincipal issuer, PermissionGrant grant) {
        Instant now = clock.instant();
        List<PermissionGrant> issuerGrants = effectiveGrants(issuer, grant.projectId(), now);
        authorizationPolicy.authorize(
                issuer, issuerGrants, grant.projectId(), ActionType.ISSUE_GRANT,
                grant.allowedClassifications().iterator().next(), null, now
        );
        if (authService.findActor(grant.actorId()).isEmpty()) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "Target actor does not exist: " + grant.actorId());
        }
        if (grantRepository.exists(grant.grantId())) {
            throw new DomainRuleException(ErrorCode.CONFLICTING_REPLAY, "Grant already exists: " + grant.grantId());
        }
        grantRepository.save(grant);
        return grant;
    }

    @Transactional
    public PermissionGrant revokeGrant(ActorPrincipal issuer, String grantId) {
        PermissionGrant existing = grantRepository.findById(grantId).orElseThrow(() ->
                new DomainRuleException(ErrorCode.VALIDATION_ERROR, "Grant not found: " + grantId));
        Instant now = clock.instant();
        List<PermissionGrant> issuerGrants = effectiveGrants(issuer, existing.projectId(), now);
        authorizationPolicy.authorize(
                issuer, issuerGrants, existing.projectId(), ActionType.REVOKE_GRANT,
                existing.allowedClassifications().iterator().next(), null, now
        );
        grantRepository.revoke(grantId);
        return existing.withRevoked();
    }

    @Transactional(readOnly = true)
    public TaskInspectionView inspectTask(String taskId) {
        FactoryTask task = loadTaskOrThrow(taskId);
        // A GET must not start a model evaluation or fabricate passed review evidence.
        NextHumanOversightPort.ReviewResponse oversightStatus = nextHumanOversightPort instanceof
                org.hcc.nextdeveloper.service.contracts.DeferredNextHumanOversightAdapter adapter
                ? adapter.probeServiceStatus()
                : new NextHumanOversightPort.ReviewResponse("status-"+taskId,NextHumanOversightPort.CONTRACT_VERSION,
                    NextHumanOversightPort.AvailabilityStatus.UNAVAILABLE_DEFERRED,false,
                    "No revision-specific independent assessment requested by this read",
                    "INDEPENDENT_HUMAN_REVIEW_REQUIRED",clock.instant());
        NextRoadmapPort.RoadmapAnalysisRef roadmapRef = nextRoadmapPort
                .findCanonicalAnalysis(task.getSpec().projectId())
                .orElse(null);
        List<TaskJdbcRepository.AiExecutionRow> aiExecutions = taskRepository.findAiExecutions(taskId);
        List<PipelineRunJdbcRepository.PipelineRunRecord> pipelineRuns = pipelineRunRepository.findByTaskId(taskId);
        return new TaskInspectionView(task, oversightStatus, roadmapRef, aiExecutions, pipelineRuns);
    }

    @Transactional(readOnly = true)
    public List<TaskJdbcRepository.TaskSummaryRow> listTasks() {
        return taskRepository.listAll();
    }

    public boolean canReadTask(ActorPrincipal actor, TaskSpec spec) {
        Instant now = clock.instant();
        return effectiveGrants(actor, spec.projectId(), now).stream().anyMatch(g ->
                g.projectId().equals(spec.projectId()) && g.isActiveAt(now)
                        && g.allowedClassifications().contains(spec.dataClassification()));
    }

    public boolean canReadTaskId(ActorPrincipal actor, String taskId) {
        return taskRepository.findById(taskId).map(task -> canReadTask(actor, task.getSpec())).orElse(false);
    }

    public void authorizeTaskRead(ActorPrincipal actor, String taskId) {
        if (!canReadTask(actor, loadTaskOrThrow(taskId).getSpec())) {
            throw new DomainRuleException(ErrorCode.WRONG_PROJECT, "No active project/classification grant for task");
        }
    }

    public List<TaskJdbcRepository.TaskSummaryRow> listTasksForActor(ActorPrincipal actor) {
        return taskRepository.listAll().stream()
                .filter(row -> canReadTask(actor, loadTaskOrThrow(row.taskId()).getSpec())).toList();
    }

    /** Authorize pipeline delegation before any temporary identities or grants are created. */
    public void authorizePipelineOperator(ActorPrincipal actor, TaskSpec spec) {
        Instant now = clock.instant();
        authorizationPolicy.authorize(actor, effectiveGrants(actor, spec.projectId(), now),
                spec.projectId(), ActionType.APPROVE_SCOPE, spec.dataClassification(), null, now);
    }

    private List<PermissionGrant> effectiveGrants(ActorPrincipal actor, String projectId, Instant now) {
        if(!authService.boundProjectAllowed(actor,projectId))return List.of();
        List<PermissionGrant> combined = new java.util.ArrayList<>(grantRepository.findByActorId(actor.actorId()));
        combined.addAll(authService.resolveOidcSessionGrants(actor, projectId, now));
        return combined;
    }

    private FactoryTask loadTaskOrThrow(String taskId) {
        return taskRepository.findById(taskId).orElseThrow(() ->
                new DomainRuleException(ErrorCode.VALIDATION_ERROR, "Task not found: " + taskId));
    }

    private void emitLatestAuditToOutbox(FactoryTask task, Instant now) {
        List<AuditEvent> trail = task.getAuditTrail();
        if (trail.isEmpty()) {
            return;
        }
        AuditEvent latest = trail.get(trail.size() - 1);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("eventId", latest.eventId());
        payload.put("taskId", latest.taskId());
        payload.put("projectId", latest.projectId());
        payload.put("eventType", latest.eventType());
        payload.put("actorId", latest.actorId());
        payload.put("fromState", latest.fromState());
        payload.put("toState", latest.toState());
        payload.put("revisionId", latest.revisionId());
        payload.put("payloadDigest", latest.payloadDigest());
        payload.put("occurredAt", latest.occurredAt());
        outboxRepository.enqueueIfAbsent(
                latest.eventId(), latest.taskId(), latest.projectId(), latest.eventType(), payload, now
        );
        nextLogAuditForwarder.forwardQuietly(latest);
    }

    public record RevisionSubmissionResult(
            FactoryTask task,
            NextContributionPort.Receipt contributionReceipt
    ) {
    }

    public record TaskInspectionView(
            FactoryTask task,
            NextHumanOversightPort.ReviewResponse nextHumanOversight,
            NextRoadmapPort.RoadmapAnalysisRef nextRoadmapReference,
            List<TaskJdbcRepository.AiExecutionRow> aiExecutions,
            List<PipelineRunJdbcRepository.PipelineRunRecord> pipelineRuns
    ) {
        public org.hcc.nextdeveloper.core.model.ContributionSummary getContributionSummary() {
            return task.getCurrentRevision()
                    .map(r -> org.hcc.nextdeveloper.core.model.ContributionSummary.from(r.revisionId(), r.contributors()))
                    .orElseGet(() -> org.hcc.nextdeveloper.core.model.ContributionSummary.from(null, List.of()));
        }
    }
}
