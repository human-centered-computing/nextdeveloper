package org.hcc.nextdeveloper.core.contracts;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Provider-neutral AI execution output. AI output is proposed evidence only,
 * never human authorship proof or release authorization.
 */
public record AiExecutionResult(
        String requestId,
        String providerId,
        String modelVersion,
        boolean mockExecution,
        int attemptsUsed,
        BigDecimal estimatedCostUsd,
        String proposedArtifactSummary,
        String proposedContentDigest,
        String limitations,
        Instant completedAt
) {
}
