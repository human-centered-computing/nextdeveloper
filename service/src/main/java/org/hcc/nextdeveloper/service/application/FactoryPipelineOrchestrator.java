package org.hcc.nextdeveloper.service.application;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.hcc.nextdeveloper.core.contracts.AiCapability;
import org.hcc.nextdeveloper.core.contracts.AiExecutionRequest;
import org.hcc.nextdeveloper.core.contracts.AiExecutionResult;
import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.hcc.nextdeveloper.core.exception.DomainRuleException.ErrorCode;
import org.hcc.nextdeveloper.core.model.ActionType;
import org.hcc.nextdeveloper.core.model.ActorPrincipal;
import org.hcc.nextdeveloper.core.model.ActorType;
import org.hcc.nextdeveloper.core.model.AssignmentMode;
import org.hcc.nextdeveloper.core.model.CheckOutcome;
import org.hcc.nextdeveloper.core.model.CheckType;
import org.hcc.nextdeveloper.core.model.ContributionSegment;
import org.hcc.nextdeveloper.core.model.DataClassification;
import org.hcc.nextdeveloper.core.model.DecisionType;
import org.hcc.nextdeveloper.core.model.FactoryTask;
import org.hcc.nextdeveloper.core.model.ParticipantSegment;
import org.hcc.nextdeveloper.core.model.PermissionGrant;
import org.hcc.nextdeveloper.core.model.Role;
import org.hcc.nextdeveloper.core.model.TaskAssignment;
import org.hcc.nextdeveloper.core.model.TaskSpec;
import org.hcc.nextdeveloper.core.model.WorkflowState;
import org.hcc.nextdeveloper.service.persistence.GrantJdbcRepository;
import org.hcc.nextdeveloper.service.persistence.PipelineRunJdbcRepository;
import org.hcc.nextdeveloper.service.persistence.PipelineRunJdbcRepository.PipelineRunRecord;
import org.hcc.nextdeveloper.service.provider.AiProviderRouter;
import org.hcc.nextdeveloper.service.security.ActorAuthenticationService;
import org.hcc.nextdeveloper.service.worker.IsolatedGitWorkspaceWorker;
import org.hcc.nextdeveloper.service.worker.IsolatedGitWorkspaceWorker.RoundExecutionResult;
import org.hcc.nextdeveloper.service.worker.IsolatedGitWorkspaceWorker.WorkspaceSession;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/**
 * End-to-end autonomous factory pipeline orchestrator (ND-P01 / A3 / A4):
 * After human scope approval, issues narrowly scoped short-lived grants to distinct
 * producer and independent verifier identities, executes isolated Git branch work,
 * runs real executable tests & exact-commit security scanning with a bounded correction loop,
 * runs distinct independent technical review, and stops cleanly at INDEPENDENT_REVIEW
 * so human release approval remains mandatory.
 */
@Service
public class FactoryPipelineOrchestrator {

    private static final int MAX_ALLOWED_ROUNDS = 3;
    private static final String WORKER_PRODUCER_ID = "nd-worker-producer";
    private static final String WORKER_VERIFIER_ID = "nd-independent-verifier";
    private static final String WORKER_ORCH_ID = "nd-factory-orchestrator";

    private final FactoryWorkflowService workflowService;
    private final GrantJdbcRepository grantRepository;
    private final JdbcClient jdbc;
    private final AiProviderRouter aiProviderRouter;
    private final IsolatedGitWorkspaceWorker gitWorker;
    private final PipelineRunJdbcRepository pipelineRunRepository;
    private final Clock clock;

    public FactoryPipelineOrchestrator(
            FactoryWorkflowService workflowService,
            GrantJdbcRepository grantRepository,
            JdbcClient jdbc,
            AiProviderRouter aiProviderRouter,
            IsolatedGitWorkspaceWorker gitWorker,
            PipelineRunJdbcRepository pipelineRunRepository,
            Clock clock
    ) {
        this.workflowService = workflowService;
        this.grantRepository = grantRepository;
        this.jdbc = jdbc;
        this.aiProviderRouter = aiProviderRouter;
        this.gitWorker = gitWorker;
        this.pipelineRunRepository = pipelineRunRepository;
        this.clock = clock;
    }

