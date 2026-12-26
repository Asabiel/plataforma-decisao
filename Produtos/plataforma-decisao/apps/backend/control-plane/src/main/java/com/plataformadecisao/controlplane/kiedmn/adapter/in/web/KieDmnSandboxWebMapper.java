package com.plataformadecisao.controlplane.kiedmn.adapter.in.web;

import com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto.KieDmnDecisionResultResponse;
import com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto.KieDmnMessageResponse;
import com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto.SimulateKieDmnRequest;
import com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto.SimulateKieDmnResponse;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnEvaluationResult;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnSimulationCommand;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnSimulationOutcome;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Mapper entre DTOs REST e modelos de domínio da simulação Sandbox DMN.
 */
@Component
public class KieDmnSandboxWebMapper {

    public KieDmnSimulationCommand toCommand(String engineKey, SimulateKieDmnRequest request) {
        return new KieDmnSimulationCommand(
            engineKey,
            request.target(),
            request.versionNumber(),
            request.input(),
            request.decisionNames()
        );
    }

    public SimulateKieDmnResponse toResponse(KieDmnSimulationOutcome outcome) {
        KieDmnEvaluationResult eval = outcome.evaluationResult();
        List<KieDmnDecisionResultResponse> decisionResponses = eval.decisions().stream()
            .map(d -> new KieDmnDecisionResultResponse(
                d.decisionId(),
                d.decisionName(),
                d.status(),
                d.result(),
                d.messages()
            ))
            .toList();

        List<KieDmnMessageResponse> messageResponses = eval.messages().stream()
            .map(m -> new KieDmnMessageResponse(
                m.severity(),
                m.messageType(),
                m.sourceId(),
                m.text()
            ))
            .toList();

        double elapsedMs = Math.round((eval.durationMicros() / 1_000.0) * 1000.0) / 1000.0;

        return new SimulateKieDmnResponse(
            outcome.engineKey(),
            outcome.target(),
            outcome.ruleVersion(),
            eval.modelNamespace(),
            eval.modelName(),
            eval.hasErrors(),
            elapsedMs,
            eval.outputs(),
            decisionResponses,
            messageResponses,
            outcome.appliedModels()
        );
    }
}
