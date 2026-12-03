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

    private final NextAiGatewayProviderAdapter gateway;
    private final boolean centralOnly;
    public boolean isCentralOnly(){return centralOnly;}

    private final Map<String, AiProviderAdapter> adapters = new LinkedHashMap<>();

    public AiProviderRouter(List<AiProviderAdapter> adapterList, NextAiGatewayProviderAdapter gateway, @org.springframework.beans.factory.annotation.Value("${nextdeveloper.integrations.nextai.central-only:true}") boolean centralOnly) {
        this.gateway=gateway;this.centralOnly=centralOnly;
        for (AiProviderAdapter adapter : adapterList) {
            adapters.put(adapter.descriptor().providerId(), adapter);
        }
    }

    public Collection<AiProviderDescriptor> listProviders() {
        if(centralOnly)return gateway.centralProviders();
        return adapters.values().stream()
                .map(AiProviderAdapter::descriptor)
                .toList();
    }

    public AiProviderDescriptor requireAvailable(String providerId,org.hcc.nextdeveloper.core.model.DataClassification classification) {
        var descriptor=listProviders().stream().filter(p->p.providerId().equals(providerId)).findFirst()
            .orElseThrow(()->new DomainRuleException(ErrorCode.CAPABILITY_UNSUPPORTED,"Unknown AI route: "+providerId));
        if(!descriptor.enabled())throw new DomainRuleException(ErrorCode.CHECK_UNAVAILABLE,"AI route is unavailable: "+providerId+". Choose an enabled route or human review.");
        if(!descriptor.allowedClassifications().contains(classification))throw new DomainRuleException(ErrorCode.DATA_POLICY_VIOLATION,"AI route is not allowed for this classification");
        return descriptor;
    }
    public AiExecutionResult executeWithProvider(String providerId, AiExecutionRequest request) {
        AiProviderAdapter adapter;
        if(centralOnly){
            var descriptor=gateway.centralProviders().stream().filter(p->p.providerId().equals(providerId)).findFirst().orElseThrow(()->new DomainRuleException(ErrorCode.CAPABILITY_UNSUPPORTED,"Unknown NextAI route: "+providerId));
            adapter=new AiProviderAdapter(){public AiProviderDescriptor descriptor(){return descriptor;}public AiExecutionResult execute(AiExecutionRequest r){return gateway.executeFor(providerId,r);}};
        }else adapter=adapters.get(providerId);
        if (adapter == null) {
            throw new DomainRuleException(
                    ErrorCode.CAPABILITY_UNSUPPORTED,
                    "Unknown or unapproved AI provider: " + providerId
            );
        }
        AiProviderDescriptor desc = adapter.descriptor();
        if(!desc.enabled())throw new DomainRuleException(ErrorCode.CHECK_UNAVAILABLE,"AI route is disabled: "+providerId);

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
