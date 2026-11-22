package com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto;

import java.util.List;

/**
 * Resumo estrutural extraído do modelo DMN compilado.
 */
public record KieDmnModelSummaryResponse(
    String modelNamespace,
    String modelName,
    List<String> decisionNames,
    List<String> inputDataNames
) {
}
