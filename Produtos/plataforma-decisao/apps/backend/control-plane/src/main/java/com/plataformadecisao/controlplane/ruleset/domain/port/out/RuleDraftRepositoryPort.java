package com.plataformadecisao.controlplane.ruleset.domain.port.out;

import com.plataformadecisao.controlplane.ruleset.domain.model.RuleDraft;
import com.plataformadecisao.core.engine.EngineKey;
import java.util.Optional;

/**
 * Porta de saída para persistência de rascunhos de regras.
 */
public interface RuleDraftRepositoryPort {

    Optional<RuleDraft> findByEngineKey(EngineKey engineKey);

    RuleDraft save(RuleDraft draft);
}
