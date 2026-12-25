package com.plataformadecisao.controlplane.experiment.domain.model;

import java.time.Instant;

public record ExperimentDispatch(
    String eventId,
    String status,
    int attempts,
    Instant lastAttemptAt,
    Instant publishedAt,
    String lastError
) {
    public static final String PENDING = "PENDING";
    public static final String SENT = "SENT";
    public static final String FAILED = "FAILED";

    public static ExperimentDispatch pending(String eventId) {
        return new ExperimentDispatch(eventId, PENDING, 0, null, null, null);
    }

    public ExperimentDispatch markSent(Instant at) {
        return new ExperimentDispatch(eventId, SENT, attempts + 1, at, at, null);
    }

    public ExperimentDispatch markFailed(Instant at, String error, int maxAttempts) {
        int nextAttempts = attempts + 1;
        String nextStatus = nextAttempts >= maxAttempts ? FAILED : PENDING;
        String truncated = error == null ? null : (error.length() > 500 ? error.substring(0, 500) : error);
        return new ExperimentDispatch(eventId, nextStatus, nextAttempts, at, publishedAt, truncated);
    }
}
