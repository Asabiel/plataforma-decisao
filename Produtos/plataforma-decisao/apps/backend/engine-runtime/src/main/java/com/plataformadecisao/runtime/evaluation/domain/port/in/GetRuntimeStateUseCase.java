package com.plataformadecisao.runtime.evaluation.domain.port.in;

import com.plataformadecisao.runtime.evaluation.domain.model.RuntimeState;

/**
 * Porta de entrada para consulta operacional do estado do snapshot em memória.
 */
public interface GetRuntimeStateUseCase {

    RuntimeState getState();
}
