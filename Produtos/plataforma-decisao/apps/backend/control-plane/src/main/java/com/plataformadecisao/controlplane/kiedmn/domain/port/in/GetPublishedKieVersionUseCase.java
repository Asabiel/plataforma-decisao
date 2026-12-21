package com.plataformadecisao.controlplane.kiedmn.domain.port.in;

import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnSnapshot;

/**
 * Porta de entrada para consulta imutável de um snapshot DMN específico por número de versão.
 */
public interface GetPublishedKieVersionUseCase {

    KieDmnSnapshot getByEngineKeyAndVersion(String engineKey, int versionNumber);
}
