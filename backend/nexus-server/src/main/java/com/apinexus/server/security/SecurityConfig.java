package com.apinexus.server.security;

import com.apinexus.server.common.Errors;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.util.*;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.*;
import org.springframework.security.web.*;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy;
import org.springframework.web.cors.*;

@Configuration
public class SecurityConfig {
    @Bean BCryptPasswordEncoder passwords() { return new BCryptPasswordEncoder(12); }

    @Bean SecretKey signingKey(@Value("${app.signing-key}") String value) {
        byte[] key = Base64.getDecoder().decode(value);
        if (key.length != 32) throw new IllegalStateException("Provide a Base64 encoded 32-byte key");
        return new SecretKeySpec(key, "HmacSHA256");
    }

    @Bean JwtEncoder encoder(SecretKey key) { return new NimbusJwtEncoder(new ImmutableSecret<>(key)); }

    @Bean JwtDecoder decoder(SecretKey key, JdbcTemplate db) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefaultWithIssuer("api-nexus"),
                jwt -> {
                    boolean valid = jwt.getExpiresAt() != null && jwt.getExpiresAt().isAfter(java.time.Instant.now())
                            && Boolean.TRUE.equals(db.queryForObject("""
                            select exists(select 1 from login_sessions s join accounts a on s.account_id=a.id
                            where s.id=? and a.id=? and a.active and s.revoked_at is null
                            and s.expires_at>now() and a.role=?)
                            """, Boolean.class, UUID.fromString(jwt.getClaimAsString("sid")),
                            UUID.fromString(jwt.getSubject()), jwt.getClaimAsString("role")));
                    return valid ? OAuth2TokenValidatorResult.success()
                            : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
                }));
        return decoder;
    }

    @Bean SecurityFilterChain chain(HttpSecurity http, Errors errors,
            @Value("${app.origin}") String origin, @Value("${app.secure}") boolean secure) throws Exception {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(List.of(origin));
        cors.setAllowCredentials(true);
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-XSRF-TOKEN", "X-Correlation-ID"));
        cors.setExposedHeaders(List.of("X-Correlation-ID"));
        var csrf = new CookieCsrfTokenRepository();
        csrf.setCookieCustomizer(c -> c.secure(secure).sameSite("Strict").path("/").httpOnly(true));
        var csrfLogin = new CsrfAuthenticationStrategy(csrf);
        AuthenticationEntryPoint unauthorized = (req, res, ex) -> errors.write(res, HttpStatus.UNAUTHORIZED);
        AccessDeniedHandler forbidden = (req, res, ex) -> errors.write(res, HttpStatus.FORBIDDEN);
        var roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName("role");
        roles.setAuthorityPrefix("ROLE_");
        var converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(roles);
        String ci = "/api/v1/ci/workspaces/*/apis/*/check";
        return http.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(c -> c.disable())
                .cors(c -> c.configurationSource(request -> cors))
                .csrf(c -> c.csrfTokenRepository(csrf).ignoringRequestMatchers(ci)
                        .sessionAuthenticationStrategy((authentication, request, response) -> {
                            // Revalidating an existing stateless JWT is not a new browser login.
                            if (!(authentication instanceof JwtAuthenticationToken))
                                csrfLogin.onAuthentication(authentication, request, response);
                        }))
                .exceptionHandling(e -> e.authenticationEntryPoint(unauthorized).accessDeniedHandler(forbidden))
                .oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(converter))
                        .authenticationEntryPoint(unauthorized).accessDeniedHandler(forbidden))
                .authorizeHttpRequests(a -> a
                        .requestMatchers(HttpMethod.POST, ci).permitAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/health", "/api/v1/auth/accounts", "/api/v1/auth/csrf",
                                "/v3/api-docs").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/register",
                                "/api/v1/auth/logout-all", "/api/v1/auth/login", "/api/v1/auth/refresh").permitAll()
                        .requestMatchers("/api/v1/admin/**").hasRole("SUPER_ADMIN")
                        .requestMatchers("/api/v1/**").authenticated()
                        .anyRequest().denyAll())
                .build();
    }
}
