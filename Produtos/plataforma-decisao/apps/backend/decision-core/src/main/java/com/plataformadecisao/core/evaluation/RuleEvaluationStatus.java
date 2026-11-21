package com.plataformadecisao.core.evaluation;

/**
 * Status de avaliação de uma linha na Tabela de Decisão para fins de rastreabilidade (Sandbox / auditoria).
 */
public enum RuleEvaluationStatus {
    MATCHED,
    NOT_MATCHED,
    SKIPPED_DISABLED,
    SKIPPED_AFTER_FIRST
}
