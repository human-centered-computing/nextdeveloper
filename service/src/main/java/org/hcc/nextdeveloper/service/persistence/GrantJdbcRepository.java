package org.hcc.nextdeveloper.service.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.hcc.nextdeveloper.core.model.ActionType;
import org.hcc.nextdeveloper.core.model.DataClassification;
import org.hcc.nextdeveloper.core.model.PermissionGrant;
import org.hcc.nextdeveloper.core.model.Role;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class GrantJdbcRepository {

    private final JdbcClient jdbc;
    private final ObjectMapper objectMapper;

    public GrantJdbcRepository(JdbcClient jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    public void save(PermissionGrant grant) {
        jdbc.sql("""
                INSERT INTO permission_grants (
                    grant_id, actor_id, project_id, role, allowed_actions_json, allowed_classes_json,
                    assignment_id, issued_at, expires_at, revoked, issued_by_human_id
                ) VALUES (
                    :grantId, :actorId, :projectId, :role, :actionsJson, :classesJson,
                    :assignmentId, :issuedAt, :expiresAt, :revoked, :issuedByHumanId
                )
                """)
                .param("grantId", grant.grantId())
                .param("actorId", grant.actorId())
                .param("projectId", grant.projectId())
                .param("role", grant.role().name())
                .param("actionsJson", toJson(grant.allowedActions()))
                .param("classesJson", toJson(grant.allowedClassifications()))
                .param("assignmentId", grant.assignmentId())
                .param("issuedAt", Timestamp.from(grant.issuedAt()))
                .param("expiresAt", Timestamp.from(grant.expiresAt()))
                .param("revoked", grant.revoked())
                .param("issuedByHumanId", grant.issuedByHumanId())
                .update();
    }

    public boolean exists(String grantId) {
        Integer count = jdbc.sql("SELECT COUNT(*) FROM permission_grants WHERE grant_id = :grantId")
                .param("grantId", grantId)
                .query(Integer.class)
                .single();
        return count != null && count > 0;
    }

    public Optional<PermissionGrant> findById(String grantId) {
        return jdbc.sql("SELECT * FROM permission_grants WHERE grant_id = :grantId")
                .param("grantId", grantId)
                .query((rs, rowNum) -> mapRow(
                        rs.getString("grant_id"),
                        rs.getString("actor_id"),
                        rs.getString("project_id"),
                        rs.getString("role"),
                        rs.getString("allowed_actions_json"),
                        rs.getString("allowed_classes_json"),
                        rs.getString("assignment_id"),
                        rs.getTimestamp("issued_at").toInstant(),
                        rs.getTimestamp("expires_at").toInstant(),
                        rs.getBoolean("revoked"),
                        rs.getString("issued_by_human_id")
                ))
                .optional();
    }

    public List<PermissionGrant> findByActorId(String actorId) {
        return jdbc.sql("SELECT * FROM permission_grants WHERE actor_id = :actorId AND grant_id NOT LIKE 'delegation-%' ORDER BY issued_at ASC")
                .param("actorId", actorId)
                .query((rs, rowNum) -> mapRow(
                        rs.getString("grant_id"),
                        rs.getString("actor_id"),
                        rs.getString("project_id"),
                        rs.getString("role"),
                        rs.getString("allowed_actions_json"),
                        rs.getString("allowed_classes_json"),
                        rs.getString("assignment_id"),
                        rs.getTimestamp("issued_at").toInstant(),
                        rs.getTimestamp("expires_at").toInstant(),
                        rs.getBoolean("revoked"),
                        rs.getString("issued_by_human_id")
                ))
                .list();
    }

    public int revoke(String grantId) {
        return jdbc.sql("UPDATE permission_grants SET revoked = TRUE WHERE grant_id = :grantId")
                .param("grantId", grantId)
                .update();
    }

    private PermissionGrant mapRow(
            String grantId, String actorId, String projectId, String role,
            String actionsJson, String classesJson, String assignmentId,
            Instant issuedAt, Instant expiresAt, boolean revoked, String issuedByHumanId
    ) {
        return new PermissionGrant(
                grantId,
                actorId,
                projectId,
                Role.valueOf(role),
                fromJson(actionsJson, new TypeReference<Set<ActionType>>() {}),
                fromJson(classesJson, new TypeReference<Set<DataClassification>>() {}),
                assignmentId,
                issuedAt,
                expiresAt,
                revoked,
                issuedByHumanId
        );
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed serializing grant field", e);
        }
    }

    private <T> T fromJson(String json, TypeReference<T> ref) {
        try {
            return objectMapper.readValue(json, ref);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed deserializing grant field", e);
        }
    }
}
