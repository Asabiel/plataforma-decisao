package com.plataformadecisao.kieruntime.evaluation.domain.port.out;

import com.plataformadecisao.kieruntime.evaluation.domain.model.CompiledKieSnapshot;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieEvaluationResult;
import java.util.List;
import java.util.Map;

/**
 * Porta de avaliação síncrona em memória sobre um modelo DMN já pré-compilado (RN-015).
 */
public interface CompiledKieDmnEvaluatorPort {

    KieEvaluationResult evaluate(CompiledKieSnapshot snapshot, Map<String, Object> input, List<String> decisionNames);
}
