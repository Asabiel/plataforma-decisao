package com.plataformadecisao.controlplane.publication.domain.port.out;

import com.plataformadecisao.controlplane.publication.domain.model.RuleSnapshot;

/**
 * Porta de saída para envio de eventos de versão publicada ao tópico Kafka de distribuição (RN-007).
 */
public interface RulePublishedEventPublisherPort {

    void publish(RuleSnapshot snapshot, String correlationId);
}
