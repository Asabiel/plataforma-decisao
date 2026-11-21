package com.plataformadecisao.controlplane.publication.domain.model;

import java.util.Objects;

/**
 * Resultado da publicação indicando se a resposta veio de replay idempotente (200) ou nova criação (201).
 */
public record PublishRuleResult(
    RuleSnapshot snapshot,
    boolean replayed
) {

    public PublishRuleResult {
        Objects.requireNonNull(snapshot, "O snapshot publicado não pode ser nulo.");
    }
}
