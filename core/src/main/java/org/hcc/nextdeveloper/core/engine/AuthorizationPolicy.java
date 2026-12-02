package org.hcc.nextdeveloper.core.engine;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.hcc.nextdeveloper.core.exception.DomainRuleException.ErrorCode;
import org.hcc.nextdeveloper.core.model.ActionType;
import org.hcc.nextdeveloper.core.model.ActorPrincipal;
import org.hcc.nextdeveloper.core.model.DataClassification;
import org.hcc.nextdeveloper.core.model.FactoryTask;
import org.hcc.nextdeveloper.core.model.PermissionGrant;
import org.hcc.nextdeveloper.core.model.Role;

/**
 * Deny-by-default authorization and separation-of-duties evaluator.
 * Note: Domain-level checks do not replace runtime authentication/IdP enforcement.
 */
public final class AuthorizationPolicy {

    private static final Set<ActionType> HUMAN_ONLY_ACTIONS = Set.of(
            ActionType.APPROVE_SCOPE,
            ActionType.ISSUE_GRANT,
            ActionType.REVOKE_GRANT,
            ActionType.APPROVE_HUMAN_DECISION,
            ActionType.DELIVER_SIMULATED
    );

    public PermissionGrant authorize(
            ActorPrincipal actor,
            Collection<PermissionGrant> grants,
            String projectId,
            ActionType action,
            DataClassification classification,
            String assignmentId,
            Instant now
    ) {
        if (actor == null) {
            throw new DomainRuleException(ErrorCode.UNAUTHORIZED, "Authenticated actor principal is required");
        }
        if (HUMAN_ONLY_ACTIONS.contains(action) && actor.isAiWorkload()) {
            throw new DomainRuleException(
                    ErrorCode.AI_DECISION_FORBIDDEN,
                    "AI workload '" + actor.actorId() + "' cannot perform human-only action " + action
            );
        }

        List<PermissionGrant> actorGrants = grants.stream()
                .filter(g -> g.actorId().equals(actor.actorId()))
                .toList();

        if (actorGrants.isEmpty()) {
            throw new DomainRuleException(
                    ErrorCode.UNAUTHORIZED,
                    "No grants found for actor '" + actor.actorId() + "'"
            );
        }

        List<PermissionGrant> projectGrants = actorGrants.stream()
                .filter(g -> g.projectId().equals(projectId))
                .toList();

        if (projectGrants.isEmpty()) {
            throw new DomainRuleException(
                    ErrorCode.WRONG_PROJECT,
                    "Actor '" + actor.actorId() + "' has no grant for project '" + projectId + "'"
            );
        }

        boolean sawExpiredOrRevokedMatch = false;
        for (PermissionGrant grant : projectGrants) {
            if (actor.isAiWorkload() && grant.role().isHumanOnly()) {
                continue;
            }
            if (!grant.allowedActions().contains(action)) {
                continue;
            }
            if (!grant.allowedClassifications().contains(classification)) {
                continue;
            }
            if (grant.assignmentId() != null && !grant.assignmentId().equals(assignmentId)) {
                continue;
            }
            if (!grant.isActiveAt(now)) {
                sawExpiredOrRevokedMatch = true;
                continue;
            }
            return grant;
        }

        if (sawExpiredOrRevokedMatch) {
            throw new DomainRuleException(
                    ErrorCode.EXPIRED_GRANT,
                    "Matching grant for actor '" + actor.actorId() + "' on project '" + projectId
                            + "' for action " + action + " is expired or revoked"
            );
        }

        throw new DomainRuleException(
                ErrorCode.UNAUTHORIZED,
                "Actor '" + actor.actorId() + "' is not authorized for action " + action
                        + " on project '" + projectId + "' with classification " + classification
        );
    }

    public void assertIndependentReviewerRole(Role role) {
        if (!role.isIndependentReviewRole()) {
            throw new DomainRuleException(
                    ErrorCode.UNAUTHORIZED,
                    "Role " + role + " is not an independent verification/review role"
            );
        }
    }

    public void assertNotAuthorOrConflict(ActorPrincipal actor, FactoryTask task, String revisionId, String operation) {
        Set<String> involvedAuthors = task.getInvolvedAuthorIdsForRevision(revisionId);
        if (involvedAuthors.contains(actor.actorId())) {
            throw new DomainRuleException(
                    ErrorCode.SELF_APPROVAL_FORBIDDEN,
                    "Actor '" + actor.actorId() + "' participated in authoring/uploading revision '"
                            + revisionId + "' and cannot perform " + operation + " even with multiple roles"
            );
        }
    }
}
