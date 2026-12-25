package com.plataformadecisao.controlplane.engine.adapter.in.web.dto;

import com.plataformadecisao.core.engine.FieldType;

/**
 * DTO de resposta para campo de saída do contrato do motor.
 */
public record OutputFieldResponse(
    String name,
    FieldType type,
    String description,
    boolean pii
) {
    public OutputFieldResponse(String name, FieldType type, String description) {
        this(name, type, description, false);
    }
}
