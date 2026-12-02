package org.hcc.nextdeveloper.core.contracts;

/**
 * Provider-neutral execution port (ND-04 / NextAI-compatible seam).
 * Core has no dependency on any concrete model vendor or SDK.
 */
public interface AiProviderAdapter {
    AiProviderDescriptor descriptor();

    AiExecutionResult execute(AiExecutionRequest request);
}
