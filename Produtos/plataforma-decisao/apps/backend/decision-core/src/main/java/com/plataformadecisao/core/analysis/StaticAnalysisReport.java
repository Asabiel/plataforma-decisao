package com.plataformadecisao.core.analysis;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Relatório completo da análise estática de um motor nativo ou Apache KIE DMN (US-019, RN-020).
 */
public record StaticAnalysisReport(
    String engineType,
    Integer draftVersion,
    Instant analyzedAt,
    int errorCount,
    int warningCount,
    List<RuleAnalysisFinding> findings,
    List<String> limitedFields
) {
    public StaticAnalysisReport {
        Objects.requireNonNull(engineType, "engineType é obrigatório.");
        Objects.requireNonNull(analyzedAt, "analyzedAt é obrigatório.");
        findings = findings == null ? List.of() : List.copyOf(findings);
        limitedFields = limitedFields == null ? List.of() : List.copyOf(limitedFields);
    }

    public static StaticAnalysisReport of(
        String engineType,
        Integer draftVersion,
        Instant analyzedAt,
        List<RuleAnalysisFinding> findings,
        List<String> limitedFields
    ) {
        List<RuleAnalysisFinding> safeFindings = findings == null ? List.of() : List.copyOf(findings);
        int errors = (int) safeFindings.stream().filter(f -> f.severity() == AnalysisSeverity.ERROR).count();
        int warnings = (int) safeFindings.stream().filter(f -> f.severity() == AnalysisSeverity.WARNING).count();
        return new StaticAnalysisReport(engineType, draftVersion, analyzedAt, errors, warnings, safeFindings, limitedFields);
    }

    public StaticAnalysisSummary toSummary() {
        return new StaticAnalysisSummary(errorCount, warningCount, analyzedAt);
    }

    public boolean hasErrors() {
        return errorCount > 0;
    }
}
