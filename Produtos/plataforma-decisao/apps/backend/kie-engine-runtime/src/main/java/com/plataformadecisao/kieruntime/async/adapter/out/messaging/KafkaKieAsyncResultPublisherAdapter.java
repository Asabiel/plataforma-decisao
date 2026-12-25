package com.plataformadecisao.kieruntime.async.adapter.out.messaging;

import com.plataformadecisao.kieruntime.async.domain.port.KieAsyncResultPublisherPort;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieEvaluationOutcome;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Component
public class KafkaKieAsyncResultPublisherAdapter implements KieAsyncResultPublisherPort {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final JsonMapper jsonMapper;

    public KafkaKieAsyncResultPublisherAdapter(KafkaTemplate<String, String> kafkaTemplate, JsonMapper jsonMapper) {
        this.kafkaTemplate = kafkaTemplate;
        this.jsonMapper = jsonMapper;
    }

    @Override
    public void publishCompleted(
            String topic,
            String partitionKey,
            String requestId,
            String correlationId,
            KieEvaluationOutcome outcome
    ) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("requestId", requestId);
        payload.put("decisionId", outcome.decisionId());
        payload.put("engineType", outcome.engineType());
        payload.put("engineKey", outcome.engineKey().value());
        payload.put("ruleVersion", outcome.ruleVersion());
        payload.put("variant", outcome.variant());
        payload.put("matched", !outcome.hasErrors());
        payload.put("outputs", outcome.outputs());
        payload.put("evaluationTimeMs", outcome.evaluationTimeMs());
        payload.put("enrichmentWarnings", outcome.enrichmentWarnings());

        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("eventId", UUID.randomUUID().toString());
        envelope.put("eventType", "plataforma-decisao.decisions.evaluate.completed");
        envelope.put("eventVersion", "1.0");
        envelope.put("occurredAt", Instant.now().toString());
        envelope.put("source", "kie-engine-runtime");
        envelope.put("correlationId", correlationId);
        envelope.put("aggregateId", requestId);
        envelope.put("payload", payload);

        kafkaTemplate.send(topic, partitionKey, jsonMapper.writeValueAsString(envelope));
    }
}
