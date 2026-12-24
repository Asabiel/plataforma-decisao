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
    Instant startedAt,
    long executionsLastMinute,
    String nodeName,
    String podNamespace
) {

    public KieRuntimeState(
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
        this(
            engineKey,
            engineType,
            instanceId,
            snapshotLoaded,
            activeVersion,
            checksumSha256,
            modelNamespace,
            modelName,
            decisionCount,
            compilationTimeMs,
            loadedAt,
            startedAt,
            0L,
            null,
            null
        );
    }

    public KieRuntimeState {
        Objects.requireNonNull(engineKey, "engineKey é obrigatório.");
        if (engineType == null || engineType.isBlank()) {
            engineType = KieRuntimeIdentity.ENGINE_TYPE;
        }
        if (instanceId == null || instanceId.isBlank()) {
            throw new IllegalArgumentException("instanceId é obrigatório.");
        }
        Objects.requireNonNull(startedAt, "startedAt é obrigatório.");
        if (executionsLastMinute < 0L) {
            executionsLastMinute = 0L;
        }
        nodeName = (nodeName == null || nodeName.isBlank()) ? null : nodeName.trim();
        podNamespace = (podNamespace == null || podNamespace.isBlank()) ? null : podNamespace.trim();
    }
}
