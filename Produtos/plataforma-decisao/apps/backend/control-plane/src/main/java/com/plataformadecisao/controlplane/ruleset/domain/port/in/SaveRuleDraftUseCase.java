package com.plataformadecisao.controlplane.ruleset.domain.port.in;

import com.plataformadecisao.controlplane.ruleset.domain.model.RuleDraft;
import com.plataformadecisao.core.rule.DecisionTableDefinition;

/**
 * Caso de uso para criação e atualização do rascunho (DRAFT) de regras de um motor.
 */
public interface SaveRuleDraftUseCase {

    RuleDraft save(SaveRuleDraftCommand command);

    record SaveRuleDraftCommand(
        String engineKey,
        DecisionTableDefinition ruleDefinition,
        Long expectedVersion,
        String updatedBy
    ) {
    }
}
