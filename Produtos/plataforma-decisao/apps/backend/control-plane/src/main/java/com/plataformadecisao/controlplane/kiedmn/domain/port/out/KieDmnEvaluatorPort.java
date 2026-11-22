package com.plataformadecisao.controlplane.kiedmn.domain.port.out;

import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnEvaluationResult;
import java.util.List;
import java.util.Map;

/**
 * Porta de saída para compilação segura e avaliação em memória de um modelo .dmn.
 */
public interface KieDmnEvaluatorPort {

    KieDmnEvaluationResult evaluate(String dmnXml, Map<String, Object> input, List<String> decisionNames);
}
