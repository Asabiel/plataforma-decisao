package com.plataformadecisao.core.diff;

import java.util.List;
import java.util.Objects;

/**
 * Diferença em um campo do contrato de entrada ou saída entre duas versões (US-018, RN-019).
 */
public record ContractFieldDiff(
    String section,
    String fieldName,
    DiffChangeType changeType,
    String beforeSummary,
    String afterSummary,
    List<String> changedAttributes
) {
    public ContractFieldDiff {
        Objects.requireNonNull(section, "section é obrigatório.");
        Objects.requireNonNull(fieldName, "fieldName é obrigatório.");
        Objects.requireNonNull(changeType, "changeType é obrigatório.");
        changedAttributes = changedAttributes == null ? List.of() : List.copyOf(changedAttributes);
    }
}
