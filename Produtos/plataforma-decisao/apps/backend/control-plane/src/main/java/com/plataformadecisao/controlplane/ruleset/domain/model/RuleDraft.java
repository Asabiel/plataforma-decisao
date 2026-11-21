package com.plataformadecisao.controlplane.ruleset.domain.model;

import com.plataformadecisao.controlplane.ruleset.domain.exception.RuleDraftConcurrencyException;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import java.time.Instant;
import java.util.Objects;

/**
 * Agregado de domínio que representa o rascunho (DRAFT) único de regras de um motor (RN-003).
 */
public record RuleDraft(
    String id,
    EngineKey engineKey,
    DecisionTableDefinition ruleDefinition,
    Integer basedOnVersion,
    Long version,
    String updatedBy,
    Instant createdAt,
    Instant updatedAt
) {

    public RuleDraft {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("O id do rascunho é obrigatório.");
        }
        id = id.trim();
        Objects.requireNonNull(engineKey, "engineKey é obrigatório.");
        Objects.requireNonNull(ruleDefinition, "ruleDefinition é obrigatório.");
        updatedBy = normalizeUpdatedBy(updatedBy);
        Objects.requireNonNull(createdAt, "createdAt é obrigatório.");
        Objects.requireNonNull(updatedAt, "updatedAt é obrigatório.");
    }

    public static RuleDraft createNew(
        String id,
        EngineKey engineKey,
        DecisionTableDefinition ruleDefinition,
        String updatedBy,
        Instant now
    ) {
        return new RuleDraft(id, engineKey, ruleDefinition, null, null, updatedBy, now, now);
    }

    public RuleDraft update(
        DecisionTableDefinition newDefinition,
        Long expectedVersion,
        String actor,
        Instant now
    ) {
        if (expectedVersion == null || this.version == null || !this.version.equals(expectedVersion)) {
            throw new RuleDraftConcurrencyException(this.engineKey.value());
        }
        return new RuleDraft(
            this.id,
            this.engineKey,
            newDefinition,
            this.basedOnVersion,
            this.version,
            actor,
            this.createdAt,
            now
        );
    }

    private static String normalizeUpdatedBy(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
