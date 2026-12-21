package com.plataformadecisao.kieruntime.evaluation.domain.model;

/**
 * Desfecho determinístico do processamento de um snapshot DMN candidato no ciclo de vida do runtime.
 */
public enum SnapshotApplyResult {
    APPLIED,
    IGNORED_OTHER_ENGINE,
    IGNORED_DUPLICATE_EVENT,
    IGNORED_STALE_VERSION
}
