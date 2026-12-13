package org.hcc.nextdeveloper.service.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Security filter chain supporting both:
 * 1. NextLife / NextID OIDC JWT Resource Server mode (NEXTDEVELOPER_OIDC_ENABLED=true)
 *    validating Keycloak JWT signature, public issuer and dedicated API audience.
 * 2. Standalone local synthetic pilot mode (NEXTDEVELOPER_OIDC_ENABLED=false), where
 *    ActorAuthenticationService enforces X-ND-Actor-Id / X-ND-Actor-Token header checks.
 */
@Configuration
public class SecurityConfig {

    @Value("${nextdeveloper.security.oidc-enabled:false}")
    private boolean oidcEnabled;

    @Value("${nextdeveloper.security.issuer-uri:}")
    private String issuerUri;

    @Value("${nextdeveloper.security.jwk-set-uri:}")
    private String jwkSetUri;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS));

        if (oidcEnabled) {
            http
                    .authorizeHttpRequests(auth -> auth
                            .requestMatchers(
                                    "/actuator/health",
                                    "/actuator/info",
                                    "/api/nextdeveloper/health",
                                    "/api/v1/integrations/status",
                                    "/api/v1/roles"
                            ).permitAll()
                            .anyRequest().authenticated()
                    )
                    .oauth2ResourceServer(oauth2 -> oauth2.jwt(jwt -> jwt.decoder(buildJwtDecoder())));
        } else {
            http.authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
        }

        return http.build();
    }

    private JwtDecoder buildJwtDecoder() {
        if (issuerUri == null || issuerUri.isBlank()) {
            throw new IllegalStateException("A trusted NextID issuer is required in OIDC mode");
        }
        String effectiveJwkUri = (jwkSetUri != null && !jwkSetUri.isBlank())
                ? jwkSetUri
                : issuerUri.replaceAll("/+$", "") + "/protocol/openid-connect/certs";
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(effectiveJwkUri).build();
        decoder.setJwtValidator(accessTokenValidator(issuerUri));
        return decoder;
    }

    static OAuth2TokenValidator<Jwt> accessTokenValidator(String issuer) {
        return new DelegatingOAuth2TokenValidator<>(
                new JwtTimestampValidator(), new JwtIssuerValidator(issuer), jwt -> {
                    var audience = jwt.getAudience();
                    if (audience != null && audience.contains("nextdeveloper-api")) {
                        return OAuth2TokenValidatorResult.success();
                    }
                    return OAuth2TokenValidatorResult.failure(
                            new OAuth2Error("invalid_token", "NextDeveloper API audience required", null));
                });
    }
}
