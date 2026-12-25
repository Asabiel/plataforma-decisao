package com.plataformadecisao.controlplane.governance.adapter.in.web;

import com.plataformadecisao.controlplane.engine.adapter.in.web.CorrelationIdFilter;
import com.plataformadecisao.controlplane.engine.adapter.in.web.dto.PagedResponse;
import com.plataformadecisao.controlplane.governance.application.service.ChangeRequestManagementService;
import com.plataformadecisao.controlplane.governance.domain.model.ActorPrincipal;
import com.plataformadecisao.controlplane.governance.domain.model.ChangeRequest;
import com.plataformadecisao.controlplane.governance.domain.model.ChangeRequestStatus;
import com.plataformadecisao.controlplane.governance.domain.model.ChangeRequestType;
import com.plataformadecisao.controlplane.governance.domain.port.out.CurrentActorPort;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import org.slf4j.MDC;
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
 * Endpoints REST da fila de aprovação 4-olhos (Maker-Checker) (US-021, RN-022).
 */
@RestController
@RequestMapping("/api/v1/change-requests")
@Tag(name = "Change Requests", description = "Fluxo 4-olhos (Maker-Checker) para aprovação de mudanças críticas")
public class ChangeRequestController {

    private final ChangeRequestManagementService service;
    private final CurrentActorPort currentActorPort;

    public ChangeRequestController(ChangeRequestManagementService service, CurrentActorPort currentActorPort) {
        this.service = service;
        this.currentActorPort = currentActorPort;
    }

    public record ApproveRequest(String comment) {
    }

    public record RejectRequest(@NotBlank(message = "Justificativa de rejeição é obrigatória.") String reason) {
    }

    @GetMapping
    @Operation(summary = "Lista solicitações de mudança com filtros opcionais")
    public ResponseEntity<PagedResponse<ChangeRequest>> list(
        @RequestParam(required = false) ChangeRequestStatus status,
        @RequestParam(required = false) String engineType,
        @RequestParam(required = false) String engineKey,
        @RequestParam(required = false) ChangeRequestType type,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        int safeSize = Math.min(100, Math.max(1, size));
        List<ChangeRequest> items = service.listPage(status, engineType, engineKey, type, page, safeSize);
        long total = service.count(status, engineType, engineKey, type);
        int totalPages = (int) Math.ceil((double) total / safeSize);
        return ResponseEntity.ok(new PagedResponse<>(items, Math.max(0, page), safeSize, total, totalPages));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulta detalhe de uma solicitação de mudança")
    public ResponseEntity<ChangeRequest> getById(@PathVariable String id) {
        return ResponseEntity.ok(service.getById(id));
    }

    @PostMapping("/{id}/approve")
    @Operation(summary = "Aprova e executa a mudança (proibida autoaprovação RN-022)")
    public ResponseEntity<ChangeRequest> approve(
        @PathVariable String id,
        @RequestBody(required = false) ApproveRequest request,
        @RequestHeader(name = "X-Actor-Id", required = false) String actorHeader,
        @RequestHeader(name = CorrelationIdFilter.HEADER_NAME, required = false) String correlationIdHeader
    ) {
        ActorPrincipal approver = currentActorPort.resolveCurrentActor(actorHeader);
        String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
        if (correlationId == null || correlationId.isBlank()) {
            correlationId = correlationIdHeader;
        }
        String comment = request == null ? null : request.comment();
        return ResponseEntity.ok(service.approve(id, approver, comment, correlationId));
    }

    @PostMapping("/{id}/reject")
    @Operation(summary = "Rejeita a solicitação de mudança com justificativa obrigatória")
    public ResponseEntity<ChangeRequest> reject(
        @PathVariable String id,
        @Valid @RequestBody RejectRequest request,
        @RequestHeader(name = "X-Actor-Id", required = false) String actorHeader
    ) {
        ActorPrincipal approver = currentActorPort.resolveCurrentActor(actorHeader);
        return ResponseEntity.ok(service.reject(id, approver, request.reason()));
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "Cancela uma solicitação pendente (solicitante ou ADMIN)")
    public ResponseEntity<ChangeRequest> cancel(
        @PathVariable String id,
        @RequestHeader(name = "X-Actor-Id", required = false) String actorHeader
    ) {
        ActorPrincipal actor = currentActorPort.resolveCurrentActor(actorHeader);
        return ResponseEntity.ok(service.cancel(id, actor));
    }
}
