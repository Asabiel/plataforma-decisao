package com.plataformadecisao.controlplane.governance.config;

import com.plataformadecisao.controlplane.governance.domain.model.ActorPrincipal;
import com.plataformadecisao.controlplane.governance.domain.model.PlatformRole;
import com.plataformadecisao.controlplane.governance.domain.port.out.CurrentActorPort;
import java.util.Collection;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Configuração de segurança OIDC/JWT Resource Server com RBAC estrito ({@code app.security.enabled=true}) (US-021, RN-022).
 * Ignora completamente {@code X-Actor-Id}, extraindo identidade e papéis exclusivamente do JWT.
 */
@Configuration
@EnableMethodSecurity
@ConditionalOnProperty(name = "app.security.enabled", havingValue = "true")
public class OidcSecurityConfig {

    @Bean
    SecurityFilterChain oidcSecurityFilterChain(
        HttpSecurity http,
        @Value("${app.security.roles-claim:roles}") String rolesClaim
    ) throws Exception {
        Converter<Jwt, AbstractAuthenticationToken> converter = jwt -> {
            Collection<GrantedAuthority> authorities = extractRoles(jwt, rolesClaim).stream()
                .map(role -> new SimpleGrantedAuthority("ROLE_" + role.name()))
                .collect(Collectors.toList());
            String principalName = jwt.getClaimAsString("preferred_username");
            if (principalName == null || principalName.isBlank()) {
                principalName = jwt.getSubject();
            }
            return new JwtAuthenticationToken(jwt, authorities, principalName);
        };

        return http
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/actuator/health/**", "/actuator/prometheus", "/api/v1/auth/config").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/v1/gitops/webhooks/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/auth/me").authenticated()
                .requestMatchers("/api/v1/tenants/**", "/api/v1/gitops/configs/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/v1/promotions/**").hasAnyRole("OPERATOR", "APPROVER", "ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/v1/engines/*/versions/*/export-bundle", "/api/v1/kie-engines/*/versions/*/export-bundle").hasAnyRole("OPERATOR", "APPROVER", "ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/v1/promotions/**").hasAnyRole("VIEWER", "AUTHOR", "APPROVER", "OPERATOR", "ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/v1/engines/*/sandbox/counterfactual", "/api/v1/kie-engines/*/sandbox/counterfactual").hasAnyRole("VIEWER", "AUTHOR", "APPROVER", "OPERATOR", "ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/v1/change-requests/**").hasAnyRole("VIEWER", "AUTHOR", "APPROVER", "OPERATOR", "ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/v1/change-requests/*/approve", "/api/v1/change-requests/*/reject").hasAnyRole("APPROVER", "ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/v1/change-requests/*/cancel").hasAnyRole("AUTHOR", "ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/v1/**").hasAnyRole("VIEWER", "AUTHOR", "APPROVER", "OPERATOR", "ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/v1/engines", "/api/v1/kie-engines").hasAnyRole("OPERATOR", "ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/v1/engines/*", "/api/v1/kie-engines/*").hasAnyRole("OPERATOR", "ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/v1/connectors", "/api/v1/connectors/**").hasAnyRole("OPERATOR", "ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/v1/connectors/**", "/api/v1/engines/*/connectors", "/api/v1/kie-engines/*/connectors").hasAnyRole("OPERATOR", "ADMIN")
                .requestMatchers(HttpMethod.DELETE, "/api/v1/connectors/**").hasAnyRole("OPERATOR", "ADMIN")
                .requestMatchers("/api/v1/**").hasAnyRole("AUTHOR", "OPERATOR", "ADMIN")
                .anyRequest().authenticated()
            )
            .oauth2ResourceServer(oauth2 -> oauth2.jwt(jwt -> jwt.jwtAuthenticationConverter(converter)))
            .build();
    }

    @Bean
    CurrentActorPort jwtCurrentActorPort(@Value("${app.security.roles-claim:roles}") String rolesClaim) {
        return ignoredHeader -> {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth instanceof JwtAuthenticationToken jwtAuth) {
                Jwt jwt = jwtAuth.getToken();
                String actorId = jwt.getClaimAsString("preferred_username");
                if (actorId == null || actorId.isBlank()) {
                    actorId = jwt.getSubject();
                }
                String displayName = jwt.getClaimAsString("name");
                Set<PlatformRole> roles = extractRoles(jwt, rolesClaim);
                return new ActorPrincipal(actorId, displayName == null ? actorId : displayName, roles);
            }
            if (auth != null && auth.isAuthenticated()) {
                Set<PlatformRole> roles = auth.getAuthorities().stream()
                    .map(GrantedAuthority::getAuthority)
                    .map(a -> a.startsWith("ROLE_") ? a.substring(5) : a)
                    .map(OidcSecurityConfig::parseRole)
                    .filter(r -> r != null)
                    .collect(Collectors.toCollection(() -> EnumSet.noneOf(PlatformRole.class)));
                return new ActorPrincipal(auth.getName(), auth.getName(), roles);
            }
            throw new IllegalStateException("Contexto de segurança sem principal autenticado.");
        };
    }

    static Set<PlatformRole> extractRoles(Jwt jwt, String rolesClaimPath) {
        Object current = jwt.getClaims();
        for (String segment : rolesClaimPath.split("\\.")) {
            if (current instanceof Map<?, ?> map) {
                current = map.get(segment);
            } else {
                current = null;
                break;
            }
        }
        Set<PlatformRole> roles = EnumSet.noneOf(PlatformRole.class);
        if (current instanceof Collection<?> items) {
            for (Object item : items) {
                PlatformRole parsed = parseRole(String.valueOf(item));
                if (parsed != null) {
                    roles.add(parsed);
                }
            }
        }
        return roles;
    }

    private static PlatformRole parseRole(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return PlatformRole.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }
}
