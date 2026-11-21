package com.plataformadecisao.controlplane.ruleset.adapter.in.web;

import com.plataformadecisao.controlplane.ruleset.adapter.in.web.dto.DecisionRuleRequest;
import com.plataformadecisao.controlplane.ruleset.adapter.in.web.dto.DecisionRuleResponse;
import com.plataformadecisao.controlplane.ruleset.adapter.in.web.dto.RuleConditionRequest;
import com.plataformadecisao.controlplane.ruleset.adapter.in.web.dto.RuleConditionResponse;
import com.plataformadecisao.controlplane.ruleset.adapter.in.web.dto.RuleDraftResponse;
import com.plataformadecisao.controlplane.ruleset.adapter.in.web.dto.SaveRuleDraftRequest;
import com.plataformadecisao.controlplane.ruleset.domain.model.RuleDraft;
import com.plataformadecisao.controlplane.ruleset.domain.port.in.SaveRuleDraftUseCase.SaveRuleDraftCommand;
import com.plataformadecisao.core.rule.DecisionRule;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import com.plataformadecisao.core.rule.InvalidRuleDefinitionException;
import com.plataformadecisao.core.rule.RuleCondition;
import com.plataformadecisao.core.rule.RuleDefinition;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Mapper entre DTOs REST e modelos de domínio do contexto {@code ruleset}.
 */
@Component
public class RuleDraftWebMapper {

    public SaveRuleDraftCommand toCommand(String engineKey, SaveRuleDraftRequest request, String actorId) {
        if (request.ruleType() != null
            && !request.ruleType().isBlank()
            && !RuleDefinition.RULE_TYPE_DECISION_TABLE.equals(request.ruleType().trim())) {
            throw InvalidRuleDefinitionException.invalidRuleDefinition(
                "ruleType",
                "Tipo de regra não suportado: '%s'. Use '%s'."
                    .formatted(request.ruleType(), RuleDefinition.RULE_TYPE_DECISION_TABLE)
            );
        }

        List<DecisionRuleRequest> rawRules = request.rules();
        List<DecisionRule> rules = new ArrayList<>(rawRules.size());
        for (int index = 0; index < rawRules.size(); index++) {
            DecisionRuleRequest rawRule = rawRules.get(index);
            List<RuleCondition> conditions = rawRule.conditions() == null
                ? List.of()
                : rawRule.conditions().stream()
                    .map(RuleDraftWebMapper::toDomainCondition)
                    .toList();

            rules.add(new DecisionRule(
                rawRule.id(),
                index,
                rawRule.priority(),
                rawRule.description(),
                rawRule.enabled() == null || rawRule.enabled(),
                conditions,
                rawRule.outputs()
            ));
        }

        DecisionTableDefinition table = new DecisionTableDefinition(
            request.hitPolicy(),
            rules,
            request.defaultOutput()
        );

        return new SaveRuleDraftCommand(engineKey, table, request.version(), actorId);
    }

    public RuleDraftResponse toResponse(RuleDraft draft) {
        DecisionTableDefinition table = draft.ruleDefinition();
        return new RuleDraftResponse(
            draft.id(),
            draft.engineKey().value(),
            table.ruleType(),
            table.hitPolicy(),
            toRuleResponses(table),
            table.defaultOutput(),
            draft.basedOnVersion(),
            draft.version(),
            draft.updatedBy(),
            draft.createdAt(),
            draft.updatedAt()
        );
    }

    public static List<DecisionRuleResponse> toRuleResponses(DecisionTableDefinition table) {
        return table.rules().stream()
            .map(rule -> new DecisionRuleResponse(
                rule.id(),
                rule.order(),
                rule.priority(),
                rule.description(),
                rule.enabled(),
                rule.conditions().stream()
                    .map(cond -> new RuleConditionResponse(cond.field(), cond.operator(), cond.value()))
                    .toList(),
                rule.outputs()
            ))
            .toList();
    }

    private static RuleCondition toDomainCondition(RuleConditionRequest request) {
        return new RuleCondition(request.field(), request.operator(), request.value());
    }
}
