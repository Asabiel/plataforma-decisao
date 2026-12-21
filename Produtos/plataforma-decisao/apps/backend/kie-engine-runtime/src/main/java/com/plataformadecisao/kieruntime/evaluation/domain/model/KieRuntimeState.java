package com.plataformadecisao.kieruntime.evaluation.domain.model;

import com.plataformadecisao.core.engine.EngineKey;
import java.time.Instant;
import java.util.Objects;

/**
 * Estado operacional corrente exposto em {@code GET /api/v1/runtime/info} e no healthcheck.
 */
public record KieRuntimeState(
    EngineKey engineKey,
    String engineType,
    String instanceId,
    boolean snapshotLoaded,
    Integer activeVersion,
    String checksumSha256,
    String modelNamespace,
    String modelName,
    Integer decisionCount,
    Double compilationTimeMs,
    Instant loadedAt,
    Instant startedAt
) {

    public KieRuntimeState {
        Objects.requireNonNull(engineKey, "engineKey é obrigatório.");
        if (engineType == null || engineType.isBlank()) {
            engineType = KieRuntimeIdentity.ENGINE_TYPE;
        }
        if (instanceId == null || instanceId.isBlank()) {
            throw new IllegalArgumentException("instanceId é obrigatório.");
        }
        Objects.requireNonNull(startedAt, "startedAt é obrigatório.");
    }
}
