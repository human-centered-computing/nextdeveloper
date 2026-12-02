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
 * Synthetic mock adapter simulating a code-focused AI provider (ND-04).
 * Performs zero external network calls and uses no live credentials.
 */
@Component
public class MockCodexProviderAdapter implements AiProviderAdapter {

    private static final AiProviderDescriptor DESCRIPTOR = new AiProviderDescriptor(
            "mock-codex",
            "Mock Codex Execution Adapter (Synthetic Pilot Only)",
            "mock-codex-sim-1.0",
            true,
            Set.of(AiCapability.REASONING, AiCapability.CODE_GENERATION, AiCapability.TEST_GENERATION),
            Set.of(DataClassification.PUBLIC, DataClassification.INTERNAL),
            new BigDecimal("0.50"),
            2,
            "env://NEXTAI_CODEX_API_KEY_REF_UNUSED_IN_MOCK"
    );

    private final Clock clock;

    public MockCodexProviderAdapter(Clock clock) {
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
                new BigDecimal("0.05"),
                "[MOCK-CODEX] Proposed synthetic patch and unit test plan for task " + request.taskId(),
                digest,
                "Mock provider output only; no live model invoked, not human authorship proof, requires independent review.",
                clock.instant()
        );
    }
}
