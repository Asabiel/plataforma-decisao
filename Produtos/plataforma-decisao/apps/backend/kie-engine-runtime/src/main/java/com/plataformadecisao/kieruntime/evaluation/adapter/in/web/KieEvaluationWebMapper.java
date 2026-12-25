package com.plataformadecisao.kieruntime.evaluation.adapter.in.web;

import com.plataformadecisao.kieruntime.evaluation.adapter.in.web.dto.EvaluateKieDmnResponse;
import com.plataformadecisao.kieruntime.evaluation.adapter.in.web.dto.KieDecisionOutcomeResponse;
import com.plataformadecisao.kieruntime.evaluation.adapter.in.web.dto.KieMessageOutcomeResponse;
import com.plataformadecisao.kieruntime.evaluation.adapter.in.web.dto.KieRuntimeInfoResponse;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieEvaluationOutcome;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieRuntimeState;
import org.springframework.stereotype.Component;

/**
 * Converte modelos de domínio em DTOs REST para os endpoints do {@code kie-engine-runtime}.
 */
@Component
public class KieEvaluationWebMapper {

    public EvaluateKieDmnResponse toEvaluateResponse(KieEvaluationOutcome outcome) {
        return new EvaluateKieDmnResponse(
            outcome.engineKey().value(),
            outcome.engineType(),
            outcome.ruleVersion(),
            outcome.instanceId(),
            outcome.modelNamespace(),
            outcome.modelName(),
            outcome.hasErrors(),
            outcome.evaluationTimeMs(),
            outcome.outputs(),
            outcome.decisions().stream()
                .map(d -> new KieDecisionOutcomeResponse(
                    d.decisionId(),
                    d.decisionName(),
                    d.status(),
                    d.result(),
                    d.messages()
                ))
                .toList(),
            outcome.messages().stream()
                .map(m -> new KieMessageOutcomeResponse(
                    m.severity(),
                    m.messageType(),
                    m.sourceId(),
                    m.text()
                ))
                .toList(),
            outcome.decisionId(),
            outcome.variant(),
            outcome.enrichmentWarnings(),
            outcome.appliedModels()
        );
    }

    public KieRuntimeInfoResponse toRuntimeInfoResponse(KieRuntimeState state) {
        return new KieRuntimeInfoResponse(
            state.engineKey().value(),
            state.engineType(),
            state.instanceId(),
            state.snapshotLoaded(),
            state.activeVersion(),
            state.checksumSha256(),
            state.modelNamespace(),
            state.modelName(),
            state.decisionCount(),
            state.compilationTimeMs(),
            state.loadedAt(),
            state.startedAt(),
            state.executionsLastMinute(),
            state.nodeName(),
            state.podNamespace()
        );
    }
}
