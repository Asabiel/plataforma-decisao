package com.plataformadecisao.runtime.async.adapter.out.messaging;

import com.plataformadecisao.runtime.async.domain.port.AsyncResultPublisherPort;
import com.plataformadecisao.runtime.evaluation.domain.model.RuntimeEvaluationOutcome;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Component
public class KafkaAsyncResultPublisherAdapter implements AsyncResultPublisherPort {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final JsonMapper jsonMapper;

    public KafkaAsyncResultPublisherAdapter(KafkaTemplate<String, String> kafkaTemplate, JsonMapper jsonMapper) {
        this.kafkaTemplate = kafkaTemplate;
        this.jsonMapper = jsonMapper;
    }

    @Override
    public void publishCompleted(
            String topic,
            String partitionKey,
            String requestId,
            String correlationId,
            RuntimeEvaluationOutcome outcome
    ) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("requestId", requestId);
        payload.put("decisionId", outcome.decisionId());
        payload.put("engineType", "NATIVE");
        payload.put("engineKey", outcome.engineKey().value());
        payload.put("ruleVersion", outcome.ruleVersion());
        payload.put("variant", outcome.variant());
        payload.put("matched", outcome.matched());
        payload.put("outputs", outcome.output());
        payload.put("evaluationTimeMs", outcome.evaluationTimeMs());
        payload.put("enrichmentWarnings", outcome.enrichmentWarnings());

        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("eventId", UUID.randomUUID().toString());
        envelope.put("eventType", "plataforma-decisao.decisions.evaluate.completed");
        envelope.put("eventVersion", "1.0");
        envelope.put("occurredAt", Instant.now().toString());
        envelope.put("source", "engine-runtime");
        envelope.put("correlationId", correlationId);
        envelope.put("aggregateId", requestId);
        envelope.put("payload", payload);

        kafkaTemplate.send(topic, partitionKey, jsonMapper.writeValueAsString(envelope));
    }
}
