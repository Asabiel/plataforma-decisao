package com.plataformadecisao.core.diff;

/**
 * Classificação de alteração de um item no diff estrutural entre versões (US-018, RN-019).
 */
public enum DiffChangeType {
    ADDED,
    REMOVED,
    MODIFIED,
    UNCHANGED
}
