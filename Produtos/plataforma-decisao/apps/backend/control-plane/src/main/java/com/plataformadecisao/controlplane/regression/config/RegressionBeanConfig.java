package com.plataformadecisao.controlplane.regression.config;

import com.plataformadecisao.controlplane.engine.domain.port.out.EngineRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnDraftRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnEvaluatorPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KiePublishedSnapshotReaderPort;
import com.plataformadecisao.controlplane.regression.application.service.TestScenarioManagementService;
import com.plataformadecisao.controlplane.regression.application.service.TestSuiteExecutionService;
import com.plataformadecisao.controlplane.regression.domain.port.out.RegressionMetricsPort;
import com.plataformadecisao.controlplane.regression.domain.port.out.TestScenarioRepositoryPort;
import com.plataformadecisao.controlplane.regression.domain.port.out.TestSuiteRunRepositoryPort;
import com.plataformadecisao.controlplane.ruleset.domain.port.out.RuleDraftRepositoryPort;
import com.plataformadecisao.controlplane.sandbox.domain.port.out.PublishedSnapshotReaderPort;
import java.time.Clock;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RegressionBeanConfig {

    @Bean
    TestScenarioManagementService testScenarioManagementService(
        TestScenarioRepositoryPort scenarioRepository,
        EngineRepositoryPort engineRepository,
        KieEngineRepositoryPort kieEngineRepository,
        ObjectProvider<Clock> clockProvider
    ) {
        return new TestScenarioManagementService(
            scenarioRepository,
            engineRepository,
            kieEngineRepository,
            clockProvider.getIfAvailable(Clock::systemUTC),
            () -> UUID.randomUUID().toString()
        );
    }

    @Bean
    TestSuiteExecutionService testSuiteExecutionService(
        TestScenarioRepositoryPort scenarioRepository,
        TestSuiteRunRepositoryPort runRepository,
        EngineRepositoryPort engineRepository,
        RuleDraftRepositoryPort draftRepository,
        PublishedSnapshotReaderPort publishedSnapshotReader,
        KieEngineRepositoryPort kieEngineRepository,
        KieDmnDraftRepositoryPort kieDraftRepository,
        KiePublishedSnapshotReaderPort kiePublishedSnapshotReader,
        KieDmnEvaluatorPort kieEvaluator,
        RegressionMetricsPort metricsPort,
        ObjectProvider<Clock> clockProvider
    ) {
        return new TestSuiteExecutionService(
            scenarioRepository,
            runRepository,
            engineRepository,
            draftRepository,
            publishedSnapshotReader,
            kieEngineRepository,
            kieDraftRepository,
            kiePublishedSnapshotReader,
            kieEvaluator,
            metricsPort,
            clockProvider.getIfAvailable(Clock::systemUTC),
            () -> UUID.randomUUID().toString()
        );
    }
}
