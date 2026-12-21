package com.plataformadecisao.controlplane.kiedmn.domain.port.in;

import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnSnapshot;

/**
 * Porta de entrada para consulta da versão publicada mais recente de um motor DMN.
 */
public interface GetLatestPublishedKieVersionUseCase {

    KieDmnSnapshot getLatestByEngineKey(String engineKey);
}
