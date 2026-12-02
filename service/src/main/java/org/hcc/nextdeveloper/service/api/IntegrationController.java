package org.hcc.nextdeveloper.service.api;

import java.time.Clock;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.hcc.nextdeveloper.core.contracts.AiProviderDescriptor;
import org.hcc.nextdeveloper.core.contracts.NextContributionPort;
import org.hcc.nextdeveloper.core.contracts.NextHumanOversightPort;
import org.hcc.nextdeveloper.core.contracts.NextRoadmapPort;
import org.hcc.nextdeveloper.core.model.ActorPrincipal;
import org.hcc.nextdeveloper.service.application.FactoryWorkflowService;
import org.hcc.nextdeveloper.service.contracts.DeferredNextHumanOversightAdapter;
import org.hcc.nextdeveloper.service.contracts.MockNextContributionAdapter;
import org.hcc.nextdeveloper.service.contracts.NextLogAuditForwarder;
import org.hcc.nextdeveloper.service.persistence.OutboxJdbcRepository;
import org.hcc.nextdeveloper.service.persistence.OutboxJdbcRepository.OutboxEventRow;
import org.hcc.nextdeveloper.service.persistence.TaskJdbcRepository.TaskSummaryRow;
import org.hcc.nextdeveloper.service.provider.AiProviderRouter;
import org.hcc.nextdeveloper.service.provider.HostCliBridgeClient;
import org.hcc.nextdeveloper.service.provider.LocalOpenAiCompatibleProviderAdapter;
import org.hcc.nextdeveloper.service.provider.NextAiGatewayProviderAdapter;
import org.hcc.nextdeveloper.service.security.ActorAuthenticationService;
import org.hcc.nextdeveloper.service.worker.RemoteTestRunnerClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Exposes NextLife health/summary endpoints, Phase A integration contract seam status,
 * registered mock AI providers, actor directory, and transactional outbox entries.
 */
@RestController
@RequestMapping
public class IntegrationController {

    private final AiProviderRouter aiProviderRouter;
    private final OutboxJdbcRepository outboxRepository;
    private final NextHumanOversightPort nextHumanOversightPort;
    private final MockNextContributionAdapter nextContributionAdapter;
    private final NextAiGatewayProviderAdapter nextAiGatewayAdapter;
    private final LocalOpenAiCompatibleProviderAdapter localLlmAdapter;
    private final HostCliBridgeClient hostCliBridgeClient;
    private final RemoteTestRunnerClient remoteTestRunnerClient;
    private final NextLogAuditForwarder nextLogAuditForwarder;
    private final FactoryWorkflowService workflowService;
    private final ActorAuthenticationService authService;
    private final Clock clock;

    public IntegrationController(
            AiProviderRouter aiProviderRouter,
            OutboxJdbcRepository outboxRepository,
            NextHumanOversightPort nextHumanOversightPort,
            MockNextContributionAdapter nextContributionAdapter,
            NextAiGatewayProviderAdapter nextAiGatewayAdapter,
            LocalOpenAiCompatibleProviderAdapter localLlmAdapter,
            HostCliBridgeClient hostCliBridgeClient,
            RemoteTestRunnerClient remoteTestRunnerClient,
            NextLogAuditForwarder nextLogAuditForwarder,
            FactoryWorkflowService workflowService,
            ActorAuthenticationService authService,
            Clock clock
    ) {
        this.aiProviderRouter = aiProviderRouter;
        this.outboxRepository = outboxRepository;
        this.nextHumanOversightPort = nextHumanOversightPort;
        this.nextContributionAdapter = nextContributionAdapter;
        this.nextAiGatewayAdapter = nextAiGatewayAdapter;
        this.localLlmAdapter = localLlmAdapter;
        this.hostCliBridgeClient = hostCliBridgeClient;
        this.remoteTestRunnerClient = remoteTestRunnerClient;
        this.nextLogAuditForwarder = nextLogAuditForwarder;
        this.workflowService = workflowService;
        this.authService = authService;
        this.clock = clock;
    }

