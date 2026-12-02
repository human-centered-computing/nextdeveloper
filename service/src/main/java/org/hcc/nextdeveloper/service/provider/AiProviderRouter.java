package org.hcc.nextdeveloper.service.provider;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.hcc.nextdeveloper.core.contracts.AiCapability;
import org.hcc.nextdeveloper.core.contracts.AiExecutionRequest;
import org.hcc.nextdeveloper.core.contracts.AiExecutionResult;
import org.hcc.nextdeveloper.core.contracts.AiProviderAdapter;
import org.hcc.nextdeveloper.core.contracts.AiProviderDescriptor;
import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.hcc.nextdeveloper.core.exception.DomainRuleException.ErrorCode;
import org.springframework.stereotype.Service;

/**
 * Provider-neutral AI router enforcing capability matching, data classification policy,
 * budget ceilings, and bounded retries (fail closed on any unsupported requirement).
 */
@Service
public class AiProviderRouter {

    private final Map<String, AiProviderAdapter> adapters = new LinkedHashMap<>();

    public AiProviderRouter(List<AiProviderAdapter> adapterList) {
        for (AiProviderAdapter adapter : adapterList) {
            adapters.put(adapter.descriptor().providerId(), adapter);
        }
    }

    public Collection<AiProviderDescriptor> listProviders() {
        return adapters.values().stream()
                .map(AiProviderAdapter::descriptor)
                .toList();
    }

    public AiExecutionResult executeWithProvider(String providerId, AiExecutionRequest request) {
        AiProviderAdapter adapter = adapters.get(providerId);
        if (adapter == null) {
            throw new DomainRuleException(
                    ErrorCode.CAPABILITY_UNSUPPORTED,
                    "Unknown or unapproved AI provider: " + providerId
            );
        }
        AiProviderDescriptor desc = adapter.descriptor();

        // Fail closed on disallowed data classification (e.g. RESTRICTED never transmitted).
        if (!desc.allowedClassifications().contains(request.dataClassification())) {
            throw new DomainRuleException(
                    ErrorCode.DATA_POLICY_VIOLATION,
                    "Provider '" + providerId + "' is not authorized for data classification " + request.dataClassification()
            );
        }

        // Fail closed on any unsupported required capability.
        for (AiCapability capability : request.requiredCapabilities()) {
            if (!desc.supportedCapabilities().contains(capability)) {
                throw new DomainRuleException(
                        ErrorCode.CAPABILITY_UNSUPPORTED,
                        "Provider '" + providerId + "' does not support required capability " + capability
                );
            }
        }

        // Enforce budget limit.
        if (request.budgetLimitUsd().compareTo(desc.maxCostPerCallUsd()) < 0) {
            throw new DomainRuleException(
                    ErrorCode.VALIDATION_ERROR,
                    "Task budget limit (" + request.budgetLimitUsd() + ") is below provider max call cost ("
                            + desc.maxCostPerCallUsd() + ")"
            );
        }

        // Enforce bounded retry ceiling.
        int boundedAttempts = Math.max(1, Math.min(request.maxAttempts(), desc.maxRetries()));
        RuntimeException lastError = null;
        for (int attempt = 1; attempt <= boundedAttempts; attempt++) {
            try {
                return adapter.execute(request);
            } catch (RuntimeException ex) {
                lastError = ex;
            }
        }
        throw new DomainRuleException(
                ErrorCode.CAPABILITY_UNSUPPORTED,
                "Provider '" + providerId + "' failed after " + boundedAttempts + " bounded attempts: "
                        + (lastError != null ? lastError.getMessage() : "unknown")
        );
    }
}
