package com.plataformadecisao.core.audit;

/**
 * Estratégia de mascaramento LGPD aplicada em memória antes da emissão de eventos de auditoria (RN-025).
 */
public enum MaskingStrategy {
    NONE,
    REDACT,
    SHA256_HASH
}
