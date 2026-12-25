package com.plataformadecisao.controlplane.kiedmn.adapter.in.web;

import com.plataformadecisao.controlplane.engine.adapter.in.web.CorrelationIdFilter;
import com.plataformadecisao.controlplane.engine.adapter.in.web.dto.PagedResponse;
import com.plataformadecisao.controlplane.governance.adapter.in.web.PublishGovernanceGuard;
import com.plataformadecisao.controlplane.governance.domain.model.ChangeRequest;
import com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto.KieDmnSnapshotResponse;
import com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto.KieDmnVersionSummaryResponse;
import com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto.PublishKieDmnRequest;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnSnapshot;
import com.plataformadecisao.controlplane.kiedmn.domain.model.PublishKieDmnCommand;
import com.plataformadecisao.controlplane.kiedmn.domain.model.PublishKieDmnResult;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.GetLatestPublishedKieVersionUseCase;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.GetPublishedKieVersionUseCase;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.ListPublishedKieVersionsUseCase;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.ListPublishedKieVersionsUseCase.ListPublishedKieVersionsQuery;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.PublishKieDmnVersionUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.Map;
import java.util.Optional;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints REST segregados para publicação imutável de snapshots DMN (.dmn) e consulta read-only (US-012, RN-006).
 * Não expõe PUT, PATCH nem DELETE sobre versões publicadas, garantindo {@code 405 Method Not Allowed}.
 */
@RestController
@RequestMapping("/api/v1/kie-engines/{engineKey}")
@Tag(name = "KIE DMN Publications", description = "Publicação imutável de snapshots DMN, Embedded Outbox e consultas de versões")
public class KieDmnPublicationController {

    static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";
    static final String ACTOR_ID_HEADER = "X-Actor-Id";
    static final String DEFAULT_ACTOR = "portal-analyst";

    private final PublishKieDmnVersionUseCase publishUseCase;
    private final ListPublishedKieVersionsUseCase listUseCase;
    private final GetPublishedKieVersionUseCase getVersionUseCase;
    private final GetLatestPublishedKieVersionUseCase getLatestUseCase;
    private final KieDmnPublicationWebMapper mapper;
    private PublishGovernanceGuard governanceGuard;

    @Autowired(required = false)
    public void setGovernanceGuard(PublishGovernanceGuard governanceGuard) {
        this.governanceGuard = governanceGuard;
    }

    public KieDmnPublicationController(
        PublishKieDmnVersionUseCase publishUseCase,
        ListPublishedKieVersionsUseCase listUseCase,
        GetPublishedKieVersionUseCase getVersionUseCase,
        GetLatestPublishedKieVersionUseCase getLatestUseCase,
        KieDmnPublicationWebMapper mapper
    ) {
        this.publishUseCase = publishUseCase;
        this.listUseCase = listUseCase;
        this.getVersionUseCase = getVersionUseCase;
        this.getLatestUseCase = getLatestUseCase;
        this.mapper = mapper;
    }

    @PostMapping("/publish")
    @Operation(summary = "Publica o rascunho DMN ativo gerando snapshot imutável, SHA-256 e evento Kafka")
    public ResponseEntity<?> publish(
        @PathVariable String engineKey,
        @Valid @RequestBody PublishKieDmnRequest request,
        @RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String idempotencyKey,
        @RequestHeader(name = ACTOR_ID_HEADER, required = false) String actorId,
        @RequestHeader(name = CorrelationIdFilter.HEADER_NAME, required = false) String correlationIdHeader
    ) {
        if (governanceGuard != null) {
            Optional<ChangeRequest> pending = governanceGuard.checkKiePublish(
                engineKey, request.expectedDraftVersion(), request.releaseNotes(), actorId
            );
            if (pending.isPresent()) {
                ChangeRequest cr = pending.get();
                return ResponseEntity.accepted()
                    .location(URI.create("/api/v1/change-requests/" + cr.id()))
                    .body(Map.of("changeRequestId", cr.id(), "status", cr.status().name()));
            }
        }
        String effectiveActor = (actorId == null || actorId.isBlank()) ? DEFAULT_ACTOR : actorId.trim();
        String effectiveCorrelationId = resolveCorrelationId(correlationIdHeader);
        PublishKieDmnCommand command = mapper.toCommand(
            engineKey,
            request,
            idempotencyKey,
            effectiveActor,
            effectiveCorrelationId
        );
        PublishKieDmnResult result = publishUseCase.publish(command);
        KieDmnSnapshotResponse response = mapper.toSnapshotResponse(result.snapshot());

        if (result.replayed()) {
            return ResponseEntity.ok(response);
        }
        URI location = URI.create(
            "/api/v1/kie-engines/" + response.engineKey() + "/versions/" + response.versionNumber()
        );
        return ResponseEntity.created(location).body(response);
    }

    @GetMapping("/versions")
    @Operation(summary = "Lista o histórico paginado de versões DMN publicadas em ordem decrescente")
    public ResponseEntity<PagedResponse<KieDmnVersionSummaryResponse>> listVersions(
        @PathVariable String engineKey,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(
            mapper.toVersionsPage(listUseCase.list(new ListPublishedKieVersionsQuery(engineKey, page, size)))
        );
    }

    @GetMapping("/versions/latest")
    @Operation(summary = "Consulta o snapshot DMN completo da versão publicada mais recente (somente leitura)")
    public ResponseEntity<KieDmnSnapshotResponse> getLatestVersion(@PathVariable String engineKey) {
        KieDmnSnapshot snapshot = getLatestUseCase.getLatestByEngineKey(engineKey);
        return ResponseEntity.ok(mapper.toSnapshotResponse(snapshot));
    }

    @GetMapping("/versions/{versionNumber}")
    @Operation(summary = "Consulta o snapshot DMN completo de uma versão publicada específica (somente leitura)")
    public ResponseEntity<KieDmnSnapshotResponse> getVersion(
        @PathVariable String engineKey,
        @PathVariable int versionNumber
    ) {
        KieDmnSnapshot snapshot = getVersionUseCase.getByEngineKeyAndVersion(engineKey, versionNumber);
        return ResponseEntity.ok(mapper.toSnapshotResponse(snapshot));
    }

    private static String resolveCorrelationId(String headerValue) {
        String fromMdc = MDC.get(CorrelationIdFilter.MDC_KEY);
        if (fromMdc != null && !fromMdc.isBlank()) {
            return fromMdc;
        }
        return headerValue;
    }
}
