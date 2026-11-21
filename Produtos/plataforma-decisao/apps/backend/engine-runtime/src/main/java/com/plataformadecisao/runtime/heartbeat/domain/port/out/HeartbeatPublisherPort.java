package com.plataformadecisao.runtime.heartbeat.domain.port.out;

import com.plataformadecisao.runtime.heartbeat.domain.model.RuntimeHeartbeat;

/**
 * Porta de saída para publicação assíncrona do heartbeat de presença da instância.
 */
public interface HeartbeatPublisherPort {

    void publish(RuntimeHeartbeat heartbeat);
}
