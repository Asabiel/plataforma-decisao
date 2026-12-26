package com.plataformadecisao.controlplane.kiedmn.config;

import com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence.KieDmnDraftPersistenceMapper;
import com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence.KieDmnSnapshotPersistenceMapper;
import com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence.KieEnginePersistenceMapper;
import com.plataformadecisao.controlplane.kiedmn.application.service.KieDmnDraftManagementService;
import com.plataformadecisao.controlplane.kiedmn.application.service.KieDmnPublicationOutboxRelay;
import com.plataformadecisao.controlplane.kiedmn.application.service.KieDmnPublicationService;
import com.plataformadecisao.controlplane.kiedmn.application.service.KieDmnSandboxSimulationService;
import com.plataformadecisao.controlplane.kiedmn.application.service.KieEngineManagementService;
import com.plataformadecisao.controlplane.kiedmn.application.service.RollbackKieDmnVersionService;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.DmnModelValidatorPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnDraftRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnEvaluatorPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnPublishedEventPublisherPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnSnapshotRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineVersionSequencePort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieIdempotencyStorePort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KiePublicationMetricsPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KiePublicationOutboxPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KiePublishedSnapshotReaderPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieSandboxMlExecutorPort;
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
    KieDmnSnapshotPersistenceMapper kieDmnSnapshotPersistenceMapper() {
        return new KieDmnSnapshotPersistenceMapper();
    }

    @Bean
    KiePublicationMetricsPort kiePublicationMetricsPort(
        ObjectProvider<MeterRegistry> meterRegistryProvider,
        KiePublicationOutboxPort outboxPort
    ) {
        MeterRegistry registry = meterRegistryProvider.getIfAvailable();
        if (registry == null) {
            return KiePublicationMetricsPort.NOOP;
        }
        Gauge.builder("plataforma_decisao_kie_outbox_pending", outboxPort, KiePublicationOutboxPort::countPending)
            .description("Snapshots DMN publicados aguardando envio ao Kafka no Embedded Outbox")
            .register(registry);
        return (engineKey, status, origin) -> {
            Counter.builder("plataforma_decisao_kie_publications_total")
                .tag("engineKey", engineKey)
                .tag("status", status.name())
                .register(registry)
                .increment();
            Counter.builder("plataforma_decisao_kie_outbox_dispatch_total")
                .tag("status", status.name())
                .tag("origin", origin)
                .register(registry)
                .increment();
        };
    }

    @Bean
    KieDmnPublicationOutboxRelay kieDmnPublicationOutboxRelay(
        KiePublicationOutboxPort outboxPort,
        KieDmnPublishedEventPublisherPort eventPublisherPort,
        KiePublicationMetricsPort metricsPort,
        Clock systemClock,
        @Value("${app.outbox.relay.retry-backoff-ms:5000}") long retryBackoffMs,
        @Value("${app.outbox.relay.max-attempts:5}") int maxAttempts,
        @Value("${app.outbox.relay.batch-size:50}") int batchSize
    ) {
        return new KieDmnPublicationOutboxRelay(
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
        KieDmnEvaluatorPort evaluatorPort,
        ObjectProvider<KieSandboxMlExecutorPort> mlExecutorProvider
    ) {
        return new KieDmnSandboxSimulationService(
            engineRepositoryPort,
            draftRepositoryPort,
            snapshotReaderPort,
            evaluatorPort,
            mlExecutorProvider.getIfAvailable(() -> KieSandboxMlExecutorPort.NOOP)
        );
    }

    @Bean
    KieDmnPublicationService kieDmnPublicationService(
        KieEngineRepositoryPort engineRepositoryPort,
        KieDmnDraftRepositoryPort draftRepositoryPort,
        DmnModelValidatorPort modelValidatorPort,
        KieDmnSnapshotRepositoryPort snapshotRepositoryPort,
        KieEngineVersionSequencePort versionSequencePort,
        KieIdempotencyStorePort idempotencyStorePort,
        KieDmnPublicationOutboxRelay outboxRelay,
        Clock systemClock
    ) {
        return new KieDmnPublicationService(
            engineRepositoryPort,
            draftRepositoryPort,
            modelValidatorPort,
            snapshotRepositoryPort,
            versionSequencePort,
            idempotencyStorePort,
            outboxRelay,
            systemClock,
            () -> UUID.randomUUID().toString()
        );
    }

    @Bean
    RollbackKieDmnVersionService rollbackKieDmnVersionService(
        KieEngineRepositoryPort engineRepositoryPort,
        KieDmnSnapshotRepositoryPort snapshotRepositoryPort,
        KieEngineVersionSequencePort versionSequencePort,
        KieIdempotencyStorePort idempotencyStorePort,
        KieDmnPublicationOutboxRelay outboxRelay,
        Clock systemClock
    ) {
        return new RollbackKieDmnVersionService(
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
