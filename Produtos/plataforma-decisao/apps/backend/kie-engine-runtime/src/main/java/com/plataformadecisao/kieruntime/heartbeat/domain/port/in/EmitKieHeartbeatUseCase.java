package com.plataformadecisao.kieruntime.heartbeat.domain.port.in;

/**
 * Caso de uso para emissão de heartbeat de presença do {@code kie-engine-runtime}.
 */
public interface EmitKieHeartbeatUseCase {

    boolean emitCurrentState();

    default boolean emitShutdown() {
        return false;
    }
}
