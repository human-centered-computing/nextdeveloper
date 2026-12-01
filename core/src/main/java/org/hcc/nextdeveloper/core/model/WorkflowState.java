package org.hcc.nextdeveloper.core.model;

/**
 * Explicit task lifecycle states defined in core/TASK-ROLE-CONTRACT.md and ND-01.
 * DELIVERED is a simulated domain state in the Phase A pilot, not production deployment.
 */
public enum WorkflowState {
    PROPOSED,
    SCOPED,
    ASSIGNED,
    IN_PROGRESS,
    SUBMITTED,
    INDEPENDENT_REVIEW,
    HUMAN_APPROVED,
    DELIVERED,
    CHANGES_REQUESTED,
    BLOCKED,
    CANCELLED;

    public boolean isTerminal() {
        return this == DELIVERED || this == CANCELLED;
    }
}
