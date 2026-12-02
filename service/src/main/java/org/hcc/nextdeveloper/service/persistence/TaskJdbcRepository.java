package org.hcc.nextdeveloper.service.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.hcc.nextdeveloper.core.contracts.AiExecutionResult;
import org.hcc.nextdeveloper.core.model.ActorType;
import org.hcc.nextdeveloper.core.model.ArtifactRevision;
import org.hcc.nextdeveloper.core.model.AssignmentMode;
import org.hcc.nextdeveloper.core.model.AuditEvent;
import org.hcc.nextdeveloper.core.model.CheckOutcome;
import org.hcc.nextdeveloper.core.model.CheckType;
import org.hcc.nextdeveloper.core.model.ContributionEvidenceRecord;
import org.hcc.nextdeveloper.core.model.ContributionSegment;
import org.hcc.nextdeveloper.core.model.DataClassification;
import org.hcc.nextdeveloper.core.model.DecisionType;
import org.hcc.nextdeveloper.core.model.FactoryTask;
import org.hcc.nextdeveloper.core.model.HumanDecision;
import org.hcc.nextdeveloper.core.model.IndependentCheckEvidence;
import org.hcc.nextdeveloper.core.model.ParticipantSegment;
import org.hcc.nextdeveloper.core.model.Role;
import org.hcc.nextdeveloper.core.model.TaskAssignment;
import org.hcc.nextdeveloper.core.model.TaskSpec;
import org.hcc.nextdeveloper.core.model.WorkflowState;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * JDBC persistence repository for the FactoryTask aggregate and all revision,
 * verification, decision, contribution, audit, and idempotency tables (ND-02).
 * Every state read rehydrates from PostgreSQL so container restarts preserve full state.
 */
@Repository
public class TaskJdbcRepository {

    private final JdbcClient jdbc;
    private final ObjectMapper objectMapper;

