package com.plataformadecisao.controlplane.kiedmn.domain.port.out;

import com.plataformadecisao.controlplane.kiedmn.domain.model.KiePublicationDispatchStatus;

/**
 * Porta de saída para métricas de publicação e despacho do Outbox DMN.
 */
public interface KiePublicationMetricsPort {

    KiePublicationMetricsPort NOOP = (engineKey, status, origin) -> {
    };

    void recordPublication(String engineKey, KiePublicationDispatchStatus status, String origin);
}
