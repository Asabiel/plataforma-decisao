package com.plataformadecisao.controlplane.kiedmn.domain.model;

import java.time.Instant;
import java.util.Objects;

/**
 * Registro de idempotência para evitar publicação duplicada em retries DMN.
 */
public record KieIdempotencyRecord(
    String id,
    String requestHash,
    String snapshotId,
    int versionNumber,
    Instant createdAt
) {

    public KieIdempotencyRecord {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("id da chave de idempotência é obrigatório.");
        }
        if (requestHash == null || requestHash.isBlank()) {
            throw new IllegalArgumentException("requestHash é obrigatório.");
        }
        if (snapshotId == null || snapshotId.isBlank()) {
            throw new IllegalArgumentException("snapshotId é obrigatório.");
        }
        if (versionNumber < 1) {
            throw new IllegalArgumentException("versionNumber deve ser >= 1.");
        }
        Objects.requireNonNull(createdAt, "createdAt é obrigatório.");
    }
}
