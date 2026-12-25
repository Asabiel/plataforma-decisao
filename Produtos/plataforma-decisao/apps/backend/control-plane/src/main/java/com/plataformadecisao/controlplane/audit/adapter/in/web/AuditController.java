package com.plataformadecisao.controlplane.audit.adapter.in.web;

import com.plataformadecisao.controlplane.audit.application.service.AuditQueryService;
import com.plataformadecisao.controlplane.audit.domain.model.AuditPage;
import com.plataformadecisao.controlplane.audit.domain.model.AuditSearchCriteria;
import com.plataformadecisao.controlplane.audit.domain.model.DecisionAuditEntry;
import com.plataformadecisao.controlplane.engine.adapter.in.web.dto.PagedResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints REST de consulta à trilha de auditoria e Decision Trace LGPD (US-024, RN-025).
 */
@RestController
@RequestMapping("/api/v1/audit/decisions")
@Tag(name = "Auditoria & Decision Trace", description = "Consulta paginada e trace detalhado de decisões (LGPD)")
public class AuditController {

    private final AuditQueryService queryService;

    public AuditController(AuditQueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping
    @Operation(summary = "Busca paginada na trilha de auditoria (janela máxima 31 dias)")
    public PagedResponse<DecisionAuditSummaryResponse> search(
        @RequestParam(required = false) String engineType,
        @RequestParam(required = false) String engineKey,
        @RequestParam(required = false) Integer ruleVersion,
        @RequestParam(required = false) String variant,
        @RequestParam(required = false) String correlationId,
        @RequestParam(required = false) Boolean matched,
        @RequestParam(required = false) Boolean hasErrors,
        @RequestParam(required = false) Instant from,
        @RequestParam(required = false) Instant to,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        AuditPage result = queryService.search(new AuditSearchCriteria(
            engineType, engineKey, ruleVersion, variant, correlationId, matched, hasErrors, from, to, page, size
        ));
        List<DecisionAuditSummaryResponse> items = result.items().stream()
            .map(AuditController::toSummary)
            .toList();
        return new PagedResponse<>(items, result.page(), result.size(), result.totalElements(), result.totalPages());
    }

    @GetMapping("/{decisionId}")
    @Operation(summary = "Detalha uma decisão e seu Decision Trace passo a passo")
    public DecisionAuditDetailResponse getDetail(@PathVariable String decisionId) {
        DecisionAuditEntry e = queryService.getByDecisionId(decisionId);
        return new DecisionAuditDetailResponse(
            e.decisionId(), e.correlationId(), e.engineType(), e.engineKey(), e.ruleVersion(),
            e.variant(), e.instanceId(), e.matched(), e.appliedRuleId(), e.hasErrors(),
            e.evaluationTimeMs(), e.inputMasked(), e.outputMasked(), e.trace(), e.evaluatedAt(), e.expiresAt()
        );
    }

    private static DecisionAuditSummaryResponse toSummary(DecisionAuditEntry e) {
        return new DecisionAuditSummaryResponse(
            e.decisionId(), e.correlationId(), e.engineType(), e.engineKey(), e.ruleVersion(),
            e.variant(), e.instanceId(), e.matched(), e.appliedRuleId(), e.hasErrors(),
            e.evaluationTimeMs(), e.evaluatedAt(), e.expiresAt()
        );
    }

    public record DecisionAuditSummaryResponse(
        String decisionId,
        String correlationId,
        String engineType,
        String engineKey,
        int ruleVersion,
        String variant,
        String instanceId,
        boolean matched,
        String appliedRuleId,
        boolean hasErrors,
        double evaluationTimeMs,
        Instant evaluatedAt,
        Instant expiresAt
    ) {}

    public record DecisionAuditDetailResponse(
        String decisionId,
        String correlationId,
        String engineType,
        String engineKey,
        int ruleVersion,
        String variant,
        String instanceId,
        boolean matched,
        String appliedRuleId,
        boolean hasErrors,
        double evaluationTimeMs,
        Map<String, Object> inputMasked,
        Map<String, Object> outputMasked,
        List<Map<String, Object>> trace,
        Instant evaluatedAt,
        Instant expiresAt
    ) {}
}
