package org.hcc.nextdeveloper.service.security;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import static org.junit.jupiter.api.Assertions.*;

class StrictJwtPolicyTests {

    private static final String ISSUER = "https://identity.example.invalid/realms/test";
    private static final String AUDIENCE = StrictJwtPolicy.PRODUCT_AUDIENCE;
    private final Instant now = Instant.now();

    @Test
    void acceptsDedicatedAudienceInStringAndListForms() {
        assertFalse(validate(AUDIENCE, ISSUER, "fixture-reader", now.plusSeconds(120)));
        assertFalse(validate(List.of("account", AUDIENCE), ISSUER, "fixture-reader", now.plusSeconds(120)));
    }

    @Test
    void deniesAudienceOfAnUnrelatedServiceAndMissingAudience() {
        assertTrue(validate(List.of("different-service"), ISSUER, "fixture-reader", now.plusSeconds(120)));
        assertTrue(validate(null, ISSUER, "fixture-reader", now.plusSeconds(120)));
        assertTrue(validate(List.of(), ISSUER, "fixture-reader", now.plusSeconds(120)));
    }

    @Test
    void deniesMalformedAndNonExactAudience() {
        assertTrue(validate(List.of(AUDIENCE, 7), ISSUER, "fixture-reader", now.plusSeconds(120)));
        assertTrue(validate("NEXTDEVELOPER-API", ISSUER, "fixture-reader", now.plusSeconds(120)));
        assertTrue(validate(" " + AUDIENCE, ISSUER, "fixture-reader", now.plusSeconds(120)));
    }

    @Test
    void alsoRequiresTrustedIssuerLifetimeAndSubject() {
        assertTrue(validate(AUDIENCE, "https://other.example.invalid/realms/test", "fixture-reader", now.plusSeconds(120)));
        assertTrue(validate(AUDIENCE, ISSUER, "fixture-reader", now.minusSeconds(180)));
        assertTrue(validate(AUDIENCE, ISSUER, "fixture-reader", null));
        assertTrue(validate(AUDIENCE, ISSUER, " ", now.plusSeconds(120)));
    }

    @Test
    void validatesConfigurationBeforeStartingStrictMode() {
        assertDoesNotThrow(() -> StrictJwtPolicy.validateConfiguration(true, ISSUER, "", AUDIENCE));
        assertDoesNotThrow(() -> StrictJwtPolicy.validateConfiguration(true, ISSUER, "http://test-jwks/keys.json", AUDIENCE));
        assertThrows(IllegalStateException.class, () -> StrictJwtPolicy.validateConfiguration(false, ISSUER, "", AUDIENCE));
        for (String value : List.of("", "different-service", " " + AUDIENCE)) {
            assertThrows(IllegalStateException.class, () -> StrictJwtPolicy.validateConfiguration(true, ISSUER, "", value));
        }
        for (String value : List.of("", "/jwks", "file:///tmp/jwks", "https://user@example.invalid/",
                "https://example.invalid/keys?override=1", "https://example.invalid/keys#fragment",
                "https://example.invalid:65536/keys", "https://[")) {
            assertThrows(IllegalStateException.class, () -> StrictJwtPolicy.validateConfiguration(true, value, "", AUDIENCE));
        }
        assertThrows(IllegalStateException.class, () -> StrictJwtPolicy.validateConfiguration(true, ISSUER, "file:///tmp/jwks", AUDIENCE));
    }

    private boolean validate(Object audience, String issuer, String sub, Instant expires) {
        var builder = Jwt.withTokenValue("synthetic-fixture").header("alg", "RS256")
                .subject(sub).issuer(issuer).issuedAt(now.minusSeconds(360));
        if (audience != null) builder.claim("aud", audience);
        if (expires != null) builder.expiresAt(expires);
        return StrictJwtPolicy.validator(ISSUER, AUDIENCE).validate(builder.build()).hasErrors();
    }
}
