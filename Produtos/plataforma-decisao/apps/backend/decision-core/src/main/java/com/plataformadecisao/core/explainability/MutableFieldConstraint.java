package com.plataformadecisao.core.explainability;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

/**
 * Restrição determinística de um campo mutável para análise contrafactual (US-029, RN-030).
 */
public record MutableFieldConstraint(
    String fieldName,
    String fieldType,
    BigDecimal minValue,
    BigDecimal maxValue,
    BigDecimal step,
    List<Object> allowedValues
) {

    public MutableFieldConstraint {
        if (fieldName == null || fieldName.isBlank()) {
            throw new IllegalArgumentException("fieldName não pode ser vazio.");
        }
        if (fieldType == null || fieldType.isBlank()) {
            throw new IllegalArgumentException("fieldType não pode ser vazio.");
        }
        fieldType = fieldType.trim().toUpperCase(Locale.ROOT);
        if (!List.of("NUMBER", "BOOLEAN", "STRING", "LIST").contains(fieldType)) {
            throw new IllegalArgumentException("fieldType inválido para contrafactual: " + fieldType);
        }
        allowedValues = allowedValues == null ? List.of() : List.copyOf(allowedValues);
        if ("NUMBER".equals(fieldType)) {
            if (minValue == null || maxValue == null || minValue.compareTo(maxValue) > 0) {
                throw new IllegalArgumentException("Campo NUMBER '" + fieldName + "' exige minValue <= maxValue.");
            }
            if (step != null && step.compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException("step deve ser positivo para campo '" + fieldName + "'.");
            }
        }
    }
}
