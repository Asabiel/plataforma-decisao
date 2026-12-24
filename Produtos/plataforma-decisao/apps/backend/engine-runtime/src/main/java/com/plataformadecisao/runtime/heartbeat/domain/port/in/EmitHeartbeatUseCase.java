package com.plataformadecisao.runtime.heartbeat.domain.port.in;

/**
 * Caso de uso para emissão do heartbeat da instância atual de runtime (CA-01).
 */
public interface EmitHeartbeatUseCase {

    /**
     * Emite um heartbeat representando o estado atual em memória.
     *
     * @return {@code true} quando publicado com sucesso; {@code false} quando falhou e foi tolerado em alerta.
     */
    boolean emit();

    default boolean emitShutdown() {
        return false;
    }
}
