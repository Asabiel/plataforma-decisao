package com.plataformadecisao.controlplane.connector.adapter.out.messaging;

import com.plataformadecisao.controlplane.connector.domain.model.ManagedConnector;
import com.plataformadecisao.controlplane.connector.domain.port.ConnectorUpdatedPublisherPort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Component
public class KafkaConnectorUpdatedPublisherAdapter implements ConnectorUpdatedPublisherPort {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final JsonMapper jsonMapper;
    private final String topic;

    public KafkaConnectorUpdatedPublisherAdapter(
            KafkaTemplate<String, String> kafkaTemplate,
            JsonMapper jsonMapper,
            @Value("${app.kafka.topics.connectors-updated:plataforma-decisao.connectors.updated.v1}") String topic
    ) {
        this.kafkaTemplate = kafkaTemplate;
        this.jsonMapper = jsonMapper;
        this.topic = topic;
    }

    @Override
    public void publish(ManagedConnector connector, boolean deleted) {
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("eventId", UUID.randomUUID().toString());
        envelope.put("eventType", "plataforma-decisao.connectors.updated");
        envelope.put("eventVersion", "1.0");
        envelope.put("occurredAt", Instant.now().toString());
        envelope.put("source", "control-plane");
        envelope.put("aggregateId", connector.definition().connectorKey());
        envelope.put("deleted", deleted);
        envelope.put("payload", connector.definition());

        String json = jsonMapper.writeValueAsString(envelope);
        try {
            kafkaTemplate.send(topic, connector.definition().connectorKey(), json).get(5, TimeUnit.SECONDS);
        } catch (Exception ex) {
            throw new RuntimeException("Falha ao publicar evento de conector atualizado", ex);
        }
    }
}
