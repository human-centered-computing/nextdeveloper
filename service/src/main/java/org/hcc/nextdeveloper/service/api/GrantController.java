package org.hcc.nextdeveloper.service.api;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.hcc.nextdeveloper.core.model.ActorPrincipal;
import org.hcc.nextdeveloper.core.model.PermissionGrant;
import org.hcc.nextdeveloper.service.api.ApiDtos.IssueGrantRequest;
import org.hcc.nextdeveloper.service.application.FactoryWorkflowService;
import org.hcc.nextdeveloper.service.persistence.GrantJdbcRepository;
import org.hcc.nextdeveloper.service.security.ActorAuthenticationService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/grants")
public class GrantController {

    private final FactoryWorkflowService workflowService;
    private final GrantJdbcRepository grantRepository;
    private final ActorAuthenticationService authService;
    private final Clock clock;

    public GrantController(
            FactoryWorkflowService workflowService,
            GrantJdbcRepository grantRepository,
            ActorAuthenticationService authService,
            Clock clock
    ) {
        this.workflowService = workflowService;
        this.grantRepository = grantRepository;
        this.authService = authService;
        this.clock = clock;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PermissionGrant issueGrant(
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_ID, required = false) String actorId,
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_TOKEN, required = false) String token,
            @RequestBody IssueGrantRequest req
    ) {
        ActorPrincipal issuer = authService.authenticate(actorId, token);
        Instant now = clock.instant();
        String grantId = (req.grantId() == null || req.grantId().isBlank())
                ? "grant-" + UUID.randomUUID() : req.grantId();
        PermissionGrant grant = new PermissionGrant(
                grantId, req.actorId(), req.projectId(), req.role(),
                req.allowedActions(), req.allowedClassifications(),
                req.assignmentId(), now, req.expiresAt(), false, issuer.actorId()
        );
        return workflowService.issueGrant(issuer, grant);
    }

    @PostMapping("/{grantId}/revoke")
    public PermissionGrant revokeGrant(
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_ID, required = false) String actorId,
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_TOKEN, required = false) String token,
            @PathVariable String grantId
    ) {
        ActorPrincipal issuer = authService.authenticate(actorId, token);
        return workflowService.revokeGrant(issuer, grantId);
    }

    @GetMapping("/actor/{targetActorId}")
    public List<PermissionGrant> listGrantsForActor(
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_ID, required = false) String actorId,
            @RequestHeader(value = ActorAuthenticationService.HEADER_ACTOR_TOKEN, required = false) String token,
            @PathVariable String targetActorId
    ) {
        authService.authenticate(actorId, token);
        return grantRepository.findByActorId(targetActorId);
    }
}
