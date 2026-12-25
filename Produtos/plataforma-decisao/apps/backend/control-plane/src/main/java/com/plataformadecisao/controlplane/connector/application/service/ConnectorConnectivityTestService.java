package com.plataformadecisao.controlplane.connector.application.service;

import com.plataformadecisao.controlplane.connector.domain.exception.ConnectorExceptions;
import com.plataformadecisao.controlplane.connector.domain.model.ConnectorTestResult;
import com.plataformadecisao.controlplane.connector.domain.model.ManagedConnector;
import com.plataformadecisao.controlplane.connector.domain.port.ConnectorProbePort;
import com.plataformadecisao.controlplane.connector.domain.port.ConnectorRepositoryPort;
import com.plataformadecisao.core.enrichment.SsrfUrlValidator;

import java.util.Map;
import java.util.Objects;
import java.util.Set;

public class ConnectorConnectivityTestService {

    private final ConnectorRepositoryPort repository;
    private final ConnectorProbePort probePort;
    private final Set<String> allowedHosts;
    private final boolean allowHttpLocal;

    public ConnectorConnectivityTestService(
            ConnectorRepositoryPort repository,
            ConnectorProbePort probePort,
            Set<String> allowedHosts,
            boolean allowHttpLocal
    ) {
        this.repository = Objects.requireNonNull(repository);
        this.probePort = Objects.requireNonNull(probePort);
        this.allowedHosts = allowedHosts == null ? Set.of() : Set.copyOf(allowedHosts);
        this.allowHttpLocal = allowHttpLocal;
    }

    public ConnectorTestResult testConnector(String connectorKey, Map<String, Object> sampleInput) {
        ManagedConnector connector = repository.findByKey(connectorKey)
                .orElseThrow(() -> new ConnectorExceptions.ConnectorNotFoundException("Conector não encontrado: " + connectorKey));
        try {
            SsrfUrlValidator.validateUrl(
                    connector.definition().baseUrl(),
                    connector.definition().pathTemplate(),
                    allowedHosts,
                    allowHttpLocal
            );
        } catch (IllegalArgumentException ex) {
            throw new ConnectorExceptions.SsrfPolicyViolationException(ex.getMessage());
        }
        return probePort.executeProbe(connector.definition(), sampleInput == null ? Map.of() : sampleInput);
    }
}
