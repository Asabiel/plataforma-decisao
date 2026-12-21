package com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto;

import java.time.Instant;

/**
 * Snapshot DMN publicado completo (somente leitura) retornado em /publish, /versions/latest e /versions/{n}.
 */
public record KieDmnSnapshotResponse(
    String snapshotId,
    String engineKey,
    int versionNumber,
    String dmnXml,
    KieDmnModelSummaryResponse modelSummary,
    int xmlSizeBytes,
    String checksumSha256,
    String releaseNotes,
    String publishedBy,
    Instant publishedAt,
    KieDmnPublicationDispatchResponse publicationDispatch
) {
}
