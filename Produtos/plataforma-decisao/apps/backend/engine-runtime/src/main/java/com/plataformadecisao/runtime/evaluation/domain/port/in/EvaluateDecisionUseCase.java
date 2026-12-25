package com.plataformadecisao.runtime.evaluation.domain.port.in;

import com.plataformadecisao.runtime.evaluation.domain.model.RuntimeEvaluationOutcome;
import java.util.Map;

/**
 * Porta de entrada para avaliação síncrona de decisões contra o snapshot ativo em memória.
 */
public interface EvaluateDecisionUseCase {

    RuntimeEvaluationOutcome evaluate(Map<String, Object> rawInput);

    default RuntimeEvaluationOutcome evaluate(Map<String, Object> rawInput, String routingKey, String correlationId) {
        return evaluate(rawInput);
    }
}
