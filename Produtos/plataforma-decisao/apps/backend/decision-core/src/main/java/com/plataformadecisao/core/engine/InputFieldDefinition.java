package com.plataformadecisao.core.engine;

/**
 * Definição tipada de um campo aceito na entrada do motor de decisão.
 */
public record InputFieldDefinition(
    String name,
    FieldType type,
    boolean required,
    String description,
    boolean pii
) {

    public InputFieldDefinition(String name, FieldType type, boolean required, String description) {
        this(name, type, required, description, false);
    }

    public InputFieldDefinition {
        name = ContractFieldValidation.normalizeName(name, "inputFields.name");
        type = ContractFieldValidation.requireType(type, "inputFields.type");
        description = ContractFieldValidation.normalizeDescription(description, "inputFields.description");
    }
}
