package com.plataformadecisao.controlplane.governance.config;

import jakarta.annotation.PostConstruct;
import java.util.Arrays;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Impede inicialização em perfil {@code prod} com {@code app.security.enabled=false} (US-021, RN-022).
 */
@Component
public class ProdSecurityGuard {

    private final Environment environment;
    private final boolean securityEnabled;

    public ProdSecurityGuard(
        Environment environment,
        @Value("${app.security.enabled:false}") boolean securityEnabled
    ) {
        this.environment = environment;
        this.securityEnabled = securityEnabled;
    }

    @PostConstruct
    void verify() {
        boolean isProd = Arrays.stream(environment.getActiveProfiles())
            .anyMatch(p -> "prod".equalsIgnoreCase(p));
        if (isProd && !securityEnabled) {
            throw new IllegalStateException(
                "Inicialização abortada (fail-fast): perfil 'prod' exige APP_SECURITY_ENABLED=true (RN-022)."
            );
        }
    }
}
