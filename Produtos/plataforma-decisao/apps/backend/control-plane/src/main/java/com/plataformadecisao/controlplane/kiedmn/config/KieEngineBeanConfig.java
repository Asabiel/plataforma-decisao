package com.plataformadecisao.controlplane.kiedmn.config;

import com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence.KieDmnDraftPersistenceMapper;
import com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence.KieEnginePersistenceMapper;
import com.plataformadecisao.controlplane.kiedmn.application.service.KieDmnDraftManagementService;
import com.plataformadecisao.controlplane.kiedmn.application.service.KieDmnSandboxSimulationService;
import com.plataformadecisao.controlplane.kiedmn.application.service.KieEngineManagementService;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.DmnModelValidatorPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnDraftRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnEvaluatorPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KiePublishedSnapshotReaderPort;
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
    KieDmnDraftPersistenceMapper kieDmnDraftPersistenceMapper() {
        return new KieDmnDraftPersistenceMapper();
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

    @Bean
    KieDmnDraftManagementService kieDmnDraftManagementService(
        KieEngineRepositoryPort engineRepositoryPort,
        KieDmnDraftRepositoryPort draftRepositoryPort,
        DmnModelValidatorPort modelValidatorPort,
        Clock systemClock
    ) {
        return new KieDmnDraftManagementService(
            engineRepositoryPort,
            draftRepositoryPort,
            modelValidatorPort,
            systemClock,
            () -> UUID.randomUUID().toString()
        );
    }

    @Bean
    KieDmnSandboxSimulationService kieDmnSandboxSimulationService(
        KieEngineRepositoryPort engineRepositoryPort,
        KieDmnDraftRepositoryPort draftRepositoryPort,
        KiePublishedSnapshotReaderPort snapshotReaderPort,
        KieDmnEvaluatorPort evaluatorPort
    ) {
        return new KieDmnSandboxSimulationService(
            engineRepositoryPort,
            draftRepositoryPort,
            snapshotReaderPort,
            evaluatorPort
        );
    }
}
