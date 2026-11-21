package com.plataformadecisao.controlplane.publication.domain.model;

import java.time.Instant;
import java.util.Objects;

/**
 * Registro de idempotência para proteção contra duplo clique e retries no endpoint de publicação.
 */
public record IdempotencyRecord(
    String id,
    String requestHash,
    String snapshotId,
    int versionNumber,
    Instant createdAt
) {

    public IdempotencyRecord {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("O id de idempotência é obrigatório.");
        }
        if (requestHash == null || requestHash.isBlank()) {
            throw new IllegalArgumentException("O requestHash de idempotência é obrigatório.");
        }
        if (snapshotId == null || snapshotId.isBlank()) {
            throw new IllegalArgumentException("O snapshotId de idempotência é obrigatório.");
        }
        if (versionNumber < 1) {
            throw new IllegalArgumentException("O versionNumber de idempotência deve ser >= 1.");
        }
        Objects.requireNonNull(createdAt, "O instante createdAt de idempotência é obrigatório.");
    }
}
