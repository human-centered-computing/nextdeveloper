package org.hcc.nextdeveloper.core.model;

import java.time.Instant;
import java.util.Set;
import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.hcc.nextdeveloper.core.exception.DomainRuleException.ErrorCode;

/**
 * Scoped, project-bound, expiring, revocable permission grant.
 * Deny by default: actions, classifications, project, assignment, and expiry must all match.
 */
public record PermissionGrant(
        String grantId,
        String actorId,
        String projectId,
        Role role,
        Set<ActionType> allowedActions,
        Set<DataClassification> allowedClassifications,
        String assignmentId,
        Instant issuedAt,
        Instant expiresAt,
        boolean revoked,
        String issuedByHumanId
) {
    public PermissionGrant {
        if (grantId == null || grantId.isBlank()) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "grantId must not be blank");
        }
        if (actorId == null || actorId.isBlank()) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "actorId must not be blank");
        }
        if (projectId == null || projectId.isBlank()) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "projectId must not be blank");
        }
        if (role == null) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "role must not be null");
        }
        if (allowedActions == null || allowedActions.isEmpty()) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "allowedActions must not be empty");
        }
        if (allowedClassifications == null || allowedClassifications.isEmpty()) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "allowedClassifications must not be empty");
        }
        if (issuedAt == null || expiresAt == null || !expiresAt.isAfter(issuedAt)) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "expiresAt must be strictly after issuedAt");
        }
        if (issuedByHumanId == null || issuedByHumanId.isBlank()) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "issuedByHumanId must not be blank");
        }
        allowedActions = Set.copyOf(allowedActions);
        allowedClassifications = Set.copyOf(allowedClassifications);
    }

    public boolean isExpiredAt(Instant now) {
        return !now.isBefore(expiresAt);
    }

    public boolean isActiveAt(Instant now) {
        return !revoked && !isExpiredAt(now);
    }

    public PermissionGrant withRevoked() {
        return new PermissionGrant(
                grantId, actorId, projectId, role, allowedActions, allowedClassifications,
                assignmentId, issuedAt, expiresAt, true, issuedByHumanId
        );
    }
}
