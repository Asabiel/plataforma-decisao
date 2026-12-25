package com.plataformadecisao.controlplane.governance.domain.model;

/**
 * Ciclo de vida de uma solicitação de mudança 4-olhos (US-021, RN-022).
 */
public enum ChangeRequestStatus {
    PENDING_APPROVAL,
    APPROVED,
    EXECUTED,
    REJECTED,
    CANCELLED,
    FAILED
}
