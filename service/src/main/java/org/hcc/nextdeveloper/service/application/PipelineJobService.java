package org.hcc.nextdeveloper.service.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.hcc.nextdeveloper.core.engine.DigestUtils;
import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.hcc.nextdeveloper.core.exception.DomainRuleException.ErrorCode;
import org.hcc.nextdeveloper.core.model.*;
import org.hcc.nextdeveloper.service.persistence.*;
import org.hcc.nextdeveloper.service.provider.AiProviderRouter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.hcc.nextdeveloper.service.security.ActorAuthenticationService;
import org.springframework.transaction.support.TransactionTemplate;

/** Durable HTTP-independent execution. Captures scoped delegation, never a user's bearer token. */
@Service
public class PipelineJobService {
    private final JdbcClient db;
    private final TaskJdbcRepository tasks;
    private final GrantJdbcRepository grants;
    private final FactoryWorkflowService workflow;
    private final FactoryPipelineOrchestrator pipeline;
    private final DeliveryWorkflowService delivery;
    private final DeliveryGate gate;
    private final AiProviderRouter providers;
    private final TransactionTemplate tx;
    private final ObjectMapper json;
    private final Clock clock;
    private final boolean enabled;
    private final ProjectIntakeService projects;
    private final ActorAuthenticationService auth;
    // Session credentials are process-local, never persisted or logged. Lost sessions require reauthorization.
    private record JobSession(Authentication authentication,String authorization,Instant expiry) {
        @Override public String toString(){return "JobSession[redacted]";}
    }
    private final ConcurrentMap<String,JobSession> sessions=new ConcurrentHashMap<>();
    private static final long LEASE_SECONDS=90;
    private final ExecutorService executor=Executors.newFixedThreadPool(2);
    private final Semaphore slots=new Semaphore(2);
    public PipelineJobService(JdbcClient db,TaskJdbcRepository tasks,GrantJdbcRepository grants,
            FactoryWorkflowService workflow,FactoryPipelineOrchestrator pipeline,DeliveryWorkflowService delivery,
            DeliveryGate gate,AiProviderRouter providers,TransactionTemplate tx,ObjectMapper json,Clock clock,ProjectIntakeService projects,ActorAuthenticationService auth,
            @Value("${nextdeveloper.jobs.enabled:true}")boolean enabled) {
        this.db=db;this.tasks=tasks;this.grants=grants;this.workflow=workflow;this.pipeline=pipeline;
        this.delivery=delivery;this.gate=gate;this.providers=providers;this.tx=tx;this.json=json;this.clock=clock;this.enabled=enabled;this.projects=projects;this.auth=auth;
    }
    public Map<String,Object> enqueue(ActorPrincipal actor,String taskId,String requestKey,String operation,
            String producer,String reviewer,int rounds,Instant sessionExpiry) {
        return enqueue(actor,taskId,requestKey,operation,producer,reviewer,rounds,sessionExpiry,null);
    }
    public Map<String,Object> enqueue(ActorPrincipal actor,String taskId,String requestKey,String operation,
            String producer,String reviewer,int rounds,Instant sessionExpiry,String authorization) {
        if(!actor.isHuman())throw rule(ErrorCode.AI_DECISION_FORBIDDEN,"A human must authorize a factory job");
        UUID.fromString(requestKey);
        if(!Set.of("PIPELINE","DELIVERY_ADVANCE").contains(operation))throw rule(ErrorCode.VALIDATION_ERROR,"Unknown factory operation");
        var task=workflow.inspectTask(taskId).task();workflow.authorizePipelineOperator(actor,task.getSpec());
        if(task.getState()==WorkflowState.PROPOSED || task.getState()==WorkflowState.BLOCKED || task.getState()==WorkflowState.HUMAN_APPROVED || task.getState().isTerminal())
            throw rule(ErrorCode.INVALID_STATE_TRANSITION,"Approve the scope, or request changes on a stopped task, before starting work");
        String fingerprint=DigestUtils.sha256Hex(operation,producer,reviewer,Integer.toString(rounds));
        var old=db.sql("SELECT * FROM factory_jobs WHERE task_id=:task AND request_key=:key").param("task",taskId).param("key",requestKey).query().listOfRows();
        if(!old.isEmpty()) {
            if(!fingerprint.equals(old.getFirst().get("request_digest")))throw rule(ErrorCode.CONFLICTING_REPLAY,"Idempotency key belongs to another request");
            return view(old.getFirst());
        }
        // Fail before changing a task to IN_PROGRESS when a selected route cannot run.
        if(producer!=null && !producer.isBlank())providers.requireAvailable(producer,task.getSpec().dataClassification());
        else if(!gate.managed(taskId) || !"HUMAN".equals(gate.developmentMode(taskId)))
            throw rule(ErrorCode.CAPABILITY_UNSUPPORTED,"Select an enabled producer route");
        if(!"human-review".equals(reviewer))providers.requireAvailable(reviewer,task.getSpec().dataClassification());
        if(Objects.equals(producer,reviewer))throw rule(ErrorCode.VALIDATION_ERROR,"Producer and independent reviewer must differ");
        Instant now=clock.instant();Instant expiry=now.plusSeconds(Math.min(1800,task.getSpec().timeLimitMinutes()*60L));
        if(sessionExpiry!=null && sessionExpiry.isBefore(expiry))expiry=sessionExpiry;
        if(!expiry.isAfter(now))throw rule(ErrorCode.EXPIRED_GRANT,"The authorization expired; sign in again");
        Instant grantExpiry=expiry;
        var session=new JobSession(SecurityContextHolder.getContext().getAuthentication(),authorization,expiry);
        var createdId=new java.util.concurrent.atomic.AtomicReference<String>();
        var result=tx.execute(status->{
            tasks.lockForMutation(taskId);
            var latest=workflow.inspectTask(taskId).task();
            workflow.authorizePipelineOperator(actor,latest.getSpec());
            if(!Objects.equals(task.getCurrentRevisionId(),latest.getCurrentRevisionId()) || task.getState()!=latest.getState())
                throw rule(ErrorCode.STALE_REVISION,"Task changed during enqueue; inspect current state");
            var replay=db.sql("SELECT * FROM factory_jobs WHERE task_id=:task AND request_key=:key")
                .param("task",taskId).param("key",requestKey).query().listOfRows();
            if(!replay.isEmpty()) {
                if(!fingerprint.equals(replay.getFirst().get("request_digest")))throw rule(ErrorCode.CONFLICTING_REPLAY,"Idempotency key belongs to another request");
                return view(replay.getFirst());
            }
            int active=db.sql("SELECT COUNT(*) FROM factory_jobs WHERE task_id=:task AND state IN ('QUEUED','RUNNING')")
                .param("task",taskId).query(Integer.class).single();
            if(active>0)throw rule(ErrorCode.CONFLICTING_REPLAY,"This task already has a queued/running job; inspect its status");
            String id="job-"+UUID.randomUUID();String grant="delegation-"+id;
            grants.save(new PermissionGrant(grant,actor.actorId(),task.getSpec().projectId(),Role.ORCHESTRATOR,
                Set.of(ActionType.READ_TASK),Set.of(task.getSpec().dataClassification()),
                id,now,grantExpiry,false,actor.actorId()));
            db.sql("""
                INSERT INTO factory_jobs(job_id,task_id,request_key,request_digest,operation,state,actor_id,actor_name,
                producer,reviewer,max_rounds,grant_id,created_at,updated_at,owner_id,lease_expires_at,task_revision,task_state)
                VALUES (:id,:task,:key,:digest,:operation,'QUEUED',:actor,:name,:producer,:reviewer,:rounds,:grant,:now,:now,:owner,:lease,:revision,:taskState)
                """).param("id",id).param("task",taskId).param("key",requestKey).param("digest",fingerprint)
                .param("operation",operation).param("actor",actor.actorId()).param("name",actor.displayName())
                .param("producer",producer).param("reviewer",reviewer).param("rounds",Math.max(1,Math.min(rounds,3)))
                .param("grant",grant).param("now",Timestamp.from(now)).param("owner",DeliveryLease.OWNER)
                .param("lease",Timestamp.from(now.plusSeconds(LEASE_SECONDS))).param("revision",latest.getCurrentRevisionId())
                .param("taskState",latest.getState().name()).update();
            createdId.set(id);
            return inspect(actor,taskId,id);
        });
        if(createdId.get()!=null)sessions.put(createdId.get(),session);
        return result;
    }
    @Scheduled(fixedDelay=1000,initialDelay=2000)
    public void dispatch() {
        if(!enabled || !slots.tryAcquire())return;
        var queued=db.sql("SELECT job_id FROM factory_jobs WHERE state='QUEUED' AND owner_id=:owner ORDER BY created_at LIMIT 20").param("owner",DeliveryLease.OWNER).query(String.class).list().stream().filter(sessions::containsKey).limit(1).toList();
        if(queued.isEmpty()){slots.release();return;}
        try{executor.submit(()->{try{execute(queued.getFirst());}finally{slots.release();}});}
        catch(RejectedExecutionException stopped){slots.release();}
    }
    public void execute(String id) {
        if(db.sql("UPDATE factory_jobs SET state='RUNNING',updated_at=:now WHERE job_id=:id AND state='QUEUED' AND owner_id=:owner AND lease_expires_at>:now")
                .param("owner",DeliveryLease.OWNER).param("now",Timestamp.from(clock.instant())).param("id",id).update()!=1)return;
        var previousContext=SecurityContextHolder.getContext();
        var job=db.sql("SELECT * FROM factory_jobs WHERE job_id=:id").param("id",id).query().singleRow();
        String grantId=(String)job.get("grant_id");String task=(String)job.get("task_id");
        var actor=new ActorPrincipal((String)job.get("actor_id"),(String)job.get("actor_name"),ActorType.HUMAN);
        try {
            var session=sessions.get(id);
            if(session==null) throw rule(ErrorCode.EXPIRED_GRANT,"The original live job session is unavailable; authorize a new job");
            var context=SecurityContextHolder.createEmptyContext();
            context.setAuthentication(session.authentication());
            SecurityContextHolder.setContext(context);
            Runnable guard=()->requireLive(id,task,grantId,actor,session);
            guard.run();
            var latest=workflow.inspectTask(task).task();
            if(!Objects.equals(job.get("task_revision"),latest.getCurrentRevisionId()) || !Objects.equals(job.get("task_state"),latest.getState().name()))
                throw rule(ErrorCode.STALE_REVISION,"Task revision/state changed after enqueue");
            JobExecutionGuard.install(guard);
            Map<String,Object> result;
            if("DELIVERY_ADVANCE".equals(job.get("operation")))result=delivery.advance(actor,task,(String)job.get("producer"),(String)job.get("reviewer"),(Integer)job.get("max_rounds"));
            else {
                var run=pipeline.runAutonomousPipeline(actor,task,(String)job.get("producer"),(String)job.get("reviewer"),(Integer)job.get("max_rounds"),false);
                result=Map.of("runId",run.runId(),"status",run.status());
            }
            JobExecutionGuard.check();
            finish(id,"SUCCEEDED",json.writeValueAsString(result),null,null);
        } catch(Exception error) {
            String code=error instanceof DomainRuleException domain?domain.getCode().name():"EXECUTION_FAILED";
            String message=error instanceof DomainRuleException?error.getMessage():"Execution failed; inspect retained evidence and request changes before retrying";
            finish(id,cancelled(id)?"CANCELLED":"FAILED",null,code,message);
        } finally {
            JobExecutionGuard.clear();
            SecurityContextHolder.setContext(previousContext);
            sessions.remove(id);
            grants.revoke(grantId);
        }
    }
    private void requireLive(String id,String task,String marker,ActorPrincipal actor,JobSession session) {
        Instant now=clock.instant();
        if(!session.expiry().isAfter(now) || grants.findById(marker).filter(g->g.isActiveAt(now)).isEmpty())
            throw rule(ErrorCode.EXPIRED_GRANT,"Job authorization expired or was revoked");
        if(auth.findActor(actor.actorId()).isEmpty() || (auth.isOidcEnabled() && !(session.authentication() instanceof org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken)))
            throw rule(ErrorCode.UNAUTHORIZED,"Original human session is no longer available");
        if(db.sql("SELECT COUNT(*) FROM factory_jobs WHERE job_id=:id AND task_id=:task AND owner_id=:owner AND state='RUNNING' AND lease_expires_at>:now AND cancel_requested=FALSE")
            .param("id",id).param("task",task).param("owner",DeliveryLease.OWNER).param("now",Timestamp.from(now)).query(Integer.class).single()!=1)
            throw rule(ErrorCode.INVALID_STATE_TRANSITION,"Job lease lost or cancellation requested");
        var current=workflow.inspectTask(task).task();
        if(current.getState()==WorkflowState.BLOCKED || current.getState().isTerminal() || current.getState()==WorkflowState.HUMAN_APPROVED)
            throw rule(ErrorCode.INVALID_STATE_TRANSITION,"Task was stopped or closed during execution");
        workflow.authorizePipelineOperator(actor,current.getSpec()); // recheck real authority; marker is never an authorization grant
        projects.requireFresh(session.authorization(),task);
    }
    private boolean cancelled(String id){return db.sql("SELECT cancel_requested FROM factory_jobs WHERE job_id=:id").param("id",id).query(Boolean.class).single();}
    private void finish(String id,String state,String result,String error,String message) {
        db.sql("UPDATE factory_jobs SET state=:state,result_json=:result,error_code=:error,error_message=:message,updated_at=:now WHERE job_id=:id AND owner_id=:owner AND state='RUNNING' AND lease_expires_at>:now")
            .param("state",state).param("result",result).param("error",error).param("message",message)
            .param("now",Timestamp.from(clock.instant())).param("id",id).param("owner",DeliveryLease.OWNER).update();
    }
    @Scheduled(fixedDelay=10000,initialDelay=10000)
    public void heartbeat() {
        if(!enabled)return;
        Instant now=clock.instant();
        for(String id:sessions.keySet()) {
            if(sessions.get(id)==null)continue;
            db.sql("UPDATE factory_jobs SET lease_expires_at=:lease WHERE job_id=:id AND owner_id=:owner AND state IN ('QUEUED','RUNNING') AND lease_expires_at>:now")
                .param("lease",Timestamp.from(now.plusSeconds(LEASE_SECONDS))).param("id",id).param("owner",DeliveryLease.OWNER).param("now",Timestamp.from(now)).update();
        }
        recoverInterrupted();
    }
    @EventListener(ApplicationReadyEvent.class)
    public void recoverInterrupted() {
        // Do not replay unresolved work. Only expired owner leases may be fenced.
        var now=Timestamp.from(clock.instant());
        var rows=db.sql("SELECT job_id,grant_id FROM factory_jobs WHERE state IN ('QUEUED','RUNNING') AND (lease_expires_at IS NULL OR lease_expires_at<=:now)")
            .param("now",now).query().listOfRows();
        for(var row:rows) {
            String id=(String)row.get("job_id");
            int changed=db.sql("UPDATE factory_jobs SET state='INTERRUPTED',error_code='PROCESS_INTERRUPTED',error_message='Lease expired; inspect evidence and authorize a new job',updated_at=:now WHERE job_id=:id AND state IN ('QUEUED','RUNNING') AND (lease_expires_at IS NULL OR lease_expires_at<=:now)")
                .param("now",now).param("id",id).update();
            if(changed==1) {sessions.remove(id);grants.revoke((String)row.get("grant_id"));}
        }
    }
    public Map<String,Object> inspect(ActorPrincipal actor,String task,String job) {
        workflow.authorizeTaskRead(actor,task);
        var rows=db.sql("SELECT * FROM factory_jobs WHERE task_id=:task AND job_id=:job").param("task",task).param("job",job).query().listOfRows();
        return view(rows.isEmpty()?null:rows.getFirst());
    }
    public List<Map<String,Object>> list(ActorPrincipal actor,String task) {
        workflow.authorizeTaskRead(actor,task);
        return db.sql("SELECT * FROM factory_jobs WHERE task_id=:task ORDER BY created_at DESC LIMIT 10").param("task",task).query().listOfRows().stream().map(this::view).toList();
    }
    private Map<String,Object> view(Map<String,Object> row) {
        if(row==null || row.isEmpty())throw rule(ErrorCode.VALIDATION_ERROR,"Job not found");
        var result=new LinkedHashMap<String,Object>();
        for(String field:List.of("job_id","task_id","operation","state","created_at","updated_at","error_code","error_message","result_json"))result.put(field,row.get(field));
        result.put("statusUrl","/api/v1/tasks/"+row.get("task_id")+"/jobs/"+row.get("job_id"));return result;
    }
    @PreDestroy public void shutdown(){executor.shutdownNow();sessions.clear();}
    private DomainRuleException rule(ErrorCode code,String message){return new DomainRuleException(code,message);}
}
