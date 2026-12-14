package org.hcc.nextdeveloper.service.application;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.core.type.TypeReference;
import java.time.*;
import java.sql.Timestamp;
import java.util.*;
import org.hcc.nextdeveloper.core.model.*;
import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.hcc.nextdeveloper.core.exception.DomainRuleException.ErrorCode;
import org.hcc.nextdeveloper.service.persistence.*;
import org.hcc.nextdeveloper.service.contracts.DeliveryBridgeClient;
import org.hcc.nextdeveloper.service.worker.IsolatedGitWorkspaceWorker;
import org.hcc.nextdeveloper.service.security.ActorAuthenticationService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** Durable stage checkpoints; each advance stops at the next independent human decision. */
@Service
public class DeliveryWorkflowService {
    private final FactoryWorkflowService workflow;
    private final ModuleReportService reports;
    private final FactoryPipelineOrchestrator pipeline;
    private final DeliveryGate gate;
    private final DeliveryBridgeClient bridge;
    private final IsolatedGitWorkspaceWorker worker;
    private final GrantJdbcRepository grants;
    private final JdbcClient jdbc;
    private final ObjectMapper mapper;
    private final boolean enabled;
    private final DeliveryCheckpoint checkpoint;
    public DeliveryWorkflowService(FactoryWorkflowService workflow,ModuleReportService reports,
            FactoryPipelineOrchestrator pipeline,DeliveryGate gate,DeliveryBridgeClient bridge,
            IsolatedGitWorkspaceWorker worker,GrantJdbcRepository grants,JdbcClient jdbc,ObjectMapper mapper,
            @Value("${nextdeveloper.delivery.enabled:false}") boolean enabled,DeliveryCheckpoint checkpoint) {
        this.workflow=workflow;this.reports=reports;this.pipeline=pipeline;this.gate=gate;
        this.bridge=bridge;this.worker=worker;this.grants=grants;this.jdbc=jdbc;this.mapper=mapper;this.enabled=enabled;this.checkpoint=checkpoint;
    }
    private FactoryTask operator(ActorPrincipal actor,String taskId) {
        if(!actor.isHuman()) throw new DomainRuleException(ErrorCode.AI_DECISION_FORBIDDEN,"Human operator required");
        var task=workflow.inspectTask(taskId).task();
        workflow.authorizePipelineOperator(actor,task.getSpec());
        return task;
    }
    public Map<String,Object> initialize(ActorPrincipal actor,String taskId,String profile) {
        return initialize(actor,taskId,profile,"AI");
    }
    public Map<String,Object> initialize(ActorPrincipal actor,String taskId,String profile,String mode) {
        var task=operator(actor,taskId);
        if(!enabled) throw new DomainRuleException(ErrorCode.CAPABILITY_UNSUPPORTED,"Enable configured real delivery before initialization");
        if(gate.managed(taskId)) {
            var configured=jdbc.sql("SELECT profile FROM delivery_tasks WHERE task_id=:task").param("task",taskId).query(String.class).single();
            if(!"CODE_ONLY".equals(configured))return status(actor,taskId);
            if(task.getState()==WorkflowState.HUMAN_APPROVED || task.getState().isTerminal())
                throw new DomainRuleException(ErrorCode.INVALID_STATE_TRANSITION,"Cannot change an approved release environment");
            var descriptor=bridge.call("profile",Map.of("repositoryRef",task.getSpec().repositoryRef(),"profile",profile));
            if(!(descriptor.get("profileDigest") instanceof String digest) || !digest.matches("[0-9a-f]{64}"))
                throw new DomainRuleException(ErrorCode.VALIDATION_ERROR,"Invalid release profile");
            claim(taskId,"CONFIGURE");
            try {jdbc.sql("UPDATE delivery_tasks SET profile=:profile,profile_digest=:digest,environment_name=:environment WHERE task_id=:task AND profile='CODE_ONLY'")
                .param("profile",profile).param("digest",descriptor.get("profileDigest")).param("environment",descriptor.get("environment")).param("task",taskId).update();}
            finally{unlock(taskId);}
            return status(actor,taskId);
        }
        if(task.getState()!=WorkflowState.SCOPED || profile==null || !profile.matches("[A-Za-z0-9_-]{1,100}")
                || !task.getSpec().sourceRevision().matches("[0-9a-f]{40}"))
            throw new DomainRuleException(ErrorCode.INVALID_STATE_TRANSITION,"Initialize a scoped exact-revision task with an operator profile");
        if(!Set.of("AI","HUMAN","HYBRID").contains(mode)) throw new DomainRuleException(ErrorCode.VALIDATION_ERROR,"Select AI, HUMAN or HYBRID development");
        var descriptor=bridge.call("profile",Map.of("repositoryRef",task.getSpec().repositoryRef(),"profile",profile));
        if(!(descriptor.get("profileDigest") instanceof String digest) || !digest.matches("[0-9a-f]{64}"))
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR,"Invalid release profile descriptor");
        // Test the actual source connection before switching this task into mandatory delivery gates.
        readSource(task.getSpec());
        jdbc.sql("INSERT INTO delivery_tasks(task_id,profile,source_revision,updated_at,development_mode,initialized_by,profile_digest,environment_name) VALUES (:task,:profile,:source,:at,:mode,:actor,:digest,:environment)")
            .param("task",taskId).param("profile",profile).param("source",task.getSpec().sourceRevision()).param("mode",mode).param("actor",actor.actorId()).param("digest",descriptor.get("profileDigest")).param("environment",descriptor.get("environment"))
            .param("at",Timestamp.from(Instant.now())).update();
        return status(actor,taskId);
    }
    public Map<String,Object> status(ActorPrincipal actor,String taskId) {
        workflow.authorizeTaskRead(actor,taskId);
        if(!gate.managed(taskId)) return Map.of("managed",false,"enabled",enabled);
        var state=jdbc.sql("SELECT * FROM delivery_tasks WHERE task_id=:task").param("task",taskId).query().singleRow();
        var result=new LinkedHashMap<String,Object>(state);
        result.put("managed",true); result.put("enabled",enabled);
        var task=workflow.inspectTask(taskId).task();
        boolean localNextCode = NextCodeTarget.REPOSITORY.equalsIgnoreCase(canonicalRepository(task.getSpec().repositoryRef()))
            && !gate.workspacePath(taskId).isBlank();
        result.put("nextCodeLocalSave",localNextCode);
        result.put("canSaveNextCode",enabled && localNextCode && canOperateDelivery(actor,task));
        for(Role role:DeliveryGate.ROLES) {
            try { gate.approved(taskId,role); }
            catch(DomainRuleException e) { result.put("nextRole",role.name());return result; }
        }
        result.put("nextRole","HUMAN_APPROVER");return result;
    }
    private boolean canOperateDelivery(ActorPrincipal actor,FactoryTask task) {
        if(!actor.isHuman()) return false;
        try {
            workflow.authorizePipelineOperator(actor,task.getSpec());
            return true;
        } catch(DomainRuleException denied) {
            return false;
        }
    }
    private void claim(String task,String operation) {
        if(!gate.managed(task)) throw new DomainRuleException(ErrorCode.INVALID_STATE_TRANSITION,"Initialize real delivery first");
        checkpoint.claim(task,operation);
    }
    private void unlock(String task) {
        jdbc.sql("UPDATE delivery_tasks SET busy=FALSE,busy_operation=NULL,busy_owner=NULL,updated_at=:at WHERE task_id=:task")
            .param("at",Timestamp.from(Instant.now())).param("task",task).update();
    }
    public Map<String,Object> advance(ActorPrincipal actor,String taskId,String producer,String reviewer,int rounds) {
        var task=operator(actor,taskId);
        if(task.getState()==WorkflowState.BLOCKED || task.getState().isTerminal() || task.getState()==WorkflowState.HUMAN_APPROVED)
            throw new DomainRuleException(ErrorCode.INVALID_STATE_TRANSITION,"Task is stopped or already approved");
        claim(taskId,"ADVANCE");
        try {
            for(Role role:DeliveryGate.ROLES) {
                JobExecutionGuard.check();
                if(role==Role.DEVOPS) { gate.context(taskId,role);verify(actor,taskId); }
                try { gate.approved(taskId,role);continue; } catch(DomainRuleException ignored) { }
                if(role==Role.DEVELOPER) {
                    var candidate=gate.candidate(taskId);
                    if(candidate==null || task.getState()==WorkflowState.CHANGES_REQUESTED || !Objects.equals(task.getCurrentRevisionId(),candidate.finalRevisionId())
                            || !"READY_FOR_HUMAN_APPROVAL".equals(candidate.status()))
                    {
                        var queued=jdbc.sql("SELECT * FROM delivery_human_proposals WHERE task_id=:task AND consumed=FALSE AND planning_context=:context ORDER BY created_at DESC")
                            .param("task",taskId).param("context",gate.planningKey(taskId)).query().listOfRows();
                        String mode=jdbc.sql("SELECT development_mode FROM delivery_tasks WHERE task_id=:task").param("task",taskId).query(String.class).single();
                        if(!queued.isEmpty() && !"AI".equals(mode)) {
                            var proposal=queued.getFirst();
                            var author=new ActorPrincipal((String)proposal.get("author_id"),(String)proposal.get("author_id"),ActorType.HUMAN);
                            reports.authorizeHumanCode(author,taskId); // Revoked permissions cannot be revived by a queued upload.
                            for(var queuedProposal:queued)
                                jdbc.sql("UPDATE delivery_human_proposals SET consumed=TRUE WHERE proposal_id=:id")
                                    .param("id",queuedProposal.get("proposal_id")).update();
                            pipeline.runHumanPipeline(actor,taskId,author,(String)proposal.get("bundle_json"),reviewer);
                        } else if("HUMAN".equals(mode)) {
                            return Map.of("status","WAITING_DEVELOPER","role",Role.DEVELOPER);
                        } else pipeline.runAutonomousPipeline(actor,taskId,producer,reviewer,rounds,false);
                    }
                }
                String context=gate.context(taskId,role);
                var pending=jdbc.sql("""
                    SELECT r.report_id,d.report_id AS decision_id FROM module_reports r LEFT JOIN module_report_decisions d ON r.report_id=d.report_id
                    WHERE r.task_id=:task AND r.role=:role AND r.context_digest=:context
                    ORDER BY r.created_at DESC,r.report_id DESC
                    """).param("task",taskId).param("role",role.name()).param("context",context).query().listOfRows();
                if(!pending.isEmpty() && pending.getFirst().get("decision_id")==null) return Map.of("status","WAITING_HUMAN","role",role,"reportId",pending.getFirst().get("report_id"));
                String content;
                var candidate=gate.candidate(taskId);
                if(role==Role.DEVOPS) {
                    var verification=verify(actor,taskId);
                    content="# Exact candidate build and health verification\n"+json(verification);
                } else if(DeliveryGate.ROLES.indexOf(role)>=6) {
                    content="# "+role+" evidence proposal — independent human review required\n"
                        +"Candidate: "+candidate.finalCommitSha()+"\nRevision: "+candidate.finalRevisionId()
                        +"\nTest command: "+candidate.testCommand()+"\nTest result:\n"+candidate.testOutput()
                        +"\nSecurity snapshot:\n"+candidate.securityScanJson()+"\nAdvisory independent AI notes:\n"+candidate.independentReviewNotes()
                        +"\nAutomated execution is not independent acceptance or verified human benefit. Review against approved requirements.";
                } else {
                    content=null;
                }
                var specialist=worker(role,task.getSpec(),actor);
                String grant="delivery-grant-"+UUID.randomUUID();
                var now=Instant.now();
                grants.save(new PermissionGrant(grant,specialist.actorId(),task.getSpec().projectId(),role,
                    Set.of(ActionType.EXECUTE_AI,ActionType.SUBMIT_REVISION),Set.of(task.getSpec().dataClassification()),
                    null,now,now.plusSeconds(1800),false,actor.actorId()));
                try {
                    if(content==null) {
                        StringBuilder prompt=new StringBuilder("Prepare the "+role+" specialist report. Evidence only; mark unverified claims, open-source and human benefit unknowns. Never claim approval or execute actions.\n");
                        prompt.append("Need: ").append(task.getSpec().naturalLanguageNeed()).append("\nAcceptance: ").append(task.getSpec().acceptanceCriteria());
                        for(Role previous:DeliveryGate.ROLES.subList(0,DeliveryGate.ROLES.indexOf(role)))
                            prompt.append("\nApproved ").append(previous).append(": ").append(gate.approved(taskId,previous).get("content"));
                        prompt.append("\nPinned real source:\n").append(readSource(task.getSpec()));
                        var draft=reports.assist(specialist,taskId,role,producer,prompt.toString());
                        content="# "+role+" — AI proposal\nProvider: "+draft.providerId()+"\nModel: "+draft.modelVersion()
                            +"\nAI request: "+draft.requestId()+"\n"+draft.proposedArtifactSummary()+"\nLimitations: "+draft.limitations();
                    }
                    JobExecutionGuard.check();
                    String report=reports.submit(specialist,taskId,role,content);
                    return Map.of("status","WAITING_HUMAN","role",role,"reportId",report);
                } finally { grants.revoke(grant); }
            }
            return Map.of("status","WAITING_FINAL_HUMAN_APPROVAL","revisionId",gate.candidate(taskId).finalRevisionId());
        } finally { unlock(taskId); }
    }
    public Map<String,Object> submitHumanCode(ActorPrincipal actor,String task,String bundle) {
        reports.authorizeHumanCode(actor,task);
        if(!gate.managed(task)) throw new DomainRuleException(ErrorCode.INVALID_STATE_TRANSITION,"Initialize real delivery first");
        gate.planning(task);
        if("AI".equals(gate.developmentMode(task))) throw new DomainRuleException(ErrorCode.INVALID_STATE_TRANSITION,"Human code intake requires HUMAN or HYBRID mode");
        var current=workflow.inspectTask(task).task();
        if(!Set.of(WorkflowState.SCOPED,WorkflowState.ASSIGNED,WorkflowState.IN_PROGRESS,WorkflowState.CHANGES_REQUESTED).contains(current.getState()))
            throw new DomainRuleException(ErrorCode.INVALID_STATE_TRANSITION,"An open managed delivery with approved planning is required");
        org.hcc.nextdeveloper.service.worker.GeneratedProjectBundle.tryParse(mapper,bundle)
            .orElseThrow(()->new DomainRuleException(ErrorCode.VALIDATION_ERROR,"Provide a valid changed-file bundle with executable tests"));
        String id="human-proposal-"+UUID.randomUUID();
        jdbc.sql("INSERT INTO delivery_human_proposals(proposal_id,task_id,author_id,bundle_json,created_at,planning_context) VALUES (:id,:task,:author,:bundle,:at,:context)")
            .param("id",id).param("task",task).param("author",actor.actorId()).param("bundle",bundle)
            .param("at",Timestamp.from(Instant.now())).param("context",gate.planningKey(task)).update();
        return Map.of("proposalId",id,"status","QUEUED_FOR_INDEPENDENT_EXECUTION");
    }
    private ActorPrincipal worker(Role role,TaskSpec spec,ActorPrincipal operator) {
        String id="nd-delivery-"+role.name().toLowerCase(Locale.ROOT);
        // Non-login identities; synthetic tokens are never issued for these accounts.
        if(jdbc.sql("SELECT COUNT(*) FROM actors WHERE actor_id=:id").param("id",id).query(Integer.class).single()==0)
            try { jdbc.sql("INSERT INTO actors(actor_id,display_name,actor_type,token_hash,active,created_at) VALUES (:id,:name,'AI_WORKLOAD',:hash,FALSE,:at)")
                .param("id",id).param("name","Delivery "+role).param("hash",ActorAuthenticationService.hashToken(UUID.randomUUID().toString()))
                .param("at",Timestamp.from(Instant.now())).update(); }
            catch (org.springframework.dao.DuplicateKeyException concurrentIdentity) { /* Identity already created by another job. */ }
        return new ActorPrincipal(id,"Delivery "+role,ActorType.AI_WORKLOAD);
    }
    private String readSource(TaskSpec spec) {
        var payload=bridge.call("source",gate.sourceRequest(spec));
        var session=worker.openProductWorkspace(spec,"inspect-"+UUID.randomUUID().toString().substring(0,8),payload);
        try { return worker.sourceContext(session); } finally { worker.cleanupQuietly(session); }
    }
    private Map<String,Object> candidateBody(String task) {
        var run=gate.candidate(task);
        if(run==null || !"READY_FOR_HUMAN_APPROVAL".equals(run.status()))
            throw new DomainRuleException(ErrorCode.REQUIRED_CHECKS_INCOMPLETE,"No passed real candidate");
        var body=parse(run.generatedFilesJson());
        body.remove("files");
        body.put("repositoryRef",workflow.inspectTask(task).task().getSpec().repositoryRef());
        body.put("branchName",run.branchName());body.put("title",run.prProposalTitle());
        var state=jdbc.sql("SELECT profile,profile_digest FROM delivery_tasks WHERE task_id=:task").param("task",task).query().singleRow();
        body.put("profile",state.get("profile"));body.put("profileDigest",state.get("profile_digest")); return body;
    }
    private Map<String,Object> verify(ActorPrincipal actor,String task) {
        var run=gate.candidate(task);
        var stored=jdbc.sql("SELECT verified_run_id,verification_json FROM delivery_tasks WHERE task_id=:task").param("task",task).query().singleRow();
        if(run.runId().equals(stored.get("verified_run_id"))) return parse((String)stored.get("verification_json"));
        var body=candidateBody(task);body.put("action","verify");body.put("requestId","verify-"+run.runId());
        var result=bridge.call("release",body);
        validateReceipt(body,result);
        jdbc.sql("UPDATE delivery_tasks SET verified_run_id=:run,verification_json=:result WHERE task_id=:task")
            .param("task",task).param("run",run.runId()).param("result",json(result)).update();
        return result;
    }
    public Map<String,Object> publish(ActorPrincipal actor,String task) {
        return saveApprovedCandidate(actor,task,false);
    }
    public Map<String,Object> saveNextCode(ActorPrincipal actor,String task) {
        return saveApprovedCandidate(actor,task,true);
    }
    private Map<String,Object> saveApprovedCandidate(ActorPrincipal actor,String task,boolean nextCodeOnly) {
        var current=operator(actor,task);
        var workspace=gate.workspacePath(task);
        boolean localNextCode=NextCodeTarget.REPOSITORY.equalsIgnoreCase(canonicalRepository(current.getSpec().repositoryRef()));
        if(nextCodeOnly && (!localNextCode || workspace.isBlank()))
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR,"Select a project bound to an institution NextCode application");
        requireApproved(current);gate.release(task,current.getCurrentRevisionId());
        claim(task,"PUBLISH");
        try {
            current=operator(actor,task);requireApproved(current);gate.release(task,current.getCurrentRevisionId());
            var body=candidateBody(task);
            if(localNextCode && (workspace.isBlank() || !Objects.equals(workspace,body.get("workspacePath"))))
                throw new DomainRuleException(ErrorCode.STALE_REVISION,"Candidate does not match the project application scope");
            var result=bridge.call(nextCodeOnly ? "save-nextcode" : "publish",body);
            if(result==null || !gate.candidate(task).finalCommitSha().equals(result.get("pushedCommitSha")))
                throw new DomainRuleException(ErrorCode.STALE_REVISION,"Published commit does not match approved candidate");
            if(localNextCode && (!"LOCAL_NEXTCODE".equals(result.get("storageBackend")) ||
                    !Boolean.TRUE.equals(result.get("githubSyncPending")) ||
                    !(result.get("nextCodeHandoff") instanceof Map<?,?> receipt) ||
                    !"AWAITING_GITHUB_APPROVAL".equals(receipt.get("status")) ||
                    !Objects.equals(workspace,receipt.get("workspacePath")) ||
                    !Objects.equals(body.get("finalCommitSha"),receipt.get("finalCommitSha"))))
                throw new DomainRuleException(ErrorCode.CHECK_UNAVAILABLE,"Institution NextCode did not attest the approved local save");
            if(!localNextCode && !githubPublicationMatches(body,result))
                throw new DomainRuleException(ErrorCode.CHECK_UNAVAILABLE,"GitHub publication receipt does not attest this exact candidate");
            jdbc.sql("UPDATE delivery_tasks SET publication_json=:result WHERE task_id=:task").param("task",task).param("result",json(result)).update();
            return result;
        } finally { unlock(task); }
    }
    public Map<String,Object> deploy(ActorPrincipal actor,String task) {
        var current=operator(actor,task); requireApproved(current);gate.release(task,current.getCurrentRevisionId());
        claim(task,"DEPLOY");
        try {
            current=operator(actor,task);requireApproved(current);gate.release(task,current.getCurrentRevisionId());
            var state=jdbc.sql("SELECT release_status,release_json,publication_json FROM delivery_tasks WHERE task_id=:task").param("task",task).query().singleRow();
            if("DEPLOYED".equals(state.get("release_status"))) return parse((String)state.get("release_json"));
            if(!"NOT_STARTED".equals(state.get("release_status")))
                throw new DomainRuleException(ErrorCode.CONFLICTING_REPLAY,"Release requires operator reconciliation; never retry an ambiguous deployment");
            var body=candidateBody(task);
            requireGithubPublication(body,state.get("publication_json"));
            String request="release-"+UUID.randomUUID();
            jdbc.sql("UPDATE delivery_tasks SET release_status='DEPLOYING',release_request_id=:request,release_actor=:actor WHERE task_id=:task")
                .param("task",task).param("request",request).param("actor",actor.actorId()).update();
            body.put("action","deploy");body.put("requestId",request);
            try {
                var result=bridge.call("release",body);
                validateReceipt(body,result);
                storeRelease(task,"DEPLOYED",result);return result;
            } catch(Exception failure) {
                // Reconcile/rollback through the same trusted profile, never an AI-generated shell command.
                body.put("action","rollback");
                try { var rollback=bridge.call("release",body);validateReceipt(body,rollback);storeRelease(task,"ROLLED_BACK",rollback); }
                catch(Exception rollbackFailure) { storeRelease(task,"NEEDS_RECONCILIATION",Map.of("status","UNKNOWN","requestId",request)); }
                throw failure;
            }
        } finally { unlock(task); }
    }
    public Map<String,Object> reconcile(ActorPrincipal actor,String task,boolean rollback) {
        var current=operator(actor,task);
        if(!gate.managed(task)) throw new DomainRuleException(ErrorCode.INVALID_STATE_TRANSITION,"No managed delivery");
        boolean interruptedCandidate=checkpoint.recover(task);
        try {
            var state=jdbc.sql("SELECT release_status,release_request_id FROM delivery_tasks WHERE task_id=:task").param("task",task).query().singleRow();
            if(Set.of("DEPLOYING","NEEDS_RECONCILIATION").contains(state.get("release_status"))) {
                var body=candidateBody(task);body.put("action",rollback?"rollback":"status");body.put("requestId",state.get("release_request_id"));
                var receipt=bridge.call("release",body);validateReceipt(body,receipt);
                String status=(String)receipt.get("status");
                if(!Set.of("DEPLOYED","ROLLED_BACK").contains(status))
                    throw new DomainRuleException(ErrorCode.CHECK_UNAVAILABLE,"Driver could not reconcile the runtime");
                storeRelease(task,status,receipt);
                return receipt;
            }
            if(interruptedCandidate && current.getState()!=WorkflowState.BLOCKED && !current.getState().isTerminal()
                    && current.getState()!=WorkflowState.HUMAN_APPROVED)
                workflow.recordHumanDecision(actor,task,"recover-"+UUID.randomUUID(),current.getCurrentRevisionId(),
                    DecisionType.REQUEST_CHANGES,"Human requested recovery of interrupted candidate execution","Prior process lease was abandoned; no release authorization inferred");
            return Map.of("status","CHECKPOINT_RECOVERED","candidateInterrupted",interruptedCandidate);
        } finally {unlock(task);}
    }
    private void requireGithubPublication(Map<String,Object> candidate,Object stored) {
        Map<String,Object> receipt=null;
        if(stored instanceof String value) {
            try { receipt=parse(value); }
            catch(IllegalStateException invalidReceipt) { /* Fail closed without including the receipt in errors. */ }
        }
        if(!githubPublicationMatches(candidate,receipt))
            throw new DomainRuleException(ErrorCode.REQUIRED_CHECKS_INCOMPLETE,
                "Verified GitHub publication of the exact candidate is required; a local save is insufficient");
    }
    private static boolean githubPublicationMatches(Map<String,Object> candidate,Map<String,Object> receipt) {
        if(receipt==null || !"GITHUB".equals(receipt.get("storageBackend"))
                || !Boolean.FALSE.equals(receipt.get("githubSyncPending")) || receipt.containsKey("nextCodeHandoff"))
            return false;
        return candidate.get("repositoryRef") instanceof String repository && !canonicalRepository(repository).isBlank()
            && canonicalRepository(repository).equals(receipt.get("repositoryRef"))
            && matches(candidate,"baseCommitSha",receipt,"baseCommitSha")
            && matches(candidate,"finalCommitSha",receipt,"pushedCommitSha")
            && matches(candidate,"branchName",receipt,"branchName");
    }
    // Match the broker's accepted repository spelling without changing the selected target.
    private static String canonicalRepository(String value) {
        String cleaned=value.trim();
        if(cleaned.endsWith(".git"))cleaned=cleaned.substring(0,cleaned.length()-4);
        return cleaned.replaceAll("^/+|/+$","");
    }
    private static boolean matches(Map<String,Object> candidate,String expected,Map<String,Object> receipt,String actual) {
        return candidate.get(expected) instanceof String value && !value.isBlank() && value.equals(receipt.get(actual));
    }

    private void validateReceipt(Map<String,Object> request,Map<String,Object> result) {
        if(!Boolean.TRUE.equals(result.get("passed")) || !Objects.equals(request.get("finalCommitSha"),result.get("commitSha"))
            || !Objects.equals(request.get("requestId"),result.get("requestId")) || !Objects.equals(request.get("action"),result.get("action")))
            throw new DomainRuleException(ErrorCode.STALE_REVISION,"Driver receipt does not attest this exact request and commit");
        String expected=switch((String)request.get("action")) { case "verify"->"VERIFIED";case "deploy"->"DEPLOYED";case "rollback"->"ROLLED_BACK";default->"";};
        if(!expected.isEmpty() && !expected.equals(result.get("status")))
            throw new DomainRuleException(ErrorCode.CHECK_UNAVAILABLE,"Driver did not confirm the requested runtime status");
    }
    private void storeRelease(String task,String status,Map<String,Object> result) {
        jdbc.sql("UPDATE delivery_tasks SET release_status=:status,release_json=:result WHERE task_id=:task")
            .param("task",task).param("status",status).param("result",json(result)).update();
    }
    private void requireApproved(FactoryTask task) {
        if(task.getState()!=WorkflowState.HUMAN_APPROVED && task.getState()!=WorkflowState.DELIVERED)
            throw new DomainRuleException(ErrorCode.INVALID_STATE_TRANSITION,"Independent final human approval is required");
    }
    private String json(Object value) { try{return mapper.writeValueAsString(value);}catch(Exception e){throw new IllegalStateException(e);} }
    private Map<String,Object> parse(String value) { try{return mapper.readValue(value,new TypeReference<>(){});}catch(Exception e){throw new IllegalStateException(e);} }
}
