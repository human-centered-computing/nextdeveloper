package org.hcc.nextdeveloper.core.contracts;

import java.math.BigDecimal;
import java.util.Set;
import org.hcc.nextdeveloper.core.model.DataClassification;

/**
 * Provider-neutral metadata describing an AI execution adapter's capabilities,
 * data-policy boundaries, and non-secret configuration reference (ND-04).
 */
public record AiProviderDescriptor(
        String providerId,
        String displayName,
        String modelVersion,
        boolean mockOnly,
        Set<AiCapability> supportedCapabilities,
        Set<DataClassification> allowedClassifications,
        BigDecimal maxCostPerCallUsd,
        int maxRetries,
        String secretReferenceName,
        boolean enabled
) {
    public AiProviderDescriptor(String id,String name,String model,boolean mock,Set<AiCapability> capabilities,
            Set<DataClassification> classes,BigDecimal cost,int retries,String reference) {
        this(id,name,model,mock,capabilities,classes,cost,retries,reference,true);
    }
    public AiProviderDescriptor {
        supportedCapabilities = Set.copyOf(supportedCapabilities);
        allowedClassifications = Set.copyOf(allowedClassifications);
    }
}
