package org.hcc.nextdeveloper.service.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.hcc.nextdeveloper.core.contracts.AiCapability;
import org.hcc.nextdeveloper.core.model.ActionType;
import org.hcc.nextdeveloper.core.model.AssignmentMode;
import org.hcc.nextdeveloper.core.model.CheckOutcome;
import org.hcc.nextdeveloper.core.model.CheckType;
import org.hcc.nextdeveloper.core.model.ContributionSegment;
import org.hcc.nextdeveloper.core.model.DataClassification;
import org.hcc.nextdeveloper.core.model.DecisionType;
import org.hcc.nextdeveloper.core.model.ParticipantSegment;
import org.hcc.nextdeveloper.core.model.Role;

public final class ApiDtos {

    private ApiDtos() {
    }

    public record ProposeTaskRequest(
            String eventId,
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
            Boolean humanApprovalRequired
    ) {
    }

    public record ScopeApprovalRequest(
            String eventId,
            String rationale
    ) {
    }

    public record AssignTaskRequest(
            String eventId,
            String assignmentId,
            AssignmentMode mode,
            List<ParticipantSegment> participants,
            String accountableHumanId,
            Instant expiresAt
    ) {
    }

    public record StartWorkRequest(
            String eventId
    ) {
    }

    public record ExecuteAiRequest(
            String requestId,
            String providerId,
            Role role,
            String promptSummary,
            Set<AiCapability> requiredCapabilities,
            Integer maxAttempts
    ) {
    }

    public record SubmitRevisionRequest(
            String eventId,
            String artifactId,
            String revisionId,
            String contentDigest,
            List<ContributionSegment> contributors,
            String summary
    ) {
    }

    public record IndependentCheckRequest(
            String eventId,
            String revisionId,
            CheckType checkType,
            CheckOutcome outcome,
            String summary,
            String reproducibleCommand
    ) {
    }

    public record HumanDecisionRequest(
            String eventId,
            String revisionId,
            DecisionType decisionType,
            String rationale,
            String limitations
    ) {
    }

    public record DeliverRequest(
            String eventId,
            String revisionId,
            String deliveryNote
    ) {
    }

    public record IssueGrantRequest(
            String grantId,
            String actorId,
            String projectId,
            Role role,
            Set<ActionType> allowedActions,
            Set<DataClassification> allowedClassifications,
            String assignmentId,
            Instant expiresAt
    ) {
    }

    public record RunPipelineRequest(
            String producerProviderId,
            String reviewerProviderId,
            Integer maxRounds,
            Boolean simulateInitialTestFailure
    ) {
    }
}
