package com.plataformadecisao.core.analysis;

/**
 * Tipo de anomalia identificada pela análise estática de regras (US-019, RN-020).
 */
public enum AnalysisFindingType {
    GAP,
    OVERLAP,
    UNREACHABLE_RULE,
    REDUNDANT_CONDITION,
    ANALYSIS_TRUNCATED
}
