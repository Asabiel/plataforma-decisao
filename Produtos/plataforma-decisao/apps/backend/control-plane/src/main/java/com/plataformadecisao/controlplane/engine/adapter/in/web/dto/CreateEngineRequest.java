package com.plataformadecisao.controlplane.engine.adapter.in.web.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Payload de entrada para cadastro de um novo motor de decisão ({@code POST /api/v1/engines}).
 */
public record CreateEngineRequest(
    @NotNull(message = "engineKey é obrigatório.")
    String engineKey,

    @NotBlank(message = "Nome do motor é obrigatório.")
    @Size(min = 3, max = 100, message = "Nome do motor deve possuir entre 3 e 100 caracteres.")
    String name,

    @Size(max = 500, message = "Descrição do motor não pode exceder 500 caracteres.")
    String description,

    @NotNull(message = "inputFields é obrigatório.")
    @Valid
    List<InputFieldRequest> inputFields,

    @NotNull(message = "outputFields é obrigatório.")
    @Valid
    List<OutputFieldRequest> outputFields
) {
}
