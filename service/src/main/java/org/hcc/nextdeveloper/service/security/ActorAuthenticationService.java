package org.hcc.nextdeveloper.service.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.hcc.nextdeveloper.core.engine.DigestUtils;
import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.hcc.nextdeveloper.core.exception.DomainRuleException.ErrorCode;
import org.hcc.nextdeveloper.core.model.ActionType;
import org.hcc.nextdeveloper.core.model.ActorPrincipal;
import org.hcc.nextdeveloper.core.model.ActorType;
import org.hcc.nextdeveloper.core.model.DataClassification;
import org.hcc.nextdeveloper.core.model.PermissionGrant;
import org.hcc.nextdeveloper.core.model.Role;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;

/**
 * Resolves the authenticated principal either from a verified NextID OIDC JWT
 * (when running integrated inside NextLife) or from local synthetic pilot headers
 * (X-ND-Actor-Id + X-ND-Actor-Token) in standalone pilot mode.
 */
@Service
public class ActorAuthenticationService {

    public static final String HEADER_ACTOR_ID = "X-ND-Actor-Id";
    public static final String HEADER_ACTOR_TOKEN = "X-ND-Actor-Token";

    private final JdbcClient jdbc;
    private final boolean oidcEnabled;

    public ActorAuthenticationService(
            JdbcClient jdbc,
            @Value("${nextdeveloper.security.oidc-enabled:false}") boolean oidcEnabled
    ) {
        this.jdbc = jdbc;
        this.oidcEnabled = oidcEnabled;
    }

    public boolean isOidcEnabled() {
        return oidcEnabled;
    }

    public ActorPrincipal authenticate(String actorId, String token) {
        Optional<Jwt> jwtOpt = currentVerifiedJwt();
        if (jwtOpt.isPresent()) {
            return resolvePrincipalFromJwt(jwtOpt.get());
        }
        if (oidcEnabled) {
            throw new DomainRuleException(
                    ErrorCode.UNAUTHORIZED,
                    "Verified NextID OIDC Bearer token is required"
            );
        }

        if (actorId == null || actorId.isBlank() || token == null || token.isBlank()) {
            throw new DomainRuleException(
                    ErrorCode.UNAUTHORIZED,
                    "Missing authentication headers (" + HEADER_ACTOR_ID + " and " + HEADER_ACTOR_TOKEN + ")"
            );
        }

        Optional<ActorRow> row = jdbc.sql(
                        "SELECT actor_id, display_name, actor_type, token_hash, active FROM actors WHERE actor_id = :actorId")
                .param("actorId", actorId)
                .query((rs, num) -> new ActorRow(
                        rs.getString("actor_id"),
                        rs.getString("display_name"),
                        ActorType.valueOf(rs.getString("actor_type")),
                        rs.getString("token_hash"),
                        rs.getBoolean("active")
                ))
                .optional();

        if (row.isEmpty() || !row.get().active()) {
            throw new DomainRuleException(ErrorCode.UNAUTHORIZED, "Unknown or inactive actor principal");
        }

        if(row.get().tokenHash().equals(hashToken("oidc-managed-no-local-token-"+actorId)))
            throw new DomainRuleException(ErrorCode.UNAUTHORIZED,"OIDC-managed identities cannot use pilot credentials");
        String suppliedHash = hashToken(token);
        boolean matches = MessageDigest.isEqual(
                suppliedHash.getBytes(StandardCharsets.UTF_8),
                row.get().tokenHash().getBytes(StandardCharsets.UTF_8)
        );
        if (!matches) {
            throw new DomainRuleException(ErrorCode.UNAUTHORIZED, "Invalid actor credentials");
        }

        return new ActorPrincipal(row.get().actorId(), row.get().displayName(), row.get().actorType());
    }

