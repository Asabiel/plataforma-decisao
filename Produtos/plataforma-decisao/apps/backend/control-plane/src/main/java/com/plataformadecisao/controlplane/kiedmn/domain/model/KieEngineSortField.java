package com.plataformadecisao.controlplane.kiedmn.domain.model;

/**
 * Campos permitidos para ordenação na listagem paginada de motores DMN (KIE).
 */
public enum KieEngineSortField {
    CREATED_AT("createdAt"),
    NAME("name"),
    ENGINE_KEY("engineKey");

    private final String propertyName;

    KieEngineSortField(String propertyName) {
        this.propertyName = propertyName;
    }

    public String propertyName() {
        return propertyName;
    }
}
