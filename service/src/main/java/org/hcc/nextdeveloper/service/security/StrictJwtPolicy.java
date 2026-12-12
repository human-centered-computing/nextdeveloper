package org.hcc.nextdeveloper.service.security;

import java.net.URI;
import java.util.Collection;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtValidators;

/** Required issuer and dedicated audience for the strict shared-service rollout. */
final class StrictJwtPolicy {

    static final String PRODUCT_AUDIENCE = "nextdeveloper-api";
    private static final OAuth2Error INVALID_TOKEN =
            new OAuth2Error("invalid_token", "Required NextDeveloper token claims are missing or invalid", null);

    private StrictJwtPolicy() {}

    static void validateConfiguration(boolean oidcEnabled, String issuer, String jwks, String audience) {
        if (!oidcEnabled) {
            throw new IllegalStateException("NextDeveloper strict audience mode requires OIDC to be enabled.");
        }
        if (!PRODUCT_AUDIENCE.equals(audience)) {
            throw new IllegalStateException("NextDeveloper strict audience must be nextdeveloper-api.");
        }
        requireHttpUrl(issuer, "issuer");
        if (jwks != null && !jwks.isBlank()) {
            requireHttpUrl(jwks, "JWK Set");
        }
    }

    private static void requireHttpUrl(String value, String label) {
        boolean valid = false;
        if (value != null && !value.isBlank()) {
            try {
                var uri = URI.create(value);
                var scheme = uri.getScheme();
                valid = ("https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme))
                        && uri.getHost() != null && uri.getUserInfo() == null
                        && uri.getQuery() == null && uri.getFragment() == null
                        && uri.getPort() != 0 && uri.getPort() <= 65535;
            } catch (IllegalArgumentException ignored) {
                // Treat malformed configuration as invalid without printing its value.
            }
        }
        if (!valid) {
            throw new IllegalStateException("NextDeveloper strict mode requires a valid HTTP(S) " + label + " URL.");
        }
    }

    static OAuth2TokenValidator<Jwt> validator(String issuer, String expectedAudience) {
        validateConfiguration(true, issuer, null, expectedAudience);
        OAuth2TokenValidator<Jwt> required = jwt -> {
            Object audience = jwt.getClaims().get("aud");
            boolean matches = expectedAudience.equals(audience)
                    || (audience instanceof Collection<?> values
                            && values.stream().allMatch(String.class::isInstance)
                            && values.contains(expectedAudience));
            if (!matches || jwt.getExpiresAt() == null || jwt.getSubject() == null || jwt.getSubject().isBlank()) {
                return OAuth2TokenValidatorResult.failure(INVALID_TOKEN);
            }
            return OAuth2TokenValidatorResult.success();
        };
        return new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefaultWithIssuer(issuer), required);
    }
}
