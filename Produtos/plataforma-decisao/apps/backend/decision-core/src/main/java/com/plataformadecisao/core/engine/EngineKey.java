package com.plataformadecisao.core.engine;

import java.util.regex.Pattern;

/**
 * Identificador único e imutável de um motor de decisão em formato kebab-case (RN-001).
 */
public record EngineKey(String value) {

    public static final int MIN_LENGTH = 3;
    public static final int MAX_LENGTH = 64;
    private static final Pattern KEBAB_CASE_PATTERN = Pattern.compile("^[a-z0-9]+(?:-[a-z0-9]+)*$");

    public EngineKey {
        if (value == null) {
            throw new InvalidEngineKeyException("engineKey é obrigatório (RN-001).");
        }
        String normalized = value.trim();
        if (normalized.length() < MIN_LENGTH || normalized.length() > MAX_LENGTH) {
            throw new InvalidEngineKeyException(
                "engineKey deve possuir entre %d e %d caracteres (RN-001).".formatted(MIN_LENGTH, MAX_LENGTH)
            );
        }
        if (!KEBAB_CASE_PATTERN.matcher(normalized).matches()) {
            throw new InvalidEngineKeyException(
                "engineKey '%s' deve seguir o padrão kebab-case usando apenas letras minúsculas, números e hífens simples (RN-001)."
                    .formatted(normalized)
            );
        }
        value = normalized;
    }
}
