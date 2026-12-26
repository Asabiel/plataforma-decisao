package com.plataformadecisao.controlplane.sandbox.adapter.in.web;

import com.plataformadecisao.controlplane.sandbox.adapter.in.web.dto.ConditionEvaluationTraceResponse;
import com.plataformadecisao.controlplane.sandbox.adapter.in.web.dto.RuleEvaluationTraceResponse;
import com.plataformadecisao.controlplane.sandbox.adapter.in.web.dto.SimulationRequest;
import com.plataformadecisao.controlplane.sandbox.adapter.in.web.dto.SimulationResponse;
import com.plataformadecisao.controlplane.sandbox.domain.model.SimulationCommand;
import com.plataformadecisao.controlplane.sandbox.domain.model.SimulationOutcome;
import com.plataformadecisao.core.evaluation.EvaluationResult;
import com.plataformadecisao.core.evaluation.RuleEvaluationTrace;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Mapper entre DTOs REST e modelos do contexto {@code sandbox}.
 */
@Component
public class SandboxWebMapper {

    public SimulationCommand toCommand(String engineKey, SimulationRequest request) {
        return new SimulationCommand(
            engineKey,
            request.target(),
            request.versionNumber(),
            request.input()
        );
    }

    public SimulationResponse toResponse(SimulationOutcome outcome) {
        EvaluationResult result = outcome.evaluationResult();
        List<RuleEvaluationTraceResponse> traces = result.evaluatedRules().stream()
            .map(SandboxWebMapper::toRuleTraceResponse)
            .toList();

        double elapsedMs = Math.round((result.durationMicros() / 1_000.0) * 1000.0) / 1000.0;

        return new SimulationResponse(
            outcome.engineKey(),
            outcome.target(),
            outcome.ruleVersion(),
            result.matched(),
            result.fallbackApplied(),
            result.appliedRuleId(),
            result.appliedRuleDescription(),
            result.output(),
            traces,
            elapsedMs,
            outcome.appliedModels()
        );
    }

    private static RuleEvaluationTraceResponse toRuleTraceResponse(RuleEvaluationTrace trace) {
        List<ConditionEvaluationTraceResponse> conditionResponses = trace.conditionResults().stream()
            .map(c -> new ConditionEvaluationTraceResponse(
                c.field(),
                c.operator(),
                c.expectedValue(),
                c.actualValue(),
                c.satisfied()
            ))
            .toList();

        return new RuleEvaluationTraceResponse(
            trace.ruleId(),
            trace.order(),
            trace.priority(),
            trace.description(),
            trace.status(),
            trace.fallback(),
            conditionResponses
        );
    }
}
