package org.hcc.nextdeveloper.core.model;

import java.math.BigDecimal;
import java.util.Set;
import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.hcc.nextdeveloper.core.exception.DomainRuleException.ErrorCode;

/**
 * Immutable task specification captured at intake and scope definition.
 */
public record TaskSpec(
        String taskId,
        String requestId,
        String projectId,
        String repositoryRef,
        String sourceRevision,
        String title,
        String naturalLanguageNeed,
        String purpose,
        String benefitHypothesis,
        String acceptanceCriteria,
        String acceptanceCriteriaVersion,
        DataClassification dataClassification,
        String approvedScope,
        BigDecimal budgetLimitUsd,
        int timeLimitMinutes,
        String accountableHumanId,
        Role requiredRole,
        String securityPolicyRevision,
        Set<CheckType> requiredChecks,
        boolean humanApprovalRequired
) {
    public TaskSpec {
        if (isBlank(taskId) || isBlank(requestId) || isBlank(projectId)) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "taskId, requestId, and projectId are required");
        }
        if (isBlank(repositoryRef) || isBlank(sourceRevision)) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "repositoryRef and sourceRevision are required");
        }
        if (isBlank(title) || isBlank(naturalLanguageNeed) || isBlank(purpose) || isBlank(benefitHypothesis)) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "title, need, purpose, and benefitHypothesis are required");
        }
        if (isBlank(acceptanceCriteria) || isBlank(acceptanceCriteriaVersion)) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "acceptanceCriteria and version are required");
        }
        if (dataClassification == null || requiredRole == null) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "dataClassification and requiredRole are required");
        }
        if (isBlank(approvedScope) || isBlank(accountableHumanId) || isBlank(securityPolicyRevision)) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "approvedScope, accountableHumanId, and securityPolicyRevision are required");
        }
        if (budgetLimitUsd == null || budgetLimitUsd.signum() < 0) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "budgetLimitUsd must be non-negative");
        }
        if (timeLimitMinutes <= 0) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "timeLimitMinutes must be positive");
        }
        if (requiredChecks == null || requiredChecks.isEmpty()) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR, "At least one required independent check must be configured");
        }
        requiredChecks = Set.copyOf(requiredChecks);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
