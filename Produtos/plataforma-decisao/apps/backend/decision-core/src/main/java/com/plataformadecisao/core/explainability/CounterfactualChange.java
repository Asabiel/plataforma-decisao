package com.plataformadecisao.core.explainability;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Alteração sugerida em um campo para atingir o desfecho desejado (US-029, RN-030).
 */
public record CounterfactualChange(
    String fieldName,
    Object originalValue,
    Object suggestedValue,
    BigDecimal normalizedDelta
) {

    public CounterfactualChange {
        Objects.requireNonNull(fieldName, "fieldName não pode ser nulo");
        normalizedDelta = normalizedDelta == null ? BigDecimal.ZERO : normalizedDelta;
    }
}
