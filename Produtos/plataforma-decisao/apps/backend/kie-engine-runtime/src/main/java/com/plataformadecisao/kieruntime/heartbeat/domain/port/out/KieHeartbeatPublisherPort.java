package com.plataformadecisao.kieruntime.heartbeat.domain.port.out;

import com.plataformadecisao.kieruntime.heartbeat.domain.model.KieRuntimeHeartbeat;

/**
 * Porta de saída para publicação de heartbeats do runtime Apache KIE no broker de mensageria.
 */
public interface KieHeartbeatPublisherPort {

    void publish(KieRuntimeHeartbeat heartbeat);
}
