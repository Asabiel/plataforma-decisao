package com.plataformadecisao.controlplane.kiedmn.domain.port.out;

import com.plataformadecisao.core.engine.EngineKey;
import java.time.Instant;

/**
 * Porta de saída para incremento atômico sequencial de versões DMN e marcação de {@code basedOnVersion}.
 */
public interface KieEngineVersionSequencePort {

    int allocateNextVersionAndMarkPublished(EngineKey engineKey, Instant updatedAt);

    void updateDraftBasedOnVersion(EngineKey engineKey, int versionNumber);
}
