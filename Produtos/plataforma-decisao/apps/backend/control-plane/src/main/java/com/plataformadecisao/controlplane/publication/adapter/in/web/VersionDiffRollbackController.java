package com.plataformadecisao.controlplane.publication.adapter.in.web;

import com.plataformadecisao.controlplane.engine.adapter.in.web.CorrelationIdFilter;
import com.plataformadecisao.controlplane.engine.domain.exception.EngineNotFoundException;
import com.plataformadecisao.controlplane.engine.domain.model.DecisionEngine;
import com.plataformadecisao.controlplane.engine.domain.port.out.EngineRepositoryPort;
import com.plataformadecisao.controlplane.governance.application.service.ChangeRequestManagementService;
import com.plataformadecisao.controlplane.governance.domain.model.ActorPrincipal;
import com.plataformadecisao.controlplane.governance.domain.model.ChangeRequest;
import com.plataformadecisao.controlplane.governance.domain.model.ChangeRequestType;
import com.plataformadecisao.controlplane.governance.domain.port.out.CurrentActorPort;
import com.plataformadecisao.controlplane.kiedmn.adapter.in.web.KieDmnPublicationWebMapper;
import com.plataformadecisao.controlplane.kiedmn.application.service.RollbackKieDmnVersionService;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieEngine;
import com.plataformadecisao.controlplane.kiedmn.domain.model.PublishKieDmnResult;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineRepositoryPort;
import com.plataformadecisao.controlplane.publication.application.service.RollbackRuleVersionService;
import com.plataformadecisao.controlplane.publication.application.service.VersionDiffService;
import com.plataformadecisao.controlplane.publication.domain.model.PublishRuleResult;
import com.plataformadecisao.core.engine.EngineKey;
import io.micrometer.core.instrument.MeterRegistry;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.Map;
import org.slf4j.MDC;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints REST de diff estrutural e rollback imutável em 1 clique para motores NATIVE e APACHE_KIE_DMN (US-018, RN-019).
 */
@RestController
@Tag(name = "Version Diff & Rollback", description = "Comparação estrutural e rollback imutável (vN+1) entre versões")
public class VersionDiffRollbackController {

    private final VersionDiffService diffService;
    private final RollbackRuleVersionService rollbackRuleService;
    private final RollbackKieDmnVersionService rollbackKieService;
    private final EngineRepositoryPort engineRepository;
    private final KieEngineRepositoryPort kieEngineRepository;
    private final ChangeRequestManagementService changeRequestService;
    private final CurrentActorPort currentActorPort;
    private final RulePublicationWebMapper ruleWebMapper;
    private final KieDmnPublicationWebMapper kieWebMapper;
    private final MeterRegistry meterRegistry;

    public VersionDiffRollbackController(
        VersionDiffService diffService,
        RollbackRuleVersionService rollbackRuleService,
        RollbackKieDmnVersionService rollbackKieService,
        EngineRepositoryPort engineRepository,
        KieEngineRepositoryPort kieEngineRepository,
        ChangeRequestManagementService changeRequestService,
        CurrentActorPort currentActorPort,
        RulePublicationWebMapper ruleWebMapper,
        KieDmnPublicationWebMapper kieWebMapper,
        ObjectProvider<MeterRegistry> meterRegistryProvider
    ) {
        this.diffService = diffService;
        this.rollbackRuleService = rollbackRuleService;
        this.rollbackKieService = rollbackKieService;
        this.engineRepository = engineRepository;
        this.kieEngineRepository = kieEngineRepository;
        this.changeRequestService = changeRequestService;
        this.currentActorPort = currentActorPort;
        this.ruleWebMapper = ruleWebMapper;
        this.kieWebMapper = kieWebMapper;
        this.meterRegistry = meterRegistryProvider.getIfAvailable();
    }

    public record RollbackRequest(
        @NotBlank(message = "Justificativa do rollback é obrigatória.")
        @Size(min = 5, max = 500, message = "Justificativa deve ter entre 5 e 500 caracteres.")
        String reason,
        Integer expectedLatestVersion
    ) {
    }

    @GetMapping("/api/v1/engines/{engineKey}/versions/diff")
    @Operation(summary = "Compara estruturalmente duas versões (ou DRAFT) de um motor nativo")
    public ResponseEntity<VersionDiffService.NativeDiffOutcome> diffNative(
        @PathVariable String engineKey,
        @RequestParam String from,
        @RequestParam String to
    ) {
        return ResponseEntity.ok(diffService.compareNative(engineKey, from, to));
    }

    @GetMapping("/api/v1/kie-engines/{engineKey}/versions/diff")
    @Operation(summary = "Compara estrutural e textualmente duas versões (ou DRAFT) de um motor DMN")
    public ResponseEntity<VersionDiffService.KieDmnDiffOutcome> diffKie(
        @PathVariable String engineKey,
        @RequestParam String from,
        @RequestParam String to
    ) {
        return ResponseEntity.ok(diffService.compareKie(engineKey, from, to));
    }

