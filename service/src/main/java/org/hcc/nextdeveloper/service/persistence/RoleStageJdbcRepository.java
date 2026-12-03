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
public class RoleStageJdbcRepository {

    private final JdbcClient jdbc;

    public RoleStageJdbcRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @org.springframework.transaction.annotation.Transactional
    public void upsert(RoleStageRecord stage) {
        jdbc.sql("""
                INSERT INTO factory_role_stage_history
                (snapshot_id, task_id, stage_order, role, status, artifact_content,
                 provider_id, published_commit_sha, created_at)
                VALUES (:id, :task, :ord, :role, :status, :content, :provider, :sha, :at)
                """)
                .param("id", java.util.UUID.randomUUID().toString()).param("task", stage.taskId())
                .param("ord", stage.stageOrder()).param("role", stage.role()).param("status", stage.status())
                .param("content", stage.artifactContent()).param("provider", stage.providerId())
                .param("sha", stage.publishedCommitSha()).param("at", Timestamp.from(stage.updatedAt())).update();
        Integer exists = jdbc.sql("SELECT COUNT(*) FROM factory_role_stages WHERE task_id = :taskId AND stage_order = :ord")
                .param("taskId", stage.taskId())
                .param("ord", stage.stageOrder())
                .query(Integer.class)
                .single();
        if (exists != null && exists > 0) {
            jdbc.sql("""
                    UPDATE factory_role_stages
                       SET repository_ref = :repoRef,
                           target_path = :targetPath,
                           status = :status,
                           provider_id = :providerId,
                           artifact_summary = :summary,
                           artifact_content = :content,
                           published_branch = COALESCE(:pubBranch, published_branch),
                           published_commit_sha = COALESCE(:pubSha, published_commit_sha),
                           published_url = COALESCE(:pubUrl, published_url),
                           updated_at = :updatedAt
                     WHERE task_id = :taskId AND stage_order = :ord
                    """)
                    .param("repoRef", stage.repositoryRef())
                    .param("targetPath", stage.targetPath())
                    .param("status", stage.status())
                    .param("providerId", stage.providerId())
                    .param("summary", stage.artifactSummary())
                    .param("content", stage.artifactContent())
                    .param("pubBranch", stage.publishedBranch())
                    .param("pubSha", stage.publishedCommitSha())
                    .param("pubUrl", stage.publishedUrl())
                    .param("updatedAt", Timestamp.from(stage.updatedAt()))
                    .param("taskId", stage.taskId())
                    .param("ord", stage.stageOrder())
                    .update();
            return;
        }
        jdbc.sql("""
                INSERT INTO factory_role_stages (
                    stage_id, task_id, project_id, stage_order, role, workspace_name,
                    repository_ref, target_path, status, provider_id,
                    artifact_summary, artifact_content,
                    published_branch, published_commit_sha, published_url, updated_at
                ) VALUES (
                    :stageId, :taskId, :projectId, :ord, :role, :workspace,
                    :repoRef, :targetPath, :status, :providerId,
                    :summary, :content,
                    :pubBranch, :pubSha, :pubUrl, :updatedAt
                )
                """)
                .param("stageId", stage.stageId())
                .param("taskId", stage.taskId())
                .param("projectId", stage.projectId())
                .param("ord", stage.stageOrder())
                .param("role", stage.role())
                .param("workspace", stage.workspaceName())
                .param("repoRef", stage.repositoryRef())
                .param("targetPath", stage.targetPath())
                .param("status", stage.status())
                .param("providerId", stage.providerId())
                .param("summary", stage.artifactSummary())
                .param("content", stage.artifactContent())
                .param("pubBranch", stage.publishedBranch())
                .param("pubSha", stage.publishedCommitSha())
                .param("pubUrl", stage.publishedUrl())
                .param("updatedAt", Timestamp.from(stage.updatedAt()))
                .update();
    }

    public List<RoleStageRecord> findByTaskId(String taskId) {
        return jdbc.sql("SELECT * FROM factory_role_stages WHERE task_id = :taskId ORDER BY stage_order ASC")
                .param("taskId", taskId)
                .query(this::mapRow)
                .list();
    }

    public Optional<RoleStageRecord> findByTaskIdAndOrder(String taskId, int stageOrder) {
        return jdbc.sql("SELECT * FROM factory_role_stages WHERE task_id = :taskId AND stage_order = :ord")
                .param("taskId", taskId)
                .param("ord", stageOrder)
                .query(this::mapRow)
                .optional();
    }

    private RoleStageRecord mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new RoleStageRecord(
                rs.getString("stage_id"),
                rs.getString("task_id"),
                rs.getString("project_id"),
                rs.getInt("stage_order"),
                rs.getString("role"),
                rs.getString("workspace_name"),
                rs.getString("repository_ref"),
                rs.getString("target_path"),
                rs.getString("status"),
                rs.getString("provider_id"),
                rs.getString("artifact_summary"),
                rs.getString("artifact_content"),
                rs.getString("published_branch"),
                rs.getString("published_commit_sha"),
                rs.getString("published_url"),
                rs.getTimestamp("updated_at").toInstant()
        );
    }

    public record RoleStageRecord(
            String stageId,
            String taskId,
            String projectId,
            int stageOrder,
            String role,
            String workspaceName,
            String repositoryRef,
            String targetPath,
            String status,
            String providerId,
            String artifactSummary,
            String artifactContent,
            String publishedBranch,
            String publishedCommitSha,
            String publishedUrl,
            Instant updatedAt
    ) {
    }
}
