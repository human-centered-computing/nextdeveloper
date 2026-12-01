package org.hcc.nextdeveloper.service.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Transactional outbox persistence (ND-02) storing domain events atomically
 * within the same database transaction as task state mutations.
 */
@Repository
public class OutboxJdbcRepository {

    private final JdbcClient jdbc;
    private final ObjectMapper objectMapper;

    public OutboxJdbcRepository(JdbcClient jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    public void enqueueIfAbsent(String eventId, String taskId, String projectId, String eventType, Object payload, Instant now) {
        Integer count = jdbc.sql("SELECT COUNT(*) FROM outbox_events WHERE task_id = :taskId AND event_id = :eventId")
                .param("taskId", taskId)
                .param("eventId", eventId)
                .query(Integer.class)
                .single();
        if (count != null && count > 0) {
            return;
        }
        String json;
        try {
            json = objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed serializing outbox event payload", e);
        }
        jdbc.sql("""
                INSERT INTO outbox_events (outbox_id, event_id, task_id, project_id, event_type, payload_json, status, created_at)
                VALUES (:outboxId, :eventId, :taskId, :projectId, :eventType, :payloadJson, 'PENDING', :createdAt)
                """)
                .param("outboxId", "outbox-" + UUID.randomUUID())
                .param("eventId", eventId)
                .param("taskId", taskId)
                .param("projectId", projectId)
                .param("eventType", eventType)
                .param("payloadJson", json)
                .param("createdAt", Timestamp.from(now))
                .update();
    }

    public List<OutboxEventRow> listRecent(int limit) {
        return jdbc.sql("""
                SELECT outbox_id, event_id, task_id, project_id, event_type, payload_json, status, created_at
                  FROM outbox_events
                 ORDER BY created_at DESC
                 LIMIT :limit
                """)
                .param("limit", limit)
                .query((rs, rowNum) -> new OutboxEventRow(
                        rs.getString("outbox_id"),
                        rs.getString("event_id"),
                        rs.getString("task_id"),
                        rs.getString("project_id"),
                        rs.getString("event_type"),
                        rs.getString("payload_json"),
                        rs.getString("status"),
                        rs.getTimestamp("created_at").toInstant()
                ))
                .list();
    }

    public record OutboxEventRow(
            String outboxId,
            String eventId,
            String taskId,
            String projectId,
            String eventType,
            String payloadJson,
            String status,
            Instant createdAt
    ) {
    }
}
