package org.hcc.nextdeveloper.core.contracts;

import java.math.BigDecimal;
import java.util.Set;
import org.hcc.nextdeveloper.core.model.DataClassification;
import org.hcc.nextdeveloper.core.model.Role;

public record AiExecutionRequest(
        String requestId,
        String taskId,
        String projectId,
        String sourceRevision,
        Role role,
        String promptSummary,
        Set<AiCapability> requiredCapabilities,
        DataClassification dataClassification,
        BigDecimal budgetLimitUsd,
        int maxAttempts
) {
    public AiExecutionRequest {
        requiredCapabilities = Set.copyOf(requiredCapabilities);
    }
}
