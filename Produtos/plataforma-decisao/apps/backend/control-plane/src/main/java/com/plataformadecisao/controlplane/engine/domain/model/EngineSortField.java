package com.plataformadecisao.controlplane.engine.domain.model;

/**
 * Campos permitidos para ordenação na listagem paginada de motores.
 */
public enum EngineSortField {
    CREATED_AT("createdAt"),
    NAME("name"),
    ENGINE_KEY("engineKey");

    private final String propertyName;

    EngineSortField(String propertyName) {
        this.propertyName = propertyName;
    }

    public String propertyName() {
        return propertyName;
    }
}
