package com.plataformadecisao.kieruntime.evaluation.domain.port.in;

import com.plataformadecisao.kieruntime.evaluation.domain.model.KieRuntimeState;

/**
 * Caso de uso de consulta do estado operacional do runtime Apache KIE DMN.
 */
public interface GetKieRuntimeInfoUseCase {

    KieRuntimeState getInfo();
}
