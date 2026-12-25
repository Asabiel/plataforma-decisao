package com.plataformadecisao.runtime.evaluation.adapter.in.web;

import com.plataformadecisao.runtime.evaluation.adapter.in.web.dto.EvaluateResponse;
import com.plataformadecisao.runtime.evaluation.adapter.in.web.dto.RuntimeInfoResponse;
import com.plataformadecisao.runtime.evaluation.domain.model.RuntimeEvaluationOutcome;
import com.plataformadecisao.runtime.evaluation.domain.model.RuntimeState;
import org.springframework.stereotype.Component;

/**
 * Mapeia resultados do domínio do runtime para DTOs REST.
 */
@Component
public class EvaluationWebMapper {

    public EvaluateResponse toEvaluateResponse(RuntimeEvaluationOutcome outcome) {
        return new EvaluateResponse(
            outcome.engineKey().value(),
            outcome.ruleVersion(),
            outcome.matched(),
            outcome.fallbackApplied(),
            outcome.appliedRuleId(),
            outcome.output(),
            outcome.evaluationTimeMs(),
            outcome.instanceId(),
            outcome.decisionId(),
            outcome.variant(),
            outcome.enrichmentWarnings(),
            outcome.appliedModels()
        );
    }

    public RuntimeInfoResponse toRuntimeInfoResponse(RuntimeState state) {
        return new RuntimeInfoResponse(
            state.engineKey().value(),
            state.instanceId(),
            state.snapshotLoaded(),
            state.activeVersion(),
            state.checksumSha256(),
            state.loadedAt(),
            state.startedAt(),
            state.executionsLastMinute(),
            state.nodeName(),
            state.podNamespace()
        );
    }
}
