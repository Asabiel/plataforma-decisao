package com.plataformadecisao.controlplane.connector.domain.port;

import com.plataformadecisao.controlplane.connector.domain.model.ManagedConnector;
import com.plataformadecisao.core.enrichment.ConnectorBinding;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface ConnectorRepositoryPort {

    ManagedConnector save(ManagedConnector connector);

    Optional<ManagedConnector> findByKey(String connectorKey);

    boolean existsByKey(String connectorKey);

    void deleteByKey(String connectorKey);

    List<ManagedConnector> findAll(String search, int page, int size);

    long count(String search);

    List<ManagedConnector> claimPendingDispatches(String owner, Instant now, Instant leaseUntil, int limit, int maxAttempts);

    void markPublished(String connectorKey, Instant now);

    void markFailed(String connectorKey, Instant now);

    boolean isConnectorInUse(String connectorKey);

    boolean engineExists(String engineType, String engineKey);

    List<ConnectorBinding> getEngineBindings(String engineType, String engineKey);

    void saveEngineBindings(String engineType, String engineKey, List<ConnectorBinding> bindings);

    Set<String> findNativeInputFieldNames(String engineKey);
}
