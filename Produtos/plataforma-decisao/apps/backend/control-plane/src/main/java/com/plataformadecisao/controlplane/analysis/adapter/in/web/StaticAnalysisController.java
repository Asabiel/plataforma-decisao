package com.plataformadecisao.controlplane.analysis.adapter.in.web;

import com.plataformadecisao.controlplane.analysis.adapter.in.web.dto.StaticAnalysisDtos.AnalyzeKieDraftRequest;
import com.plataformadecisao.controlplane.analysis.adapter.in.web.dto.StaticAnalysisDtos.AnalyzeNativeDraftRequest;
import com.plataformadecisao.controlplane.analysis.adapter.in.web.dto.StaticAnalysisDtos.RuleAnalysisFindingResponse;
import com.plataformadecisao.controlplane.analysis.adapter.in.web.dto.StaticAnalysisDtos.StaticAnalysisReportResponse;
import com.plataformadecisao.controlplane.analysis.domain.port.in.AnalyzeDraftUseCase;
import com.plataformadecisao.controlplane.ruleset.adapter.in.web.RuleDraftWebMapper;
import com.plataformadecisao.core.analysis.StaticAnalysisReport;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints REST de análise estática para motores nativos e Apache KIE DMN (US-019, RN-020).
 */
@RestController
@Tag(name = "Static Analysis", description = "Análise estática de lacunas, sobreposições e redundâncias em regras")
public class StaticAnalysisController {

    private final AnalyzeDraftUseCase analyzeDraftUseCase;
    private final RuleDraftWebMapper ruleDraftWebMapper;

    public StaticAnalysisController(
        AnalyzeDraftUseCase analyzeDraftUseCase,
        RuleDraftWebMapper ruleDraftWebMapper
    ) {
        this.analyzeDraftUseCase = analyzeDraftUseCase;
        this.ruleDraftWebMapper = ruleDraftWebMapper;
    }

    @PostMapping("/api/v1/engines/{engineKey}/draft/analyze")
    @Operation(summary = "Executa análise estática sobre o rascunho de Tabela de Decisão")
    public ResponseEntity<StaticAnalysisReportResponse> analyzeNative(
        @PathVariable String engineKey,
        @RequestBody(required = false) AnalyzeNativeDraftRequest request
    ) {
        DecisionTableDefinition tableOverride = request != null && request.tableOverride() != null
            ? ruleDraftWebMapper.toCommand(engineKey, request.tableOverride(), null).ruleDefinition()
            : null;
        StaticAnalysisReport report = analyzeDraftUseCase.analyzeNativeDraft(engineKey, tableOverride);
        return ResponseEntity.ok(toResponse(report));
    }

    @PostMapping("/api/v1/kie-engines/{engineKey}/draft/analyze")
    @Operation(summary = "Executa análise estática sobre o rascunho XML DMN via Apache KIE")
    public ResponseEntity<StaticAnalysisReportResponse> analyzeKie(
        @PathVariable String engineKey,
        @RequestBody(required = false) AnalyzeKieDraftRequest request
    ) {
        String xmlOverride = request == null ? null : request.dmnXmlOverride();
        StaticAnalysisReport report = analyzeDraftUseCase.analyzeKieDraft(engineKey, xmlOverride);
        return ResponseEntity.ok(toResponse(report));
    }

    static StaticAnalysisReportResponse toResponse(StaticAnalysisReport report) {
        return new StaticAnalysisReportResponse(
            report.engineType(),
            report.draftVersion(),
            report.analyzedAt(),
            report.errorCount(),
            report.warningCount(),
            report.findings().stream()
                .map(f -> new RuleAnalysisFindingResponse(
                    f.findingType(),
                    f.severity(),
                    f.targetId(),
                    f.fieldName(),
                    f.message(),
                    f.suggestion()
                ))
                .toList(),
            report.limitedFields()
        );
    }
}
