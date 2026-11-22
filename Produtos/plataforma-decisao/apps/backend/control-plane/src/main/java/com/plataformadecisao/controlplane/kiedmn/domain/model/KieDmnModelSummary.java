package com.plataformadecisao.controlplane.kiedmn.domain.model;

import com.plataformadecisao.controlplane.kiedmn.domain.exception.InvalidKieEngineMetadataException;
import java.util.List;

/**
 * Metadados estruturais extraídos de um modelo DMN compilado com sucesso (US-010).
 */
public record KieDmnModelSummary(
    String modelNamespace,
    String modelName,
    List<String> decisionNames,
    List<String> inputDataNames
) {

    public KieDmnModelSummary {
        if (modelNamespace == null || modelNamespace.isBlank()) {
            throw new InvalidKieEngineMetadataException(
                "modelNamespace",
                "Namespace extraído do modelo DMN é obrigatório."
            );
        }
        if (modelName == null || modelName.isBlank()) {
            throw new InvalidKieEngineMetadataException(
                "modelName",
                "Nome extraído do modelo DMN é obrigatório."
            );
        }
        modelNamespace = modelNamespace.trim();
        modelName = modelName.trim();
        decisionNames = decisionNames == null ? List.of() : List.copyOf(decisionNames);
        inputDataNames = inputDataNames == null ? List.of() : List.copyOf(inputDataNames);
    }
}
