package com.plataformadecisao.controlplane.kiedmn.config;

import com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence.KieEnginePersistenceMapper;
import com.plataformadecisao.controlplane.kiedmn.application.service.KieEngineManagementService;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineRepositoryPort;
import java.time.Clock;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Composição dos beans de aplicação e mapeadores do domínio segregado Apache KIE DMN.
 */
@Configuration
public class KieEngineBeanConfig {

    @Bean
    KieEnginePersistenceMapper kieEnginePersistenceMapper() {
        return new KieEnginePersistenceMapper();
    }

    @Bean
    KieEngineManagementService kieEngineManagementService(
        KieEngineRepositoryPort repositoryPort,
        Clock systemClock
    ) {
        return new KieEngineManagementService(
            repositoryPort,
            systemClock,
            () -> UUID.randomUUID().toString()
        );
    }
}
