package org.hcc.nextdeveloper.service.security;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import static org.junit.jupiter.api.Assertions.*;

class AccessTokenValidatorTests {
    private static final String ISSUER = "https://identity.example.invalid/realms/synthetic";

    private Jwt token(String issuer, List<String> audience, Instant expiresAt) {
        var builder = Jwt.withTokenValue("claims-only-unit-fixture")
                .header("alg", "RS256")
                .issuer(issuer)
                .subject("synthetic-member")
                .issuedAt(expiresAt.minusSeconds(300))
                .expiresAt(expiresAt);
        if (audience != null) builder.audience(audience);
        return builder.build();
    }

    @Test
    void acceptsDedicatedAudienceAlongsideASeparateDownstreamAudience() {
        assertFalse(SecurityConfig.accessTokenValidator(ISSUER)
                .validate(token(ISSUER, List.of("nextdeveloper-api", "nextproject-api"), Instant.now().plusSeconds(120)))
                .hasErrors());
    }

    @Test
    void refusesMissingUnrelatedOrIncorrectlyCasedAudience() {
        var validator = SecurityConfig.accessTokenValidator(ISSUER);
        var expiration = Instant.now().plusSeconds(120);
        assertTrue(validator.validate(token(ISSUER, null, expiration)).hasErrors());
        assertTrue(validator.validate(token(ISSUER, List.of("nextproject-api"), expiration)).hasErrors());
        assertTrue(validator.validate(token(ISSUER, List.of("NEXTDEVELOPER-API"), expiration)).hasErrors());
    }

    @Test
    void dedicatedAudienceDoesNotReplaceIssuerOrExpirationChecks() {
        var validator = SecurityConfig.accessTokenValidator(ISSUER);
        var audience = List.of("nextdeveloper-api");
        assertTrue(validator.validate(token("https://other.example.invalid/realms/synthetic", audience,
                Instant.now().plusSeconds(120))).hasErrors());
        assertTrue(validator.validate(token(ISSUER, audience, Instant.now().minusSeconds(180))).hasErrors());
    }
}
