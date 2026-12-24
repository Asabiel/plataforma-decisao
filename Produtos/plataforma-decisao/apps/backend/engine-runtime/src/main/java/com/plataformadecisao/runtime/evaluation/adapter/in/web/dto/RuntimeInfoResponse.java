package com.plataformadecisao.runtime.evaluation.adapter.in.web.dto;

import java.time.Instant;

/**
 * Informações operacionais do snapshot em memória expostas em {@code GET /api/v1/runtime/info}.
 */
public record RuntimeInfoResponse(
    String engineKey,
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
}
