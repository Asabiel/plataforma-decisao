package com.plataformadecisao.controlplane.publication.adapter.in.web;

import com.plataformadecisao.controlplane.engine.adapter.in.web.CorrelationIdFilter;
import com.plataformadecisao.controlplane.engine.adapter.in.web.dto.PagedResponse;
import com.plataformadecisao.controlplane.governance.adapter.in.web.PublishGovernanceGuard;
import com.plataformadecisao.controlplane.governance.domain.model.ChangeRequest;
import com.plataformadecisao.controlplane.publication.adapter.in.web.dto.PublishRuleRequest;
import com.plataformadecisao.controlplane.publication.adapter.in.web.dto.RuleSnapshotResponse;
import com.plataformadecisao.controlplane.publication.adapter.in.web.dto.RuleVersionSummaryResponse;
import com.plataformadecisao.controlplane.publication.domain.model.PublishRuleCommand;
import com.plataformadecisao.controlplane.publication.domain.model.PublishRuleResult;
import com.plataformadecisao.controlplane.publication.domain.model.RuleSnapshot;
import com.plataformadecisao.controlplane.publication.domain.port.in.GetLatestPublishedVersionUseCase;
import com.plataformadecisao.controlplane.publication.domain.port.in.GetPublishedVersionUseCase;
import com.plataformadecisao.controlplane.publication.domain.port.in.ListPublishedVersionsUseCase;
import com.plataformadecisao.controlplane.publication.domain.port.in.ListPublishedVersionsUseCase.ListPublishedVersionsQuery;
import com.plataformadecisao.controlplane.publication.domain.port.in.PublishRuleVersionUseCase;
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
 * Endpoints REST para publicação imutável de versões de regras e consulta read-only de snapshots (RN-006).
 * Não expõe PUT, PATCH nem DELETE sobre versões publicadas, garantindo {@code 405 Method Not Allowed}.
 */
@RestController
@RequestMapping("/api/v1/engines/{engineKey}")
@Tag(name = "Rule Publications", description = "Publicação imutável e consulta de snapshots versionados de regras")
public class RulePublicationController {

    static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";
    static final String ACTOR_ID_HEADER = "X-Actor-Id";

    private final PublishRuleVersionUseCase publishUseCase;
    private final ListPublishedVersionsUseCase listUseCase;
    private final GetPublishedVersionUseCase getVersionUseCase;
    private final GetLatestPublishedVersionUseCase getLatestUseCase;
    private final RulePublicationWebMapper mapper;
    private PublishGovernanceGuard governanceGuard;

    @Autowired(required = false)
    public void setGovernanceGuard(PublishGovernanceGuard governanceGuard) {
        this.governanceGuard = governanceGuard;
    }

    public RulePublicationController(
        PublishRuleVersionUseCase publishUseCase,
        ListPublishedVersionsUseCase listUseCase,
        GetPublishedVersionUseCase getVersionUseCase,
        GetLatestPublishedVersionUseCase getLatestUseCase,
        RulePublicationWebMapper mapper
    ) {
        this.publishUseCase = publishUseCase;
        this.listUseCase = listUseCase;
        this.getVersionUseCase = getVersionUseCase;
        this.getLatestUseCase = getLatestUseCase;
        this.mapper = mapper;
    }

    @PostMapping("/publish")
    @Operation(summary = "Publica o rascunho atual do motor gerando snapshot imutável e evento Kafka")
    public ResponseEntity<?> publish(
        @PathVariable String engineKey,
        @Valid @RequestBody PublishRuleRequest request,
        @RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String idempotencyKey,
        @RequestHeader(name = ACTOR_ID_HEADER, required = false) String actorId,
        @RequestHeader(name = CorrelationIdFilter.HEADER_NAME, required = false) String correlationIdHeader
    ) {
        if (governanceGuard != null) {
            Optional<ChangeRequest> pending = governanceGuard.checkNativePublish(
                engineKey, request.expectedDraftVersion(), request.releaseNotes(), actorId
            );
            if (pending.isPresent()) {
                ChangeRequest cr = pending.get();
                return ResponseEntity.accepted()
                    .location(URI.create("/api/v1/change-requests/" + cr.id()))
                    .body(Map.of("changeRequestId", cr.id(), "status", cr.status().name()));
            }
        }
        String effectiveCorrelationId = resolveCorrelationId(correlationIdHeader);
        PublishRuleCommand command = mapper.toCommand(
            engineKey,
            request,
            idempotencyKey,
            actorId,
            effectiveCorrelationId
        );
        PublishRuleResult result = publishUseCase.publish(command);
        RuleSnapshotResponse response = mapper.toSnapshotResponse(result.snapshot());

        if (result.replayed()) {
            return ResponseEntity.ok(response);
        }
        URI location = URI.create(
            "/api/v1/engines/" + response.engineKey() + "/versions/" + response.versionNumber()
        );
        return ResponseEntity.created(location).body(response);
    }

    @GetMapping("/versions")
    @Operation(summary = "Lista o histórico paginado de versões publicadas em ordem decrescente")
    public ResponseEntity<PagedResponse<RuleVersionSummaryResponse>> listVersions(
        @PathVariable String engineKey,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(
            mapper.toVersionsPage(listUseCase.list(new ListPublishedVersionsQuery(engineKey, page, size)))
        );
    }

    @GetMapping("/versions/latest")
    @Operation(summary = "Consulta o snapshot completo da versão publicada mais recente (somente leitura)")
    public ResponseEntity<RuleSnapshotResponse> getLatestVersion(@PathVariable String engineKey) {
        RuleSnapshot snapshot = getLatestUseCase.getLatestByEngineKey(engineKey);
        return ResponseEntity.ok(mapper.toSnapshotResponse(snapshot));
    }

    @GetMapping("/versions/{versionNumber}")
    @Operation(summary = "Consulta o snapshot completo de uma versão publicada específica (somente leitura)")
    public ResponseEntity<RuleSnapshotResponse> getVersion(
        @PathVariable String engineKey,
        @PathVariable int versionNumber
    ) {
        RuleSnapshot snapshot = getVersionUseCase.getByEngineKeyAndVersion(engineKey, versionNumber);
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
