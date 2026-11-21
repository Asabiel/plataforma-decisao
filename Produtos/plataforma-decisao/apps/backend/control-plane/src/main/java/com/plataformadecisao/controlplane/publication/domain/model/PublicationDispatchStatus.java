package com.plataformadecisao.controlplane.publication.domain.model;

/**
 * Estado do envio assíncrono de notificação de publicação via Embedded Outbox (ADR-0002).
 */
public enum PublicationDispatchStatus {
    PENDING,
    SENT,
    FAILED
}
