package org.hcc.nextdeveloper.service.provider;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.Set;
import org.hcc.nextdeveloper.core.contracts.AiCapability;
import org.hcc.nextdeveloper.core.contracts.AiExecutionRequest;
import org.hcc.nextdeveloper.core.contracts.AiExecutionResult;
import org.hcc.nextdeveloper.core.contracts.AiProviderAdapter;
import org.hcc.nextdeveloper.core.contracts.AiProviderDescriptor;
import org.hcc.nextdeveloper.core.engine.DigestUtils;
import org.hcc.nextdeveloper.core.model.DataClassification;
import org.springframework.stereotype.Component;

/**
 * Second distinct synthetic mock adapter simulating a review/reasoning-focused AI provider (ND-04).
 * Demonstrates switching providers under the identical domain contract with distinct capability/data policy limits.
 */
@Component
public class MockGeminiProviderAdapter implements AiProviderAdapter {

    private static final AiProviderDescriptor DESCRIPTOR = new AiProviderDescriptor(
            "mock-gemini",
            "Mock Gemini Review & Reasoning Adapter (Synthetic Pilot Only)",
            "mock-gemini-sim-2.0",
            true,
            Set.of(AiCapability.REASONING, AiCapability.TECHNICAL_REVIEW, AiCapability.DOCUMENTATION),
            Set.of(DataClassification.PUBLIC, DataClassification.INTERNAL, DataClassification.CONFIDENTIAL),
            new BigDecimal("0.40"),
            2,
            "env://NEXTAI_GEMINI_API_KEY_REF_UNUSED_IN_MOCK"
    );

    private final Clock clock;

    public MockGeminiProviderAdapter(Clock clock) {
        this.clock = clock;
    }

    @Override
    public AiProviderDescriptor descriptor() {
        return DESCRIPTOR;
    }

    @Override
    public AiExecutionResult execute(AiExecutionRequest request) {
        String digest = "sha256:" + DigestUtils.sha256Hex(
                DESCRIPTOR.providerId(), request.taskId(), request.sourceRevision(), request.promptSummary());
        return new AiExecutionResult(
                request.requestId(),
                DESCRIPTOR.providerId(),
                DESCRIPTOR.modelVersion(),
                true,
                1,
                new BigDecimal("0.04"),
                "[MOCK-GEMINI] Technical challenge notes and documentation analysis for task " + request.taskId(),
                digest,
                "Mock provider output only; AI review is evidence only and never final release permission.",
                clock.instant()
        );
    }
}
