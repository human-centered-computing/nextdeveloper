package org.hcc.nextdeveloper.service.provider;

import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.hcc.nextdeveloper.core.exception.DomainRuleException.ErrorCode;
import org.hcc.nextdeveloper.core.model.Role;

/** Preserve complete structured output or fail explicitly; never truncate project JSON. */
public final class ProviderOutput {
    private ProviderOutput() { }
    public static String requireComplete(String text) {
        if (text == null || text.isBlank() || text.length() > 48_000) {
            throw new DomainRuleException(ErrorCode.CAPABILITY_UNSUPPORTED,
                    "Provider output must be nonempty and at most 48000 characters; no partial artifact accepted");
        }
        return text;
    }
    public static String instruction(Role role) {
        return role == Role.DEVELOPER
                ? "You are a scoped NextDeveloper engineer. Follow the requested output schema exactly. Return complete JSON files, not bullet points. /no_think"
                : "You are a scoped NextDeveloper specialist. Produce concise testable review notes and list limitations. /no_think";
    }
}
