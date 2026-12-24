package com.plataformadecisao.runtime.heartbeat.adapter.out.messaging;

import com.plataformadecisao.runtime.heartbeat.domain.model.RuntimeHeartbeat;
import com.plataformadecisao.runtime.heartbeat.domain.port.out.HeartbeatPublisherPort;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Publicador Kafka de heartbeats de presença no tópico {@code plataforma-decisao.runtime.heartbeat.v1}.
 */
@Component
public class KafkaHeartbeatPublisherAdapter implements HeartbeatPublisherPort {

    static final String EVENT_TYPE = "plataforma-decisao.runtime.heartbeat";
    static final String EVENT_VERSION = "1.0";
    static final String SOURCE = "engine-runtime";

    private final ObjectProvider<KafkaOperations<String, String>> kafkaOperationsProvider;
    private final String heartbeatTopic;
    private final long sendTimeoutMs;
    private final JsonMapper jsonMapper;

    public KafkaHeartbeatPublisherAdapter(
        ObjectProvider<KafkaOperations<String, String>> kafkaOperationsProvider,
        @Value("${app.kafka.topics.runtime-heartbeat:plataforma-decisao.runtime.heartbeat.v1}") String heartbeatTopic,
        @Value("${app.heartbeat.send-timeout-ms:2000}") long sendTimeoutMs
    ) {
        this.kafkaOperationsProvider = kafkaOperationsProvider;
        this.heartbeatTopic = heartbeatTopic;
        this.sendTimeoutMs = Math.max(100L, sendTimeoutMs);
        this.jsonMapper = JsonMapper.builder().build();
    }

    @Override
    public void publish(RuntimeHeartbeat heartbeat) {
        KafkaOperations<String, String> kafkaOperations = kafkaOperationsProvider.getIfAvailable();
        if (kafkaOperations == null) {
            throw new IllegalStateException("KafkaOperations indisponível para envio de heartbeat.");
        }
        String correlationId = heartbeat.instanceId() + "-hb-" + UUID.randomUUID().toString().substring(0, 8);
        String json = toEnvelopeJson(heartbeat, UUID.randomUUID().toString(), correlationId);
        ProducerRecord<String, String> record = new ProducerRecord<>(
            heartbeatTopic,
            heartbeat.partitionKey(),
            json
        );
        record.headers()
            .add("eventType", EVENT_TYPE.getBytes(StandardCharsets.UTF_8))
            .add("correlationId", correlationId.getBytes(StandardCharsets.UTF_8))
            .add("engineKey", heartbeat.engineKey().value().getBytes(StandardCharsets.UTF_8))
            .add("engineType", "NATIVE".getBytes(StandardCharsets.UTF_8))
            .add("contentType", "application/json".getBytes(StandardCharsets.UTF_8));

        try {
            kafkaOperations.send(record).get(sendTimeoutMs, TimeUnit.MILLISECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Envio de heartbeat interrompido no Kafka.", ex);
        } catch (ExecutionException | TimeoutException ex) {
            throw new IllegalStateException("Falha ao enviar heartbeat ao tópico " + heartbeatTopic + ".", ex);
        }
    }

    public String toEnvelopeJson(RuntimeHeartbeat heartbeat, String eventId, String correlationId) {
        HeartbeatEnvelope envelope = new HeartbeatEnvelope(
            eventId,
            EVENT_TYPE,
            EVENT_VERSION,
            heartbeat.timestamp(),
            SOURCE,
            correlationId,
            heartbeat.instanceId(),
            new HeartbeatPayload(
                "NATIVE",
                heartbeat.engineKey().value(),
                heartbeat.instanceId(),
                heartbeat.activeVersion(),
                heartbeat.startedAt(),
                heartbeat.timestamp(),
                heartbeat.hostAddress(),
                heartbeat.executionsLastMinute(),
                heartbeat.lifecycleState(),
                heartbeat.nodeName(),
                heartbeat.podNamespace()
            )
        );
        return jsonMapper.writeValueAsString(envelope);
    }

    record HeartbeatEnvelope(
        String eventId,
        String eventType,
        String eventVersion,
        Instant occurredAt,
        String source,
        String correlationId,
        String aggregateId,
        HeartbeatPayload payload
    ) {
    }

    record HeartbeatPayload(
        String engineType,
        String engineKey,
        String instanceId,
        Integer activeVersion,
        Instant startedAt,
        Instant timestamp,
        String hostAddress,
        long executionsLastMinute,
        String lifecycleState,
        String nodeName,
        String podNamespace
    ) {
    }
}
