package org.hcc.nextdeveloper.service.application;

import org.hcc.nextdeveloper.core.model.TaskSpec;
import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.hcc.nextdeveloper.core.exception.DomainRuleException.ErrorCode;

/** Single source-code destination; a product owns one top-level application folder. */
public final class NextCodeTarget {
    public static final String REPOSITORY = "human-centered-computing/nextcode";
    private NextCodeTarget() {}

    public static String applicationName(TaskSpec spec) {
        // Existing scoped tasks retain their repository's stable application name.
        String name = REPOSITORY.equals(spec.repositoryRef()) ? spec.title()
                : spec.repositoryRef().substring(spec.repositoryRef().lastIndexOf('/') + 1);
        return validate(name);
    }

    public static String validate(String name) {
        if (name == null || !name.matches("[A-Za-z][A-Za-z0-9_-]{1,63}")
                || java.util.Set.of("tools", "tests", "docs", "security").contains(name.toLowerCase(java.util.Locale.ROOT))) {
            throw new DomainRuleException(ErrorCode.VALIDATION_ERROR,
                    "NextCode requires a stable application name (2-64 ASCII letters, digits, _ or -); for a NextCode task use the application name as its title");
        }
        // HCC module names normalize to the existing NextCode folder convention.
        if (name.toLowerCase(java.util.Locale.ROOT).startsWith("next") && name.length() > 4) {
            for (String known : java.util.List.of("NextAI", "NextContribution", "NextDeveloper", "NextHuman", "NextID", "NextLedger", "NextLife", "NextLog", "NextOpenSource", "NextOrg", "NextProject", "NextResult", "NextRole", "NextSupport", "NextVoice")) {
                if (known.equalsIgnoreCase(name)) return known;
            }
        }
        return name;
    }
}
