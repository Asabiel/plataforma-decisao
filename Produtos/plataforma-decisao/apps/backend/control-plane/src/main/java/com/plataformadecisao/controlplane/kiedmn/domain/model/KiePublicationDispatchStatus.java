package com.plataformadecisao.controlplane.kiedmn.domain.model;

/**
 * Estado de despacho do Embedded Outbox para eventos Kafka de publicação DMN.
 */
public enum KiePublicationDispatchStatus {
    PENDING,
    SENT,
    FAILED
}
