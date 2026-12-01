package org.hcc.nextdeveloper.core.exception;

/**
 * Domain rule violation raised when an authorization, workflow, revision,
 * attribution, or replay invariant fails.
 */
public class DomainRuleException extends RuntimeException {

    public enum ErrorCode {
        UNAUTHORIZED,
        EXPIRED_GRANT,
        WRONG_PROJECT,
        SELF_APPROVAL_FORBIDDEN,
        AI_DECISION_FORBIDDEN,
        STALE_REVISION,
        CHECK_UNAVAILABLE,
        CHECK_FAILED,
        REQUIRED_CHECKS_INCOMPLETE,
        CONFLICTING_REPLAY,
        INVALID_STATE_TRANSITION,
        INVALID_ASSIGNMENT,
        INVALID_ATTRIBUTION,
        TASK_ALREADY_TERMINAL,
        VALIDATION_ERROR,
        CAPABILITY_UNSUPPORTED,
        DATA_POLICY_VIOLATION
    }

    private final ErrorCode code;

    public DomainRuleException(ErrorCode code, String message) {
        super(message);
        this.code = code;
    }

    public ErrorCode getCode() {
        return code;
    }
}
