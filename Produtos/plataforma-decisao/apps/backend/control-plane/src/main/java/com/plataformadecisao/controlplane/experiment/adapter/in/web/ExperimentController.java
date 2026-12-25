package com.plataformadecisao.controlplane.experiment.adapter.in.web;

import com.plataformadecisao.controlplane.engine.adapter.in.web.CorrelationIdFilter;
import com.plataformadecisao.controlplane.engine.adapter.in.web.dto.PagedResponse;
import com.plataformadecisao.controlplane.experiment.application.service.ExperimentManagementService;
import com.plataformadecisao.controlplane.experiment.application.service.ExperimentManagementService.ComparisonPage;
import com.plataformadecisao.controlplane.experiment.application.service.ExperimentManagementService.CreateExperimentCommand;
import com.plataformadecisao.controlplane.experiment.application.service.ExperimentManagementService.ExperimentPage;
import com.plataformadecisao.controlplane.experiment.application.service.ExperimentManagementService.ExperimentView;
import com.plataformadecisao.controlplane.experiment.domain.model.Experiment;
import com.plataformadecisao.controlplane.experiment.domain.model.ShadowComparison;
import com.plataformadecisao.controlplane.governance.application.service.ChangeRequestManagementService;
import com.plataformadecisao.controlplane.governance.domain.model.ActorPrincipal;
import com.plataformadecisao.controlplane.governance.domain.model.ChangeRequest;
import com.plataformadecisao.controlplane.governance.domain.model.ChangeRequestType;
import com.plataformadecisao.controlplane.governance.domain.port.out.CurrentActorPort;
import com.plataformadecisao.core.experiment.ExperimentMode;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints REST de gestão de experimentos Shadow Mode e Champion/Challenger (US-022, RN-023).
 */
@RestController
@Tag(name = "Experimentos (Shadow & Champion/Challenger)", description = "Experimentos dual-version para motores NATIVE e APACHE_KIE_DMN")
public class ExperimentController {

    private final ExperimentManagementService service;
    private final ChangeRequestManagementService changeRequestService;
    private final CurrentActorPort currentActorPort;

    public ExperimentController(
        ExperimentManagementService service,
        ChangeRequestManagementService changeRequestService,
        CurrentActorPort currentActorPort
    ) {
        this.service = service;
        this.changeRequestService = changeRequestService;
        this.currentActorPort = currentActorPort;
    }

    @GetMapping("/api/v1/engines/{engineKey}/experiments/active")
    public ResponseEntity<ExperimentResponse> getActiveNative(@PathVariable String engineKey) {
        return getActive(ExperimentManagementService.ENGINE_TYPE_NATIVE, engineKey);
    }

    @GetMapping("/api/v1/kie-engines/{engineKey}/experiments/active")
    public ResponseEntity<ExperimentResponse> getActiveKie(@PathVariable String engineKey) {
        return getActive(ExperimentManagementService.ENGINE_TYPE_KIE, engineKey);
    }

    @GetMapping("/api/v1/engines/{engineKey}/experiments")
    public PagedResponse<ExperimentResponse> listNative(
        @PathVariable String engineKey,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return list(ExperimentManagementService.ENGINE_TYPE_NATIVE, engineKey, page, size);
    }

    @GetMapping("/api/v1/kie-engines/{engineKey}/experiments")
    public PagedResponse<ExperimentResponse> listKie(
        @PathVariable String engineKey,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return list(ExperimentManagementService.ENGINE_TYPE_KIE, engineKey, page, size);
    }

    @PostMapping("/api/v1/engines/{engineKey}/experiments")
    public ResponseEntity<?> createNative(
        @PathVariable String engineKey,
        @Valid @RequestBody CreateExperimentRequest request,
        @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
        @RequestHeader(value = "X-Actor-Id", required = false) String actorHeader,
        HttpServletRequest httpRequest
    ) {
        return create(ExperimentManagementService.ENGINE_TYPE_NATIVE, engineKey, request, idempotencyKey, actorHeader, httpRequest);
    }

    @PostMapping("/api/v1/kie-engines/{engineKey}/experiments")
    public ResponseEntity<?> createKie(
        @PathVariable String engineKey,
        @Valid @RequestBody CreateExperimentRequest request,
        @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
        @RequestHeader(value = "X-Actor-Id", required = false) String actorHeader,
        HttpServletRequest httpRequest
    ) {
        return create(ExperimentManagementService.ENGINE_TYPE_KIE, engineKey, request, idempotencyKey, actorHeader, httpRequest);
    }

    @PatchMapping("/api/v1/engines/{engineKey}/experiments/{id}")
    public ExperimentResponse patchNative(
        @PathVariable String engineKey,
        @PathVariable String id,
        @Valid @RequestBody UpdatePercentageRequest request,
        HttpServletRequest httpRequest
    ) {
        return patch(ExperimentManagementService.ENGINE_TYPE_NATIVE, engineKey, id, request, httpRequest);
    }

