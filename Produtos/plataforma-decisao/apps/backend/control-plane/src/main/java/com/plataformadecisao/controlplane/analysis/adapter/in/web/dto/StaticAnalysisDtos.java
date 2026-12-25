package com.plataformadecisao.controlplane.analysis.adapter.in.web.dto;

import com.plataformadecisao.core.analysis.AnalysisFindingType;
import com.plataformadecisao.core.analysis.AnalysisSeverity;
import java.time.Instant;
import java.util.List;

/**
 * DTOs HTTP de entrada e saída da análise estática (US-019).
 */
public final class StaticAnalysisDtos {

    private StaticAnalysisDtos() {
    }

    public record AnalyzeKieDraftRequest(String dmnXmlOverride) {
    }

    public record AnalyzeNativeDraftRequest(
        com.plataformadecisao.controlplane.ruleset.adapter.in.web.dto.SaveRuleDraftRequest tableOverride
    ) {
    }

    public record RuleAnalysisFindingResponse(
        AnalysisFindingType findingType,
        AnalysisSeverity severity,
        String targetId,
        String fieldName,
        String message,
        String suggestion
    ) {
    }

    public record StaticAnalysisReportResponse(
        String engineType,
        Integer draftVersion,
        Instant analyzedAt,
        int errorCount,
        int warningCount,
        List<RuleAnalysisFindingResponse> findings,
        List<String> limitedFields
    ) {
    }
}
