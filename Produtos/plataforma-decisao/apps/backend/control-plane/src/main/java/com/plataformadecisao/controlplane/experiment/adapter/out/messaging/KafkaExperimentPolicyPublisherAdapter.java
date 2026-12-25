package com.plataformadecisao.controlplane.experiment.adapter.out.messaging;

import com.plataformadecisao.controlplane.experiment.domain.model.Experiment;
import com.plataformadecisao.controlplane.experiment.domain.port.out.ExperimentPolicyPublisherPort;
import com.plataformadecisao.core.experiment.ExperimentPolicy;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
public class KafkaExperimentPolicyPublisherAdapter implements ExperimentPolicyPublisherPort {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final JsonMapper jsonMapper;
    private final String topic;

    public KafkaExperimentPolicyPublisherAdapter(
        KafkaTemplate<String, String> kafkaTemplate,
        JsonMapper jsonMapper,
        @Value("${app.kafka.topics.experiments-policy:plataforma-decisao.experiments.policy.v1}") String topic
    ) {
        this.kafkaTemplate = kafkaTemplate;
        this.jsonMapper = jsonMapper;
        this.topic = topic;
    }

    @Override
    public void publish(Experiment experiment, String correlationId) {
        ExperimentPolicy p = experiment.toPolicy();
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("eventId", experiment.dispatch().eventId());
        envelope.put("eventType", "plataforma-decisao.experiments.policy.updated");
        envelope.put("eventVersion", "1.0");
        envelope.put("occurredAt", Instant.now().toString());
        envelope.put("source", "control-plane");
        envelope.put("correlationId", correlationId);
        envelope.put("aggregateId", experiment.id());
        envelope.put("payload", p);

        String key = experiment.engineType() + ":" + experiment.engineKey();
        String json = jsonMapper.writeValueAsString(envelope);
        try {
            kafkaTemplate.send(topic, key, json).get(5, TimeUnit.SECONDS);
        } catch (Exception ex) {
            throw new IllegalStateException("Erro ao publicar política de experimento no Kafka: " + ex.getMessage(), ex);
        }
    }
}
