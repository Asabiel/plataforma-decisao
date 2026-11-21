package com.plataformadecisao.controlplane.ruleset.config;

import com.plataformadecisao.controlplane.engine.domain.port.out.EngineContractCompatibilityPort;
import com.plataformadecisao.controlplane.engine.domain.port.out.EngineRepositoryPort;
import com.plataformadecisao.controlplane.ruleset.adapter.out.persistence.RuleDraftPersistenceMapper;
import com.plataformadecisao.controlplane.ruleset.application.service.DraftEngineContractCompatibilityAdapter;
import com.plataformadecisao.controlplane.ruleset.application.service.RuleDraftManagementService;
import com.plataformadecisao.controlplane.ruleset.domain.port.out.RuleDraftRepositoryPort;
import java.time.Clock;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/**
 * Composição dos beans do contexto {@code ruleset} e integração de compatibilidade de contratos (RN-011).
 */
@Configuration
public class RuleDraftBeanConfig {

    @Bean
    RuleDraftPersistenceMapper ruleDraftPersistenceMapper() {
        return new RuleDraftPersistenceMapper();
    }

    @Bean
    @Primary
    EngineContractCompatibilityPort draftEngineContractCompatibilityPort(
        RuleDraftRepositoryPort draftRepositoryPort
    ) {
        return new DraftEngineContractCompatibilityAdapter(draftRepositoryPort);
    }

    @Bean
    RuleDraftManagementService ruleDraftManagementService(
        EngineRepositoryPort engineRepositoryPort,
        RuleDraftRepositoryPort draftRepositoryPort,
        Clock systemClock
    ) {
        return new RuleDraftManagementService(
            engineRepositoryPort,
            draftRepositoryPort,
            systemClock,
            () -> UUID.randomUUID().toString()
        );
    }
}
