package com.plataformadecisao.controlplane.publication.config;

import com.plataformadecisao.controlplane.engine.domain.port.out.EngineRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnDraftRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnSnapshotRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineRepositoryPort;
import com.plataformadecisao.controlplane.publication.adapter.out.persistence.RuleSnapshotPersistenceMapper;
import com.plataformadecisao.controlplane.publication.application.service.RollbackRuleVersionService;
import com.plataformadecisao.controlplane.publication.application.service.RulePublicationOutboxRelay;
import com.plataformadecisao.controlplane.publication.application.service.RulePublicationService;
import com.plataformadecisao.controlplane.publication.application.service.VersionDiffService;
import com.plataformadecisao.controlplane.publication.domain.port.out.EngineVersionSequencePort;
import com.plataformadecisao.controlplane.publication.domain.port.out.IdempotencyStorePort;
import com.plataformadecisao.controlplane.publication.domain.port.out.PublicationMetricsPort;
import com.plataformadecisao.controlplane.publication.domain.port.out.PublicationOutboxPort;
import com.plataformadecisao.controlplane.publication.domain.port.out.RulePublishedEventPublisherPort;
import com.plataformadecisao.controlplane.publication.domain.port.out.RuleSnapshotRepositoryPort;
import com.plataformadecisao.controlplane.ruleset.domain.port.out.RuleDraftRepositoryPort;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.Duration;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Composição dos beans do contexto {@code publication} e registro de métricas Micrometer.
 */
@Configuration
public class PublicationBeanConfig {

    @Bean
    RuleSnapshotPersistenceMapper ruleSnapshotPersistenceMapper() {
        return new RuleSnapshotPersistenceMapper();
    }

    @Bean
    PublicationMetricsPort publicationMetricsPort(
        ObjectProvider<MeterRegistry> meterRegistryProvider,
        PublicationOutboxPort outboxPort
    ) {
        MeterRegistry registry = meterRegistryProvider.getIfAvailable();
        if (registry == null) {
            return PublicationMetricsPort.NOOP;
        }
        Gauge.builder("plataforma_decisao_outbox_pending", outboxPort, PublicationOutboxPort::countPending)
            .description("Quantidade de snapshots publicados aguardando envio ao Kafka no Embedded Outbox")
            .register(registry);
        return (engineKey, status) -> Counter.builder("plataforma_decisao_publications_total")
            .tag("engineKey", engineKey)
            .tag("status", status.name())
            .register(registry)
            .increment();
    }

    @Bean
    RulePublicationOutboxRelay rulePublicationOutboxRelay(
        PublicationOutboxPort outboxPort,
        RulePublishedEventPublisherPort eventPublisherPort,
        PublicationMetricsPort metricsPort,
        Clock systemClock,
        @Value("${app.outbox.relay.retry-backoff-ms:5000}") long retryBackoffMs,
        @Value("${app.outbox.relay.max-attempts:5}") int maxAttempts,
        @Value("${app.outbox.relay.batch-size:50}") int batchSize
    ) {
        return new RulePublicationOutboxRelay(
            outboxPort,
            eventPublisherPort,
            metricsPort,
            systemClock,
            Duration.ofMillis(retryBackoffMs),
            maxAttempts,
            batchSize
        );
    }

    @Bean
    RulePublicationService rulePublicationService(
        EngineRepositoryPort engineRepositoryPort,
        RuleDraftRepositoryPort draftRepositoryPort,
        RuleSnapshotRepositoryPort snapshotRepositoryPort,
        EngineVersionSequencePort versionSequencePort,
        IdempotencyStorePort idempotencyStorePort,
        RulePublicationOutboxRelay outboxRelay,
        Clock systemClock
    ) {
        return new RulePublicationService(
            engineRepositoryPort,
            draftRepositoryPort,
            snapshotRepositoryPort,
            versionSequencePort,
            idempotencyStorePort,
            outboxRelay,
            systemClock,
            () -> UUID.randomUUID().toString()
        );
    }

    @Bean
    VersionDiffService versionDiffService(
        EngineRepositoryPort engineRepositoryPort,
        RuleDraftRepositoryPort draftRepositoryPort,
        RuleSnapshotRepositoryPort snapshotRepositoryPort,
        KieEngineRepositoryPort kieEngineRepositoryPort,
        KieDmnDraftRepositoryPort kieDraftRepositoryPort,
        KieDmnSnapshotRepositoryPort kieSnapshotRepositoryPort
    ) {
        return new VersionDiffService(
            engineRepositoryPort,
            draftRepositoryPort,
            snapshotRepositoryPort,
            kieEngineRepositoryPort,
            kieDraftRepositoryPort,
            kieSnapshotRepositoryPort
        );
    }

    @Bean
    RollbackRuleVersionService rollbackRuleVersionService(
        EngineRepositoryPort engineRepositoryPort,
        RuleSnapshotRepositoryPort snapshotRepositoryPort,
        EngineVersionSequencePort versionSequencePort,
        IdempotencyStorePort idempotencyStorePort,
        RulePublicationOutboxRelay outboxRelay,
        Clock systemClock
    ) {
        return new RollbackRuleVersionService(
            engineRepositoryPort,
            snapshotRepositoryPort,
            versionSequencePort,
            idempotencyStorePort,
            outboxRelay,
            systemClock,
            () -> UUID.randomUUID().toString()
        );
    }
}
