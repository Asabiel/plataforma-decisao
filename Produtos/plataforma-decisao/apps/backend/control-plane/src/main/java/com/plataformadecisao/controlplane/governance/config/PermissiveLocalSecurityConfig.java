package com.plataformadecisao.controlplane.governance.config;

import com.plataformadecisao.controlplane.governance.domain.model.ActorPrincipal;
import com.plataformadecisao.controlplane.governance.domain.model.PlatformRole;
import com.plataformadecisao.controlplane.governance.domain.port.out.CurrentActorPort;
import java.util.EnumSet;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Configuração de segurança permissiva exclusiva para perfil local ({@code app.security.enabled=false}) (US-021, RN-022).
 */
@Configuration
@ConditionalOnProperty(name = "app.security.enabled", havingValue = "false", matchIfMissing = true)
public class PermissiveLocalSecurityConfig {

    public static final String DEFAULT_LOCAL_ACTOR = "portal-analyst";

    @Bean
    SecurityFilterChain permissiveSecurityFilterChain(HttpSecurity http) throws Exception {
        return http
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
            .build();
    }

    @Bean
    CurrentActorPort localHeaderActorPort() {
        return header -> {
            String actor = (header == null || header.isBlank()) ? DEFAULT_LOCAL_ACTOR : header.trim();
            return new ActorPrincipal(actor, actor, EnumSet.allOf(PlatformRole.class));
        };
    }
}
