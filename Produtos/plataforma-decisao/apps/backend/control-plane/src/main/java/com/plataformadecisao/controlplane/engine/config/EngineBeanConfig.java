package com.plataformadecisao.controlplane.engine.config;

import com.plataformadecisao.controlplane.engine.adapter.out.persistence.EnginePersistenceMapper;
import com.plataformadecisao.controlplane.engine.application.service.EngineManagementService;
import com.plataformadecisao.controlplane.engine.domain.port.out.EngineContractCompatibilityPort;
import com.plataformadecisao.controlplane.engine.domain.port.out.EngineRepositoryPort;
import java.time.Clock;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Composição dos beans de aplicação e adaptadores do domínio de motores.
 */
@Configuration
public class EngineBeanConfig {

    @Bean
    Clock systemClock() {
        return Clock.systemUTC();
    }

    @Bean
    EnginePersistenceMapper enginePersistenceMapper() {
        return new EnginePersistenceMapper();
    }

    @Bean
    @ConditionalOnMissingBean(EngineContractCompatibilityPort.class)
    EngineContractCompatibilityPort defaultEngineContractCompatibilityPort() {
        return (engineKey, currentContract, proposedContract) -> {
        };
    }

    @Bean
    EngineManagementService engineManagementService(
        EngineRepositoryPort repositoryPort,
        EngineContractCompatibilityPort contractCompatibilityPort,
        Clock systemClock
    ) {
        return new EngineManagementService(
            repositoryPort,
            contractCompatibilityPort,
            systemClock,
            () -> UUID.randomUUID().toString()
        );
    }
}
