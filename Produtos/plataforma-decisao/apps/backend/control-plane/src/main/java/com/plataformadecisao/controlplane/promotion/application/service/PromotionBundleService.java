package com.plataformadecisao.controlplane.promotion.application.service;

import com.plataformadecisao.controlplane.governance.domain.model.ActorPrincipal;
import com.plataformadecisao.controlplane.governance.domain.model.ChangeRequest;
import com.plataformadecisao.controlplane.promotion.domain.exception.PromotionExceptions.BundleChecksumMismatchException;
import com.plataformadecisao.controlplane.promotion.domain.exception.PromotionExceptions.InvalidBundleSignatureException;
import com.plataformadecisao.controlplane.promotion.domain.exception.PromotionExceptions.MissingBundleDependencyException;
import com.plataformadecisao.controlplane.promotion.domain.model.PromotionModels.PromotionImportMode;
import com.plataformadecisao.controlplane.promotion.domain.model.PromotionModels.PromotionRecord;
import com.plataformadecisao.controlplane.promotion.domain.port.out.PromotionPorts.ExportableSnapshot;
import com.plataformadecisao.controlplane.promotion.domain.port.out.PromotionPorts.PromotionBundleSignerPort;
import com.plataformadecisao.controlplane.promotion.domain.port.out.PromotionPorts.PromotionEngineGatewayPort;
import com.plataformadecisao.controlplane.promotion.domain.port.out.PromotionPorts.PromotionRecordRepositoryPort;
import com.plataformadecisao.controlplane.tenant.application.service.TenantContextHolder;
import com.plataformadecisao.core.tenant.PromotionBundleCrypto;
import com.plataformadecisao.core.tenant.PromotionBundleManifest;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import tools.jackson.databind.json.JsonMapper;

/**
 * Exportação e importação de pacotes de promoção assinados (`DEV -> HML -> PRD`) com verificação
 * criptográfica, integridade SHA-256, checagem de dependências e integração 4-olhos (US-030, RN-031).
 */
public class PromotionBundleService {

    private final PromotionRecordRepositoryPort recordRepo;
    private final PromotionBundleSignerPort signer;
    private final PromotionEngineGatewayPort engineGateway;
    private final JsonMapper jsonMapper;
    private final String environmentName;
    private final Clock clock;

    public PromotionBundleService(
        PromotionRecordRepositoryPort recordRepo,
        PromotionBundleSignerPort signer,
        PromotionEngineGatewayPort engineGateway,
        JsonMapper jsonMapper,
        String environmentName,
        Clock clock
    ) {
        this.recordRepo = recordRepo;
        this.signer = signer;
        this.engineGateway = engineGateway;
        this.jsonMapper = jsonMapper;
        this.environmentName = environmentName == null || environmentName.isBlank() ? "DEV" : environmentName;
        this.clock = clock;
    }

    public PromotionBundleManifest exportBundle(String engineType, String engineKey, int versionNumber, String actorId) {
        String tenantId = TenantContextHolder.currentId();
        ExportableSnapshot snapshot = engineGateway.loadPublishedSnapshot(engineType, engineKey, versionNumber);
        String canonicalJson = canonicalize(snapshot.payload());
        String checksum = PromotionBundleCrypto.computeCanonicalSha256(canonicalJson);
        String signature = signer.sign(canonicalJson.getBytes(StandardCharsets.UTF_8));
        Instant now = clock.instant();

        return new PromotionBundleManifest(
            "1.0",
            UUID.randomUUID().toString(),
            environmentName,
            tenantId,
            engineType,
            engineKey,
            versionNumber,
            now,
            actorId,
            snapshot.payload(),
            snapshot.requiredConnectorKeys(),
            snapshot.requiredMlModelRefs(),
            checksum,
            signer.algorithm(),
            signature,
            signer.signingKeyId()
        );
    }

    public PromotionRecord importBundle(
        PromotionBundleManifest bundle,
        PromotionImportMode mode,
        String idempotencyKey,
        String reason,
        ActorPrincipal actor,
        String correlationId
    ) {
        String tenantId = TenantContextHolder.currentId();
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            Optional<PromotionRecord> existing = recordRepo.findByTenantAndIdempotencyKey(tenantId, idempotencyKey.trim());
            if (existing.isPresent()) {
                return existing.get();
            }
        }

