package com.plataformadecisao.runtime.evaluation.domain.model;

/**
 * Desfecho idempotente da tentativa de aplicar um snapshot publicado em memória.
 */
public enum SnapshotApplyOutcome {
    APPLIED,
    IGNORED_OTHER_ENGINE,
    IGNORED_DUPLICATE_EVENT,
    IGNORED_STALE_VERSION
}
