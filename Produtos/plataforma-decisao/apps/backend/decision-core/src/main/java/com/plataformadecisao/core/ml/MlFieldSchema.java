package com.plataformadecisao.core.ml;

import java.util.Objects;

/**
 * Descritor imutável de um campo de entrada ou saída de um modelo preditivo (US-028).
 */
public record MlFieldSchema(String name, String dataType, boolean required) {

    public MlFieldSchema {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Nome do campo ML não pode ser vazio.");
        }
        Objects.requireNonNull(dataType, "dataType não pode ser nulo");
        if (dataType.isBlank()) {
            throw new IllegalArgumentException("dataType do campo ML não pode ser vazio.");
        }
    }
}
