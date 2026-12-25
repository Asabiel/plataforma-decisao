package com.plataformadecisao.controlplane.kiedmn.domain.port.out;

import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnEvaluationResult;
import java.util.List;
import java.util.Map;

/**
 * Porta de saída para compilação segura e avaliação em memória de um modelo .dmn.
 */
public interface KieDmnEvaluatorPort {

    KieDmnEvaluationResult evaluate(String dmnXml, Map<String, Object> input, List<String> decisionNames);

    /**
     * Pré-compila o modelo DMN uma única vez para reuso eficiente em backtesting em lote (US-023, RN-024).
     */
    default CompiledDmnHandle compile(String dmnXml) {
        return (input, decisionNames) -> evaluate(dmnXml, input, decisionNames);
    }

    @FunctionalInterface
    interface CompiledDmnHandle {
        KieDmnEvaluationResult evaluate(Map<String, Object> input, List<String> decisionNames);
    }
}
