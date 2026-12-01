package org.hcc.nextdeveloper.core.model;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.hcc.nextdeveloper.core.exception.DomainRuleException.ErrorCode;

/**
 * Scoped, expiring task assignment supporting HUMAN_ONLY, AI_ONLY, and HYBRID modes
 * with distinct named participants and an accountable human maintainer.
 */
public record TaskAssignment(
        String assignmentId,
        String taskId,
        String projectId,
        AssignmentMode mode,
        List<ParticipantSegment> participants,
        String accountableHumanId,
        String assignedByActorId,
        Instant assignedAt,
        Instant expiresAt
) {
    public TaskAssignment {
        if (assignmentId == null || assignmentId.isBlank()) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "assignmentId must not be blank");
        }
        if (taskId == null || taskId.isBlank()) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "taskId must not be blank");
        }
        if (projectId == null || projectId.isBlank()) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "projectId must not be blank");
        }
        if (mode == null) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "mode must not be null");
        }
        if (participants == null || participants.isEmpty()) {
            throw new DomainRuleException(ErrorCode.INVALID_ASSIGNMENT, "participants must not be empty");
        }
        if (accountableHumanId == null || accountableHumanId.isBlank()) {
            throw new DomainRuleException(ErrorCode.INVALID_ASSIGNMENT, "accountableHumanId is required");
        }
        if (assignedByActorId == null || assignedByActorId.isBlank()) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "assignedByActorId must not be blank");
        }
        if (assignedAt == null || expiresAt == null || !expiresAt.isAfter(assignedAt)) {
            throw new DomainRuleException(ErrorCode.INVALID_ASSIGNMENT, "expiresAt must be after assignedAt");
        }

        participants = List.copyOf(participants);

        Set<String> distinctIds = new HashSet<>();
        boolean hasHuman = false;
        boolean hasAi = false;
        for (ParticipantSegment segment : participants) {
            if (!distinctIds.add(segment.actorId())) {
                throw new DomainRuleException(
                        ErrorCode.INVALID_ASSIGNMENT,
                        "Duplicate participant actorId in assignment: " + segment.actorId()
                );
            }
            if (segment.actorType() == ActorType.HUMAN) {
                hasHuman = true;
            } else {
                hasAi = true;
            }
        }

        switch (mode) {
            case HUMAN_ONLY -> {
                if (hasAi || !hasHuman) {
                    throw new DomainRuleException(
                            ErrorCode.INVALID_ASSIGNMENT,
                            "HUMAN_ONLY assignment must contain only human participants"
                    );
                }
            }
            case AI_ONLY -> {
                if (hasHuman || !hasAi) {
                    throw new DomainRuleException(
                            ErrorCode.INVALID_ASSIGNMENT,
                            "AI_ONLY assignment must contain only AI workload participants"
                    );
                }
            }
            case HYBRID -> {
                if (!hasHuman || !hasAi) {
                    throw new DomainRuleException(
                            ErrorCode.INVALID_ASSIGNMENT,
                            "HYBRID assignment must include both distinct human and AI participants"
                    );
                }
            }
        }
    }

    public boolean isExpiredAt(Instant now) {
        return !now.isBefore(expiresAt);
    }

    public boolean includesActor(String actorId) {
        return participants.stream().anyMatch(p -> p.actorId().equals(actorId));
    }
}
