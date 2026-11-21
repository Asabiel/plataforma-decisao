package com.plataformadecisao.runtime.evaluation.adapter.in.web.dto;

import java.util.Map;

/**
 * Resposta REST síncrona da avaliação de decisão em memória (US-005).
 */
public record EvaluateResponse(
    String engineKey,
    int ruleVersion,
    boolean matched,
    boolean fallbackApplied,
    String appliedRuleId,
    Map<String, Object> output,
    double evaluationTimeMs,
    String instanceId
) {
}