    @GetMapping("/api/nextdeveloper/health")
    public Map<String, Object> nextLifeHealth() {
        return Map.of(
                "status", "UP",
                "module", "nextdeveloper",
                "oidcEnabled", authService.isOidcEnabled(),
                "nextLogConfigured", nextLogAuditForwarder.isConfigured()
        );
    }

    @GetMapping("/api/nextdeveloper/summary")
    public Map<String, Object> nextLifeSummary(
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_ID, required = false) String actorId,
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_TOKEN, required = false) String token
    ) {
        ActorPrincipal principal = authService.authenticate(actorId, token);
        List<TaskSummaryRow> tasks = workflowService.listTasksForActor(principal);
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("module", "nextdeveloper");
        summary.put("actor", principal);
        summary.put("taskCount", tasks.size());
        summary.put("oidcEnabled", authService.isOidcEnabled());
        summary.put("nextLogConfigured", nextLogAuditForwarder.isConfigured());
        summary.put("nextHumanStatus", "UNAVAILABLE_DEFERRED");
        return summary;
    }

    @GetMapping("/api/v1/actors")
    public List<ActorPrincipal> listActors(
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_ID, required = false) String actorId,
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_TOKEN, required = false) String token
    ) {
        authService.authenticate(actorId, token);
        return authService.listActiveActors();
    }

    @GetMapping("/api/v1/roles")
    public List<Map<String, Object>> listCanonicalRoles() {
        return List.of(
                Map.of("role", "ORCHESTRATOR", "workspace", "NextDeveloper", "humanOnly", false, "responsibility", "Task assignment, coordination, bounded retries and escalation"),
                Map.of("role", "ANALYST", "workspace", "NextRoadmap", "humanOnly", false, "responsibility", "Canonical project analysis, alternatives and acceptance criteria"),
                Map.of("role", "HUMAN_CENTERED_TRANSFORMATION_ARCHITECT", "workspace", "NextHCTA", "humanOnly", false, "responsibility", "Human needs, participatory transformation, rights and outcome criteria"),
                Map.of("role", "ARCHITECT", "workspace", "NextArchitecture", "humanOnly", false, "responsibility", "Technical ADRs, domain/API contracts and boundaries"),
                Map.of("role", "UX_UI_DESIGNER", "workspace", "NextDesign", "humanOnly", false, "responsibility", "Original product UX/UI, localization and accessibility"),
                Map.of("role", "DEVELOPER", "workspace", "NextDeveloper / Product Repo", "humanOnly", false, "responsibility", "Scoped implementation and tests in independent product repository"),
                Map.of("role", "OPEN_SOURCE_SPECIALIST", "workspace", "NextOpenSource", "humanOnly", false, "responsibility", "Upstream/Core provenance, license and adaptation boundaries"),
                Map.of("role", "TEST_SPECIALIST", "workspace", "NextSecurity", "humanOnly", false, "responsibility", "Independent functional, regression and accessibility verification"),
                Map.of("role", "SECURITY_SPECIALIST", "workspace", "NextSecurity", "humanOnly", false, "responsibility", "Threat modeling, snapshot security checks and remediation"),
                Map.of("role", "AUDITOR", "workspace", "NextAudit", "humanOnly", false, "responsibility", "Independent evidence review; never approves own work"),
                Map.of("role", "DEVOPS", "workspace", "NextDevOps", "humanOnly", false, "responsibility", "Reproducible builds, rollback and operational continuity"),
                Map.of("role", "HUMAN_APPROVER", "workspace", "NextApproval", "humanOnly", true, "responsibility", "Authorized human-only scope and release decision")
        );
    }

    @GetMapping("/api/v1/providers")
    public Collection<AiProviderDescriptor> listProviders(
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_ID, required = false) String actorId,
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_TOKEN, required = false) String token
    ) {
        authService.authenticate(actorId, token);
        return aiProviderRouter.listProviders();
    }

    @GetMapping("/api/v1/outbox")
    public List<OutboxEventRow> listOutbox(
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_ID, required = false) String actorId,
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_TOKEN, required = false) String token,
            @RequestParam(defaultValue = "50") int limit
    ) {
        ActorPrincipal principal = authService.authenticate(actorId, token);
        return outboxRepository.listRecent(Math.min(Math.max(limit, 1), 200)).stream()
                .filter(event -> workflowService.canReadTaskId(principal, event.taskId())).toList();
    }

    @GetMapping("/api/v1/integrations/status")
    public Map<String, Object> integrationStatus() {
        NextHumanOversightPort.ReviewResponse probe = (nextHumanOversightPort instanceof DeferredNextHumanOversightAdapter adapter)
                ? adapter.probeServiceStatus()
                : nextHumanOversightPort.requestIndependentAssessment(
                        new NextHumanOversightPort.ReviewRequest(
                                "status-probe", "probe", "probe", null, "status", "status", "policy", clock.instant()
                        )
                );
        Map<String, Object> status = new LinkedHashMap<>();
        status.put("phase", "Phase A Pilot (ND-01 core + ND-02/03/04 service + NextLife OIDC/UI integration)");
        status.put("productionDeploymentAuthorized", false);
        status.put("nextIdOidc", Map.of(
                "enabled", authService.isOidcEnabled(),
                "mode", authService.isOidcEnabled() ? "NEXTID_OIDC_JWT_RESOURCE_SERVER" : "LOCAL_PILOT_SYNTHETIC_HEADERS"
        ));
        status.put("nextLogAudit", Map.of(
                "configured", nextLogAuditForwarder.isConfigured(),
                "mode", nextLogAuditForwarder.isConfigured() ? "LIVE_FORWARDING_FAIL_SAFE" : "LOCAL_OUTBOX_ONLY"
        ));
        status.put("nextHumanOversight", Map.of(
                "contractVersion", NextHumanOversightPort.CONTRACT_VERSION,
                "status", probe.availabilityStatus().name(),
                "humanCenterednessVerified", probe.humanCenterednessVerified(),
                "fallbackGate", probe.requiredFallbackGate(),
                "summary", probe.summary()
        ));
        status.put("nextContribution", Map.of(
                "contractVersion", NextContributionPort.CONTRACT_VERSION,
                "status", nextContributionAdapter.isRemoteConfigured()
                        ? "LIVE_NEXTCONTRIBUTION_SERVICE"
                        : "LOCAL_MOCK_ADAPTER",
                "disclosure", nextContributionAdapter.isRemoteConfigured()
                        ? MockNextContributionAdapter.LIVE_MODE_DISCLOSURE
                        : MockNextContributionAdapter.MODE_DISCLOSURE
        ));
        status.put("nextAiGateway", Map.of(
                "configured", nextAiGatewayAdapter.isConfigured(),
                "mode", nextAiGatewayAdapter.isConfigured()
                        ? "SHARED_ASSIST_GATEWAY_FAIL_CLOSED"
                        : "UNCONFIGURED_FAIL_CLOSED"
        ));
        status.put("nextRoadmap", Map.of(
                "contractVersion", NextRoadmapPort.CONTRACT_VERSION,
                "status", "MOCK_READ_ONLY_REFERENCE"
        ));
        status.put("cliBridge", hostCliBridgeClient.probeHealth());
        status.put("isolatedTestRunner", remoteTestRunnerClient.probeHealth());
        String providerMode = (hostCliBridgeClient.isConfigured() && localLlmAdapter.isConfigured())
                ? "HOST_CLI_BRIDGE_AND_LOCAL_LLM_CONFIGURED"
                : (hostCliBridgeClient.isConfigured()
                        ? "HOST_CLI_BRIDGE_CONFIGURED_PLUS_MOCK_FALLBACK"
                        : (localLlmAdapter.isConfigured()
                                ? "LOCAL_LLM_CONFIGURED_PLUS_MOCK_FALLBACK"
                                : "MOCK_ONLY_NO_LIVE_PROVIDER_CREDENTIALS"));
        status.put("aiProviders", Map.of(
                "mode", providerMode,
                "localLlmConfigured", localLlmAdapter.isConfigured(),
                "cliBridgeConfigured", hostCliBridgeClient.isConfigured(),
                "registeredMockAdapters", aiProviderRouter.listProviders().stream()
                        .map(AiProviderDescriptor::providerId)
                        .toList()
        ));
        return status;
    }
}
