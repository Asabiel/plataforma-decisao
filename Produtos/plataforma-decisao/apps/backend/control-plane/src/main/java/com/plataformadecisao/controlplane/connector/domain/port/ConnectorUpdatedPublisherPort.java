package com.plataformadecisao.controlplane.connector.domain.port;

import com.plataformadecisao.controlplane.connector.domain.model.ManagedConnector;

public interface ConnectorUpdatedPublisherPort {
    void publish(ManagedConnector connector, boolean deleted);
}
