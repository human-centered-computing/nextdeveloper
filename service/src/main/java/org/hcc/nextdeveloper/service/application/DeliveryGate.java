package org.hcc.nextdeveloper.service.application;

import java.util.*;
import org.hcc.nextdeveloper.core.model.*;
import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.hcc.nextdeveloper.core.exception.DomainRuleException.ErrorCode;
import org.hcc.nextdeveloper.core.engine.DigestUtils;
import org.hcc.nextdeveloper.service.persistence.PipelineRunJdbcRepository;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Single policy shared by the specialist API, legacy pipeline, approval and publication routes. */
@Component
public class DeliveryGate {
    public static final List<Role> ROLES=List.of(Role.ORCHESTRATOR,Role.ANALYST,
        Role.HUMAN_CENTERED_TRANSFORMATION_ARCHITECT,Role.OPEN_SOURCE_SPECIALIST,Role.ARCHITECT,
        Role.UX_UI_DESIGNER,Role.DEVELOPER,Role.TEST_SPECIALIST,Role.SECURITY_SPECIALIST,Role.AUDITOR,Role.DEVOPS);
    private final JdbcClient jdbc;
    private final PipelineRunJdbcRepository runs;
    public DeliveryGate(JdbcClient jdbc, PipelineRunJdbcRepository runs) { this.jdbc=jdbc; this.runs=runs; }
    public String workspacePath(String task) {
        return jdbc.sql("SELECT workspace_path FROM factory_project_bindings WHERE task_id=:task").param("task",task).query(String.class).optional().orElse("");
    }
    public Map<String,Object> sourceRequest(TaskSpec spec) {
        return Map.of("repositoryRef",spec.repositoryRef(),"sourceRevision",spec.sourceRevision(),"workspacePath",workspacePath(spec.taskId()));
    }
    public boolean managed(String task) {
        return jdbc.sql("SELECT COUNT(*) FROM delivery_tasks WHERE task_id=:task").param("task",task).query(Integer.class).single()>0;
    }
    public PipelineRunJdbcRepository.PipelineRunRecord candidate(String task) {
        if(managed(task)) {
            String stored=jdbc.sql("SELECT candidate_context FROM delivery_tasks WHERE task_id=:task").param("task",task).query(String.class).optional().orElse("");
            try { if(!stored.equals(planningKey(task))) return null; }
            catch(DomainRuleException pendingPlanning) { return null; }
        }
        return runs.findByTaskId(task).stream().filter(r->"REAL_REPOSITORY".equals(r.workspaceMode()))
            .findFirst().orElse(null);
    }
    public String context(String task, Role role) {
        if (!managed(task)) return null;
        String source=jdbc.sql("SELECT source_revision FROM delivery_tasks WHERE task_id=:task").param("task",task).query(String.class).single();
        StringBuilder context=new StringBuilder(source);
        int index=ROLES.indexOf(role);
        if(index<0) throw new DomainRuleException(ErrorCode.VALIDATION_ERROR,"Unknown specialist stage");
        String revision="";
        if(index>=6) {
            var candidate=candidate(task);
            if(candidate==null || !"READY_FOR_HUMAN_APPROVAL".equals(candidate.status()))
                throw new DomainRuleException(ErrorCode.REQUIRED_CHECKS_INCOMPLETE,"A tested real candidate is required");
            revision="|"+candidate.finalRevisionId();
        }
        var rows=jdbc.sql("""
            SELECT r.*,d.approved FROM module_reports r
            LEFT JOIN module_report_decisions d ON r.report_id=d.report_id
            WHERE r.task_id=:task ORDER BY r.created_at DESC,r.report_id DESC
            """).param("task",task).query().listOfRows();
        for(int i=0;i<index;i++) {
            Role previous=ROLES.get(i);
            var latest=rows.stream().filter(r->previous.name().equals(r.get("role"))).findFirst().orElse(null);
            String expected=DigestUtils.sha256Hex(context.toString()+(i>=6 ? revision : ""));
            if(latest==null || !expected.equals(latest.get("context_digest")) || !Boolean.TRUE.equals(latest.get("approved")))
                throw new DomainRuleException(ErrorCode.REQUIRED_CHECKS_INCOMPLETE,"Current human-approved report required: "+previous);
            context.append("|").append(latest.get("report_id"));
        }
        String profile=index==10 ? "|profile="+jdbc.sql("SELECT profile_digest FROM delivery_tasks WHERE task_id=:task").param("task",task).query(String.class).single() : "";
        return DigestUtils.sha256Hex(context.toString()+revision+profile);
    }
    public Map<String,Object> approved(String task, Role role) {
        String expected=context(task,role);
        var rows=jdbc.sql("""
            SELECT r.*,d.approved FROM module_reports r
            LEFT JOIN module_report_decisions d ON r.report_id=d.report_id
            WHERE r.task_id=:task AND r.role=:role ORDER BY r.created_at DESC,r.report_id DESC
            """).param("task",task).param("role",role.name()).query().listOfRows();
        if(rows.isEmpty() || !Objects.equals(expected,rows.getFirst().get("context_digest"))
                || !Boolean.TRUE.equals(rows.getFirst().get("approved")))
            throw new DomainRuleException(ErrorCode.REQUIRED_CHECKS_INCOMPLETE,"Current human-approved report required: "+role);
        return rows.getFirst();
    }
    public String planningKey(String task) {
        return DigestUtils.sha256Hex((String)approved(task,Role.UX_UI_DESIGNER).get("report_id"));
    }
    public String developmentMode(String task) {
        return jdbc.sql("SELECT development_mode FROM delivery_tasks WHERE task_id=:task").param("task",task).query(String.class).single();
    }
    public void planning(String task) { if(managed(task)) approved(task,Role.UX_UI_DESIGNER); }
    public void release(String task, String revision) {
        if(!managed(task)) return;
        approved(task,Role.DEVOPS);
        var candidate=candidate(task);
        if(candidate==null || !Objects.equals(revision,candidate.finalRevisionId()))
            throw new DomainRuleException(ErrorCode.STALE_REVISION,"Approval must target the current tested real candidate");
        String verified=jdbc.sql("SELECT verified_run_id FROM delivery_tasks WHERE task_id=:task").param("task",task).query(String.class).optional().orElse("");
        if(!candidate.runId().equals(verified)) throw new DomainRuleException(ErrorCode.REQUIRED_CHECKS_INCOMPLETE,"Exact candidate build/health verification is required");
    }
    public void claimCandidate(String task) {
        if(!managed(task)) return;
        planning(task);
        int changed=jdbc.sql("UPDATE delivery_tasks SET candidate_busy=TRUE,candidate_owner=:owner,candidate_context=:context,verified_run_id=NULL,verification_json=NULL,publication_json=NULL WHERE task_id=:task AND candidate_busy=FALSE")
            .param("task",task).param("context",planningKey(task)).param("owner",DeliveryLease.OWNER).update();
        if(changed!=1) throw new DomainRuleException(ErrorCode.CONFLICTING_REPLAY,"Candidate execution already in progress; reconcile interrupted work before retry");
    }
    public void assertDecisionAllowed(String task) {
        if(!managed(task)) return;
        int active=jdbc.sql("SELECT COUNT(*) FROM delivery_tasks WHERE task_id=:task AND busy=TRUE AND busy_operation IN ('PUBLISH','DEPLOY')")
            .param("task",task).query(Integer.class).single();
        if(active>0) throw new DomainRuleException(ErrorCode.CONFLICTING_REPLAY,"Publication/deployment is in progress; reconcile before changing its approval");
    }
    public void finishCandidate(String task) {
        if(managed(task)) jdbc.sql("UPDATE delivery_tasks SET candidate_busy=FALSE,candidate_owner=NULL WHERE task_id=:task AND candidate_owner=:owner").param("task",task).param("owner",DeliveryLease.OWNER).update();
    }
}
