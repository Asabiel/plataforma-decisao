package com.plataformadecisao.controlplane.sandbox.config;

import com.plataformadecisao.controlplane.engine.domain.port.out.EngineRepositoryPort;
import com.plataformadecisao.controlplane.ruleset.domain.port.out.RuleDraftRepositoryPort;
import com.plataformadecisao.controlplane.sandbox.application.service.SandboxSimulationService;
import com.plataformadecisao.controlplane.sandbox.domain.port.out.PublishedSnapshotReaderPort;
import com.plataformadecisao.controlplane.sandbox.domain.port.out.SandboxMlExecutorPort;
import com.plataformadecisao.core.evaluation.DecisionTableEvaluator;
import com.plataformadecisao.core.evaluation.RuleEvaluator;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Composição dos beans do contexto {@code sandbox} utilizando o avaliador puro do {@code decision-core}.
 */
@Configuration
public class SandboxBeanConfig {

    @Bean
    RuleEvaluator decisionTableEvaluator() {
        return new DecisionTableEvaluator();
    }

    @Bean
    SandboxSimulationService sandboxSimulationService(
        EngineRepositoryPort engineRepositoryPort,
        RuleDraftRepositoryPort ruleDraftRepositoryPort,
        PublishedSnapshotReaderPort publishedSnapshotReaderPort,
        RuleEvaluator ruleEvaluator,
        ObjectProvider<SandboxMlExecutorPort> mlExecutorProvider
    ) {
        return new SandboxSimulationService(
            engineRepositoryPort,
            ruleDraftRepositoryPort,
            publishedSnapshotReaderPort,
            ruleEvaluator,
            mlExecutorProvider.getIfAvailable(() -> SandboxMlExecutorPort.NOOP)
        );
    }
}
