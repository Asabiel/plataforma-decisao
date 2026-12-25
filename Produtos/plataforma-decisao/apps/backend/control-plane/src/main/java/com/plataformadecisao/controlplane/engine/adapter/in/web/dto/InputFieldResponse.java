package com.plataformadecisao.controlplane.engine.adapter.in.web.dto;

import com.plataformadecisao.core.engine.FieldType;

/**
 * DTO de resposta para campo de entrada do contrato do motor.
 */
public record InputFieldResponse(
    String name,
    FieldType type,
    boolean required,
    String description,
    boolean pii
) {
    public InputFieldResponse(String name, FieldType type, boolean required, String description) {
        this(name, type, required, description, false);
    }
}
