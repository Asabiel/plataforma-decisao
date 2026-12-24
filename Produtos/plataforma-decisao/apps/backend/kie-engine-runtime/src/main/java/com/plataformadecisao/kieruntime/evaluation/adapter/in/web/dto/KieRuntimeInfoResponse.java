package com.plataformadecisao.kieruntime.evaluation.adapter.in.web.dto;

import java.time.Instant;

/**
 * Resposta de {@code GET /api/v1/runtime/info} expondo o snapshot DMN ativo pré-compilado.
 */
public record KieRuntimeInfoResponse(
    String engineKey,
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
}
