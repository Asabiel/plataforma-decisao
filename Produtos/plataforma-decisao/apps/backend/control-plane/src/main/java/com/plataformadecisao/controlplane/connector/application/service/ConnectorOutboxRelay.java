package com.plataformadecisao.controlplane.connector.application.service;

import com.plataformadecisao.controlplane.connector.domain.model.ManagedConnector;
import com.plataformadecisao.controlplane.connector.domain.port.ConnectorRepositoryPort;
import com.plataformadecisao.controlplane.connector.domain.port.ConnectorUpdatedPublisherPort;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

public class ConnectorOutboxRelay {

    private final ConnectorRepositoryPort repository;
    private final ConnectorUpdatedPublisherPort publisher;
    private final Clock clock;
    private final String owner;
    private final Duration leaseDuration;
    private final int maxAttempts;
    private final int batchSize;

    public ConnectorOutboxRelay(
            ConnectorRepositoryPort repository,
            ConnectorUpdatedPublisherPort publisher,
            Clock clock,
            String owner,
            Duration leaseDuration,
            int maxAttempts,
            int batchSize
    ) {
        this.repository = Objects.requireNonNull(repository);
        this.publisher = Objects.requireNonNull(publisher);
        this.clock = Objects.requireNonNull(clock);
        this.owner = owner;
        this.leaseDuration = leaseDuration;
        this.maxAttempts = maxAttempts;
        this.batchSize = batchSize;
    }

    public int relayPending() {
        Instant now = clock.instant();
        List<ManagedConnector> pending = repository.claimPendingDispatches(owner, now, now.plus(leaseDuration), batchSize, maxAttempts);
        int published = 0;
        for (ManagedConnector connector : pending) {
            try {
                publisher.publish(connector, false);
                repository.markPublished(connector.definition().connectorKey(), clock.instant());
                published++;
            } catch (Exception ex) {
                repository.markFailed(connector.definition().connectorKey(), clock.instant());
            }
        }
        return published;
    }
}
