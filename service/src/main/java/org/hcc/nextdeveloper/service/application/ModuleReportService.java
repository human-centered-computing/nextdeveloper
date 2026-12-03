package org.hcc.nextdeveloper.service.application;

import java.time.Clock;
import java.sql.Timestamp;
import java.util.*;
import org.hcc.nextdeveloper.core.model.*;
import org.hcc.nextdeveloper.core.contracts.AiCapability;
import org.hcc.nextdeveloper.core.engine.AuthorizationPolicy;
import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.hcc.nextdeveloper.core.exception.DomainRuleException.ErrorCode;
import org.hcc.nextdeveloper.service.persistence.*;
import org.hcc.nextdeveloper.service.security.ActorAuthenticationService;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Immutable specialist submissions. Approval does not approve a product or authorize release. */
@Service
public class ModuleReportService {
    private final JdbcClient jdbc;
    private final FactoryWorkflowService workflow;
    private final TaskJdbcRepository tasks;
    private final GrantJdbcRepository grants;
    private final ActorAuthenticationService auth;
    private final AuthorizationPolicy policy;
    private final Clock clock;
    private final DeliveryGate delivery;
    private final org.hcc.nextdeveloper.service.provider.AiProviderRouter router;
    public ModuleReportService(JdbcClient jdbc, FactoryWorkflowService workflow, TaskJdbcRepository tasks,
            GrantJdbcRepository grants, ActorAuthenticationService auth, AuthorizationPolicy policy, Clock clock,
            org.hcc.nextdeveloper.service.provider.AiProviderRouter router, DeliveryGate delivery) {
        this.jdbc=jdbc; this.workflow=workflow; this.tasks=tasks; this.grants=grants;
        this.auth=auth; this.policy=policy; this.clock=clock; this.router=router; this.delivery=delivery;
    }
    @Transactional
    public org.hcc.nextdeveloper.core.contracts.AiExecutionResult assist(
            ActorPrincipal actor, String taskId, Role role, String providerId, String prompt) {
        tasks.lockForMutation(taskId);
        FactoryTask task = workflow.inspectTask(taskId).task();
        if (task.getState() == WorkflowState.PROPOSED || task.getState() == WorkflowState.BLOCKED || task.getState().isTerminal()
                || task.getState() == WorkflowState.HUMAN_APPROVED || role == Role.HUMAN_APPROVER)
            throw new DomainRuleException(ErrorCode.INVALID_STATE_TRANSITION, "AI assistance requires an open scoped specialist task");
        authorize(actor, task.getSpec(), role, ActionType.EXECUTE_AI);
        int promptLimit=delivery.managed(taskId) ? 14000 : 8192;
        if (prompt == null || prompt.isBlank() || prompt.length() > promptLimit)
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "Prompt exceeded the supported context window; use a smaller scoped request or submit a human-authored report");
        delivery.context(taskId,role);
        var spec = task.getSpec();
        var request = new org.hcc.nextdeveloper.core.contracts.AiExecutionRequest(
            "module-ai-" + UUID.randomUUID(), taskId, spec.projectId(), spec.sourceRevision(), role,
            "Assist with specialist report. Output is a proposal requiring human review. Never approve or execute actions.\n" + prompt,
            Set.of(AiCapability.REASONING, AiCapability.DOCUMENTATION), spec.dataClassification(), spec.budgetLimitUsd(), 1);
        JobExecutionGuard.check();
        var result = router.executeWithProvider(providerId, request);
        JobExecutionGuard.check();
        tasks.saveAiExecution("aiexec-" + UUID.randomUUID(), taskId, spec.projectId(), actor.actorId(), result);
        return result;
    }
    @Transactional
    public String submit(ActorPrincipal actor, String taskId, Role role, String content) {
        tasks.lockForMutation(taskId);
        FactoryTask task = workflow.inspectTask(taskId).task();
        if (task.getState() == WorkflowState.PROPOSED || task.getState() == WorkflowState.BLOCKED || task.getState().isTerminal()
                || task.getState() == WorkflowState.HUMAN_APPROVED) {
            throw new DomainRuleException(ErrorCode.INVALID_STATE_TRANSITION, "A scoped, open task is required");
        }
        authorize(actor, task.getSpec(), role, ActionType.SUBMIT_REVISION);
        if (content == null || content.isBlank() || content.length() > 65536) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "Report must contain 1–65536 characters");
        }
        String context=delivery.context(taskId,role);
        var candidate=delivery.managed(taskId) ? delivery.candidate(taskId) : null;
        JobExecutionGuard.check();
        String id = UUID.randomUUID().toString();
        jdbc.sql("""
            INSERT INTO module_reports(report_id, task_id, role, source_revision, author_id, author_type, content, created_at, context_digest, candidate_revision)
            VALUES (:id, :task, :role, :revision, :author, :type, :content, :at, :context, :candidate)
            """).param("id", id).param("task", taskId).param("role", role.name())
            .param("revision", task.getSpec().sourceRevision()).param("author", actor.actorId())
            .param("type", actor.actorType().name()).param("content", content)
            .param("at", Timestamp.from(clock.instant())).param("context",context)
            .param("candidate",candidate==null ? null : candidate.finalRevisionId()).update();
        return id;
    }
    @Transactional
    public void decide(ActorPrincipal actor, String taskId, String reportId, boolean approved, String rationale) {
        tasks.lockForMutation(taskId);
        FactoryTask task = workflow.inspectTask(taskId).task();
        if (!actor.isHuman()) throw new DomainRuleException(ErrorCode.AI_DECISION_FORBIDDEN, "Human reviewer required");
        authorize(actor, task.getSpec(), Role.HUMAN_APPROVER, ActionType.APPROVE_HUMAN_DECISION);
        if (delivery.managed(taskId)) {
            var binding=jdbc.sql("SELECT role,context_digest FROM module_reports WHERE task_id=:task AND report_id=:id")
                .param("task",taskId).param("id",reportId).query().singleRow();
            String current=delivery.context(taskId,Role.valueOf((String)binding.get("role")));
            if (!current.equals(binding.get("context_digest")))
                throw new DomainRuleException(ErrorCode.STALE_REVISION,"Specialist report dependencies changed; submit a new report");
        }
        var authorId = jdbc.sql("SELECT author_id FROM module_reports WHERE report_id=:id AND task_id=:task")
            .param("id", reportId).param("task", taskId).query((rs, n) -> rs.getString("author_id")).optional()
            .orElseThrow(() -> new DomainRuleException(ErrorCode.VALIDATION_ERROR, "Report not found"));
        if (actor.actorId().equals(authorId))
            throw new DomainRuleException(ErrorCode.SELF_APPROVAL_FORBIDDEN, "Report author cannot review own submission");
        if (rationale == null || rationale.isBlank() || rationale.length() > 8192)
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "Decision rationale required (up to 8192 characters)");
        if (jdbc.sql("SELECT COUNT(*) FROM module_report_decisions WHERE report_id=:id").param("id", reportId)
                .query(Integer.class).single() > 0)
            throw new DomainRuleException(ErrorCode.CONFLICTING_REPLAY, "Report already decided; submit a new report to revise");
        jdbc.sql("""
            INSERT INTO module_report_decisions(report_id, reviewer_id, approved, rationale, created_at)
            VALUES (:id, :reviewer, :approved, :rationale, :at)
            """).param("id", reportId).param("reviewer", actor.actorId()).param("approved", approved)
            .param("rationale", rationale).param("at", Timestamp.from(clock.instant())).update();
    }
    public List<Map<String,Object>> reports(ActorPrincipal actor, String taskId) {
        workflow.authorizeTaskRead(actor, taskId);
        return jdbc.sql("""
            SELECT r.*, d.reviewer_id, d.approved, d.rationale, d.created_at AS decided_at
            FROM module_reports r LEFT JOIN module_report_decisions d ON r.report_id=d.report_id
            WHERE r.task_id=:task ORDER BY r.created_at, r.report_id
            """).param("task", taskId).query().listOfRows();
    }
    public List<Map<String,Object>> pipelineHistory(ActorPrincipal actor, String taskId) {
        workflow.authorizeTaskRead(actor, taskId);
        return jdbc.sql("SELECT * FROM factory_role_stage_history WHERE task_id=:task ORDER BY created_at, snapshot_id")
            .param("task", taskId).query().listOfRows();
    }
    public void authorizeHumanCode(ActorPrincipal actor,String taskId) {
        if(!actor.isHuman()) throw new DomainRuleException(ErrorCode.AI_DECISION_FORBIDDEN,"Human code submission requires an authenticated human");
        authorize(actor,workflow.inspectTask(taskId).task().getSpec(),Role.DEVELOPER,ActionType.SUBMIT_REVISION);
    }
    private void authorize(ActorPrincipal actor, TaskSpec spec, Role role, ActionType action) {
        var all = workflow.effectiveGrants(actor,spec.projectId(),clock.instant());
        policy.authorize(actor, all.stream().filter(g -> g.role() == role && !clock.instant().isBefore(g.issuedAt())).toList(),
            spec.projectId(), action, spec.dataClassification(), null, clock.instant());
    }
}
