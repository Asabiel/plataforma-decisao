package com.plataformadecisao.controlplane.kiedmn.domain.port.out;

import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnDraft;
import com.plataformadecisao.core.engine.EngineKey;
import java.util.Optional;

/**
 * Porta de saída para persistência segregada de rascunhos (.dmn) na coleção {@code kie_drafts}.
 */
public interface KieDmnDraftRepositoryPort {

    Optional<KieDmnDraft> findByEngineKey(EngineKey engineKey);

    KieDmnDraft save(KieDmnDraft draft);
}
