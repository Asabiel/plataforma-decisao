package com.plataformadecisao.controlplane.publication.domain.port.in;

import com.plataformadecisao.controlplane.publication.domain.model.PublishRuleCommand;
import com.plataformadecisao.controlplane.publication.domain.model.PublishRuleResult;

/**
 * Porta de entrada para publicação imutável de versão de regras (RN-002, RN-006, RN-007).
 */
public interface PublishRuleVersionUseCase {

    PublishRuleResult publish(PublishRuleCommand command);
}
