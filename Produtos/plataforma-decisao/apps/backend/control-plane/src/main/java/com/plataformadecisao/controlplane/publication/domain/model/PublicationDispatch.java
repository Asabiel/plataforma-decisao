package com.plataformadecisao.controlplane.publication.domain.model;

import java.time.Instant;
import java.util.Objects;

/**
 * Metadados imutáveis de controle de envio (Embedded Outbox) armazenados em {@code rule_snapshots}.
 */
public record PublicationDispatch(
    String eventId,
    PublicationDispatchStatus status,
    int attempts,
    Instant lastAttemptAt,
    Instant publishedToKafkaAt,
    String lastError
) {

    private static final int MAX_ERROR_LENGTH = 1000;

    public PublicationDispatch {
        if (eventId == null || eventId.isBlank()) {
            throw new IllegalArgumentException("O eventId do outbox é obrigatório.");
        }
        eventId = eventId.trim();
        Objects.requireNonNull(status, "O status do outbox é obrigatório.");
        if (attempts < 0) {
            throw new IllegalArgumentException("O contador de tentativas do outbox deve ser >= 0.");
        }
        lastError = normalizeError(lastError);
    }

    public static PublicationDispatch pending(String eventId) {
        return new PublicationDispatch(eventId, PublicationDispatchStatus.PENDING, 0, null, null, null);
    }

    public PublicationDispatch markSent(Instant attemptAt) {
        Objects.requireNonNull(attemptAt, "O instante de envio é obrigatório.");
        return new PublicationDispatch(
            eventId,
            PublicationDispatchStatus.SENT,
            attempts + 1,
            attemptAt,
            attemptAt,
            null
        );
    }

    public PublicationDispatch markAttemptFailed(Instant attemptAt, String error, int maxAttempts) {
        Objects.requireNonNull(attemptAt, "O instante da tentativa é obrigatório.");
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("maxAttempts deve ser >= 1.");
        }
        int nextAttempts = attempts + 1;
        PublicationDispatchStatus nextStatus = nextAttempts >= maxAttempts
            ? PublicationDispatchStatus.FAILED
            : PublicationDispatchStatus.PENDING;
        return new PublicationDispatch(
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
