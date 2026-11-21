package com.plataformadecisao.controlplane.publication.domain.port.out;

import com.plataformadecisao.core.engine.EngineKey;
import java.time.Instant;

/**
 * Porta atômica para alocação sequencial de versões em {@code engines} e atualização de {@code basedOnVersion}
 * em {@code rule_drafts} (RN-006, ADR-0002).
 */
public interface EngineVersionSequencePort {

    int allocateNextVersionAndMarkPublished(EngineKey engineKey, Instant updatedAt);

    void updateDraftBasedOnVersion(EngineKey engineKey, int versionNumber);
}
