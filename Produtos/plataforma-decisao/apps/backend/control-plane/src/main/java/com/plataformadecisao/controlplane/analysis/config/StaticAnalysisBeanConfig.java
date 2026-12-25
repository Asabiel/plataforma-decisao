package com.plataformadecisao.controlplane.analysis.config;

import com.plataformadecisao.controlplane.analysis.application.service.StaticAnalysisService;
import com.plataformadecisao.controlplane.analysis.domain.port.out.KieDmnStaticAnalyzerPort;
import com.plataformadecisao.controlplane.analysis.domain.port.out.StaticAnalysisMetricsPort;
import com.plataformadecisao.controlplane.engine.domain.port.out.EngineRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnDraftRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineRepositoryPort;
import com.plataformadecisao.controlplane.ruleset.domain.port.out.RuleDraftRepositoryPort;
import java.time.Clock;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuração Spring de beans do contexto {@code analysis} (US-019).
 */
@Configuration
public class StaticAnalysisBeanConfig {

    @Bean
    StaticAnalysisService staticAnalysisService(
        EngineRepositoryPort engineRepository,
        RuleDraftRepositoryPort draftRepository,
        KieEngineRepositoryPort kieEngineRepository,
        KieDmnDraftRepositoryPort kieDraftRepository,
        KieDmnStaticAnalyzerPort kieStaticAnalyzer,
        StaticAnalysisMetricsPort metricsPort,
        ObjectProvider<Clock> clockProvider
    ) {
        return new StaticAnalysisService(
            engineRepository,
            draftRepository,
            kieEngineRepository,
            kieDraftRepository,
            kieStaticAnalyzer,
            metricsPort,
            clockProvider.getIfAvailable(Clock::systemUTC)
        );
    }
}