        String canonicalJson = canonicalize(bundle.payload());
        String computedChecksum = PromotionBundleCrypto.computeCanonicalSha256(canonicalJson);
        if (bundle.checksumSha256() == null || !bundle.checksumSha256().equalsIgnoreCase(computedChecksum)) {
            throw new BundleChecksumMismatchException(
                "Checksum SHA-256 do pacote não confere com o payload recebido."
            );
        }

        if (!signer.verify(canonicalJson.getBytes(StandardCharsets.UTF_8), bundle.signatureAlgorithm(), bundle.signatureBase64())) {
            throw new InvalidBundleSignatureException("Assinatura criptográfica do pacote de promoção inválida.");
        }

        List<String> missingConnectors = engineGateway.findMissingConnectorKeys(tenantId, bundle.requiredConnectorKeys());
        if (!missingConnectors.isEmpty()) {
            throw new MissingBundleDependencyException("Conectores obrigatórios ausentes no tenant destino: " + missingConnectors);
        }
        List<String> missingModels = engineGateway.findMissingMlModelRefs(tenantId, bundle.requiredMlModelRefs());
        if (!missingModels.isEmpty()) {
            throw new MissingBundleDependencyException("Modelos ML obrigatórios ausentes no tenant destino: " + missingModels);
        }

        PromotionImportMode effectiveMode = mode == null ? PromotionImportMode.AS_DRAFT : mode;
        String effectiveReason = (reason == null || reason.isBlank())
            ? "Promoção do bundle " + bundle.bundleId() + " (" + bundle.sourceEnvironment() + " -> " + environmentName + ")"
            : reason.trim();

        engineGateway.applyDraftFromBundle(bundle.engineType(), bundle.engineKey(), bundle.payload(), actor.actorId());

        Integer targetVersion = null;
        String status = "APPLIED_AS_DRAFT";
        String changeRequestId = null;

        if (effectiveMode == PromotionImportMode.PROMOTE) {
            if (engineGateway.requiresFourEyes(bundle.engineType(), bundle.engineKey())) {
                changeRequestId = engineGateway.createPromoteBundleChangeRequest(
                    bundle.engineType(),
                    bundle.engineKey(),
                    bundle.checksumSha256(),
                    effectiveReason,
                    Map.of(
                        "bundleId", bundle.bundleId(),
                        "engineType", bundle.engineType(),
                        "engineKey", bundle.engineKey(),
                        "payload", bundle.payload()
                    ),
                    actor
                );
                status = "PENDING_APPROVAL";
            } else {
                String pubIdemp = (idempotencyKey == null || idempotencyKey.isBlank())
                    ? "bundle-" + bundle.bundleId()
                    : "bundle-" + idempotencyKey.trim();
                targetVersion = engineGateway.publishCurrentDraft(
                    bundle.engineType(), bundle.engineKey(), effectiveReason,
                    actor.actorId(), actor.actorId(), correlationId, pubIdemp
                );
                status = "PROMOTED";
            }
        }

        PromotionRecord record = new PromotionRecord(
            null,
            bundle.bundleId(),
            tenantId,
            bundle.sourceEnvironment(),
            environmentName,
            bundle.engineType(),
            bundle.engineKey(),
            bundle.versionNumber(),
            targetVersion,
            effectiveMode,
            status,
            changeRequestId,
            bundle.checksumSha256(),
            bundle.signatureAlgorithm(),
            actor.actorId(),
            idempotencyKey == null || idempotencyKey.isBlank() ? null : idempotencyKey.trim(),
            clock.instant()
        );
        return recordRepo.save(record);
    }

    public int executeApprovedBundlePromotion(ChangeRequest request, ActorPrincipal approver, String correlationId) {
        return engineGateway.publishCurrentDraft(
            request.engineType(),
            request.engineKey(),
            request.reason(),
            request.requesterId(),
            approver.actorId(),
            correlationId,
            "cr-" + request.id()
        );
    }

    public List<PromotionRecord> listHistory(String engineKey, int page, int size) {
        return recordRepo.findByTenant(TenantContextHolder.currentId(), engineKey, Math.max(0, page), Math.max(1, Math.min(size, 100)));
    }

    private String canonicalize(Map<String, Object> payload) {
        Map<String, Object> sorted = new TreeMap<>(payload == null ? Map.of() : payload);
        return jsonMapper.writeValueAsString(sorted);
    }
}
