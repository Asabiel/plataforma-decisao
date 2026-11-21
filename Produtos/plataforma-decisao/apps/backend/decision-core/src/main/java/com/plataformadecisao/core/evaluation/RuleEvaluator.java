package com.plataformadecisao.core.evaluation;

import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.rule.RuleDefinition;
import java.util.Map;

/**
 * Contrato puro de avaliação em memória de regras frente ao contrato do motor e payload de entrada.
 */
@FunctionalInterface
public interface RuleEvaluator {

    EvaluationResult evaluate(RuleDefinition definition, EngineContract contract, Map<String, Object> rawInput);
}