    @PatchMapping("/api/v1/kie-engines/{engineKey}/experiments/{id}")
    public ExperimentResponse patchKie(
        @PathVariable String engineKey,
        @PathVariable String id,
        @Valid @RequestBody UpdatePercentageRequest request,
        HttpServletRequest httpRequest
    ) {
        return patch(ExperimentManagementService.ENGINE_TYPE_KIE, engineKey, id, request, httpRequest);
    }

    @PostMapping("/api/v1/engines/{engineKey}/experiments/{id}/promote")
    public ResponseEntity<?> promoteNative(
        @PathVariable String engineKey,
        @PathVariable String id,
        @RequestBody(required = false) ReasonRequest request,
        @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
        @RequestHeader(value = "X-Actor-Id", required = false) String actorHeader,
        HttpServletRequest httpRequest
    ) {
        return promote(ExperimentManagementService.ENGINE_TYPE_NATIVE, engineKey, id, request, idempotencyKey, actorHeader, httpRequest);
    }

    @PostMapping("/api/v1/kie-engines/{engineKey}/experiments/{id}/promote")
    public ResponseEntity<?> promoteKie(
        @PathVariable String engineKey,
        @PathVariable String id,
        @RequestBody(required = false) ReasonRequest request,
        @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
        @RequestHeader(value = "X-Actor-Id", required = false) String actorHeader,
        HttpServletRequest httpRequest
    ) {
        return promote(ExperimentManagementService.ENGINE_TYPE_KIE, engineKey, id, request, idempotencyKey, actorHeader, httpRequest);
    }

    @PostMapping("/api/v1/engines/{engineKey}/experiments/{id}/stop")
    public ExperimentResponse stopNative(
        @PathVariable String engineKey,
        @PathVariable String id,
        @RequestBody(required = false) ReasonRequest request,
        HttpServletRequest httpRequest
    ) {
        return stop(ExperimentManagementService.ENGINE_TYPE_NATIVE, engineKey, id, request, httpRequest);
    }

    @PostMapping("/api/v1/kie-engines/{engineKey}/experiments/{id}/stop")
    public ExperimentResponse stopKie(
        @PathVariable String engineKey,
        @PathVariable String id,
        @RequestBody(required = false) ReasonRequest request,
        HttpServletRequest httpRequest
    ) {
        return stop(ExperimentManagementService.ENGINE_TYPE_KIE, engineKey, id, request, httpRequest);
    }

    @GetMapping("/api/v1/engines/{engineKey}/experiments/{id}/divergences")
    public PagedResponse<ShadowComparison> divergencesNative(
        @PathVariable String engineKey,
        @PathVariable String id,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size,
        @RequestParam(required = false) Boolean onlyDivergent
    ) {
        return divergences(ExperimentManagementService.ENGINE_TYPE_NATIVE, engineKey, id, onlyDivergent, page, size);
    }

    @GetMapping("/api/v1/kie-engines/{engineKey}/experiments/{id}/divergences")
    public PagedResponse<ShadowComparison> divergencesKie(
        @PathVariable String engineKey,
        @PathVariable String id,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size,
        @RequestParam(required = false) Boolean onlyDivergent
    ) {
        return divergences(ExperimentManagementService.ENGINE_TYPE_KIE, engineKey, id, onlyDivergent, page, size);
    }

    private ResponseEntity<ExperimentResponse> getActive(String engineType, String engineKey) {
        Optional<ExperimentView> active = service.getActive(engineType, engineKey);
        return active.map(v -> ResponseEntity.ok(toResponse(v))).orElseGet(() -> ResponseEntity.noContent().build());
    }

    private PagedResponse<ExperimentResponse> list(String engineType, String engineKey, int page, int size) {
        ExperimentPage result = service.list(engineType, engineKey, page, size);
        return new PagedResponse<>(
            result.items().stream().map(ExperimentController::toResponse).toList(),
            result.page(), result.size(), result.totalElements(), result.totalPages()
        );
    }

