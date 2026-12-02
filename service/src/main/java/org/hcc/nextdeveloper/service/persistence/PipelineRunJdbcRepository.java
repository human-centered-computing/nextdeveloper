package org.hcc.nextdeveloper.service.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class PipelineRunJdbcRepository {

    private final JdbcClient jdbc;

    public PipelineRunJdbcRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void save(PipelineRunRecord run) {
        jdbc.sql("""
                INSERT INTO factory_pipeline_runs (
                    run_id, task_id, project_id, triggered_by_actor_id,
                    producer_provider_id, reviewer_provider_id, workspace_mode,
                    branch_name, base_commit_sha, final_commit_sha, final_revision_id,
                    rounds_executed, max_rounds, status,
                    pr_proposal_title, pr_proposal_summary, unified_diff,
                    test_command, test_output, security_scan_json,
                    independent_review_notes, limitations, generated_files_json,
                    started_at, completed_at
                ) VALUES (
                    :runId, :taskId, :projectId, :triggeredBy,
                    :producer, :reviewer, :workspaceMode,
                    :branch, :baseSha, :finalSha, :finalRevId,
                    :roundsExecuted, :maxRounds, :status,
                    :prTitle, :prSummary, :diff,
                    :testCmd, :testOut, :secJson,
                    :reviewNotes, :limitations, :generatedFilesJson,
                    :startedAt, :completedAt
                )
                """)
                .param("runId", run.runId())
                .param("taskId", run.taskId())
                .param("projectId", run.projectId())
                .param("triggeredBy", run.triggeredByActorId())
                .param("producer", run.producerProviderId())
                .param("reviewer", run.reviewerProviderId())
                .param("workspaceMode", run.workspaceMode())
                .param("branch", run.branchName())
                .param("baseSha", run.baseCommitSha())
                .param("finalSha", run.finalCommitSha())
                .param("finalRevId", run.finalRevisionId())
                .param("roundsExecuted", run.roundsExecuted())
                .param("maxRounds", run.maxRounds())
                .param("status", run.status())
                .param("prTitle", run.prProposalTitle())
                .param("prSummary", run.prProposalSummary())
                .param("diff", run.unifiedDiff())
                .param("testCmd", run.testCommand())
                .param("testOut", run.testOutput())
                .param("secJson", run.securityScanJson())
                .param("reviewNotes", run.independentReviewNotes())
                .param("limitations", run.limitations())
                .param("generatedFilesJson", run.generatedFilesJson())
                .param("startedAt", Timestamp.from(run.startedAt()))
                .param("completedAt", Timestamp.from(run.completedAt()))
                .update();
    }

    public List<PipelineRunRecord> findByTaskId(String taskId) {
        return jdbc.sql("SELECT * FROM factory_pipeline_runs WHERE task_id = :taskId ORDER BY started_at DESC")
                .param("taskId", taskId)
                .query(this::mapRow)
                .list();
    }

    public Optional<PipelineRunRecord> findByTaskIdAndRunId(String taskId, String runId) {
        return jdbc.sql("SELECT * FROM factory_pipeline_runs WHERE task_id = :taskId AND run_id = :runId")
                .param("taskId", taskId)
                .param("runId", runId)
                .query(this::mapRow)
                .optional();
    }

    private PipelineRunRecord mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new PipelineRunRecord(
                rs.getString("run_id"),
                rs.getString("task_id"),
                rs.getString("project_id"),
                rs.getString("triggered_by_actor_id"),
                rs.getString("producer_provider_id"),
                rs.getString("reviewer_provider_id"),
                rs.getString("workspace_mode"),
                rs.getString("branch_name"),
                rs.getString("base_commit_sha"),
                rs.getString("final_commit_sha"),
                rs.getString("final_revision_id"),
                rs.getInt("rounds_executed"),
                rs.getInt("max_rounds"),
                rs.getString("status"),
                rs.getString("pr_proposal_title"),
                rs.getString("pr_proposal_summary"),
                rs.getString("unified_diff"),
                rs.getString("test_command"),
                rs.getString("test_output"),
                rs.getString("security_scan_json"),
                rs.getString("independent_review_notes"),
                rs.getString("limitations"),
                rs.getString("generated_files_json"),
                rs.getTimestamp("started_at").toInstant(),
                rs.getTimestamp("completed_at").toInstant()
        );
    }

    public record PipelineRunRecord(
            String runId,
            String taskId,
            String projectId,
            String triggeredByActorId,
            String producerProviderId,
            String reviewerProviderId,
            String workspaceMode,
            String branchName,
            String baseCommitSha,
            String finalCommitSha,
            String finalRevisionId,
            int roundsExecuted,
            int maxRounds,
            String status,
            String prProposalTitle,
            String prProposalSummary,
            String unifiedDiff,
            String testCommand,
            String testOutput,
            String securityScanJson,
            String independentReviewNotes,
            String limitations,
            String generatedFilesJson,
            Instant startedAt,
            Instant completedAt
    ) {
    }
}