    @PostMapping("/api/v1/engines/{engineKey}/versions/{versionNumber}/rollback")
    @Operation(summary = "Executa rollback imutável (vN+1) ou abre solicitação 4-olhos se fourEyesRequired=true")
    public ResponseEntity<?> rollbackNative(
        @PathVariable String engineKey,
        @PathVariable int versionNumber,
        @Valid @RequestBody RollbackRequest request,
        @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
        @RequestHeader(name = "X-Actor-Id", required = false) String actorHeader,
        @RequestHeader(name = CorrelationIdFilter.HEADER_NAME, required = false) String correlationIdHeader
    ) {
        ActorPrincipal actor = currentActorPort.resolveCurrentActor(actorHeader);
        EngineKey key = new EngineKey(engineKey);
        DecisionEngine engine = engineRepository.findByEngineKey(key)
            .orElseThrow(() -> new EngineNotFoundException(key.value()));

        if (engine.policies().governancePolicy().fourEyesRequired()) {
            ChangeRequest cr = changeRequestService.createPending(
                "NATIVE", key.value(), ChangeRequestType.ROLLBACK_NATIVE, actor,
                engine.latestPublishedVersion() == null ? null : engine.latestPublishedVersion().longValue(),
                null, versionNumber, Map.of("reason", request.reason()),
                null, null, request.reason()
            );
            recordMetric("NATIVE", "PENDING_APPROVAL");
            return ResponseEntity.accepted()
                .location(URI.create("/api/v1/change-requests/" + cr.id()))
                .body(Map.of("changeRequestId", cr.id(), "status", cr.status().name()));
        }

        PublishRuleResult result = rollbackRuleService.rollback(
            engineKey, versionNumber, request.reason(), request.expectedLatestVersion(),
            idempotencyKey, actor.actorId(), null, resolveCorrelationId(correlationIdHeader)
        );
        recordMetric("NATIVE", result.replayed() ? "REPLAYED" : "EXECUTED");
        var response = ruleWebMapper.toSnapshotResponse(result.snapshot());
        if (result.replayed()) {
            return ResponseEntity.ok(response);
        }
        return ResponseEntity.created(URI.create("/api/v1/engines/" + response.engineKey() + "/versions/" + response.versionNumber()))
            .body(response);
    }

    @PostMapping("/api/v1/kie-engines/{engineKey}/versions/{versionNumber}/rollback")
    @Operation(summary = "Executa rollback imutável DMN (vN+1) ou abre solicitação 4-olhos se fourEyesRequired=true")
    public ResponseEntity<?> rollbackKie(
        @PathVariable String engineKey,
        @PathVariable int versionNumber,
        @Valid @RequestBody RollbackRequest request,
        @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
        @RequestHeader(name = "X-Actor-Id", required = false) String actorHeader,
        @RequestHeader(name = CorrelationIdFilter.HEADER_NAME, required = false) String correlationIdHeader
    ) {
        ActorPrincipal actor = currentActorPort.resolveCurrentActor(actorHeader);
        EngineKey key = new EngineKey(engineKey);
        KieEngine engine = kieEngineRepository.findByEngineKey(key)
            .orElseThrow(() -> new KieEngineNotFoundException(key.value()));

        if (engine.policies().governancePolicy().fourEyesRequired()) {
            ChangeRequest cr = changeRequestService.createPending(
                "APACHE_KIE_DMN", key.value(), ChangeRequestType.ROLLBACK_KIE_DMN, actor,
                engine.latestPublishedVersion() == null ? null : engine.latestPublishedVersion().longValue(),
                null, versionNumber, Map.of("reason", request.reason()),
                null, null, request.reason()
            );
            recordMetric("APACHE_KIE_DMN", "PENDING_APPROVAL");
            return ResponseEntity.accepted()
                .location(URI.create("/api/v1/change-requests/" + cr.id()))
                .body(Map.of("changeRequestId", cr.id(), "status", cr.status().name()));
        }

        PublishKieDmnResult result = rollbackKieService.rollback(
            engineKey, versionNumber, request.reason(), request.expectedLatestVersion(),
            idempotencyKey, actor.actorId(), null, resolveCorrelationId(correlationIdHeader)
        );
        recordMetric("APACHE_KIE_DMN", result.replayed() ? "REPLAYED" : "EXECUTED");
        var response = kieWebMapper.toSnapshotResponse(result.snapshot());
        if (result.replayed()) {
            return ResponseEntity.ok(response);
        }
        return ResponseEntity.created(URI.create("/api/v1/kie-engines/" + response.engineKey() + "/versions/" + response.versionNumber()))
            .body(response);
    }

    private void recordMetric(String engineType, String outcome) {
        if (meterRegistry != null) {
            meterRegistry.counter("plataforma_decisao_rollbacks_total", "engineType", engineType, "outcome", outcome).increment();
        }
    }

    private static String resolveCorrelationId(String headerValue) {
        String fromMdc = MDC.get(CorrelationIdFilter.MDC_KEY);
        return (fromMdc != null && !fromMdc.isBlank()) ? fromMdc : headerValue;
    }
}
