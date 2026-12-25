package com.plataformadecisao.core.explainability;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Solicitação de análise contrafactual determinística *read-only* (US-029, RN-030).
 */
public record CounterfactualRequest(
    Map<String, Object> originalInput,
    String targetOutputField,
    Object desiredOutputValue,
    List<MutableFieldConstraint> mutableFields,
    int maxIterations,
    int maxFieldsToChange
) {

    public static final int DEFAULT_MAX_ITERATIONS = 500;
    public static final int HARD_MAX_ITERATIONS = 1000;
    public static final int DEFAULT_MAX_FIELDS = 2;

    public CounterfactualRequest {
        originalInput = originalInput == null ? Map.of() : Map.copyOf(new LinkedHashMap<>(originalInput));
        if (targetOutputField == null || targetOutputField.isBlank()) {
            throw new IllegalArgumentException("targetOutputField não pode ser vazio.");
        }
        mutableFields = mutableFields == null ? List.of() : List.copyOf(mutableFields);
        if (mutableFields.isEmpty()) {
            throw new IllegalArgumentException("Ao menos um campo mutável deve ser informado.");
        }
        if (maxIterations <= 0) {
            throw new IllegalArgumentException("maxIterations deve ser positivo.");
        }
        maxIterations = Math.min(maxIterations, HARD_MAX_ITERATIONS);
        if (maxFieldsToChange <= 0 || maxFieldsToChange > 3) {
            throw new IllegalArgumentException("maxFieldsToChange deve estar entre 1 e 3.");
        }
    }
}
