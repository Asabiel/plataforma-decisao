package com.plataformadecisao.core.ml;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Valida compatibilidade de vínculos de modelos ML com o tipo de motor e integridade de mapeamentos (US-028, RN-013, RN-029).
 */
public final class MlBindingValidator {

    private MlBindingValidator() {
    }

    public static void validateBindings(String engineType, List<MlModelBinding> bindings) {
        if (engineType == null || engineType.isBlank()) {
            throw new IllegalArgumentException("engineType não pode ser vazio.");
        }
        String normalizedType = engineType.trim().toUpperCase(Locale.ROOT);
        if (!"NATIVE".equals(normalizedType) && !"APACHE_KIE_DMN".equals(normalizedType)) {
            throw new IllegalArgumentException("engineType inválido: " + engineType);
        }
        if (bindings == null || bindings.isEmpty()) {
            return;
        }
        Set<String> targetOutputFields = new HashSet<>();
        for (MlModelBinding binding : bindings) {
            if (binding == null) {
                throw new IllegalArgumentException("Binding ML não pode ser nulo.");
            }
            if (binding.format() == MlModelFormat.PMML && "NATIVE".equals(normalizedType)) {
                throw new IllegalArgumentException(
                    "Modelo PMML '" + binding.modelKey() + "' é suportado apenas em motores APACHE_KIE_DMN."
                );
            }
            if (binding.inputMapping().isEmpty()) {
                throw new IllegalArgumentException(
                    "Binding ML '" + binding.modelKey() + "' deve definir ao menos um mapeamento de entrada."
                );
            }
            if (binding.outputMapping().isEmpty()) {
                throw new IllegalArgumentException(
                    "Binding ML '" + binding.modelKey() + "' deve definir ao menos um mapeamento de saída."
                );
            }
            if (binding.enabled()) {
                for (String targetField : binding.outputMapping().values()) {
                    if (!targetOutputFields.add(targetField)) {
                        throw new IllegalArgumentException(
                            "Conflito de mapeamento: o campo de saída '" + targetField
                                + "' já é produzido por outro binding ML ativo."
                        );
                    }
                }
            }
        }
    }
}
