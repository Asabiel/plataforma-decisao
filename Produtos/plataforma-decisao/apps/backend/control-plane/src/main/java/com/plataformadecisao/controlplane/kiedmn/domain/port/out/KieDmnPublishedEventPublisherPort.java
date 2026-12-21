package com.plataformadecisao.controlplane.kiedmn.domain.port.out;

import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnSnapshot;

/**
 * Porta de saída para envio do evento de snapshot DMN publicado ao tópico Kafka dedicado.
 */
public interface KieDmnPublishedEventPublisherPort {

    void publish(KieDmnSnapshot snapshot, String correlationId);
}
