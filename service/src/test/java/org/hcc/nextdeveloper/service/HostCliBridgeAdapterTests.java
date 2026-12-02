package org.hcc.nextdeveloper.service;

import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.Set;
import org.hcc.nextdeveloper.core.contracts.AiCapability;
import org.hcc.nextdeveloper.core.contracts.AiExecutionRequest;
import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.hcc.nextdeveloper.core.exception.DomainRuleException.ErrorCode;
import org.hcc.nextdeveloper.core.model.DataClassification;
import org.hcc.nextdeveloper.core.model.Role;
import org.hcc.nextdeveloper.service.provider.AiProviderRouter;
import org.hcc.nextdeveloper.service.security.ActorAuthenticationService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class HostCliBridgeAdapterTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AiProviderRouter aiProviderRouter;

    @Test
    @DisplayName("CLI bridge registers codex-cli and gemini-cli providers and exposes unconfigured status")
    void providersAndIntegrationStatusExposeCliBridge() throws Exception {
        mockMvc.perform(get("/api/v1/integrations/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cliBridge.configured", is(false)))
                .andExpect(jsonPath("$.cliBridge.status", is("UNCONFIGURED")))
                .andExpect(jsonPath("$.isolatedTestRunner.configured", is(false)))
                .andExpect(jsonPath("$.isolatedTestRunner.status", is("UNCONFIGURED")))
                .andExpect(jsonPath("$.aiProviders.cliBridgeConfigured", is(false)))
                .andExpect(jsonPath("$.aiProviders.registeredMockAdapters", hasItems("codex-cli", "gemini-cli")));

        mockMvc.perform(get("/api/v1/providers")
                        .header(ActorAuthenticationService.HEADER_ACTOR_ID, "human-maintainer-1")
                        .header(ActorAuthenticationService.HEADER_ACTOR_TOKEN, "pilot-maint-token-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.providerId=='codex-cli')].secretReferenceName",
                        hasItems("env://NEXTDEVELOPER_CLI_BRIDGE_TOKEN")))
                .andExpect(jsonPath("$[?(@.providerId=='gemini-cli')].secretReferenceName",
                        hasItems("env://NEXTDEVELOPER_CLI_BRIDGE_TOKEN")));

        mockMvc.perform(get("/api/v1/roles"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()", is(12)))
                .andExpect(jsonPath("$[?(@.role=='ANALYST')].repositoryRef",
                        hasItems("human-centered-computing/nextroadmap")))
                .andExpect(jsonPath("$[?(@.role=='HUMAN_APPROVER')].repositoryRef",
                        hasItems("human-centered-computing/nextapproval")));

        mockMvc.perform(get("/api/v1/github/workspaces")
                        .header(ActorAuthenticationService.HEADER_ACTOR_ID, "human-maintainer-1")
                        .header(ActorAuthenticationService.HEADER_ACTOR_TOKEN, "pilot-maint-token-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCanonicalRoles", is(12)))
                .andExpect(jsonPath("$.allowedOwners", hasItems("human-centered-computing")));
    }

    @Test
    @DisplayName("codex-cli and gemini-cli reject RESTRICTED data classification and fail closed when unconfigured")
    void cliAdaptersEnforceDataClassificationAndFailClosed() {
        AiExecutionRequest restrictedReq = new AiExecutionRequest(
                "req-restricted-1", "task-cli-1", "proj-nextcode-synthetic",
                "1111111111111111111111111111111111111111", Role.DEVELOPER, "Restricted task",
                Set.of(AiCapability.CODE_GENERATION), DataClassification.RESTRICTED,
                new BigDecimal("1.00"), 1
        );
        DomainRuleException dataEx = assertThrows(DomainRuleException.class,
                () -> aiProviderRouter.executeWithProvider("codex-cli", restrictedReq));
        assertEquals(ErrorCode.DATA_POLICY_VIOLATION, dataEx.getCode());

        AiExecutionRequest internalReq = new AiExecutionRequest(
                "req-internal-1", "task-cli-2", "proj-nextcode-synthetic",
                "1111111111111111111111111111111111111111", Role.DEVELOPER, "Internal task",
                Set.of(AiCapability.CODE_GENERATION), DataClassification.INTERNAL,
                new BigDecimal("1.00"), 1
        );
        DomainRuleException codexEx = assertThrows(DomainRuleException.class,
                () -> aiProviderRouter.executeWithProvider("codex-cli", internalReq));
        assertEquals(ErrorCode.CAPABILITY_UNSUPPORTED, codexEx.getCode());

        DomainRuleException geminiEx = assertThrows(DomainRuleException.class,
                () -> aiProviderRouter.executeWithProvider("gemini-cli", internalReq));
        assertEquals(ErrorCode.CAPABILITY_UNSUPPORTED, geminiEx.getCode());
    }
}
