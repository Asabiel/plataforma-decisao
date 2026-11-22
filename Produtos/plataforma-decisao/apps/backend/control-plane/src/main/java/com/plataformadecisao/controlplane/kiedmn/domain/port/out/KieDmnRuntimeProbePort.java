package com.plataformadecisao.controlplane.kiedmn.domain.port.out;

import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnRuntimeStatus;

/**
 * Porta de saída para verificação de compatibilidade e saúde do runtime DMN Apache KIE embarcado.
 */
public interface KieDmnRuntimeProbePort {

    KieDmnRuntimeStatus verifyCompatibility();
}
