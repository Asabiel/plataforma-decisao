package com.plataformadecisao.controlplane.mlregistry.config;

import com.plataformadecisao.controlplane.mlregistry.application.service.MlModelBindingService;
import com.plataformadecisao.controlplane.mlregistry.application.service.MlModelOutboxRelayService;
import com.plataformadecisao.controlplane.mlregistry.application.service.MlModelRegistryService;
import com.plataformadecisao.controlplane.mlregistry.domain.port.out.MlRegistryPorts.EngineMlBindingRepositoryPort;
import com.plataformadecisao.controlplane.mlregistry.domain.port.out.MlRegistryPorts.MlModelEventPublisherPort;
import com.plataformadecisao.controlplane.mlregistry.domain.port.out.MlRegistryPorts.MlModelOutboxRepositoryPort;
import com.plataformadecisao.controlplane.mlregistry.domain.port.out.MlRegistryPorts.MlModelRepositoryPort;
import com.plataformadecisao.controlplane.mlregistry.domain.port.out.MlRegistryPorts.MlModelVersionRepositoryPort;
import com.plataformadecisao.controlplane.mlregistry.domain.port.out.MlRegistryPorts.ModelArtifactStoragePort;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration
public class MlRegistryBeanConfig {

    @Bean
    MlModelRegistryService mlModelRegistryService(
        MlModelRepositoryPort modelRepo,
        MlModelVersionRepositoryPort versionRepo,
        ModelArtifactStoragePort storage,
        EngineMlBindingRepositoryPort bindingRepo,
        MlModelOutboxRepositoryPort outboxRepo,
        @Value("${app.ml.max-artifact-bytes:52428800}") long maxArtifactBytes,
        Clock clock
    ) {
        return new MlModelRegistryService(modelRepo, versionRepo, storage, bindingRepo, outboxRepo, maxArtifactBytes, clock);
    }

    @Bean
    MlModelBindingService mlModelBindingService(
        EngineMlBindingRepositoryPort bindingRepo,
        MlModelVersionRepositoryPort versionRepo,
        Clock clock
    ) {
        return new MlModelBindingService(bindingRepo, versionRepo, clock);
    }

    @Bean
    MlModelOutboxRelayService mlModelOutboxRelayService(
        MlModelOutboxRepositoryPort outboxRepo,
        MlModelEventPublisherPort publisher,
        Clock clock
    ) {
        return new MlModelOutboxRelayService(outboxRepo, publisher, clock);
    }

    @Configuration
    @ConditionalOnProperty(name = "app.ml.relay.enabled", havingValue = "true", matchIfMissing = true)
    static class MlOutboxScheduler {
        private final MlModelOutboxRelayService relayService;

        MlOutboxScheduler(MlModelOutboxRelayService relayService) {
            this.relayService = relayService;
        }

        @Scheduled(fixedDelayString = "${app.ml.relay.fixed-delay-ms:15000}")
        void publishPending() {
            relayService.relayPending(20);
        }
    }
}
