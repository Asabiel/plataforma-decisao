package com.plataformadecisao.controlplane.analysis.domain.exception;

import com.plataformadecisao.core.analysis.RuleAnalysisFinding;
import java.util.List;

/**
 * Exceção lançada quando a análise estática detecta achados ERROR e o motor possui blockOnErrors=true (RN-020).
 */
public class StaticAnalysisBlockedException extends RuntimeException {

    private static final String CODE = "STATIC_ANALYSIS_BLOCKED";
    private final List<RuleAnalysisFinding> findings;

    public StaticAnalysisBlockedException(String engineKey, List<RuleAnalysisFinding> errorFindings) {
        super("Publicação do motor '%s' bloqueada pela análise estática: %d erro(s) encontrado(s) (RN-020)."
            .formatted(engineKey, errorFindings == null ? 0 : errorFindings.size()));
        this.findings = errorFindings == null ? List.of() : List.copyOf(errorFindings);
    }

    public String getCode() {
        return CODE;
    }

    public List<RuleAnalysisFinding> getFindings() {
        return findings;
    }
}
