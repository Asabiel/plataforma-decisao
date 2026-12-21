package com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto;

import com.plataformadecisao.controlplane.kiedmn.domain.model.KiePublicationDispatchStatus;
import java.time.Instant;

/**
 * Resumo paginado de versão DMN publicada para listagem histórica sem XML completo.
 */
public record KieDmnVersionSummaryResponse(
    String snapshotId,
    String engineKey,
    int versionNumber,
    String modelNamespace,
    String modelName,
    int decisionCount,
    int xmlSizeBytes,
    String checksumSha256,
    String releaseNotes,
    String publishedBy,
    Instant publishedAt,
    KiePublicationDispatchStatus dispatchStatus,
    Instant publishedToKafkaAt
) {
}