    private ResponseEntity<?> create(
        String engineType, String engineKey, CreateExperimentRequest req, String idempotencyKey, String actorHeader, HttpServletRequest httpReq
    ) {
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            Optional<ExperimentView> active = service.getActive(engineType, engineKey);
            if (active.isPresent()) {
                Experiment e = active.get().experiment();
                boolean same = e.mode() == req.mode()
                    && e.championVersion() == req.championVersion()
                    && e.challengerVersion() == req.challengerVersion()
                    && e.challengerPercentage() == (req.challengerPercentage() == null ? 0 : req.challengerPercentage());
                if (same && Objects.equals(e.routingKeyField(), (req.routingKeyField() == null || req.routingKeyField().isBlank()) ? null : req.routingKeyField().trim())) {
                    return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(active.get()));
                }
            }
        }
        CreateExperimentCommand cmd = new CreateExperimentCommand(
            engineType, engineKey, req.mode(), req.championVersion(), req.challengerVersion(),
            req.challengerPercentage(), req.routingKeyField()
        );
        service.validateCreation(cmd);
        ActorPrincipal actor = currentActorPort.resolveCurrentActor(actorHeader);
        if (service.isFourEyesRequired(engineType, engineKey)) {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("mode", req.mode().name());
            payload.put("championVersion", req.championVersion());
            payload.put("challengerVersion", req.challengerVersion());
            payload.put("challengerPercentage", req.challengerPercentage() == null ? 0 : req.challengerPercentage());
            if (req.routingKeyField() != null) {
                payload.put("routingKeyField", req.routingKeyField());
            }
            ChangeRequest cr = changeRequestService.createPending(
                engineType, engineKey, ChangeRequestType.ACTIVATE_EXPERIMENT, actor,
                null, null, null, payload, null, null, "Ativação de experimento " + req.mode()
            );
            return ResponseEntity.status(HttpStatus.ACCEPTED).body(cr);
        }
        Experiment created = service.create(cmd, actor.actorId(), null, resolveCorrelationId(httpReq));
        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(new ExperimentView(created, 0, 0)));
    }

    private ExperimentResponse patch(
        String engineType, String engineKey, String id, UpdatePercentageRequest req, HttpServletRequest httpReq
    ) {
        Experiment updated = service.updatePercentage(engineType, engineKey, id, req.challengerPercentage(), req.version(), resolveCorrelationId(httpReq));
        return toResponse(new ExperimentView(updated, 0, 0));
    }

    private ResponseEntity<?> promote(
        String engineType, String engineKey, String id, ReasonRequest req, String idempotencyKey, String actorHeader, HttpServletRequest httpReq
    ) {
        String reason = req == null ? null : req.reason();
        Experiment existing = service.requireByEngine(engineType, engineKey, id);
        if (idempotencyKey != null && !idempotencyKey.isBlank()
            && existing.status() == com.plataformadecisao.core.experiment.ExperimentStatus.PROMOTED) {
            return ResponseEntity.ok(toResponse(new ExperimentView(existing, 0, 0)));
        }
        ActorPrincipal actor = currentActorPort.resolveCurrentActor(actorHeader);
        if (service.isFourEyesRequired(engineType, engineKey)) {
            ChangeRequest cr = changeRequestService.createPending(
                engineType, engineKey, ChangeRequestType.PROMOTE_EXPERIMENT, actor,
                null, null, null, Map.of("experimentId", id, "reason", reason == null ? "" : reason),
                null, null, reason
            );
            return ResponseEntity.status(HttpStatus.ACCEPTED).body(cr);
        }
        Experiment promoted = service.promote(engineType, engineKey, id, reason, actor.actorId(), null, resolveCorrelationId(httpReq));
        return ResponseEntity.ok(toResponse(new ExperimentView(promoted, 0, 0)));
    }

    private ExperimentResponse stop(
        String engineType, String engineKey, String id, ReasonRequest req, HttpServletRequest httpReq
    ) {
        Experiment stopped = service.stop(engineType, engineKey, id, req == null ? null : req.reason(), resolveCorrelationId(httpReq));
        return toResponse(new ExperimentView(stopped, 0, 0));
    }

    private PagedResponse<ShadowComparison> divergences(
        String engineType, String engineKey, String id, Boolean onlyDivergent, int page, int size
    ) {
        ComparisonPage result = service.listDivergences(engineType, engineKey, id, onlyDivergent, page, size);
        return new PagedResponse<>(result.items(), result.page(), result.size(), result.totalElements(), result.totalPages());
    }

    private static ExperimentResponse toResponse(ExperimentView view) {
        Experiment e = view.experiment();
        return new ExperimentResponse(
            e.id(), e.engineType(), e.engineKey(), e.mode().name(), e.status().name(),
            e.championVersion(), e.challengerVersion(), e.challengerPercentage(), e.routingKeyField(),
            e.policyVersion(), e.dispatch().status(), e.createdBy(), e.approvedBy(),
            e.promotedVersionNumber(), e.createdAt(), e.endedAt(), e.version(),
            view.totalComparisons(), view.divergentCount()
        );
    }

    private static String resolveCorrelationId(HttpServletRequest req) {
        String mdc = MDC.get(CorrelationIdFilter.MDC_KEY);
        return mdc != null ? mdc : req.getHeader(CorrelationIdFilter.HEADER_NAME);
    }

    public record CreateExperimentRequest(
        @NotNull ExperimentMode mode,
        int championVersion,
        int challengerVersion,
        Integer challengerPercentage,
        String routingKeyField
    ) {}

    public record UpdatePercentageRequest(
        int challengerPercentage,
        @NotNull Long version
    ) {}

    public record ReasonRequest(String reason) {}

    public record ExperimentResponse(
        String id,
        String engineType,
        String engineKey,
        String mode,
        String status,
        int championVersion,
        int challengerVersion,
        int challengerPercentage,
        String routingKeyField,
        long policyVersion,
        String dispatchStatus,
        String createdBy,
        String approvedBy,
        Integer promotedVersionNumber,
        Instant createdAt,
        Instant endedAt,
        Long version,
        long totalComparisons,
        long divergentCount
    ) {}
}
