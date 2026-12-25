package com.plataformadecisao.controlplane.promotion.domain.port.out;

import com.plataformadecisao.controlplane.governance.domain.model.ActorPrincipal;
import com.plataformadecisao.controlplane.promotion.domain.model.PromotionModels.PromotionRecord;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface PromotionPorts {

    interface PromotionRecordRepositoryPort {
        PromotionRecord save(PromotionRecord record);
        Optional<PromotionRecord> findByTenantAndIdempotencyKey(String tenantId, String idempotencyKey);
        List<PromotionRecord> findByTenant(String tenantId, String engineKey, int page, int size);
    }

    interface PromotionBundleSignerPort {
        String algorithm();
        String signingKeyId();
        String sign(byte[] canonicalPayloadBytes);
        boolean verify(byte[] canonicalPayloadBytes, String algorithm, String signatureBase64);
    }

    record ExportableSnapshot(
        Map<String, Object> payload,
        List<String> requiredConnectorKeys,
        List<String> requiredMlModelRefs
    ) {
    }

    interface PromotionEngineGatewayPort {
        ExportableSnapshot loadPublishedSnapshot(String engineType, String engineKey, int versionNumber);
        List<String> findMissingConnectorKeys(String tenantId, List<String> requiredConnectorKeys);
        List<String> findMissingMlModelRefs(String tenantId, List<String> requiredMlModelRefs);
        void applyDraftFromBundle(String engineType, String engineKey, Map<String, Object> payload, String actorId);
        int publishCurrentDraft(String engineType, String engineKey, String releaseNotes, String actorId, String approverId, String correlationId, String idempotencyKey);
        boolean requiresFourEyes(String engineType, String engineKey);
        String createPromoteBundleChangeRequest(String engineType, String engineKey, String checksumSha256, String reason, Map<String, Object> snapshotPayload, ActorPrincipal requester);
    }
}
