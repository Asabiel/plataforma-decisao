package com.plataformadecisao.core.ml;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Vínculo imutável entre uma versão de modelo ML e um motor de decisão (US-028, RN-029).
 */
public record MlModelBinding(
    String bindingId,
    String modelKey,
    int modelVersion,
    MlModelFormat format,
    Map<String, String> inputMapping,
    Map<String, String> outputMapping,
    boolean enabled,
    boolean failClosed
) {

    public MlModelBinding {
        if (modelKey == null || modelKey.isBlank()) {
            throw new IllegalArgumentException("modelKey não pode ser vazio.");
        }
        if (modelVersion <= 0) {
            throw new IllegalArgumentException("modelVersion deve ser positivo.");
        }
        Objects.requireNonNull(format, "format não pode ser nulo");
        inputMapping = copyImmutable(inputMapping);
        outputMapping = copyImmutable(outputMapping);
    }

    private static Map<String, String> copyImmutable(Map<String, String> map) {
        if (map == null || map.isEmpty()) {
            return Map.of();
        }
        Map<String, String> copy = new LinkedHashMap<>();
        map.forEach((k, v) -> {
            if (k != null && !k.isBlank() && v != null && !v.isBlank()) {
                copy.put(k.trim(), v.trim());
            }
        });
        return Map.copyOf(copy);
    }
}
