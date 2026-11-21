package com.plataformadecisao.controlplane.publication.domain.port.out;

import com.plataformadecisao.controlplane.publication.domain.model.PublicationDispatchStatus;

/**
 * Porta de observabilidade para contabilização de publicações e status de entrega no outbox.
 */
public interface PublicationMetricsPort {

    PublicationMetricsPort NOOP = (engineKey, status) -> {
    };

    void recordPublication(String engineKey, PublicationDispatchStatus status);
}
