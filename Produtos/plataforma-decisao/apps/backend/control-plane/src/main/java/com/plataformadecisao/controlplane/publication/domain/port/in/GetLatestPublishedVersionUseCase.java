package com.plataformadecisao.controlplane.publication.domain.port.in;

import com.plataformadecisao.controlplane.publication.domain.model.RuleSnapshot;

/**
 * Porta de entrada para obtenção do snapshot mais recente publicado de um motor.
 */
public interface GetLatestPublishedVersionUseCase {

    RuleSnapshot getLatestByEngineKey(String engineKey);
}
