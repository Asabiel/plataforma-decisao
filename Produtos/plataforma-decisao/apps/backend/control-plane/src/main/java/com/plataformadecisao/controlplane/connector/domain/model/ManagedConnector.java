package com.plataformadecisao.controlplane.connector.domain.model;

import com.plataformadecisao.core.enrichment.ConnectorDefinition;

import java.time.Instant;

public record ManagedConnector(
        String id,
        ConnectorDefinition definition,
        ConnectorDispatchStatus dispatchStatus,
        int dispatchAttempts,
        Instant claimUntil,
        String claimOwner,
        Long version,
        Instant createdAt,
        Instant updatedAt
) {}
