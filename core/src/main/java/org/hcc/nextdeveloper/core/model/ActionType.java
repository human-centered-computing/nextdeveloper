package org.hcc.nextdeveloper.core.model;

/**
 * Authorized workflow and governance actions constrained by scoped PermissionGrants.
 */
public enum ActionType {
    READ_TASK,
    PROPOSE_TASK,
    APPROVE_SCOPE,
    ISSUE_GRANT,
    REVOKE_GRANT,
    ASSIGN_TASK,
    START_WORK,
    EXECUTE_AI,
    SUBMIT_REVISION,
    RECORD_INDEPENDENT_CHECK,
    REQUEST_CHANGES,
    APPROVE_HUMAN_DECISION,
    DELIVER_SIMULATED,
    STOP_OR_BLOCK,
    CANCEL_TASK
}
