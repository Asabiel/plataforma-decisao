package com.plataformadecisao.core.diff;

import com.plataformadecisao.core.rule.DecisionRule;
import java.util.List;
import java.util.Objects;

/**
 * Diferença em uma linha da tabela de decisão correlacionada por {@code rule.id} (US-018, RN-019).
 */
public record RuleRowDiff(
    String ruleId,
    DiffChangeType changeType,
    DecisionRule beforeRule,
    DecisionRule afterRule,
    List<String> changedAttributes
) {
    public RuleRowDiff {
        Objects.requireNonNull(ruleId, "ruleId é obrigatório.");
        Objects.requireNonNull(changeType, "changeType é obrigatório.");
        changedAttributes = changedAttributes == null ? List.of() : List.copyOf(changedAttributes);
    }
}
