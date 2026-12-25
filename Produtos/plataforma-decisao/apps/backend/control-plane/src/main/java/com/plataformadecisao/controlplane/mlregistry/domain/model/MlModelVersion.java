package com.plataformadecisao.controlplane.mlregistry.domain.model;

import com.plataformadecisao.core.ml.MlFieldSchema;
import com.plataformadecisao.core.ml.MlModelFormat;
import java.time.Instant;
import java.util.List;

public record MlModelVersion(
    String id,
    String tenantId,
    String modelKey,
    int versionNumber,
    MlModelFormat format,
    String checksumSha256,
    long sizeBytes,
    String artifactStorageId,
    List<MlFieldSchema> inputSchema,
    List<MlFieldSchema> outputSchema,
    String algorithmName,
    String releaseNotes,
    String uploadedBy,
    Instant uploadedAt
) {
}
