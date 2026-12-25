package com.plataformadecisao.runtime.evaluation.domain.model;

import com.plataformadecisao.core.audit.AuditPolicy;
import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.rule.RuleDefinition;
import java.time.Instant;
import java.util.Objects;

/**
 * Snapshot recebido via bootstrap HTTP ou evento Kafka candidato a ativação em memória.
 */
public record IncomingRuleSnapshot(
    String eventId,
    EngineKey engineKey,
    int versionNumber,
    EngineContract contract,
    RuleDefinition ruleDefinition,
    String checksumSha256,
    Instant publishedAt,
    AuditPolicy auditPolicy
) {

    public IncomingRuleSnapshot(
        String eventId,
        EngineKey engineKey,
        int versionNumber,
        EngineContract contract,
        RuleDefinition ruleDefinition,
        String checksumSha256,
        Instant publishedAt
    ) {
        this(eventId, engineKey, versionNumber, contract, ruleDefinition, checksumSha256, publishedAt, AuditPolicy.DEFAULT);
    }

    public IncomingRuleSnapshot {
        eventId = (eventId == null || eventId.isBlank()) ? null : eventId.trim();
        Objects.requireNonNull(engineKey, "O engineKey do snapshot recebido é obrigatório.");
        if (versionNumber < 1) {
            throw new IllegalArgumentException("O versionNumber do snapshot recebido deve ser >= 1.");
        }
        Objects.requireNonNull(contract, "O contractSnapshot recebido é obrigatório.");
        Objects.requireNonNull(ruleDefinition, "A definição de regras recebida é obrigatória.");
        if (checksumSha256 == null || checksumSha256.isBlank()) {
            throw new IllegalArgumentException("O checksumSha256 recebido é obrigatório.");
        }
        checksumSha256 = checksumSha256.trim();
        Objects.requireNonNull(publishedAt, "O instante publishedAt recebido é obrigatório.");
        auditPolicy = auditPolicy == null ? AuditPolicy.DEFAULT : auditPolicy;
    }

    public ActiveRuleSnapshot toActiveSnapshot(Instant loadedAt) {
        return new ActiveRuleSnapshot(
            engineKey,
            versionNumber,
            contract,
            ruleDefinition,
            checksumSha256,
            publishedAt,
            loadedAt,
            auditPolicy
        );
    }
}