    /**
     * Synthesizes scoped session grants from verified NextID Keycloak realm roles for the
     * target project while preserving ND-01/ND-03 conflict-of-interest & anti-self-approval rules.
     */
    public List<PermissionGrant> resolveOidcSessionGrants(ActorPrincipal actor, String projectId, Instant now) {
        Optional<Jwt> jwtOpt = currentVerifiedJwt();
        if (jwtOpt.isEmpty()) {
            return Collections.emptyList();
        }
        Jwt jwt = jwtOpt.get();
        String sessionActor=jwt.getClaimAsString("preferred_username");
        if(sessionActor==null || sessionActor.isBlank())sessionActor=jwt.getSubject();
        // A user's JWT must never confer that user's permissions on an internal worker.
        if(!actor.actorId().equals(sessionActor) || !actor.isHuman())return Collections.emptyList();
        Set<String> realmRoles = extractRealmRoles(jwt);
        Instant exp = jwt.getExpiresAt() != null ? jwt.getExpiresAt() : now.plus(Duration.ofMinutes(15));
        if (!exp.isAfter(now)) {
            return Collections.emptyList();
        }

        if(!boundProjectAllowed(actor,projectId))return Collections.emptyList();
        Set<DataClassification> stdClasses = Set.of(DataClassification.PUBLIC,DataClassification.INTERNAL);
        Set<DataClassification> adminClasses=Set.of(DataClassification.PUBLIC,DataClassification.INTERNAL,DataClassification.CONFIDENTIAL);
        List<PermissionGrant> grants = new ArrayList<>();

        boolean isAdmin = realmRoles.contains("NEXTDEVELOPER_ADMIN") || realmRoles.contains("NEXTID_ADMIN");
        boolean isMember = isAdmin || realmRoles.contains("nextdeveloper.view");

        if (isAdmin) {
            grants.add(new PermissionGrant(
                    "oidc-admin-approver-" + actor.actorId(), actor.actorId(), projectId, Role.HUMAN_APPROVER,
                    Set.of(ActionType.PROPOSE_TASK, ActionType.APPROVE_SCOPE, ActionType.ISSUE_GRANT,
                            ActionType.REVOKE_GRANT, ActionType.APPROVE_HUMAN_DECISION, ActionType.DELIVER_SIMULATED,
                            ActionType.REQUEST_CHANGES, ActionType.STOP_OR_BLOCK, ActionType.CANCEL_TASK),
                    adminClasses, null, now.minusSeconds(1), exp, false, actor.actorId()
            ));
            grants.add(new PermissionGrant(
                    "oidc-admin-orch-" + actor.actorId(), actor.actorId(), projectId, Role.ORCHESTRATOR,
                    Set.of(ActionType.PROPOSE_TASK, ActionType.ASSIGN_TASK),
                    stdClasses, null, now.minusSeconds(1), exp, false, actor.actorId()
            ));
        }

        if(isMember)grants.add(new PermissionGrant("oidc-read-"+actor.actorId(),actor.actorId(),projectId,Role.ORCHESTRATOR,
                Set.of(ActionType.READ_TASK),stdClasses,null,now.minusSeconds(1),exp,false,actor.actorId()));
        boolean developer=isAdmin || realmRoles.contains("nextdeveloper.create") || realmRoles.contains("nextdeveloper.develop");
        if (developer) {
            grants.add(new PermissionGrant(
                    "oidc-member-dev-" + actor.actorId(), actor.actorId(), projectId, Role.DEVELOPER,
                    Set.of(ActionType.PROPOSE_TASK, ActionType.START_WORK, ActionType.EXECUTE_AI, ActionType.SUBMIT_REVISION),
                    stdClasses, null, now.minusSeconds(1), exp, false, actor.actorId()
            ));
        }
        if(isAdmin || realmRoles.contains("nextdeveloper.review")) {
            grants.add(new PermissionGrant(
                    "oidc-member-review-" + actor.actorId(), actor.actorId(), projectId, Role.SECURITY_SPECIALIST,
                    Set.of(ActionType.RECORD_INDEPENDENT_CHECK),
                    stdClasses, null, now.minusSeconds(1), exp, false, actor.actorId()
            ));
        }

        return grants;
    }

