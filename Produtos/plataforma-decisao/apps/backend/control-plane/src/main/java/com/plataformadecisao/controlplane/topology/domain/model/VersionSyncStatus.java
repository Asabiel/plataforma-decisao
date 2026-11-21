package com.plataformadecisao.controlplane.topology.domain.model;

/**
 * Estado de sincronização entre a versão em execução na instância e a última versão publicada do motor (RN-010).
 */
public enum VersionSyncStatus {
    SYNCHRONIZED,
    OUT_OF_SYNC,
    NO_PUBLISHED_VERSION
}
