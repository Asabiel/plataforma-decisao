package com.plataformadecisao.controlplane.topology.config;

import com.plataformadecisao.controlplane.topology.application.service.HeartbeatIngestionService;
import com.plataformadecisao.controlplane.topology.application.service.TopologyQueryService;
import com.plataformadecisao.controlplane.topology.domain.model.TopologyEngineType;
import com.plataformadecisao.controlplane.topology.domain.model.TopologyFilter;
import com.plataformadecisao.controlplane.topology.domain.port.in.GetTopologyUseCase;
import com.plataformadecisao.controlplane.topology.domain.port.out.EngineCatalogPort;
import com.plataformadecisao.controlplane.topology.domain.port.out.RuntimeInstanceRepositoryPort;
import com.plataformadecisao.controlplane.topology.domain.service.TopologyStatusCalculator;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Composição dos beans do contexto {@code topology} e registro de gauges Micrometer.
 */
@Configuration
public class TopologyBeanConfig {

    @Bean
    TopologyStatusCalculator topologyStatusCalculator(
        @Value("${app.topology.heartbeat-timeout-seconds:30}") long heartbeatTimeoutSeconds
    ) {
        return new TopologyStatusCalculator(Duration.ofSeconds(heartbeatTimeoutSeconds));
    }

    @Bean
    HeartbeatIngestionService heartbeatIngestionService(RuntimeInstanceRepositoryPort repositoryPort) {
        return new HeartbeatIngestionService(repositoryPort);
    }

    @Bean
    TopologyQueryService topologyQueryService(
        EngineCatalogPort engineCatalogPort,
        RuntimeInstanceRepositoryPort instanceRepositoryPort,
        TopologyStatusCalculator statusCalculator,
        Clock systemClock
    ) {
        return new TopologyQueryService(engineCatalogPort, instanceRepositoryPort, statusCalculator, systemClock);
    }

    @Bean
    MeterBinder topologyMetricsBinder(GetTopologyUseCase getTopologyUseCase) {
        return (MeterRegistry registry) -> {
            Gauge.builder(
                    "plataforma_decisao_instances_online",
                    getTopologyUseCase,
                    uc -> uc.getTopology(TopologyFilter.empty()).totalOnlineInstances()
                )
                .description("Quantidade de instâncias isoladas em estado ONLINE")
                .register(registry);

            Gauge.builder(
                    "plataforma_decisao_instances_offline",
                    getTopologyUseCase,
                    uc -> uc.getTopology(TopologyFilter.empty()).totalOfflineInstances()
                )
                .description("Quantidade de instâncias isoladas em estado OFFLINE")
                .register(registry);

            Gauge.builder(
                    "plataforma_decisao_instances_out_of_sync",
                    getTopologyUseCase,
                    uc -> uc.getTopology(TopologyFilter.empty()).totalOutOfSyncInstances()
                )
                .description("Quantidade de instâncias isoladas defasadas (OUT_OF_SYNC)")
                .register(registry);

            for (TopologyEngineType type : TopologyEngineType.values()) {
                TopologyFilter typeFilter = new TopologyFilter(null, type, null, null);
                Gauge.builder(
                        "plataforma_decisao_instances_by_type",
                        getTopologyUseCase,
                        uc -> uc.getTopology(typeFilter).totalOnlineInstances()
                    )
                    .description("Quantidade de instâncias isoladas segmentadas por engineType e status")
                    .tag("engineType", type.name())
                    .tag("status", "ONLINE")
                    .register(registry);

                Gauge.builder(
                        "plataforma_decisao_instances_by_type",
                        getTopologyUseCase,
                        uc -> uc.getTopology(typeFilter).totalOfflineInstances()
                    )
                    .description("Quantidade de instâncias isoladas segmentadas por engineType e status")
                    .tag("engineType", type.name())
                    .tag("status", "OFFLINE")
                    .register(registry);

                Gauge.builder(
                        "plataforma_decisao_instances_by_type",
                        getTopologyUseCase,
                        uc -> uc.getTopology(typeFilter).totalOutOfSyncInstances()
                    )
                    .description("Quantidade de instâncias isoladas segmentadas por engineType e status")
                    .tag("engineType", type.name())
                    .tag("status", "OUT_OF_SYNC")
                    .register(registry);

                Gauge.builder(
                        "plataforma_decisao_executions_last_minute",
                        getTopologyUseCase,
                        uc -> uc.getTopology(typeFilter).totalExecutionsLastMinute()
                    )
                    .description("Quantidade total de execuções concluídas no último minuto por engineType (RN-017)")
                    .tag("engineType", type.name())
                    .register(registry);
            }
        };
    }
}
