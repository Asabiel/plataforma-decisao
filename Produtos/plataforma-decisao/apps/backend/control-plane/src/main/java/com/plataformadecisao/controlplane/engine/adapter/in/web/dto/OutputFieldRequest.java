package com.plataformadecisao.controlplane.engine.adapter.in.web.dto;

import com.plataformadecisao.core.engine.FieldType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * DTO de campo de saída na requisição de criação ou atualização do motor.
 */
public record OutputFieldRequest(
    @NotNull(message = "Nome do campo de saída é obrigatório.")
    String name,
    @NotNull(message = "Tipo do campo de saída é obrigatório.")
    FieldType type,
    @Size(max = 255, message = "Descrição do campo não pode exceder 255 caracteres.")
    String description,
    Boolean pii
) {
    public OutputFieldRequest(String name, FieldType type, String description) {
        this(name, type, description, false);
    }
}
