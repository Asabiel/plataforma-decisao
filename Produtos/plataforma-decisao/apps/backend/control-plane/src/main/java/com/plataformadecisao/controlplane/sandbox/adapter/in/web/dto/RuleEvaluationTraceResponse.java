package com.plataformadecisao.controlplane.sandbox.adapter.in.web.dto;

import com.plataformadecisao.core.evaluation.RuleEvaluationStatus;
import java.util.List;

/**
 * DTO REST com o rastro de avaliação de cada linha (regra) da Tabela de Decisão no Sandbox.
 */
public record RuleEvaluationTraceResponse(
    String ruleId,
    int order,
    int priority,
    String description,
    RuleEvaluationStatus status,
    boolean fallback,
    List<ConditionEvaluationTraceResponse> conditionResults
) {
}
