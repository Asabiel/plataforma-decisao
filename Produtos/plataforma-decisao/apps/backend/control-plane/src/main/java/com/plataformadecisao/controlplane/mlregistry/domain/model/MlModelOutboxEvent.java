package com.plataformadecisao.controlplane.mlregistry.domain.model;

import com.plataformadecisao.core.ml.MlModelFormat;
import java.time.Instant;

public record MlModelOutboxEvent(
    String id,
    String tenantId,
    String modelKey,
    int versionNumber,
    MlModelFormat format,
    String checksumSha256,
    long sizeBytes,
    String status,
    int attempts,
    Instant createdAt,
    Instant publishedAt
) {
}
