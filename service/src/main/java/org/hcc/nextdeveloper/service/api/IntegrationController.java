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
import org.hcc.nextdeveloper.service.contracts.MockNextContributionAdapter;
import org.hcc.nextdeveloper.service.persistence.OutboxJdbcRepository;
import org.hcc.nextdeveloper.service.persistence.OutboxJdbcRepository.OutboxEventRow;
import org.hcc.nextdeveloper.service.provider.AiProviderRouter;
import org.hcc.nextdeveloper.service.security.ActorAuthenticationService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Exposes transparent status of Phase A integration contract seams, mock AI providers,
 * and transactional outbox entries. Explicitly distinguishes implemented vs deferred/mock capabilities.
 */
@RestController
@RequestMapping("/api/v1")
public class IntegrationController {

    private final AiProviderRouter aiProviderRouter;
    private final OutboxJdbcRepository outboxRepository;
    private final NextHumanOversightPort nextHumanOversightPort;
    private final ActorAuthenticationService authService;
    private final Clock clock;

    public IntegrationController(
            AiProviderRouter aiProviderRouter,
            OutboxJdbcRepository outboxRepository,
            NextHumanOversightPort nextHumanOversightPort,
            ActorAuthenticationService authService,
            Clock clock
    ) {
        this.aiProviderRouter = aiProviderRouter;
        this.outboxRepository = outboxRepository;
        this.nextHumanOversightPort = nextHumanOversightPort;
        this.authService = authService;
        this.clock = clock;
    }

    @GetMapping("/providers")
    public Collection<AiProviderDescriptor> listProviders(
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_ID, required = false) String actorId,
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_TOKEN, required = false) String token
    ) {
        authService.authenticate(actorId, token);
        return aiProviderRouter.listProviders();
    }

    @GetMapping("/outbox")
    public List<OutboxEventRow> listOutbox(
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_ID, required = false) String actorId,
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_TOKEN, required = false) String token,
            @RequestParam(defaultValue = "50") int limit
    ) {
        authService.authenticate(actorId, token);
        return outboxRepository.listRecent(Math.min(Math.max(limit, 1), 200));
    }

    @GetMapping("/integrations/status")
    public Map<String, Object> integrationStatus() {
        NextHumanOversightPort.ReviewResponse probe = nextHumanOversightPort.requestIndependentAssessment(
                new NextHumanOversightPort.ReviewRequest(
                        "status-probe", "probe", "probe", null, "status", "status", "policy", clock.instant()
                )
        );
        Map<String, Object> status = new LinkedHashMap<>();
        status.put("phase", "Phase A Pilot (ND-01 core + ND-02/03/04 local mock service)");
        status.put("productionDeploymentAuthorized", false);
        status.put("nextHumanOversight", Map.of(
                "contractVersion", NextHumanOversightPort.CONTRACT_VERSION,
                "status", probe.availabilityStatus().name(),
                "humanCenterednessVerified", probe.humanCenterednessVerified(),
                "fallbackGate", probe.requiredFallbackGate()
        ));
        status.put("nextContribution", Map.of(
                "contractVersion", NextContributionPort.CONTRACT_VERSION,
                "status", "LOCAL_MOCK_ADAPTER",
                "disclosure", MockNextContributionAdapter.MODE_DISCLOSURE
        ));
        status.put("nextRoadmap", Map.of(
                "contractVersion", NextRoadmapPort.CONTRACT_VERSION,
                "status", "MOCK_READ_ONLY_REFERENCE"
        ));
        status.put("aiProviders", Map.of(
                "mode", "MOCK_ONLY_NO_LIVE_PROVIDER_CREDENTIALS",
                "registeredMockAdapters", aiProviderRouter.listProviders().stream()
                        .map(AiProviderDescriptor::providerId)
                        .toList()
        ));
        return status;
    }
}
