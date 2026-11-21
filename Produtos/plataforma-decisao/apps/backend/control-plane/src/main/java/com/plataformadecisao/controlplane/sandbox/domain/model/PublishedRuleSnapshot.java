package com.plataformadecisao.controlplane.sandbox.domain.model;

import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.rule.RuleDefinition;
import java.util.Objects;

/**
 * Visão imutável de um snapshot de versão publicada de regras para simulação Sandbox.
 */
public record PublishedRuleSnapshot(
    EngineKey engineKey,
    int versionNumber,
    EngineContract contractSnapshot,
    RuleDefinition ruleDefinition
) {

    public PublishedRuleSnapshot {
        Objects.requireNonNull(engineKey, "O engineKey do snapshot é obrigatório.");
        if (versionNumber < 1) {
            throw new IllegalArgumentException("O número de versão publicada deve ser >= 1.");
        }
        Objects.requireNonNull(contractSnapshot, "O contractSnapshot do snapshot é obrigatório.");
        Objects.requireNonNull(ruleDefinition, "A definição de regras do snapshot é obrigatória.");
    }
}