    public boolean boundProjectAllowed(ActorPrincipal actor,String projectId) {
        var current=currentVerifiedJwt();
        if(current.isEmpty() || !actor.isHuman())return true;
        var jwt=current.get();String name=jwt.getClaimAsString("preferred_username");
        if(!actor.actorId().equals(name==null?jwt.getSubject():name))return true;
        var rows=jdbc.sql("SELECT institution_id FROM factory_project_bindings WHERE project_id=:project LIMIT 1").param("project",projectId).query(String.class).list();
        if(rows.isEmpty())return true;
        Object ids=jwt.getClaim("institution_ids");
        return rows.getFirst().equals(jwt.getClaimAsString("institution_id")) || ids instanceof Collection<?> list && list.contains(rows.getFirst());
    }
    public List<ActorPrincipal> listActiveActors() {
        return jdbc.sql("SELECT actor_id, display_name, actor_type FROM actors WHERE active = TRUE ORDER BY actor_id ASC")
                .query((rs, num) -> new ActorPrincipal(
                        rs.getString("actor_id"),
                        rs.getString("display_name"),
                        ActorType.valueOf(rs.getString("actor_type"))
                ))
                .list();
    }

    public Optional<ActorPrincipal> findActor(String actorId) {
        return jdbc.sql("SELECT actor_id, display_name, actor_type FROM actors WHERE actor_id = :actorId AND active = TRUE")
                .param("actorId", actorId)
                .query((rs, num) -> new ActorPrincipal(
                        rs.getString("actor_id"),
                        rs.getString("display_name"),
                        ActorType.valueOf(rs.getString("actor_type"))
                ))
                .optional();
    }

    private Optional<Jwt> currentVerifiedJwt() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth instanceof JwtAuthenticationToken jwtAuth && jwtAuth.isAuthenticated()) {
            return Optional.of(jwtAuth.getToken());
        }
        return Optional.empty();
    }

    private ActorPrincipal resolvePrincipalFromJwt(Jwt jwt) {
        String username = jwt.getClaimAsString("preferred_username");
        String actorId = (username != null && !username.isBlank()) ? username : jwt.getSubject();
        String name = jwt.getClaimAsString("name");
        String displayName = (name != null && !name.isBlank()) ? name : actorId;

        Integer exists = jdbc.sql("SELECT COUNT(*) FROM actors WHERE actor_id = :actorId")
                .param("actorId", actorId)
                .query(Integer.class)
                .single();
        if (exists == null || exists == 0) {
            jdbc.sql("""
                    INSERT INTO actors (actor_id, display_name, actor_type, token_hash, active, created_at)
                    VALUES (:actorId, :displayName, 'HUMAN', :tokenHash, TRUE, :createdAt)
                    """)
                    .param("actorId", actorId)
                    .param("displayName", displayName)
                    .param("tokenHash", hashToken(java.util.UUID.randomUUID().toString()))
                    .param("createdAt", Timestamp.from(Instant.now()))
                    .update();
        }
        return new ActorPrincipal(actorId, displayName, ActorType.HUMAN);
    }

    @SuppressWarnings("unchecked")
    private Set<String> extractRealmRoles(Jwt jwt) {
        Object realmAccessObj = jwt.getClaim("realm_access");
        if (realmAccessObj instanceof Map<?, ?> realmAccess) {
            Object rolesObj = realmAccess.get("roles");
            if (rolesObj instanceof Collection<?> roles) {
                return roles.stream().map(Object::toString).collect(java.util.stream.Collectors.toSet());
            }
        }
        return Set.of();
    }

    public static String hashToken(String rawToken) {
        return DigestUtils.sha256Hex("nd-pilot-token-v1", rawToken);
    }

    private record ActorRow(
            String actorId,
            String displayName,
            ActorType actorType,
            String tokenHash,
            boolean active
    ) {
    }
}