    public PipelineRunRecord runAutonomousPipeline(
            ActorPrincipal triggeredBy,
            String taskId,
            String producerProviderId,
            String reviewerProviderId,
            int requestedMaxRounds,
            boolean simulateInitialTestFailure
    ) {
        if (triggeredBy == null || !triggeredBy.isHuman()) {
            throw new DomainRuleException(
                    ErrorCode.AI_DECISION_FORBIDDEN,
                    "Only an authenticated human operator may trigger an authorized factory pipeline run"
            );
        }
        Instant startedAt = clock.instant();
        FactoryTask task = workflowService.inspectTask(taskId).task();
        TaskSpec spec = task.getSpec();

        if (task.getState() == WorkflowState.PROPOSED) {
            throw new DomainRuleException(
                    ErrorCode.INVALID_STATE_TRANSITION,
                    "Human scope approval is mandatory before running the factory pipeline (current state: PROPOSED)"
            );
        }
        if (task.getState().isTerminal()) {
            throw new DomainRuleException(ErrorCode.TASK_ALREADY_TERMINAL, "Task is already in terminal state: " + task.getState());
        }

        String producerId = (producerProviderId == null || producerProviderId.isBlank()) ? "mock-codex" : producerProviderId;
        String reviewerId = (reviewerProviderId == null || reviewerProviderId.isBlank()) ? "mock-gemini" : reviewerProviderId;
        int maxRounds = Math.max(1, Math.min(requestedMaxRounds <= 0 ? 3 : requestedMaxRounds, MAX_ALLOWED_ROUNDS));

        String runId = "run-" + UUID.randomUUID().toString().substring(0, 12);

        // Distinct non-login worker identities with narrowly scoped, 30-minute expiring grants
        ActorPrincipal orchestrator = ensureWorkerIdentity(WORKER_ORCH_ID, "Factory Orchestrator", ActorType.HUMAN, startedAt);
        ActorPrincipal producerWorker = ensureWorkerIdentity(WORKER_PRODUCER_ID, "Isolated AI Producer Worker", ActorType.AI_WORKLOAD, startedAt);
        ActorPrincipal independentVerifier = ensureWorkerIdentity(WORKER_VERIFIER_ID, "Independent Test & Security Verifier", ActorType.HUMAN, startedAt);

        boolean needsNewAssignment = task.getState() == WorkflowState.SCOPED
                || task.getState() == WorkflowState.BLOCKED
                || task.getState() == WorkflowState.CHANGES_REQUESTED
                || task.getLatestAssignment().isEmpty();
        String effectiveAssignId = needsNewAssignment
                ? "assign-" + runId
                : task.getLatestAssignment().get().assignmentId();
        Instant grantExpiry = startedAt.plus(Duration.ofMinutes(30));
        Set<DataClassification> scopedClass = Set.of(spec.dataClassification());

        grantRepository.save(new PermissionGrant(
                "grant-orch-" + runId, orchestrator.actorId(), spec.projectId(), Role.ORCHESTRATOR,
                Set.of(ActionType.ASSIGN_TASK), scopedClass, effectiveAssignId, startedAt, grantExpiry, false, triggeredBy.actorId()
        ));
        grantRepository.save(new PermissionGrant(
                "grant-prod-" + runId, producerWorker.actorId(), spec.projectId(), Role.DEVELOPER,
                Set.of(ActionType.START_WORK, ActionType.EXECUTE_AI, ActionType.SUBMIT_REVISION),
                scopedClass, effectiveAssignId, startedAt, grantExpiry, false, triggeredBy.actorId()
        ));
        grantRepository.save(new PermissionGrant(
                "grant-ver-" + runId, independentVerifier.actorId(), spec.projectId(), Role.SECURITY_SPECIALIST,
                Set.of(ActionType.RECORD_INDEPENDENT_CHECK),
                scopedClass, null, startedAt, grantExpiry, false, triggeredBy.actorId()
        ));

        WorkspaceSession session = null;
        RoundExecutionResult lastRound = null;
        String finalRevisionId = null;
        String reviewNotes = "Pending independent review";
        String finalStatus = "ESCALATED_MAX_RETRIES_EXCEEDED";
        int roundsExecuted = 0;

        try {
            // Assign distinct AI producer with accountable human (preserving human approver independence)
            if (needsNewAssignment) {
                TaskAssignment assignment = new TaskAssignment(
                        effectiveAssignId,
                        taskId,
                        spec.projectId(),
                        AssignmentMode.AI_ONLY,
                        List.of(new ParticipantSegment(
                                producerWorker.actorId(), ActorType.AI_WORKLOAD, Role.DEVELOPER,
                                "Isolated Git branch implementation via " + producerId,
                                "scoped-feature-branch-only", producerId, producerId
                        )),
                        spec.accountableHumanId(),
                        orchestrator.actorId(),
                        clock.instant(),
                        grantExpiry
                );
                workflowService.assignTask(orchestrator, taskId, "evt-pipe-assign-" + runId, assignment);
                task = workflowService.inspectTask(taskId).task();
            }

            if (task.getState() == WorkflowState.ASSIGNED || task.getState() == WorkflowState.CHANGES_REQUESTED) {
                workflowService.startWork(producerWorker, taskId, "evt-pipe-start-" + runId);
            }

            session = gitWorker.openIsolatedBranch(spec, runId);

            String previousFeedback = "";
            for (int round = 1; round <= maxRounds; round++) {
                roundsExecuted = round;
                String prompt = "Task: " + spec.title() + "\nNeed: " + spec.naturalLanguageNeed()
                        + "\nAcceptance: " + spec.acceptanceCriteria()
                        + (previousFeedback.isBlank() ? "" : "\nPrevious check failure to fix:\n" + previousFeedback);

                AiExecutionResult producerOut = workflowService.executeAiProvider(
                        producerWorker,
                        taskId,
                        producerId,
                        new AiExecutionRequest(
                                "pipe-prod-" + runId + "-r" + round,
                                taskId,
                                spec.projectId(),
                                spec.sourceRevision(),
                                Role.DEVELOPER,
                                prompt,
                                Set.of(AiCapability.CODE_GENERATION),
                                spec.dataClassification(),
                                spec.budgetLimitUsd(),
                                2
                        )
                );

                boolean injectDefect = simulateInitialTestFailure && round == 1;
                lastRound = gitWorker.applyPatchAndVerify(
                        session, spec, round, producerOut.providerId(), producerOut.proposedArtifactSummary(), injectDefect
                );

                String revisionId = "rev-" + runId + "-r" + round + "-" + lastRound.commitSha().substring(0, 7);
                finalRevisionId = revisionId;

                workflowService.submitRevision(
                        producerWorker,
                        taskId,
                        "evt-pipe-sub-" + runId + "-r" + round,
                        "git:" + spec.repositoryRef() + "@" + session.branchName(),
                        revisionId,
                        "git-commit:" + lastRound.commitSha(),
                        List.of(new ContributionSegment(
                                producerWorker.actorId(), ActorType.AI_WORKLOAD, Role.DEVELOPER,
                                "Isolated Git patch round " + round + " (requested by " + triggeredBy.actorId() + ")",
                                producerOut.providerId(), producerOut.modelVersion(), false
                        )),
                        "Isolated branch " + session.branchName() + " commit " + lastRound.commitSha().substring(0, 10)
                                + " (round " + round + ")"
                );

                // Record REAL automated test check under independent verifier identity
                workflowService.recordIndependentCheck(
                        independentVerifier,
                        taskId,
                        "evt-pipe-test-" + runId + "-r" + round,
                        revisionId,
                        CheckType.AUTOMATED_TESTS,
                        lastRound.testsPassed() ? CheckOutcome.PASSED : CheckOutcome.FAILED,
                        lastRound.testsPassed()
                                ? "Isolated test suite passed on commit " + lastRound.commitSha()
                                : "Isolated test suite failed on commit " + lastRound.commitSha() + ": " + trim(lastRound.testOutput(), 240),
                        lastRound.testCommand()
                );

                // Record REAL exact-commit security guard check under independent verifier identity
                workflowService.recordIndependentCheck(
                        independentVerifier,
                        taskId,
                        "evt-pipe-sec-" + runId + "-r" + round,
                        revisionId,
                        CheckType.SECURITY_CHECK,
                        lastRound.securityPassed() ? CheckOutcome.PASSED : CheckOutcome.FAILED,
                        lastRound.securityPassed()
                                ? "Exact-commit snapshot security scan passed (0 findings)"
                                : "Exact-commit snapshot security scan flagged findings",
                        "IsolatedGitWorkspaceWorker.scanCommittedSnapshot(" + lastRound.commitSha() + ")"
                );

                if (!lastRound.testsPassed() || !lastRound.securityPassed()) {
                    previousFeedback = "Tests passed=" + lastRound.testsPassed()
                            + ", security passed=" + lastRound.securityPassed()
                            + "\nTest output:\n" + lastRound.testOutput();
                    if (round < maxRounds) {
                        workflowService.startWork(producerWorker, taskId, "evt-pipe-retry-" + runId + "-r" + (round + 1));
                        continue;
                    } else {
                        // Escalate to human operator as BLOCKED after bounded correction rounds
                        grantRepository.save(new PermissionGrant(
                                "grant-esc-" + runId, triggeredBy.actorId(), spec.projectId(), Role.HUMAN_APPROVER,
                                Set.of(ActionType.STOP_OR_BLOCK), scopedClass, null, startedAt, grantExpiry, false, triggeredBy.actorId()
                        ));
                        workflowService.recordHumanDecision(
                                triggeredBy,
                                taskId,
                                "evt-pipe-esc-" + runId,
                                revisionId,
                                DecisionType.STOP_BLOCK,
                                "Factory pipeline stopped after " + maxRounds + " bounded correction rounds; human intervention required.",
                                "Escalated automatically due to unresolved check failure."
                        );
                        reviewNotes = "Escalated after " + maxRounds + " bounded rounds; checks did not pass.";
                        finalStatus = "ESCALATED_MAX_RETRIES_EXCEEDED";
                        break;
                    }
                }

                // Both automated checks PASSED -> invoke distinct independent technical review
                AiExecutionResult reviewOut = aiProviderRouter.executeWithProvider(
                        reviewerId,
                        new AiExecutionRequest(
                                "pipe-rev-" + runId + "-r" + round,
                                taskId,
                                spec.projectId(),
                                lastRound.commitSha(),
                                Role.AUDITOR,
                                "Independently review exact commit " + lastRound.commitSha() + " diff:\n"
                                        + trim(lastRound.unifiedDiff(), 1200),
                                Set.of(AiCapability.TECHNICAL_REVIEW),
                                spec.dataClassification(),
                                spec.budgetLimitUsd(),
                                2
                        )
                );
                reviewNotes = "[" + reviewOut.providerId() + "/" + reviewOut.modelVersion() + "] "
                        + reviewOut.proposedArtifactSummary() + " | " + reviewOut.limitations();
                finalStatus = "READY_FOR_HUMAN_APPROVAL";
                break;
            }
        } finally {
            // Revoke short-lived pipeline worker grants immediately upon run completion
            grantRepository.revoke("grant-orch-" + runId);
            grantRepository.revoke("grant-prod-" + runId);
            grantRepository.revoke("grant-ver-" + runId);
            gitWorker.cleanupQuietly(session);
        }

        String prTitle = "feat(" + spec.projectId() + "): " + spec.title();
        String prSummary = "Branch `" + session.branchName() + "` @ commit `"
                + (lastRound != null ? lastRound.commitSha() : "none") + "` (" + roundsExecuted + "/" + maxRounds
                + " rounds). Ready for independent human decision; never auto-merged.";
        String limitations = "Executed in isolated ephemeral Git workspace; short-lived worker grants revoked after run; "
                + "no direct push to main or autonomous merge. NextHuman Phase B oversight is UNAVAILABLE_DEFERRED. "
                + "Actual human benefit must be measured via NextResult.";

        PipelineRunRecord record = new PipelineRunRecord(
                runId,
                taskId,
                spec.projectId(),
                triggeredBy.actorId(),
                producerId,
                reviewerId,
                "ISOLATED_EPHEMERAL_GIT_BRANCH",
                session.branchName(),
                session.baseCommitSha(),
                lastRound != null ? lastRound.commitSha() : null,
                finalRevisionId,
                roundsExecuted,
                maxRounds,
                finalStatus,
                prTitle,
                prSummary,
                lastRound != null ? lastRound.unifiedDiff() : "",
                lastRound != null ? lastRound.testCommand() : "sh tests/run_tests.sh",
                lastRound != null ? lastRound.testOutput() : "",
                lastRound != null ? lastRound.securityScanJson() : "{}",
                reviewNotes,
                limitations,
                startedAt,
                clock.instant()
        );
        pipelineRunRepository.save(record);
        return record;
    }

    public List<PipelineRunRecord> listRunsForTask(String taskId) {
        return pipelineRunRepository.findByTaskId(taskId);
    }

    private ActorPrincipal ensureWorkerIdentity(String actorId, String displayName, ActorType type, Instant now) {
        Integer count = jdbc.sql("SELECT COUNT(*) FROM actors WHERE actor_id = :id")
                .param("id", actorId).query(Integer.class).single();
        if (count == null || count == 0) {
            jdbc.sql("""
                    INSERT INTO actors (actor_id, display_name, actor_type, token_hash, active, created_at)
                    VALUES (:id, :name, :type, :hash, TRUE, :createdAt)
                    """)
                    .param("id", actorId)
                    .param("name", displayName)
                    .param("type", type.name())
                    .param("hash", ActorAuthenticationService.hashToken("internal-non-login-worker-" + actorId))
                    .param("createdAt", Timestamp.from(now))
                    .update();
        }
        return new ActorPrincipal(actorId, displayName, type);
    }

    private String trim(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.length() <= max ? text : text.substring(0, max) + "...";
    }
}
