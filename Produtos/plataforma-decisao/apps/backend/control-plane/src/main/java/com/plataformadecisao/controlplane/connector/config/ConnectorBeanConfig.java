package com.plataformadecisao.controlplane.connector.config;

import com.plataformadecisao.controlplane.connector.adapter.out.http.JdkConnectorProbeAdapter;
import com.plataformadecisao.controlplane.connector.application.service.ConnectorBindingService;
import com.plataformadecisao.controlplane.connector.application.service.ConnectorConnectivityTestService;
import com.plataformadecisao.controlplane.connector.application.service.ConnectorManagementService;
import com.plataformadecisao.controlplane.connector.application.service.ConnectorOutboxRelay;
import com.plataformadecisao.controlplane.connector.domain.port.ConnectorProbePort;
import com.plataformadecisao.controlplane.connector.domain.port.ConnectorRepositoryPort;
import com.plataformadecisao.controlplane.connector.domain.port.ConnectorUpdatedPublisherPort;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Duration;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

@Configuration
public class ConnectorBeanConfig {

    @Bean
    Set<String> connectorAllowedHosts(@Value("${app.connectors.allowed-hosts:}") String raw) {
        if (raw == null || raw.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }

    @Bean
    ConnectorProbePort connectorProbePort(
            Set<String> connectorAllowedHosts,
            @Value("${app.connectors.allow-http-local:false}") boolean allowHttpLocal,
            JsonMapper jsonMapper
    ) {
        return new JdkConnectorProbeAdapter(connectorAllowedHosts, allowHttpLocal, jsonMapper);
    }

    @Bean
    ConnectorManagementService connectorManagementService(
            ConnectorRepositoryPort repository,
            Set<String> connectorAllowedHosts,
            @Value("${app.connectors.allow-http-local:false}") boolean allowHttpLocal,
            ObjectProvider<Clock> clockProvider
    ) {
        return new ConnectorManagementService(
                repository, connectorAllowedHosts, allowHttpLocal, clockProvider.getIfAvailable(Clock::systemUTC));
    }

    @Bean
    ConnectorBindingService connectorBindingService(ConnectorRepositoryPort repository) {
        return new ConnectorBindingService(repository);
    }

    @Bean
    ConnectorConnectivityTestService connectorConnectivityTestService(
            ConnectorRepositoryPort repository,
            ConnectorProbePort probePort,
            Set<String> connectorAllowedHosts,
            @Value("${app.connectors.allow-http-local:false}") boolean allowHttpLocal
    ) {
        return new ConnectorConnectivityTestService(repository, probePort, connectorAllowedHosts, allowHttpLocal);
    }

    @Bean
    ConnectorOutboxRelay connectorOutboxRelay(
            ConnectorRepositoryPort repository,
            ConnectorUpdatedPublisherPort publisher,
            ObjectProvider<Clock> clockProvider
    ) {
        return new ConnectorOutboxRelay(
                repository, publisher, clockProvider.getIfAvailable(Clock::systemUTC),
                "control-plane", Duration.ofSeconds(30), 5, 20);
    }
}
