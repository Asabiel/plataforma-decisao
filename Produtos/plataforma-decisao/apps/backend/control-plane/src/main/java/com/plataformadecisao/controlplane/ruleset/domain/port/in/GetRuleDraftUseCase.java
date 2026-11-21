package com.plataformadecisao.controlplane.ruleset.domain.port.in;

import com.plataformadecisao.controlplane.ruleset.domain.model.RuleDraft;

/**
 * Caso de uso para consulta do rascunho ativo de regras de um motor.
 */
public interface GetRuleDraftUseCase {

    RuleDraft getByEngineKey(String rawEngineKey);
}
