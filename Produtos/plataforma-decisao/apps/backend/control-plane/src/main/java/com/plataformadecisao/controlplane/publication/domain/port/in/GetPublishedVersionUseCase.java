package com.plataformadecisao.controlplane.publication.domain.port.in;

import com.plataformadecisao.controlplane.publication.domain.model.RuleSnapshot;

/**
 * Porta de entrada para consulta somente leitura de uma versão publicada específica.
 */
public interface GetPublishedVersionUseCase {

    RuleSnapshot getByEngineKeyAndVersion(String engineKey, int versionNumber);
}
