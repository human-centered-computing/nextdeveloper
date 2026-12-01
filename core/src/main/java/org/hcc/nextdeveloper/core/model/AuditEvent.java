package org.hcc.nextdeveloper.core.model;

import java.time.Instant;

/**
 * Immutable audit trail entry recorded on every state transition and governance event.
 */
public record AuditEvent(
        String eventId,
        String taskId,
        String projectId,
        String eventType,
        String actorId,
        ActorType actorType,
        WorkflowState fromState,
        WorkflowState toState,
        String revisionId,
        String summary,
        String payloadDigest,
        Instant occurredAt
) {
}
