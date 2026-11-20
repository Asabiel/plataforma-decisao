package com.plataformadecisao.controlplane.engine.adapter.in.web.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Payload de entrada para atualização de metadados e contrato do motor ({@code PUT /api/v1/engines/{engineKey}}).
 */
public record UpdateEngineRequest(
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
    List<OutputFieldRequest> outputFields,

    @NotNull(message = "version é obrigatória para controle otimista.")
    @Min(value = 0, message = "version deve ser >= 0.")
    Long version
) {
}
