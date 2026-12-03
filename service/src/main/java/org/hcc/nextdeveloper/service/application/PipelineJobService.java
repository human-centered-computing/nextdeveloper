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
    private final ExecutorService executor=Executors.newFixedThreadPool(2);
    private final Semaphore slots=new Semaphore(2);
    public PipelineJobService(JdbcClient db,TaskJdbcRepository tasks,GrantJdbcRepository grants,
            FactoryWorkflowService workflow,FactoryPipelineOrchestrator pipeline,DeliveryWorkflowService delivery,
            DeliveryGate gate,AiProviderRouter providers,TransactionTemplate tx,ObjectMapper json,Clock clock,
            @Value("${nextdeveloper.jobs.enabled:true}")boolean enabled) {
        this.db=db;this.tasks=tasks;this.grants=grants;this.workflow=workflow;this.pipeline=pipeline;
        this.delivery=delivery;this.gate=gate;this.providers=providers;this.tx=tx;this.json=json;this.clock=clock;this.enabled=enabled;
    }
    public Map<String,Object> enqueue(ActorPrincipal actor,String taskId,String requestKey,String operation,
            String producer,String reviewer,int rounds,Instant sessionExpiry) {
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
        return tx.execute(status->{
            tasks.lockForMutation(taskId);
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
            grants.save(new PermissionGrant(grant,actor.actorId(),task.getSpec().projectId(),Role.HUMAN_APPROVER,
                Set.of(ActionType.APPROVE_SCOPE,ActionType.STOP_OR_BLOCK),Set.of(task.getSpec().dataClassification()),
                null,now,grantExpiry,false,actor.actorId()));
            db.sql("""
                INSERT INTO factory_jobs(job_id,task_id,request_key,request_digest,operation,state,actor_id,actor_name,
                producer,reviewer,max_rounds,grant_id,created_at,updated_at)
                VALUES (:id,:task,:key,:digest,:operation,'QUEUED',:actor,:name,:producer,:reviewer,:rounds,:grant,:now,:now)
                """).param("id",id).param("task",taskId).param("key",requestKey).param("digest",fingerprint)
                .param("operation",operation).param("actor",actor.actorId()).param("name",actor.displayName())
                .param("producer",producer).param("reviewer",reviewer).param("rounds",Math.max(1,Math.min(rounds,3)))
                .param("grant",grant).param("now",Timestamp.from(now)).update();
            return inspect(actor,taskId,id);
        });
    }
    @Scheduled(fixedDelay=1000,initialDelay=2000)
    public void dispatch() {
        if(!enabled || !slots.tryAcquire())return;
        var queued=db.sql("SELECT job_id FROM factory_jobs WHERE state='QUEUED' ORDER BY created_at LIMIT 1").query(String.class).list();
        if(queued.isEmpty()){slots.release();return;}
        try{executor.submit(()->{try{execute(queued.getFirst());}finally{slots.release();}});}
        catch(RejectedExecutionException stopped){slots.release();}
    }
    public void execute(String id) {
        if(db.sql("UPDATE factory_jobs SET state='RUNNING',owner_id=:owner,updated_at=:now WHERE job_id=:id AND state='QUEUED'")
                .param("owner",DeliveryLease.OWNER).param("now",Timestamp.from(clock.instant())).param("id",id).update()!=1)return;
        var job=db.sql("SELECT * FROM factory_jobs WHERE job_id=:id").param("id",id).query().singleRow();
        String grantId=(String)job.get("grant_id");String task=(String)job.get("task_id");
        var actor=new ActorPrincipal((String)job.get("actor_id"),(String)job.get("actor_name"),ActorType.HUMAN);
        try {
            var grant=grants.findById(grantId).orElseThrow();
            if(!grant.isActiveAt(clock.instant()))throw rule(ErrorCode.EXPIRED_GRANT,"Queued authorization expired or was revoked; authorize a new job");
            Map<String,Object> result;
            if("DELIVERY_ADVANCE".equals(job.get("operation")))result=delivery.advance(actor,task,(String)job.get("producer"),(String)job.get("reviewer"),(Integer)job.get("max_rounds"));
            else {
                var run=pipeline.runAutonomousPipeline(actor,task,(String)job.get("producer"),(String)job.get("reviewer"),(Integer)job.get("max_rounds"),false);
                result=Map.of("runId",run.runId(),"status",run.status());
            }
            boolean cancelled=cancelled(id);
            finish(id,cancelled?"CANCELLED":"SUCCEEDED",json.writeValueAsString(result),null,null);
        } catch(Exception error) {
            String code=error instanceof DomainRuleException domain?domain.getCode().name():"EXECUTION_FAILED";
            String message=error instanceof DomainRuleException?error.getMessage():"Execution failed; inspect retained evidence and request changes before retrying";
            finish(id,cancelled(id)?"CANCELLED":"FAILED",null,code,message);
        } finally {grants.revoke(grantId);}
    }
    private boolean cancelled(String id){return db.sql("SELECT cancel_requested FROM factory_jobs WHERE job_id=:id").param("id",id).query(Boolean.class).single();}
    private void finish(String id,String state,String result,String error,String message) {
        db.sql("UPDATE factory_jobs SET state=:state,result_json=:result,error_code=:error,error_message=:message,updated_at=:now WHERE job_id=:id")
            .param("state",state).param("result",result).param("error",error).param("message",message)
            .param("now",Timestamp.from(clock.instant())).param("id",id).update();
    }
    @EventListener(ApplicationReadyEvent.class)
    public void recoverInterrupted() {
        // Do not automatically replay a provider call, publication or approval after process loss.
        var rows=db.sql("SELECT job_id,grant_id FROM factory_jobs WHERE state='RUNNING' AND owner_id<>:owner")
            .param("owner",DeliveryLease.OWNER).query().listOfRows();
        for(var row:rows){finish((String)row.get("job_id"),"INTERRUPTED",null,"PROCESS_INTERRUPTED","Previous process stopped; inspect evidence and request changes/reconcile before retry");grants.revoke((String)row.get("grant_id"));}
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
    @PreDestroy public void shutdown(){executor.shutdownNow();}
    private DomainRuleException rule(ErrorCode code,String message){return new DomainRuleException(code,message);}
}
