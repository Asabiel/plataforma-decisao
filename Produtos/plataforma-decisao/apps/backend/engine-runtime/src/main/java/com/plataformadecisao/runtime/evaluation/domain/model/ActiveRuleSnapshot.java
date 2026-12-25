package com.plataformadecisao.runtime.evaluation.domain.model;

import com.plataformadecisao.core.audit.AuditPolicy;
import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.rule.RuleDefinition;
import java.time.Instant;
import java.util.Objects;

/**
 * Snapshot publicado mantido em memória pela instância de execução para avaliação REST síncrona.
 */
public record ActiveRuleSnapshot(
    EngineKey engineKey,
    int versionNumber,
    EngineContract contract,
    RuleDefinition ruleDefinition,
    String checksumSha256,
    Instant publishedAt,
    Instant loadedAt,
    AuditPolicy auditPolicy
) {

    public ActiveRuleSnapshot(
        EngineKey engineKey,
        int versionNumber,
        EngineContract contract,
        RuleDefinition ruleDefinition,
        String checksumSha256,
        Instant publishedAt,
        Instant loadedAt
    ) {
        this(engineKey, versionNumber, contract, ruleDefinition, checksumSha256, publishedAt, loadedAt, AuditPolicy.DEFAULT);
    }

    public ActiveRuleSnapshot {
        Objects.requireNonNull(engineKey, "O engineKey do snapshot ativo é obrigatório.");
        if (versionNumber < 1) {
            throw new IllegalArgumentException("O número da versão ativa deve ser >= 1.");
        }
        Objects.requireNonNull(contract, "O contrato do snapshot ativo é obrigatório.");
        Objects.requireNonNull(ruleDefinition, "A definição de regras do snapshot ativo é obrigatória.");
        if (checksumSha256 == null || checksumSha256.isBlank()) {
            throw new IllegalArgumentException("O checksumSha256 do snapshot ativo é obrigatório.");
        }
        checksumSha256 = checksumSha256.trim();
        Objects.requireNonNull(publishedAt, "O instante publishedAt é obrigatório.");
        Objects.requireNonNull(loadedAt, "O instante loadedAt é obrigatório.");
        auditPolicy = auditPolicy == null ? AuditPolicy.DEFAULT : auditPolicy;
    }
}
