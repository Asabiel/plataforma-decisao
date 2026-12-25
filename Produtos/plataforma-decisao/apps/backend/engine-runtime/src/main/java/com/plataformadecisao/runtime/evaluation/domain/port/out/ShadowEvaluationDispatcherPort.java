package com.plataformadecisao.runtime.evaluation.domain.port.out;

import com.plataformadecisao.core.experiment.ExperimentPolicy;
import com.plataformadecisao.runtime.evaluation.domain.model.ActiveRuleSnapshot;
import java.util.Map;

/**
 * Dispatcher assíncrono limitado para avaliação Shadow da variante Challenger (US-022, RN-008, RN-023).
 */
public interface ShadowEvaluationDispatcherPort {
    ShadowEvaluationDispatcherPort NOOP = (policy, champ, chall, input, decisionId, champOut, champMatched, champRuleId, champMs) -> {};

    void dispatch(
        ExperimentPolicy policy,
        ActiveRuleSnapshot championSnapshot,
        ActiveRuleSnapshot challengerSnapshot,
        Map<String, Object> rawInput,
        String decisionId,
        Map<String, Object> championOutput,
        boolean championMatched,
        String championRuleId,
        double championTimeMs
    );
}
