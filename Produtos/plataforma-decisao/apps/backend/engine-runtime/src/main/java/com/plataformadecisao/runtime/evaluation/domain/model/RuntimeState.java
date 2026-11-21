package com.plataformadecisao.runtime.evaluation.domain.model;

import com.plataformadecisao.core.engine.EngineKey;
import java.time.Instant;
import java.util.Objects;

/**
 * Visão consolidada do estado atual do runtime em memória para consulta operacional ({@code /runtime/info}).
 */
public record RuntimeState(
    EngineKey engineKey,
    String instanceId,
    boolean snapshotLoaded,
    Integer activeVersion,
    String checksumSha256,
    Instant loadedAt,
    Instant startedAt
) {

    public RuntimeState {
        Objects.requireNonNull(engineKey, "O engineKey do runtime é obrigatório.");
        if (instanceId == null || instanceId.isBlank()) {
            throw new IllegalArgumentException("O instanceId do runtime é obrigatório.");
        }
        Objects.requireNonNull(startedAt, "O instante startedAt do runtime é obrigatório.");
    }
}
