package com.plataformadecisao.controlplane.audit.config;

import com.plataformadecisao.controlplane.audit.application.service.AuditIngestionService;
import com.plataformadecisao.controlplane.audit.application.service.AuditQueryService;
import com.plataformadecisao.controlplane.audit.domain.port.out.AuditMetricsPort;
import com.plataformadecisao.controlplane.audit.domain.port.out.DecisionAuditRepositoryPort;
import com.plataformadecisao.controlplane.audit.domain.port.out.EngineAuditRetentionPort;
import com.plataformadecisao.controlplane.engine.domain.port.out.EngineRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineRepositoryPort;
import com.plataformadecisao.core.audit.AuditPolicy;
import com.plataformadecisao.core.engine.EngineKey;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AuditBeanConfig {

    @Bean
    EngineAuditRetentionPort engineAuditRetentionPort(
        EngineRepositoryPort engineRepository,
        KieEngineRepositoryPort kieEngineRepository
    ) {
        return (engineType, engineKey) -> {
            try {
                EngineKey key = new EngineKey(engineKey);
                if ("APACHE_KIE_DMN".equalsIgnoreCase(engineType)) {
                    return kieEngineRepository.findByEngineKey(key)
                        .map(e -> e.policies().auditPolicy().retentionDays())
                        .orElse(AuditPolicy.DEFAULT_RETENTION_DAYS);
                }
                return engineRepository.findByEngineKey(key)
                    .map(e -> e.policies().auditPolicy().retentionDays())
                    .orElse(AuditPolicy.DEFAULT_RETENTION_DAYS);
            } catch (RuntimeException ex) {
                return AuditPolicy.DEFAULT_RETENTION_DAYS;
            }
        };
    }

    @Bean
    AuditMetricsPort auditMetricsPort(ObjectProvider<MeterRegistry> registryProvider) {
        MeterRegistry registry = registryProvider.getIfAvailable();
        if (registry == null) {
            return AuditMetricsPort.NOOP;
        }
        return (engineType, outcome) ->
            registry.counter("plataforma_decisao_audit_ingested_total",
                "engineType", engineType == null ? "UNKNOWN" : engineType,
                "outcome", outcome == null ? "UNKNOWN" : outcome
            ).increment();
    }

    @Bean
    AuditIngestionService auditIngestionService(
        DecisionAuditRepositoryPort repository,
        EngineAuditRetentionPort retentionPort,
        AuditMetricsPort metricsPort
    ) {
        return new AuditIngestionService(repository, retentionPort, metricsPort);
    }

    @Bean
    AuditQueryService auditQueryService(DecisionAuditRepositoryPort repository) {
        return new AuditQueryService(repository);
    }
}
