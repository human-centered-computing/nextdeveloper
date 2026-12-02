package org.hcc.nextdeveloper.service.provider;

import java.math.BigDecimal;
import java.util.Set;
import org.hcc.nextdeveloper.core.contracts.AiCapability;
import org.hcc.nextdeveloper.core.contracts.AiExecutionRequest;
import org.hcc.nextdeveloper.core.contracts.AiExecutionResult;
import org.hcc.nextdeveloper.core.contracts.AiProviderAdapter;
import org.hcc.nextdeveloper.core.contracts.AiProviderDescriptor;
import org.hcc.nextdeveloper.core.model.DataClassification;
import org.springframework.stereotype.Component;

/**
 * Subscription-backed Codex CLI adapter routed through the loopback-only Host CLI Bridge.
 * Permits PUBLIC and INTERNAL tasks only (never CONFIDENTIAL/RESTRICTED) and fails closed
 * when the bridge or host Codex CLI login is unavailable.
 */
@Component
public class CodexCliProviderAdapter implements AiProviderAdapter {

    private final HostCliBridgeClient bridgeClient;

    public CodexCliProviderAdapter(HostCliBridgeClient bridgeClient) {
        this.bridgeClient = bridgeClient;
    }

    @Override
    public AiProviderDescriptor descriptor() {
        return new AiProviderDescriptor(
                "codex-cli",
                bridgeClient.isConfigured()
                        ? "Host Codex CLI (ChatGPT Subscription via Loopback Bridge — Configured)"
                        : "Host Codex CLI (Unconfigured — set NEXTDEVELOPER_CLI_BRIDGE_URL & TOKEN)",
                "codex-cli",
                false,
                Set.of(AiCapability.REASONING, AiCapability.CODE_GENERATION,
                        AiCapability.TEST_GENERATION, AiCapability.TECHNICAL_REVIEW, AiCapability.DOCUMENTATION),
                Set.of(DataClassification.PUBLIC, DataClassification.INTERNAL),
                new BigDecimal("0.00"),
                1,
                "env://NEXTDEVELOPER_CLI_BRIDGE_TOKEN"
        );
    }

    @Override
    public AiExecutionResult execute(AiExecutionRequest request) {
        return bridgeClient.execute("codex-cli", request, "codex-cli");
    }
}
