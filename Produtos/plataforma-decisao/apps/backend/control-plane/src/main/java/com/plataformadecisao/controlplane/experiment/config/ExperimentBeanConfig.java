package com.plataformadecisao.controlplane.experiment.config;

import com.plataformadecisao.controlplane.experiment.application.service.ExperimentManagementService;
import com.plataformadecisao.controlplane.experiment.application.service.ExperimentPolicyOutboxRelay;
import com.plataformadecisao.controlplane.experiment.domain.port.out.ActiveExperimentCheckPort;
import com.plataformadecisao.controlplane.experiment.domain.port.out.ExperimentEnginePort;
import com.plataformadecisao.controlplane.experiment.domain.port.out.ExperimentPolicyPublisherPort;
import com.plataformadecisao.controlplane.experiment.domain.port.out.ExperimentRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.application.service.KieDmnPublicationService;
import com.plataformadecisao.controlplane.kiedmn.application.service.RollbackKieDmnVersionService;
import com.plataformadecisao.controlplane.publication.application.service.RollbackRuleVersionService;
import com.plataformadecisao.controlplane.publication.application.service.RulePublicationService;
import com.plataformadecisao.controlplane.topology.application.service.TopologyQueryService;
import com.plataformadecisao.controlplane.topology.domain.model.EngineTopologySummary.ActiveExperimentSummary;
import com.plataformadecisao.controlplane.topology.domain.port.out.TopologyExperimentLookupPort;
import java.time.Clock;
import java.time.Duration;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration
public class ExperimentBeanConfig {

    @Bean
    ExperimentPolicyOutboxRelay experimentPolicyOutboxRelay(
        ExperimentRepositoryPort repository,
        ExperimentPolicyPublisherPort publisher,
        Clock clock,
        @Value("${app.experiment.relay.retry-backoff-ms:15000}") long retryBackoffMs,
        @Value("${app.experiment.relay.claim-lease-ms:30000}") long claimLeaseMs,
        @Value("${app.experiment.relay.max-attempts:5}") int maxAttempts,
        @Value("${app.experiment.relay.batch-size:20}") int batchSize,
        @Value("${HOSTNAME:control-plane}") String claimOwner
    ) {
        return new ExperimentPolicyOutboxRelay(
            repository, publisher, clock,
            Duration.ofMillis(retryBackoffMs), Duration.ofMillis(claimLeaseMs),
            maxAttempts, batchSize, claimOwner
        );
    }

    @Bean
    ExperimentManagementService experimentManagementService(
        ExperimentRepositoryPort repository,
        ExperimentEnginePort enginePort,
        ExperimentPolicyOutboxRelay outboxRelay,
        Clock clock,
        RulePublicationService rulePublicationService,
        KieDmnPublicationService kieDmnPublicationService,
        RollbackRuleVersionService rollbackRuleVersionService,
        RollbackKieDmnVersionService rollbackKieDmnVersionService,
        TopologyQueryService topologyQueryService
    ) {
        ExperimentManagementService service = new ExperimentManagementService(
            repository, enginePort, outboxRelay, clock, () -> UUID.randomUUID().toString()
        );
        ActiveExperimentCheckPort checkPort = service::hasActiveExperiment;
        rulePublicationService.setActiveExperimentCheck(checkPort);
        kieDmnPublicationService.setActiveExperimentCheck(checkPort);
        rollbackRuleVersionService.setActiveExperimentCheck(checkPort);
        rollbackKieDmnVersionService.setActiveExperimentCheck(checkPort);
        TopologyExperimentLookupPort lookupPort = (engineType, engineKey) ->
            repository.findActive(engineType, engineKey).map(e -> new ActiveExperimentSummary(
                e.id(), e.mode().name(), e.championVersion(), e.challengerVersion(), e.challengerPercentage()
            ));
        topologyQueryService.setExperimentLookup(lookupPort);
        return service;
    }

    @Bean
    ExperimentPolicyOutboxScheduler experimentPolicyOutboxScheduler(
        ExperimentPolicyOutboxRelay relay,
        @Value("${app.outbox.relay.enabled:true}") boolean enabled
    ) {
        return new ExperimentPolicyOutboxScheduler(relay, enabled);
    }

    public static class ExperimentPolicyOutboxScheduler {
        private final ExperimentPolicyOutboxRelay relay;
        private final boolean enabled;

        public ExperimentPolicyOutboxScheduler(ExperimentPolicyOutboxRelay relay, boolean enabled) {
            this.relay = relay;
            this.enabled = enabled;
        }

        @Scheduled(fixedDelayString = "${app.experiment.relay.fixed-delay-ms:15000}")
        public void tick() {
            if (enabled) {
                relay.relayPending();
            }
        }
    }
}
