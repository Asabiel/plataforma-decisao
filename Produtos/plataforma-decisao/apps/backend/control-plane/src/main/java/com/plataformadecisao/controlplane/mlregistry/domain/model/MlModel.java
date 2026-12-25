package com.plataformadecisao.controlplane.mlregistry.domain.model;

import com.plataformadecisao.core.ml.MlModelFormat;
import com.plataformadecisao.core.ml.MlModelStatus;
import java.time.Instant;

public record MlModel(
    String id,
    String tenantId,
    String modelKey,
    String name,
    String description,
    MlModelFormat format,
    MlModelStatus status,
    int latestVersion,
    String createdBy,
    Long version,
    Instant createdAt,
    Instant updatedAt
) {
}
