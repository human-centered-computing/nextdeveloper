package org.hcc.nextdeveloper.core.model;

/**
 * Canonical NextDeveloper specialist and governance roles (ND-A03).
 * Roles describe responsibilities, not AI model providers.
 */
public enum Role {
    ORCHESTRATOR(false, false),
    ANALYST(false, false),
    HUMAN_CENTERED_TRANSFORMATION_ARCHITECT(false, false),
    ARCHITECT(false, false),
    UX_UI_DESIGNER(false, false),
    DEVELOPER(false, false),
    OPEN_SOURCE_SPECIALIST(false, false),
    TEST_SPECIALIST(false, true),
    SECURITY_SPECIALIST(false, true),
    AUDITOR(false, true),
    DEVOPS(false, false),
    HUMAN_APPROVER(true, false);

    private final boolean humanOnly;
    private final boolean independentReviewRole;

    Role(boolean humanOnly, boolean independentReviewRole) {
        this.humanOnly = humanOnly;
        this.independentReviewRole = independentReviewRole;
    }

    public boolean isHumanOnly() {
        return humanOnly;
    }

    public boolean isIndependentReviewRole() {
        return independentReviewRole;
    }
}
