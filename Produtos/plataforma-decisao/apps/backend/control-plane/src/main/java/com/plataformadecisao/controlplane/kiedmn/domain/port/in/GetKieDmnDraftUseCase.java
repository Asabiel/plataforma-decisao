package com.plataformadecisao.controlplane.kiedmn.domain.port.in;

import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnDraft;
import com.plataformadecisao.core.engine.EngineKey;

/**
 * Porta de entrada para consulta do rascunho (.dmn) ativo de um motor Apache KIE DMN.
 */
public interface GetKieDmnDraftUseCase {

    KieDmnDraft getByEngineKey(EngineKey engineKey);
}
