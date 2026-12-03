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
import org.hcc.nextdeveloper.service.contracts.GitHubWorkspaceClient;
import org.hcc.nextdeveloper.service.persistence.GrantJdbcRepository;
import org.hcc.nextdeveloper.service.persistence.OutboxJdbcRepository;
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
    private final GitHubWorkspaceClient gitHubWorkspaceClient;
    private final OutboxJdbcRepository outboxRepository;
    private final Clock clock;
    private final DeliveryGate delivery;
    private final org.hcc.nextdeveloper.service.contracts.DeliveryBridgeClient deliveryBridge;

    public FactoryPipelineOrchestrator(
            FactoryWorkflowService workflowService,
            GrantJdbcRepository grantRepository,
            JdbcClient jdbc,
            AiProviderRouter aiProviderRouter,
            IsolatedGitWorkspaceWorker gitWorker,
            PipelineRunJdbcRepository pipelineRunRepository,
            GitHubWorkspaceClient gitHubWorkspaceClient,
            OutboxJdbcRepository outboxRepository,
            Clock clock,
            DeliveryGate delivery,
            org.hcc.nextdeveloper.service.contracts.DeliveryBridgeClient deliveryBridge
    ) {
        this.workflowService = workflowService;
        this.grantRepository = grantRepository;
        this.jdbc = jdbc;
        this.aiProviderRouter = aiProviderRouter;
        this.gitWorker = gitWorker;
        this.pipelineRunRepository = pipelineRunRepository;
        this.gitHubWorkspaceClient = gitHubWorkspaceClient;
        this.outboxRepository = outboxRepository;
        this.clock = clock;
        this.delivery = delivery;
        this.deliveryBridge = deliveryBridge;
    }

    public PipelineRunRecord runAutonomousPipeline(
            ActorPrincipal triggeredBy,
            String taskId,
            String producerProviderId,
            String reviewerProviderId,
            int requestedMaxRounds,
            boolean simulateInitialTestFailure
    ) {
        return runPipeline(triggeredBy,taskId,producerProviderId,reviewerProviderId,requestedMaxRounds,simulateInitialTestFailure,null);
    }

    public PipelineRunRecord runHumanPipeline(ActorPrincipal operator,String taskId,ActorPrincipal author,String bundle,String reviewer) {
        return runPipeline(operator,taskId,"human",reviewer,1,false,new HumanProposal(author,bundle));
    }
    private record HumanProposal(ActorPrincipal author,String bundle) {}
    private PipelineRunRecord runPipeline(ActorPrincipal triggeredBy,String taskId,String producerProviderId,
            String reviewerProviderId,int requestedMaxRounds,boolean simulateInitialTestFailure,HumanProposal human) {
        if (triggeredBy == null || !triggeredBy.isHuman()) {
            throw new DomainRuleException(
                    ErrorCode.AI_DECISION_FORBIDDEN,
                    "Only an authenticated human operator may trigger an authorized factory pipeline run"
            );
        }
        Instant startedAt = clock.instant();
        FactoryTask task = workflowService.inspectTask(taskId).task();
        TaskSpec spec = task.getSpec();
        workflowService.authorizePipelineOperator(triggeredBy, spec);

        if (task.getState() == WorkflowState.PROPOSED) {
            throw new DomainRuleException(
                    ErrorCode.INVALID_STATE_TRANSITION,
                    "Human scope approval is mandatory before running the factory pipeline (current state: PROPOSED)"
            );
        }
        if (task.getState().isTerminal() || task.getState()==WorkflowState.BLOCKED || task.getState()==WorkflowState.HUMAN_APPROVED) {
            throw new DomainRuleException(ErrorCode.TASK_ALREADY_TERMINAL, "Task is already in terminal state: " + task.getState());
        }

        String producerId = (producerProviderId == null || producerProviderId.isBlank()) ? "mock-codex" : producerProviderId;
        String reviewerId = (reviewerProviderId == null || reviewerProviderId.isBlank()) ? "mock-gemini" : reviewerProviderId;
        if (producerId.equals(reviewerId)) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "Producer and reviewer providers must differ");
        }
        if (simulateInitialTestFailure && !Set.of("mock-codex", "mock-gemini").contains(producerId)) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "Defect simulation is mock-only");
        }
        int maxRounds = Math.max(1, Math.min(requestedMaxRounds <= 0 ? 3 : requestedMaxRounds, MAX_ALLOWED_ROUNDS));

        boolean real=delivery.managed(taskId);
        if(real && (producerId.startsWith("mock-") || reviewerId.startsWith("mock-") || simulateInitialTestFailure))
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR,"Real delivery cannot use simulated providers or defects");
        if(real && human==null && "HUMAN".equals(delivery.developmentMode(taskId)))
            throw new DomainRuleException(ErrorCode.INVALID_STATE_TRANSITION,"This task requires a human code proposal");
        delivery.claimCandidate(taskId);
        String runId = "run-" + UUID.randomUUID().toString().substring(0, 12);

        // Distinct non-login worker identities with narrowly scoped, 30-minute expiring grants
        ActorPrincipal orchestrator = ensureWorkerIdentity(WORKER_ORCH_ID, "Factory Orchestrator", ActorType.AI_WORKLOAD, startedAt);
        ActorPrincipal producerWorker = human==null
            ? ensureWorkerIdentity(WORKER_PRODUCER_ID, "Isolated AI Producer Worker", ActorType.AI_WORKLOAD, startedAt) : human.author();
        ActorPrincipal independentVerifier = ensureWorkerIdentity(WORKER_VERIFIER_ID, "Automated Test & Security Verifier", ActorType.AI_WORKLOAD, startedAt);

        boolean needsNewAssignment = human!=null || task.getState() == WorkflowState.SCOPED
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
            JobExecutionGuard.check();
            // Assign distinct AI producer with accountable human (preserving human approver independence)
            if (needsNewAssignment) {
                TaskAssignment assignment = new TaskAssignment(
                        effectiveAssignId,
                        taskId,
                        spec.projectId(),
                        human==null ? AssignmentMode.AI_ONLY : AssignmentMode.HUMAN_ONLY,
                        List.of(new ParticipantSegment(
                                producerWorker.actorId(), producerWorker.actorType(), Role.DEVELOPER,
                                "Isolated Git branch implementation via " + producerId,
                                "scoped-feature-branch-only", human!=null ? null : producerId, human!=null ? null : producerId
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

            JobExecutionGuard.check();
            session = real
                ? gitWorker.openProductWorkspace(spec,runId,deliveryBridge.call("source",delivery.sourceRequest(spec)))
                : gitWorker.openIsolatedBranch(spec, runId);

            String previousFeedback = "";
            boolean requestMultiFileJson = !producerId.startsWith("mock-");
            GitHubWorkspaceClient.RepoSnapshot repoSnapshot = requestMultiFileJson && !real
                    ? gitHubWorkspaceClient.fetchRepositorySnapshot(spec.repositoryRef()).orElse(null)
                    : null;
            for (int round = 1; round <= maxRounds; round++) {
                JobExecutionGuard.check();
                roundsExecuted = round;
                String prompt = real ? "Modify this actual pinned product repository. Preserve existing language, architecture and all unchanged files. "
                    + "Return only JSON {summary,testCommand,files:[{path,content}]}; files are replacements/additions, never a complete replacement project. "
                    + "Include executable tests. Allowed testCommand: sh tests/run_tests.sh or python3 -m unittest discover -s tests -v. "
                    + "No secrets, dependency downloads or production actions. Respect repository instructions in the source. "
                    + "Need: "+spec.naturalLanguageNeed()+"\nScope: "+spec.approvedScope()+"\nAcceptance: "+spec.acceptanceCriteria()
                    + "\nApproved specialist records:\n"+deliveryContext(taskId)
                    + "\nComplete pinned UTF-8 source snapshot:\n"+gitWorker.sourceContext(session)+"\nPrevious feedback:\n"+previousFeedback
                    : buildProducerPrompt(spec, previousFeedback, requestMultiFileJson, repoSnapshot);

                if(real && human==null && prompt.length()>15000)
                    throw new DomainRuleException(ErrorCode.CAPABILITY_UNSUPPORTED,"Complete source and approved reports exceed the AI context window; use a smaller task or human code mode");
                AiExecutionResult producerOut = human!=null ? null : workflowService.executeAiProvider(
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

                JobExecutionGuard.check();
                boolean injectDefect = simulateInitialTestFailure && round == 1;
                try {
                    lastRound = gitWorker.applyPatchAndVerify(
                            session, spec, round, human!=null ? "human" : producerOut.providerId(), human!=null ? human.bundle() : producerOut.proposedArtifactSummary(), injectDefect);
                } catch (IllegalArgumentException ex) {
                    if(round<maxRounds && human==null) {
                        previousFeedback="The previous response was not a complete valid project JSON bundle: "+trim(ex.getMessage(),300)
                            +". Return the complete files and a supported testCommand, without prose outside JSON.";
                        continue;
                    }
                    throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "Invalid generated project bundle after bounded correction: " + ex.getMessage());
                }

                JobExecutionGuard.check();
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
                                producerWorker.actorId(), producerWorker.actorType(), Role.DEVELOPER,
                                "Isolated Git patch round " + round + " (requested by " + triggeredBy.actorId() + ")",
                                human!=null ? null : producerOut.providerId(), human!=null ? null : producerOut.modelVersion(), false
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

                // A human-review route keeps human-only delivery possible without an AI endpoint.
                if(real && "human-review".equals(reviewerId)) {
                    reviewNotes="No AI review performed. Independent human acceptance, security and audit reports are mandatory before release.";
                } else {
                // Both automated checks PASSED -> invoke distinct independent technical review
                if(real && lastRound.unifiedDiff().length()>14000)
                    throw new DomainRuleException(ErrorCode.CAPABILITY_UNSUPPORTED,"Full diff exceeds AI review context; select independent human review");
                JobExecutionGuard.check();
                 AiExecutionResult reviewOut = aiProviderRouter.executeWithProvider(
                        reviewerId,
                        new AiExecutionRequest(
                                "pipe-rev-" + runId + "-r" + round,
                                taskId,
                                spec.projectId(),
                                lastRound.commitSha(),
                                Role.AUDITOR,
                                "Independently review exact commit " + lastRound.commitSha() + " diff:\n"
                                        + (real ? lastRound.unifiedDiff() : trim(lastRound.unifiedDiff(), 1200)),
                                Set.of(AiCapability.TECHNICAL_REVIEW),
                                spec.dataClassification(),
                                spec.budgetLimitUsd(),
                                2
                        )
                );
                reviewNotes = "[" + reviewOut.providerId() + "/" + reviewOut.modelVersion() + "] "
                        + reviewOut.proposedArtifactSummary() + " | " + reviewOut.limitations();
                }
                JobExecutionGuard.check();
                 finalStatus = "READY_FOR_HUMAN_APPROVAL";
                break;
            }
        } catch (Exception error) {
            pipelineRunRepository.save(new PipelineRunRecord(runId,taskId,spec.projectId(),triggeredBy.actorId(),
                producerId,reviewerId,real ? "REAL_REPOSITORY" : "ISOLATED_EPHEMERAL_GIT_BRANCH",
                session==null ? "nd/failed-"+runId : session.branchName(),
                session==null ? spec.sourceRevision() : session.baseCommitSha(),
                lastRound==null ? null : lastRound.commitSha(),finalRevisionId,roundsExecuted,maxRounds,"FAILED",
                "Failed pipeline","Human review required",lastRound==null ? "" : lastRound.unifiedDiff(),
                lastRound==null ? "" : lastRound.testCommand(),lastRound==null ? "" : lastRound.testOutput(),
                lastRound==null ? "{}" : lastRound.securityScanJson(),"No completed independent review",
                "Execution failed closed: "+error.getClass().getSimpleName(),
                lastRound==null ? null : lastRound.generatedFilesJson(),startedAt,clock.instant()));
            delivery.finishCandidate(taskId);
            throw error;
        } finally {
            // Revoke short-lived pipeline worker grants immediately upon run completion
            grantRepository.revoke("grant-orch-" + runId);
            grantRepository.revoke("grant-prod-" + runId);
            grantRepository.revoke("grant-ver-" + runId);
            gitWorker.cleanupQuietly(session);
        }

        String prTitle = "feat(" + spec.projectId() + "): " + spec.title();
        String workspaceMode = real ? "REAL_REPOSITORY" : (lastRound != null && lastRound.multiFileBundle())
                ? "ISOLATED_MULTI_FILE_CODEGEN"
                : "ISOLATED_EPHEMERAL_GIT_BRANCH";
        String prSummary = "Branch `" + session.branchName() + "` @ commit `"
                + (lastRound != null ? lastRound.commitSha() : "none") + "` (" + roundsExecuted + "/" + maxRounds
                + " rounds, mode=" + workspaceMode + "). Ready for independent human decision; never auto-merged.";
        String testExecutionNote = gitWorker.isRemoteTestRunnerConfigured()
                ? "generated tests executed in isolated credential-free, network-internal runner"
                : "generated tests disabled unless opted in; temporary directory is not an OS sandbox";
        String limitations = (real ? "Actual pinned source and exact candidate Git objects; " : "Synthetic baseline, not the target repository checkout; ") + testExecutionNote + "; "
                + "short-lived worker grants revoked after run; "
                + "no direct push to main or autonomous merge. Independent human approval remains mandatory; "
                + "actual human benefit must be measured via NextResult.";

        PipelineRunRecord record = new PipelineRunRecord(
                runId,
                taskId,
                spec.projectId(),
                triggeredBy.actorId(),
                producerId,
                reviewerId,
                workspaceMode,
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
                lastRound != null ? lastRound.generatedFilesJson() : null,
                startedAt,
                clock.instant()
        );
        pipelineRunRepository.save(record);
        delivery.finishCandidate(taskId);
        return record;
    }

    public List<PipelineRunRecord> listRunsForTask(String taskId) {
        return pipelineRunRepository.findByTaskId(taskId);
    }

    public byte[] exportRunBundleZip(String taskId, String runId) {
        PipelineRunRecord run = pipelineRunRepository.findByTaskIdAndRunId(taskId, runId)
                .orElseThrow(() -> new DomainRuleException(
                        ErrorCode.VALIDATION_ERROR,
                        "Pipeline run not found: " + runId + " for task " + taskId
                ));
        byte[] zip = gitWorker.buildZipArchive(run.generatedFilesJson());
        if (zip.length == 0) {
            throw new DomainRuleException(
                    ErrorCode.VALIDATION_ERROR,
                    "No downloadable generated files persisted for run: " + runId
            );
        }
        return zip;
    }

    public java.util.Map<String, Object> publishApprovedRunToGitHub(
            ActorPrincipal triggeredBy,
            String taskId,
            String requestedRunId,
            String targetSubdir
    ) {
        if (triggeredBy == null || !triggeredBy.isHuman()) {
            throw new DomainRuleException(
                    ErrorCode.AI_DECISION_FORBIDDEN,
                    "Only an authenticated human operator may publish an approved branch to GitHub"
            );
        }
        FactoryTask task = workflowService.inspectTask(taskId).task();
        TaskSpec spec = task.getSpec();
        if (task.getState() != WorkflowState.HUMAN_APPROVED && task.getState() != WorkflowState.DELIVERED) {
            throw new DomainRuleException(
                    ErrorCode.INVALID_STATE_TRANSITION,
                    "GitHub publication requires prior HUMAN_APPROVED state (current state: " + task.getState() + ")"
            );
        }
        List<PipelineRunRecord> runs = pipelineRunRepository.findByTaskId(taskId);
        PipelineRunRecord run = (requestedRunId != null && !requestedRunId.isBlank())
                ? runs.stream().filter(r -> requestedRunId.equals(r.runId())).findFirst().orElse(null)
                : runs.stream().filter(r -> "READY_FOR_HUMAN_APPROVAL".equals(r.status())).findFirst()
                        .orElse(runs.isEmpty() ? null : runs.get(0));
        if (run == null || run.generatedFilesJson() == null || run.generatedFilesJson().isBlank()) {
            throw new DomainRuleException(
                    ErrorCode.VALIDATION_ERROR,
                    "No verified pipeline run artifacts found to publish for task " + taskId
            );
        }
        if (!"READY_FOR_HUMAN_APPROVAL".equals(run.status()) || !java.util.Objects.equals(task.getCurrentRevisionId(),run.finalRevisionId()))
            throw new DomainRuleException(ErrorCode.STALE_REVISION,"Publication must use the approved current revision");
        delivery.release(taskId,run.finalRevisionId());
        if(delivery.managed(taskId)) throw new DomainRuleException(ErrorCode.INVALID_STATE_TRANSITION,
            "Use /delivery/publish for revision-bound real publication and release checkpoints");
        String safeTaskSegment = taskId.replaceAll("[^a-zA-Z0-9._-]", "-");
        workflowService.authorizePipelineOperator(triggeredBy, spec);
        String effectiveSubdir = (targetSubdir == null || targetSubdir.isBlank())
                ? NextCodeTarget.applicationName(spec)
                : NextCodeTarget.validate(targetSubdir.trim());
        String prBody = "## NextDeveloper Governed Proposal\n"
                + "- **Task ID:** `" + spec.taskId() + "`\n"
                + "- **Role:** `" + spec.requiredRole() + "`\n"
                + "- **Producer:** `" + run.producerProviderId() + "` | **Reviewer:** `" + run.reviewerProviderId() + "`\n"
                + "- **Approved By Human:** `" + triggeredBy.actorId() + "`\n"
                + "- **Isolated Commit:** `" + run.finalCommitSha() + "` (`" + run.roundsExecuted() + "/" + run.maxRounds() + "` rounds)\n"
                + "- **Automated Tests:** `" + run.testCommand() + "` (PASSED)\n"
                + "- **Security Scan:** `0` findings (pre-push exact-commit repository_guard.py verified)\n"
                + "- **Benefit Hypothesis (Unverified until NextResult):** " + spec.benefitHypothesis() + "\n";

        java.util.Map<String, Object> result = gitHubWorkspaceClient.publishApprovedBranch(
                NextCodeTarget.REPOSITORY,
                run.branchName(),
                "feat(" + safeTaskSegment + "): human-approved NextDeveloper proposal (" + run.runId() + ")",
                run.prProposalTitle(),
                prBody,
                run.generatedFilesJson(),
                effectiveSubdir
        );
        outboxRepository.enqueueIfAbsent(
                "evt-gh-pub-" + run.runId() + "-" + UUID.randomUUID().toString().substring(0, 8),
                taskId,
                spec.projectId(),
                "GITHUB_BRANCH_PUBLISHED",
                result,
                clock.instant()
        );
        return result;
    }

    private String deliveryContext(String taskId) {
        StringBuilder text=new StringBuilder();
        for(Role role:DeliveryGate.ROLES.subList(0,6))
            text.append(role).append(": ").append(delivery.approved(taskId,role).get("content")).append("\n");
        return text.toString();
    }

    private String buildProducerPrompt(
            TaskSpec spec,
            String previousFeedback,
            boolean requestMultiFileJson,
            GitHubWorkspaceClient.RepoSnapshot repoSnapshot
    ) {
        if (!requestMultiFileJson) {
            return "Task: " + spec.title() + "\nNeed: " + spec.naturalLanguageNeed()
                    + "\nAcceptance: " + spec.acceptanceCriteria()
                    + (previousFeedback.isBlank() ? "" : "\nPrevious check failure to fix:\n" + previousFeedback);
        }
        StringBuilder repoContext = new StringBuilder();
        if (repoSnapshot != null) {
            repoContext.append("\nLIVE TARGET GITHUB REPOSITORY CONTEXT (read-only snapshot @ ")
                    .append(repoSnapshot.headSha()).append("):\n");
            if (!repoSnapshot.fileTree().isEmpty()) {
                repoContext.append("Existing files (excerpt): ")
                        .append(String.join(", ", repoSnapshot.fileTree().stream().limit(25).toList()))
                        .append("\n");
            }
            if (!repoSnapshot.readmeExcerpt().isBlank()) {
                repoContext.append("README excerpt:\n")
                        .append(trim(repoSnapshot.readmeExcerpt(), 800))
                        .append("\n");
            }
        }
        return "Generate a complete, self-contained, runnable software project for the following task.\n"
                + "Task title: " + spec.title() + "\n"
                + "Target repository: " + spec.repositoryRef() + "\n"
                + "Role workspace: " + spec.requiredRole() + "\n"
                + "Natural language need: " + spec.naturalLanguageNeed() + "\n"
                + "Purpose: " + spec.purpose() + "\n"
                + "Acceptance criteria: " + spec.acceptanceCriteria() + "\n"
                + repoContext
                + "\nSTRICT OUTPUT CONTRACT:\n"
                + "Return ONLY a single valid JSON object (no markdown commentary outside JSON) with this exact schema:\n"
                + "{\"summary\":\"short technical summary\","
                + "\"testCommand\":\"python3 -m unittest discover -s tests -v\","
                + "\"files\":[{\"path\":\"README.md\",\"content\":\"...\"},{\"path\":\"src/...\",\"content\":\"...\"},{\"path\":\"tests/test_....py\",\"content\":\"...\"}]}\n"
                + "ENGINEERING RULES:\n"
                + "- Use Python 3 standard library ONLY (zero pip installs / zero external network dependencies).\n"
                + "- Include clean, modular source code under src/ (and optional static HTML/CSS/JS served by Python http.server if a web UI fits the need).\n"
                + "- Include comprehensive, real unit tests under tests/test_*.py that pass with `python3 -m unittest discover -s tests -v` (PYTHONPATH is repo root).\n"
                + "- Include README.md with exact local run & test commands.\n"
                + "- Use safe relative file paths only; never include secrets, .env files, or private keys.\n"
                + (previousFeedback.isBlank() ? "" : "\nPREVIOUS ROUND CHECK FAILURE TO FIX:\n" + previousFeedback);
    }

    private ActorPrincipal ensureWorkerIdentity(String actorId, String displayName, ActorType type, Instant now) {
        Integer count = jdbc.sql("SELECT COUNT(*) FROM actors WHERE actor_id = :id")
                .param("id", actorId).query(Integer.class).single();
        if (count == null || count == 0) {
            try { jdbc.sql("""
                    INSERT INTO actors (actor_id, display_name, actor_type, token_hash, active, created_at)
                    VALUES (:id, :name, :type, :hash, FALSE, :createdAt)
                    """)
                    .param("id", actorId)
                    .param("name", displayName)
                    .param("type", type.name())
                    .param("hash", ActorAuthenticationService.hashToken(UUID.randomUUID().toString()))
                    .param("createdAt", Timestamp.from(now))
                    .update(); } catch (org.springframework.dao.DuplicateKeyException concurrentIdentity) { /* Another job created this non-login identity. */ }
        }
        jdbc.sql("UPDATE actors SET active = FALSE WHERE actor_id = :id").param("id", actorId).update();
        return new ActorPrincipal(actorId, displayName, type);
    }

    private String trim(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.length() <= max ? text : text.substring(0, max) + "...";
    }
}
