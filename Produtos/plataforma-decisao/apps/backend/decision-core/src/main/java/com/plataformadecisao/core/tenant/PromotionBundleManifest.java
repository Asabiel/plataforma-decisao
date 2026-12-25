package com.plataformadecisao.core.tenant;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Manifesto imutável e assinado de pacote de promoção entre ambientes ({@code DEV -> HML -> PRD}) (US-030, RN-031).
 */
public record PromotionBundleManifest(
    String schemaVersion,
    String bundleId,
    String sourceEnvironment,
    String sourceTenantId,
    String engineType,
    String engineKey,
    int versionNumber,
    Instant exportedAt,
    String exportedBy,
    Map<String, Object> payload,
    List<String> requiredConnectorKeys,
    List<String> requiredMlModelRefs,
    String checksumSha256,
    String signatureAlgorithm,
    String signatureBase64,
    String signingKeyId
) {

    public PromotionBundleManifest {
        schemaVersion = (schemaVersion == null || schemaVersion.isBlank()) ? "1.0" : schemaVersion;
        payload = payload == null ? Map.of() : Map.copyOf(payload);
        requiredConnectorKeys = requiredConnectorKeys == null ? List.of() : List.copyOf(requiredConnectorKeys);
        requiredMlModelRefs = requiredMlModelRefs == null ? List.of() : List.copyOf(requiredMlModelRefs);
    }
}
