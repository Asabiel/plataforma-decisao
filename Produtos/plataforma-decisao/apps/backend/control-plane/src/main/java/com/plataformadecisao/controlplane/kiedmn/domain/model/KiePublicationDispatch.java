package com.plataformadecisao.controlplane.kiedmn.domain.model;

import java.time.Instant;
import java.util.Objects;

/**
 * Metadados imutáveis de controle de envio (Embedded Outbox) em {@code kie_snapshots} (ADR-0002).
 */
public record KiePublicationDispatch(
    String eventId,
    KiePublicationDispatchStatus status,
    int attempts,
    Instant lastAttemptAt,
    Instant publishedToKafkaAt,
    String lastError
) {

    private static final int MAX_ERROR_LENGTH = 1000;

    public KiePublicationDispatch {
        if (eventId == null || eventId.isBlank()) {
            throw new IllegalArgumentException("O eventId do outbox DMN é obrigatório.");
        }
        eventId = eventId.trim();
        Objects.requireNonNull(status, "O status do outbox DMN é obrigatório.");
        if (attempts < 0) {
            throw new IllegalArgumentException("O contador de tentativas do outbox DMN deve ser >= 0.");
        }
        lastError = normalizeError(lastError);
    }

    public static KiePublicationDispatch pending(String eventId) {
        return new KiePublicationDispatch(eventId, KiePublicationDispatchStatus.PENDING, 0, null, null, null);
    }

    public KiePublicationDispatch markSent(Instant attemptAt) {
        Objects.requireNonNull(attemptAt, "O instante de envio é obrigatório.");
        return new KiePublicationDispatch(
            eventId,
            KiePublicationDispatchStatus.SENT,
            attempts + 1,
            attemptAt,
            attemptAt,
            null
        );
    }

    public KiePublicationDispatch markAttemptFailed(Instant attemptAt, String error, int maxAttempts) {
        Objects.requireNonNull(attemptAt, "O instante da tentativa é obrigatório.");
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("maxAttempts deve ser >= 1.");
        }
        int nextAttempts = attempts + 1;
        KiePublicationDispatchStatus nextStatus = nextAttempts >= maxAttempts
            ? KiePublicationDispatchStatus.FAILED
            : KiePublicationDispatchStatus.PENDING;
        return new KiePublicationDispatch(
            eventId,
            nextStatus,
            nextAttempts,
            attemptAt,
            null,
            error
        );
    }

    private static String normalizeError(String rawError) {
        if (rawError == null) {
            return null;
        }
        String trimmed = rawError.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.length() > MAX_ERROR_LENGTH
            ? trimmed.substring(0, MAX_ERROR_LENGTH)
            : trimmed;
    }
}
