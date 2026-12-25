package com.plataformadecisao.controlplane.engine.adapter.in.web.dto;

import com.plataformadecisao.core.engine.FieldType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * DTO de campo de entrada na requisição de criação ou atualização do motor.
 */
public record InputFieldRequest(
    @NotNull(message = "Nome do campo de entrada é obrigatório.")
    String name,
    @NotNull(message = "Tipo do campo de entrada é obrigatório.")
    FieldType type,
    boolean required,
    @Size(max = 255, message = "Descrição do campo não pode exceder 255 caracteres.")
    String description,
    Boolean pii
) {
    public InputFieldRequest(String name, FieldType type, boolean required, String description) {
        this(name, type, required, description, false);
    }
}
