package com.plataformadecisao.controlplane.kiedmn.domain.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Comando de simulação stateless e read-only para modelos Apache KIE DMN (US-011).
 */
public record KieDmnSimulationCommand(
    String engineKey,
    KieSimulationTarget target,
    Integer versionNumber,
    Map<String, Object> input,
    List<String> decisionNames
) {

    public KieDmnSimulationCommand {
        // Preserva valores nulos dentro do mapa de entrada (suportado por FEEL/DMN)
        input = input == null
            ? Map.of()
            : Collections.unmodifiableMap(new LinkedHashMap<>(input));
        decisionNames = decisionNames == null
            ? List.of()
            : decisionNames.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(name -> !name.isBlank())
                .distinct()
                .toList();
    }
}
