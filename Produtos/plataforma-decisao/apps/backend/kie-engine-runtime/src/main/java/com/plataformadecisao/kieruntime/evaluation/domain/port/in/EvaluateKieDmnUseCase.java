package com.plataformadecisao.kieruntime.evaluation.domain.port.in;

import com.plataformadecisao.kieruntime.evaluation.domain.model.KieEvaluationCommand;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieEvaluationOutcome;

/**
 * Caso de uso de avaliação síncrona contra o snapshot DMN pré-compilado em memória (RN-015).
 */
public interface EvaluateKieDmnUseCase {

    KieEvaluationOutcome evaluate(KieEvaluationCommand command);
}
