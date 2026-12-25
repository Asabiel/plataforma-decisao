package com.plataformadecisao.core.engine;

/**
 * Definição tipada de um campo retornado na saída do motor de decisão.
 */
public record OutputFieldDefinition(
    String name,
    FieldType type,
    String description,
    boolean pii
) {

    public OutputFieldDefinition(String name, FieldType type, String description) {
        this(name, type, description, false);
    }

    public OutputFieldDefinition {
        name = ContractFieldValidation.normalizeName(name, "outputFields.name");
        type = ContractFieldValidation.requireType(type, "outputFields.type");
        description = ContractFieldValidation.normalizeDescription(description, "outputFields.description");
    }
}
