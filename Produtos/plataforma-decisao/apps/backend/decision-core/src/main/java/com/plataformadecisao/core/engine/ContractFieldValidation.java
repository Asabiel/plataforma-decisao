package com.plataformadecisao.core.engine;

import java.util.regex.Pattern;

/**
 * Utilitário interno para validar e normalizar definições de campos do contrato.
 */
final class ContractFieldValidation {

    static final int MAX_DESCRIPTION_LENGTH = 255;
    private static final Pattern FIELD_NAME_PATTERN = Pattern.compile("^[a-zA-Z][a-zA-Z0-9_]{0,63}$");

    private ContractFieldValidation() {
    }

    static String normalizeName(String name, String fieldPath) {
        if (name == null) {
            throw InvalidEngineContractException.invalidField(fieldPath, "Nome do campo é obrigatório.");
        }
        String normalized = name.trim();
        if (!FIELD_NAME_PATTERN.matcher(normalized).matches()) {
            throw InvalidEngineContractException.invalidField(
                fieldPath,
                "Nome de campo '%s' deve iniciar com letra e conter apenas letras, números ou '_' (1 a 64 caracteres)."
                    .formatted(normalized)
            );
        }
        return normalized;
    }

    static FieldType requireType(FieldType type, String fieldPath) {
        if (type == null) {
            throw InvalidEngineContractException.invalidField(fieldPath, "Tipo do campo é obrigatório.");
        }
        return type;
    }

    static String normalizeDescription(String description, String fieldPath) {
        if (description == null) {
            return null;
        }
        String normalized = description.trim();
        if (normalized.isEmpty()) {
            return null;
        }
        if (normalized.length() > MAX_DESCRIPTION_LENGTH) {
            throw InvalidEngineContractException.invalidField(
                fieldPath,
                "Descrição do campo não pode exceder %d caracteres.".formatted(MAX_DESCRIPTION_LENGTH)
            );
        }
        return normalized;
    }
}
