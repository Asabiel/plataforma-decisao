package com.plataformadecisao.controlplane.promotion.domain.model;

import java.time.Instant;

public final class PromotionModels {

    private PromotionModels() {
    }

    public enum PromotionImportMode {
        AS_DRAFT,
        PROMOTE
    }

    public record PromotionRecord(
        String id,
        String bundleId,
        String tenantId,
        String sourceEnvironment,
        String targetEnvironment,
        String engineType,
        String engineKey,
        int sourceVersionNumber,
        Integer targetVersionNumber,
        PromotionImportMode mode,
        String status,
        String changeRequestId,
        String checksumSha256,
        String signatureAlgorithm,
        String importedBy,
        String idempotencyKey,
        Instant importedAt
    ) {
    }
}
