package org.hcc.nextdeveloper.service.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Optional;
import org.hcc.nextdeveloper.core.engine.DigestUtils;
import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.hcc.nextdeveloper.core.exception.DomainRuleException.ErrorCode;
import org.hcc.nextdeveloper.core.model.ActorPrincipal;
import org.hcc.nextdeveloper.core.model.ActorType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/**
 * Local pilot actor authentication using X-ND-Actor-Id and X-ND-Actor-Token headers
 * verified via constant-time SHA-256 comparison against the actors table.
 *
 * Limitation (ND-03): This is a local synthetic pilot authentication boundary, not a
 * production Identity Provider (NextID / OIDC / mTLS).
 */
@Service
public class ActorAuthenticationService {

    public static final String HEADER_ACTOR_ID = "X-ND-Actor-Id";
    public static final String HEADER_ACTOR_TOKEN = "X-ND-Actor-Token";

    private final JdbcClient jdbc;

    public ActorAuthenticationService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public ActorPrincipal authenticate(String actorId, String token) {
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
