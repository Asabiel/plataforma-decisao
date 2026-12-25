package com.plataformadecisao.controlplane.governance.domain.model;

/**
 * Tipos de solicitação de mudança governados pelo fluxo 4-olhos (US-021, RN-022).
 */
public enum ChangeRequestType {
    PUBLISH_NATIVE,
    PUBLISH_KIE_DMN,
    ROLLBACK_NATIVE,
    ROLLBACK_KIE_DMN,
    ACTIVATE_EXPERIMENT,
    PROMOTE_EXPERIMENT,
    PROMOTE_BUNDLE
}
