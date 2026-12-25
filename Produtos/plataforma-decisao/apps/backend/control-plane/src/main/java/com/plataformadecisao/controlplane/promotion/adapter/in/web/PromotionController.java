package com.plataformadecisao.controlplane.promotion.adapter.in.web;

import com.plataformadecisao.controlplane.governance.domain.model.ActorPrincipal;
import com.plataformadecisao.controlplane.governance.domain.port.out.CurrentActorPort;
import com.plataformadecisao.controlplane.promotion.application.service.PromotionBundleService;
import com.plataformadecisao.controlplane.promotion.domain.model.PromotionModels.PromotionImportMode;
import com.plataformadecisao.controlplane.promotion.domain.model.PromotionModels.PromotionRecord;
import com.plataformadecisao.core.tenant.PromotionBundleManifest;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class PromotionController {

    private final PromotionBundleService service;
    private final CurrentActorPort currentActorPort;

    public PromotionController(PromotionBundleService service, CurrentActorPort currentActorPort) {
        this.service = service;
        this.currentActorPort = currentActorPort;
    }

    public record ImportBundleRequest(
        @NotNull PromotionBundleManifest bundle,
        PromotionImportMode mode,
        String reason
    ) {
    }

    @PostMapping("/engines/{engineKey}/versions/{version}/export-bundle")
    PromotionBundleManifest exportNative(
        @PathVariable String engineKey,
        @PathVariable int version,
        @RequestHeader(value = "X-Actor-Id", required = false) String actorHeader
    ) {
        return service.exportBundle("NATIVE", engineKey, version, currentActorPort.resolveCurrentActor(actorHeader).actorId());
    }

    @PostMapping("/kie-engines/{engineKey}/versions/{version}/export-bundle")
    PromotionBundleManifest exportKie(
        @PathVariable String engineKey,
        @PathVariable int version,
        @RequestHeader(value = "X-Actor-Id", required = false) String actorHeader
    ) {
        return service.exportBundle("APACHE_KIE_DMN", engineKey, version, currentActorPort.resolveCurrentActor(actorHeader).actorId());
    }

    @PostMapping("/promotions/import")
    ResponseEntity<PromotionRecord> importBundle(
        @RequestBody ImportBundleRequest request,
        @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
        @RequestHeader(value = "X-Actor-Id", required = false) String actorHeader,
        @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId
    ) {
        ActorPrincipal actor = currentActorPort.resolveCurrentActor(actorHeader);
        String corr = (correlationId == null || correlationId.isBlank()) ? UUID.randomUUID().toString() : correlationId;
        PromotionRecord record = service.importBundle(request.bundle(), request.mode(), idempotencyKey, request.reason(), actor, corr);
        HttpStatus status = "PENDING_APPROVAL".equals(record.status()) ? HttpStatus.ACCEPTED : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(record);
    }

    @GetMapping("/promotions/history")
    List<PromotionRecord> history(
        @RequestParam(required = false) String engineKey,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return service.listHistory(engineKey, page, size);
    }
}