    public TaskJdbcRepository(JdbcClient jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    public boolean exists(String taskId) {
        Integer count = jdbc.sql("SELECT COUNT(*) FROM factory_tasks WHERE task_id = :taskId")
                .param("taskId", taskId)
                .query(Integer.class)
                .single();
        return count != null && count > 0;
    }

    public void insertNew(FactoryTask task) {
        TaskSpec spec = task.getSpec();
        jdbc.sql("""
                INSERT INTO factory_tasks (
                    task_id, request_id, project_id, repository_ref, source_revision,
                    title, natural_language_need, purpose, benefit_hypothesis,
                    acceptance_criteria, acceptance_criteria_version, data_classification,
                    approved_scope, budget_limit_usd, time_limit_minutes,
                    accountable_human_id, required_role, security_policy_revision,
                    required_checks_json, human_approval_required,
                    state, state_reason, current_revision_id, created_at, updated_at
                ) VALUES (
                    :taskId, :requestId, :projectId, :repositoryRef, :sourceRevision,
                    :title, :need, :purpose, :benefitHypothesis,
                    :acceptanceCriteria, :acVersion, :classification,
                    :approvedScope, :budgetLimitUsd, :timeLimitMinutes,
                    :accountableHumanId, :requiredRole, :policyRevision,
                    :requiredChecksJson, :humanApprovalRequired,
                    :state, :stateReason, :currentRevisionId, :createdAt, :updatedAt
                )
                """)
                .param("taskId", spec.taskId())
                .param("requestId", spec.requestId())
                .param("projectId", spec.projectId())
                .param("repositoryRef", spec.repositoryRef())
                .param("sourceRevision", spec.sourceRevision())
                .param("title", spec.title())
                .param("need", spec.naturalLanguageNeed())
                .param("purpose", spec.purpose())
                .param("benefitHypothesis", spec.benefitHypothesis())
                .param("acceptanceCriteria", spec.acceptanceCriteria())
                .param("acVersion", spec.acceptanceCriteriaVersion())
                .param("classification", spec.dataClassification().name())
                .param("approvedScope", spec.approvedScope())
                .param("budgetLimitUsd", spec.budgetLimitUsd())
                .param("timeLimitMinutes", spec.timeLimitMinutes())
                .param("accountableHumanId", spec.accountableHumanId())
                .param("requiredRole", spec.requiredRole().name())
                .param("policyRevision", spec.securityPolicyRevision())
                .param("requiredChecksJson", toJson(spec.requiredChecks()))
                .param("humanApprovalRequired", spec.humanApprovalRequired())
                .param("state", task.getState().name())
                .param("stateReason", task.getStateReason())
                .param("currentRevisionId", task.getCurrentRevisionId())
                .param("createdAt", Timestamp.from(task.getCreatedAt()))
                .param("updatedAt", Timestamp.from(task.getUpdatedAt()))
                .update();

        syncChildren(task);
    }

    public void update(FactoryTask task) {
        jdbc.sql("""
                UPDATE factory_tasks
                   SET state = :state,
                       state_reason = :stateReason,
                       current_revision_id = :currentRevisionId,
                       updated_at = :updatedAt
                 WHERE task_id = :taskId
                """)
                .param("state", task.getState().name())
                .param("stateReason", task.getStateReason())
                .param("currentRevisionId", task.getCurrentRevisionId())
                .param("updatedAt", Timestamp.from(task.getUpdatedAt()))
                .param("taskId", task.getSpec().taskId())
                .update();

        syncChildren(task);
    }

    /** Hold the aggregate row lock until the caller's mutation transaction commits. */
    public void lockForMutation(String taskId) {
        jdbc.sql("SELECT task_id FROM factory_tasks WHERE task_id = :taskId FOR UPDATE")
                .param("taskId", taskId).query(String.class).optional();
    }

    public Optional<FactoryTask> findById(String taskId) {
        Optional<FactoryTask> taskOpt = jdbc.sql("SELECT * FROM factory_tasks WHERE task_id = :taskId")
                .param("taskId", taskId)
                .query((rs, rowNum) -> {
                    TaskSpec spec = new TaskSpec(
                            rs.getString("task_id"),
                            rs.getString("request_id"),
                            rs.getString("project_id"),
                            rs.getString("repository_ref"),
                            rs.getString("source_revision"),
                            rs.getString("title"),
                            rs.getString("natural_language_need"),
                            rs.getString("purpose"),
                            rs.getString("benefit_hypothesis"),
                            rs.getString("acceptance_criteria"),
                            rs.getString("acceptance_criteria_version"),
                            DataClassification.valueOf(rs.getString("data_classification")),
                            rs.getString("approved_scope"),
                            rs.getBigDecimal("budget_limit_usd"),
                            rs.getInt("time_limit_minutes"),
                            rs.getString("accountable_human_id"),
                            Role.valueOf(rs.getString("required_role")),
                            rs.getString("security_policy_revision"),
                            fromJson(rs.getString("required_checks_json"), new TypeReference<Set<CheckType>>() {}),
                            rs.getBoolean("human_approval_required")
                    );
                    FactoryTask task = new FactoryTask(spec, rs.getTimestamp("created_at").toInstant());
                    task.applyStateTransition(
                            WorkflowState.valueOf(rs.getString("state")),
                            rs.getString("state_reason"),
                            rs.getTimestamp("updated_at").toInstant()
                    );
                    task.setCurrentRevisionId(rs.getString("current_revision_id"));
                    return task;
                })
                .optional();

        if (taskOpt.isEmpty()) {
            return Optional.empty();
        }
        FactoryTask task = taskOpt.get();
        loadAssignments(task);
        loadRevisions(task);
        loadChecks(task);
        loadDecisions(task);
        loadContributionEvidence(task);
        loadAuditEvents(task);
        loadProcessedEvents(task);
        return Optional.of(task);
    }

    public List<TaskSummaryRow> listAll() {
        return jdbc.sql("""
                SELECT task_id, project_id, title, state, current_revision_id, updated_at
                  FROM factory_tasks
                 ORDER BY created_at DESC
                """)
                .query((rs, rowNum) -> new TaskSummaryRow(
                        rs.getString("task_id"),
                        rs.getString("project_id"),
                        rs.getString("title"),
                        WorkflowState.valueOf(rs.getString("state")),
                        rs.getString("current_revision_id"),
                        rs.getTimestamp("updated_at").toInstant()
                ))
                .list();
    }

    public void saveAiExecution(String executionId, String taskId, String projectId, String actorId, AiExecutionResult res) {
        jdbc.sql("""
                INSERT INTO ai_executions (
                    execution_id, request_id, task_id, project_id, actor_id,
                    provider_id, model_version, mock_execution, attempts_used,
                    estimated_cost_usd, proposed_artifact_summary, proposed_content_digest,
                    limitations, completed_at
                ) VALUES (
                    :executionId, :requestId, :taskId, :projectId, :actorId,
                    :providerId, :modelVersion, :mockExecution, :attemptsUsed,
                    :estimatedCostUsd, :summary, :digest,
                    :limitations, :completedAt
                )
                """)
                .param("executionId", executionId)
                .param("requestId", res.requestId())
                .param("taskId", taskId)
                .param("projectId", projectId)
                .param("actorId", actorId)
                .param("providerId", res.providerId())
                .param("modelVersion", res.modelVersion())
                .param("mockExecution", res.mockExecution())
                .param("attemptsUsed", res.attemptsUsed())
                .param("estimatedCostUsd", res.estimatedCostUsd())
                .param("summary", res.proposedArtifactSummary())
                .param("digest", res.proposedContentDigest())
                .param("limitations", res.limitations())
                .param("completedAt", Timestamp.from(res.completedAt()))
                .update();
    }

    public List<AiExecutionRow> findAiExecutions(String taskId) {
        return jdbc.sql("SELECT * FROM ai_executions WHERE task_id = :taskId ORDER BY completed_at ASC")
                .param("taskId", taskId)
                .query((rs, rowNum) -> new AiExecutionRow(
                        rs.getString("execution_id"),
                        rs.getString("request_id"),
                        rs.getString("actor_id"),
                        rs.getString("provider_id"),
                        rs.getString("model_version"),
                        rs.getBoolean("mock_execution"),
                        rs.getInt("attempts_used"),
                        rs.getBigDecimal("estimated_cost_usd"),
                        rs.getString("proposed_artifact_summary"),
                        rs.getString("proposed_content_digest"),
                        rs.getString("limitations"),
                        rs.getTimestamp("completed_at").toInstant()
                ))
                .list();
    }

    private void syncChildren(FactoryTask task) {
        String taskId = task.getSpec().taskId();

        for (TaskAssignment a : task.getAssignments()) {
            Integer exists = jdbc.sql("SELECT COUNT(*) FROM task_assignments WHERE assignment_id = :id")
                    .param("id", a.assignmentId()).query(Integer.class).single();
            if (exists == null || exists == 0) {
                jdbc.sql("""
                        INSERT INTO task_assignments (
                            assignment_id, task_id, project_id, mode, participants_json,
                            accountable_human_id, assigned_by_actor_id, assigned_at, expires_at
                        ) VALUES (
                            :id, :taskId, :projectId, :mode, :participantsJson,
                            :accountableHumanId, :assignedBy, :assignedAt, :expiresAt
                        )
                        """)
                        .param("id", a.assignmentId())
                        .param("taskId", a.taskId())
                        .param("projectId", a.projectId())
                        .param("mode", a.mode().name())
                        .param("participantsJson", toJson(a.participants()))
                        .param("accountableHumanId", a.accountableHumanId())
                        .param("assignedBy", a.assignedByActorId())
                        .param("assignedAt", Timestamp.from(a.assignedAt()))
                        .param("expiresAt", Timestamp.from(a.expiresAt()))
                        .update();
            }
        }

        for (ArtifactRevision r : task.getRevisions()) {
            Integer exists = jdbc.sql("SELECT COUNT(*) FROM artifact_revisions WHERE task_id = :taskId AND revision_id = :revId")
                    .param("taskId", taskId).param("revId", r.revisionId()).query(Integer.class).single();
            if (exists == null || exists == 0) {
                jdbc.sql("""
                        INSERT INTO artifact_revisions (
                            revision_id, task_id, artifact_id, content_digest, parent_revision_id,
                            submitted_by_uploader_id, uploader_actor_type, contributors_json, summary, submitted_at
                        ) VALUES (
                            :revId, :taskId, :artifactId, :digest, :parentRevId,
                            :uploaderId, :uploaderType, :contributorsJson, :summary, :submittedAt
                        )
                        """)
                        .param("revId", r.revisionId())
                        .param("taskId", taskId)
                        .param("artifactId", r.artifactId())
                        .param("digest", r.contentDigest())
                        .param("parentRevId", r.parentRevisionId())
                        .param("uploaderId", r.submittedByUploaderId())
                        .param("uploaderType", r.uploaderActorType().name())
                        .param("contributorsJson", toJson(r.contributors()))
                        .param("summary", r.summary())
                        .param("submittedAt", Timestamp.from(r.submittedAt()))
                        .update();
            }
        }

        for (IndependentCheckEvidence c : task.getCheckEvidence()) {
            Integer exists = jdbc.sql("SELECT COUNT(*) FROM independent_checks WHERE evidence_id = :id")
                    .param("id", c.evidenceId()).query(Integer.class).single();
            if (exists == null || exists == 0) {
                jdbc.sql("""
                        INSERT INTO independent_checks (
                            evidence_id, event_id, task_id, project_id, artifact_id, revision_id,
                            check_type, outcome, reviewer_actor_id, reviewer_actor_type, reviewer_role,
                            summary, reproducible_command, payload_digest, recorded_at
                        ) VALUES (
                            :id, :eventId, :taskId, :projectId, :artifactId, :revId,
                            :checkType, :outcome, :reviewerId, :reviewerType, :reviewerRole,
                            :summary, :cmd, :digest, :recordedAt
                        )
                        """)
                        .param("id", c.evidenceId())
                        .param("eventId", c.eventId())
                        .param("taskId", c.taskId())
                        .param("projectId", c.projectId())
                        .param("artifactId", c.artifactId())
                        .param("revId", c.revisionId())
                        .param("checkType", c.checkType().name())
                        .param("outcome", c.outcome().name())
                        .param("reviewerId", c.reviewerActorId())
                        .param("reviewerType", c.reviewerActorType().name())
                        .param("reviewerRole", c.reviewerRole().name())
                        .param("summary", c.summary())
                        .param("cmd", c.reproducibleCommand())
                        .param("digest", c.payloadDigest())
                        .param("recordedAt", Timestamp.from(c.recordedAt()))
                        .update();
            }
        }

        for (HumanDecision d : task.getDecisions()) {
            Integer exists = jdbc.sql("SELECT COUNT(*) FROM human_decisions WHERE decision_id = :id")
                    .param("id", d.decisionId()).query(Integer.class).single();
            if (exists == null || exists == 0) {
                jdbc.sql("""
                        INSERT INTO human_decisions (
                            decision_id, event_id, task_id, project_id, revision_id, decision_type,
                            approver_actor_id, rationale, limitations, payload_digest, decided_at
                        ) VALUES (
                            :id, :eventId, :taskId, :projectId, :revId, :decisionType,
                            :approverId, :rationale, :limitations, :digest, :decidedAt
                        )
                        """)
                        .param("id", d.decisionId())
                        .param("eventId", d.eventId())
                        .param("taskId", d.taskId())
                        .param("projectId", d.projectId())
                        .param("revId", d.revisionId())
                        .param("decisionType", d.decisionType().name())
                        .param("approverId", d.approverActorId())
                        .param("rationale", d.rationale())
                        .param("limitations", d.limitations())
                        .param("digest", d.payloadDigest())
                        .param("decidedAt", Timestamp.from(d.decidedAt()))
                        .update();
            }
        }

        for (ContributionEvidenceRecord ce : task.getContributionEvidence()) {
            Integer exists = jdbc.sql("SELECT COUNT(*) FROM contribution_evidence WHERE evidence_id = :id")
                    .param("id", ce.evidenceId()).query(Integer.class).single();
            if (exists == null || exists == 0) {
                jdbc.sql("""
                        INSERT INTO contribution_evidence (
                            evidence_id, event_id, task_id, project_id, artifact_id, revision_id,
                            uploader_actor_id, uploader_actor_type, contributor_segments_json,
                            ai_assisted, classification, security_policy_revision, recorded_at, ledger_status_note
                        ) VALUES (
                            :id, :eventId, :taskId, :projectId, :artifactId, :revId,
                            :uploaderId, :uploaderType, :segmentsJson,
                            :aiAssisted, :classification, :policyRev, :recordedAt, :note
                        )
                        """)
                        .param("id", ce.evidenceId())
                        .param("eventId", ce.eventId())
                        .param("taskId", ce.taskId())
                        .param("projectId", ce.projectId())
                        .param("artifactId", ce.artifactId())
                        .param("revId", ce.revisionId())
                        .param("uploaderId", ce.uploaderActorId())
                        .param("uploaderType", ce.uploaderActorType().name())
                        .param("segmentsJson", toJson(ce.contributorSegments()))
                        .param("aiAssisted", ce.aiAssisted())
                        .param("classification", ce.classification().name())
                        .param("policyRev", ce.securityPolicyRevision())
                        .param("recordedAt", Timestamp.from(ce.recordedAt()))
                        .param("note", ce.ledgerStatusNote())
                        .update();
            }
        }

        for (AuditEvent ev : task.getAuditTrail()) {
            Integer exists = jdbc.sql("SELECT COUNT(*) FROM audit_events WHERE task_id = :taskId AND event_id = :eventId")
                    .param("taskId", taskId).param("eventId", ev.eventId()).query(Integer.class).single();
            if (exists == null || exists == 0) {
                jdbc.sql("""
                        INSERT INTO audit_events (
                            event_id, task_id, project_id, event_type, actor_id, actor_type,
                            from_state, to_state, revision_id, summary, payload_digest, occurred_at
                        ) VALUES (
                            :eventId, :taskId, :projectId, :eventType, :actorId, :actorType,
                            :fromState, :toState, :revId, :summary, :digest, :occurredAt
                        )
                        """)
                        .param("eventId", ev.eventId())
                        .param("taskId", ev.taskId())
                        .param("projectId", ev.projectId())
                        .param("eventType", ev.eventType())
                        .param("actorId", ev.actorId())
                        .param("actorType", ev.actorType().name())
                        .param("fromState", ev.fromState() == null ? null : ev.fromState().name())
                        .param("toState", ev.toState().name())
                        .param("revId", ev.revisionId())
                        .param("summary", ev.summary())
                        .param("digest", ev.payloadDigest())
                        .param("occurredAt", Timestamp.from(ev.occurredAt()))
                        .update();
            }
        }

        for (Map.Entry<String, String> entry : task.getProcessedEventDigests().entrySet()) {
            Integer exists = jdbc.sql("SELECT COUNT(*) FROM processed_events WHERE task_id = :taskId AND event_id = :eventId")
                    .param("taskId", taskId).param("eventId", entry.getKey()).query(Integer.class).single();
            if (exists == null || exists == 0) {
                jdbc.sql("""
                        INSERT INTO processed_events (task_id, event_id, payload_digest, processed_at)
                        VALUES (:taskId, :eventId, :digest, :processedAt)
                        """)
                        .param("taskId", taskId)
                        .param("eventId", entry.getKey())
                        .param("digest", entry.getValue())
                        .param("processedAt", Timestamp.from(task.getUpdatedAt()))
                        .update();
            }
        }
    }

    private void loadAssignments(FactoryTask task) {
        jdbc.sql("SELECT * FROM task_assignments WHERE task_id = :taskId ORDER BY assigned_at ASC")
                .param("taskId", task.getSpec().taskId())
                .query((rs, rowNum) -> new TaskAssignment(
                        rs.getString("assignment_id"),
                        rs.getString("task_id"),
                        rs.getString("project_id"),
                        AssignmentMode.valueOf(rs.getString("mode")),
                        fromJson(rs.getString("participants_json"), new TypeReference<List<ParticipantSegment>>() {}),
                        rs.getString("accountable_human_id"),
                        rs.getString("assigned_by_actor_id"),
                        rs.getTimestamp("assigned_at").toInstant(),
                        rs.getTimestamp("expires_at").toInstant()
                ))
                .list()
                .forEach(task::addAssignment);
    }

    private void loadRevisions(FactoryTask task) {
        String persistedCurrentRev = task.getCurrentRevisionId();
        jdbc.sql("SELECT * FROM artifact_revisions WHERE task_id = :taskId ORDER BY submitted_at ASC")
                .param("taskId", task.getSpec().taskId())
                .query((rs, rowNum) -> new ArtifactRevision(
                        rs.getString("artifact_id"),
                        rs.getString("revision_id"),
                        rs.getString("content_digest"),
                        rs.getString("parent_revision_id"),
                        rs.getString("submitted_by_uploader_id"),
                        ActorType.valueOf(rs.getString("uploader_actor_type")),
                        fromJson(rs.getString("contributors_json"), new TypeReference<List<ContributionSegment>>() {}),
                        rs.getString("summary"),
                        rs.getTimestamp("submitted_at").toInstant()
                ))
                .list()
                .forEach(task::addRevision);
        task.setCurrentRevisionId(persistedCurrentRev);
    }

    private void loadChecks(FactoryTask task) {
        jdbc.sql("SELECT * FROM independent_checks WHERE task_id = :taskId ORDER BY recorded_at ASC")
                .param("taskId", task.getSpec().taskId())
                .query((rs, rowNum) -> new IndependentCheckEvidence(
                        rs.getString("event_id"),
                        rs.getString("evidence_id"),
                        rs.getString("task_id"),
                        rs.getString("project_id"),
                        rs.getString("artifact_id"),
                        rs.getString("revision_id"),
                        CheckType.valueOf(rs.getString("check_type")),
                        CheckOutcome.valueOf(rs.getString("outcome")),
                        rs.getString("reviewer_actor_id"),
                        ActorType.valueOf(rs.getString("reviewer_actor_type")),
                        Role.valueOf(rs.getString("reviewer_role")),
                        rs.getString("summary"),
                        rs.getString("reproducible_command"),
                        rs.getString("payload_digest"),
                        rs.getTimestamp("recorded_at").toInstant()
                ))
                .list()
                .forEach(task::addCheckEvidence);
    }

    private void loadDecisions(FactoryTask task) {
        jdbc.sql("SELECT * FROM human_decisions WHERE task_id = :taskId ORDER BY decided_at ASC")
                .param("taskId", task.getSpec().taskId())
                .query((rs, rowNum) -> new HumanDecision(
                        rs.getString("event_id"),
                        rs.getString("decision_id"),
                        rs.getString("task_id"),
                        rs.getString("project_id"),
                        rs.getString("revision_id"),
                        DecisionType.valueOf(rs.getString("decision_type")),
                        rs.getString("approver_actor_id"),
                        rs.getString("rationale"),
                        rs.getString("limitations"),
                        rs.getString("payload_digest"),
                        rs.getTimestamp("decided_at").toInstant()
                ))
                .list()
                .forEach(task::addDecision);
    }

    private void loadContributionEvidence(FactoryTask task) {
        jdbc.sql("SELECT * FROM contribution_evidence WHERE task_id = :taskId ORDER BY recorded_at ASC")
                .param("taskId", task.getSpec().taskId())
                .query((rs, rowNum) -> new ContributionEvidenceRecord(
                        rs.getString("evidence_id"),
                        rs.getString("event_id"),
                        rs.getString("task_id"),
                        rs.getString("project_id"),
                        rs.getString("artifact_id"),
                        rs.getString("revision_id"),
                        rs.getString("uploader_actor_id"),
                        ActorType.valueOf(rs.getString("uploader_actor_type")),
                        fromJson(rs.getString("contributor_segments_json"), new TypeReference<List<ContributionSegment>>() {}),
                        rs.getBoolean("ai_assisted"),
                        DataClassification.valueOf(rs.getString("classification")),
                        rs.getString("security_policy_revision"),
                        rs.getTimestamp("recorded_at").toInstant(),
                        rs.getString("ledger_status_note")
                ))
                .list()
                .forEach(task::addContributionEvidence);
    }

    private void loadAuditEvents(FactoryTask task) {
        jdbc.sql("SELECT * FROM audit_events WHERE task_id = :taskId ORDER BY seq_id ASC")
                .param("taskId", task.getSpec().taskId())
                .query((rs, rowNum) -> {
                    String fromStateStr = rs.getString("from_state");
                    return new AuditEvent(
                            rs.getString("event_id"),
                            rs.getString("task_id"),
                            rs.getString("project_id"),
                            rs.getString("event_type"),
                            rs.getString("actor_id"),
                            ActorType.valueOf(rs.getString("actor_type")),
                            fromStateStr == null ? null : WorkflowState.valueOf(fromStateStr),
                            WorkflowState.valueOf(rs.getString("to_state")),
                            rs.getString("revision_id"),
                            rs.getString("summary"),
                            rs.getString("payload_digest"),
                            rs.getTimestamp("occurred_at").toInstant()
                    );
                })
                .list()
                .forEach(task::addAuditEvent);
    }

    private void loadProcessedEvents(FactoryTask task) {
        jdbc.sql("SELECT event_id, payload_digest FROM processed_events WHERE task_id = :taskId ORDER BY processed_at ASC")
                .param("taskId", task.getSpec().taskId())
                .query((rs, rowNum) -> Map.entry(rs.getString("event_id"), rs.getString("payload_digest")))
                .list()
                .forEach(e -> task.recordProcessedEvent(e.getKey(), e.getValue()));
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("JSON serialization error", e);
        }
    }

    private <T> T fromJson(String json, TypeReference<T> ref) {
        try {
            return objectMapper.readValue(json, ref);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("JSON deserialization error", e);
        }
    }

    public record TaskSummaryRow(
            String taskId,
            String projectId,
            String title,
            WorkflowState state,
            String currentRevisionId,
            Instant updatedAt
    ) {
    }

    public record AiExecutionRow(
            String executionId,
            String requestId,
            String actorId,
            String providerId,
            String modelVersion,
            boolean mockExecution,
            int attemptsUsed,
            java.math.BigDecimal estimatedCostUsd,
            String proposedArtifactSummary,
            String proposedContentDigest,
            String limitations,
            Instant completedAt
    ) {
    }
}
