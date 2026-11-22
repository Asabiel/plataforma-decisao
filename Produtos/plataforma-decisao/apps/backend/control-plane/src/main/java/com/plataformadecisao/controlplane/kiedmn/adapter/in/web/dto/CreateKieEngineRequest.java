package com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Payload de entrada para cadastro de um novo motor Apache KIE DMN ({@code POST /api/v1/kie-engines}).
 */
public record CreateKieEngineRequest(
    @NotNull(message = "engineKey é obrigatório.")
    String engineKey,

    @NotBlank(message = "Nome do motor DMN é obrigatório.")
    @Size(min = 3, max = 100, message = "Nome do motor DMN deve possuir entre 3 e 100 caracteres.")
    String name,

    @Size(max = 500, message = "Descrição do motor DMN não pode exceder 500 caracteres.")
    String description,

    @NotBlank(message = "Namespace do modelo DMN é obrigatório.")
    @Size(max = 255, message = "Namespace do modelo DMN não pode exceder 255 caracteres.")
    String modelNamespace,

    @NotBlank(message = "Nome do modelo DMN é obrigatório.")
    @Size(min = 1, max = 120, message = "Nome do modelo DMN deve possuir entre 1 e 120 caracteres.")
    String modelName
) {
}
