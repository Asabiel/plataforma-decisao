package com.plataformadecisao.controlplane.connector.application.service;

import com.plataformadecisao.controlplane.connector.domain.exception.ConnectorExceptions;
import com.plataformadecisao.controlplane.connector.domain.model.ConnectorDispatchStatus;
import com.plataformadecisao.controlplane.connector.domain.model.ManagedConnector;
import com.plataformadecisao.controlplane.connector.domain.port.ConnectorRepositoryPort;
import com.plataformadecisao.core.enrichment.ConnectorDefinition;
import com.plataformadecisao.core.enrichment.SsrfUrlValidator;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

public class ConnectorManagementService {

    private final ConnectorRepositoryPort repository;
    private final Set<String> allowedHosts;
    private final boolean allowHttpLocal;
    private final Clock clock;

    public ConnectorManagementService(
            ConnectorRepositoryPort repository,
            Set<String> allowedHosts,
            boolean allowHttpLocal,
            Clock clock
    ) {
        this.repository = Objects.requireNonNull(repository);
        this.allowedHosts = allowedHosts == null ? Set.of() : Set.copyOf(allowedHosts);
        this.allowHttpLocal = allowHttpLocal;
        this.clock = Objects.requireNonNull(clock);
    }

    public ManagedConnector create(ConnectorDefinition definition) {
        validateSsrf(definition);
        if (repository.existsByKey(definition.connectorKey())) {
            throw new ConnectorExceptions.ConnectorAlreadyExistsException(
                    "Conector já cadastrado com chave: " + definition.connectorKey());
        }
        Instant now = clock.instant();
        ConnectorDefinition versioned = withVersion(definition, 1L);
        ManagedConnector connector = new ManagedConnector(
                UUID.randomUUID().toString(),
                versioned,
                ConnectorDispatchStatus.PENDING,
                0,
                null,
                null,
                null,
                now,
                now
        );
        return repository.save(connector);
    }

    public ManagedConnector update(String connectorKey, ConnectorDefinition definition, long expectedVersion) {
        ManagedConnector existing = repository.findByKey(connectorKey)
                .orElseThrow(() -> new ConnectorExceptions.ConnectorNotFoundException("Conector não encontrado: " + connectorKey));
        if (!Objects.equals(existing.version(), expectedVersion)) {
            throw new ConnectorExceptions.ConnectorConcurrencyException(
                    "Conflito de versão para conector " + connectorKey + " (esperada=" + expectedVersion + ", atual=" + existing.version() + ")");
        }
        if (!connectorKey.equals(definition.connectorKey())) {
            throw new ConnectorExceptions.InvalidConnectorException("connectorKey no corpo deve corresponder ao path.");
        }
        validateSsrf(definition);
        ConnectorDefinition nextDef = withVersion(definition, existing.definition().configVersion() + 1L);
        ManagedConnector updated = new ManagedConnector(
                existing.id(),
                nextDef,
                ConnectorDispatchStatus.PENDING,
                0,
                null,
                null,
                existing.version(),
                existing.createdAt(),
                clock.instant()
        );
        return repository.save(updated);
    }

    public void delete(String connectorKey) {
        if (!repository.existsByKey(connectorKey)) {
            throw new ConnectorExceptions.ConnectorNotFoundException("Conector não encontrado: " + connectorKey);
        }
        if (repository.isConnectorInUse(connectorKey)) {
            throw new ConnectorExceptions.ConnectorInUseException(
                    "Conector está vinculado a um ou mais motores e não pode ser removido: " + connectorKey);
        }
        repository.deleteByKey(connectorKey);
    }

    public ManagedConnector get(String connectorKey) {
        return repository.findByKey(connectorKey)
                .orElseThrow(() -> new ConnectorExceptions.ConnectorNotFoundException("Conector não encontrado: " + connectorKey));
    }

    public List<ManagedConnector> list(String search, int page, int size) {
        return repository.findAll(search, Math.max(0, page), Math.max(1, Math.min(size, 100)));
    }

    public long count(String search) {
        return repository.count(search);
    }

    private void validateSsrf(ConnectorDefinition definition) {
        try {
            SsrfUrlValidator.validateUrl(definition.baseUrl(), definition.pathTemplate(), allowedHosts, allowHttpLocal);
        } catch (IllegalArgumentException ex) {
            throw new ConnectorExceptions.SsrfPolicyViolationException(ex.getMessage());
        }
    }

    private static ConnectorDefinition withVersion(ConnectorDefinition d, long configVersion) {
        return new ConnectorDefinition(
                d.connectorKey(), d.name(), d.baseUrl(), d.pathTemplate(),
                d.httpMethod(), d.authType(), d.secretEnvVarName(),
                d.timeoutMs(), d.cacheTtlSeconds(), d.fallbackPolicy(),
                d.defaultValues(), d.requestMapping(), d.responseMapping(),
                configVersion
        );
    }
}
