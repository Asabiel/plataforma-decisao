package com.plataformadecisao.controlplane.kiedmn.domain.port.in;

import com.plataformadecisao.controlplane.kiedmn.domain.model.PublishKieDmnCommand;
import com.plataformadecisao.controlplane.kiedmn.domain.model.PublishKieDmnResult;

/**
 * Porta de entrada para publicar a versão ativa de rascunho DMN em snapshot imutável.
 */
public interface PublishKieDmnVersionUseCase {

    PublishKieDmnResult publish(PublishKieDmnCommand command);
}
