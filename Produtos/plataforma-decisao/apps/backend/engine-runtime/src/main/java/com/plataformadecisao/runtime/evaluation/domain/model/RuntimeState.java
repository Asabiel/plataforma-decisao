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
    Instant startedAt,
    long executionsLastMinute,
    String nodeName,
    String podNamespace
) {

    public RuntimeState(
        EngineKey engineKey,
        String instanceId,
        boolean snapshotLoaded,
        Integer activeVersion,
        String checksumSha256,
        Instant loadedAt,
        Instant startedAt
    ) {
        this(engineKey, instanceId, snapshotLoaded, activeVersion, checksumSha256, loadedAt, startedAt, 0L, null, null);
    }

    public RuntimeState {
        Objects.requireNonNull(engineKey, "O engineKey do runtime é obrigatório.");
        if (instanceId == null || instanceId.isBlank()) {
            throw new IllegalArgumentException("O instanceId do runtime é obrigatório.");
        }
        Objects.requireNonNull(startedAt, "O instante startedAt do runtime é obrigatório.");
        if (executionsLastMinute < 0L) {
            executionsLastMinute = 0L;
        }
        nodeName = (nodeName == null || nodeName.isBlank()) ? null : nodeName.trim();
        podNamespace = (podNamespace == null || podNamespace.isBlank()) ? null : podNamespace.trim();
    }
}
