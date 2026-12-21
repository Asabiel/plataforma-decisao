package com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto;

import com.plataformadecisao.controlplane.kiedmn.domain.model.KiePublicationDispatchStatus;
import java.time.Instant;

/**
 * Metadados de status do Embedded Outbox para o snapshot DMN publicado.
 */
public record KieDmnPublicationDispatchResponse(
    String eventId,
    KiePublicationDispatchStatus status,
    int attempts,
    Instant lastAttemptAt,
    Instant publishedToKafkaAt,
    String lastError
) {
}
