package com.plataformadecisao.controlplane.kiedmn.adapter.out.messaging;

import com.plataformadecisao.controlplane.kiedmn.domain.model.EngineType;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnSnapshot;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnPublishedEventPublisherPort;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Produtor Kafka 4.x com confirmação síncrona do broker, partition key {@code engineKey} (RN-007)
 * e headers UTF-8 dedicados ao tópico de snapshots DMN publicados.
 */
@Component
public class KafkaKieDmnPublishedEventPublisherAdapter implements KieDmnPublishedEventPublisherPort {

    static final String HEADER_EVENT_ID = "eventId";
    static final String HEADER_EVENT_TYPE = "eventType";
    static final String HEADER_CORRELATION_ID = "correlationId";
    static final String HEADER_ENGINE_KEY = "engineKey";
    static final String HEADER_ENGINE_TYPE = "engineType";
    static final String HEADER_CONTENT_TYPE = "contentType";
    static final String CONTENT_TYPE_JSON = "application/json";

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final JsonMapper jsonMapper;
    private final String topicName;
    private final long sendTimeoutSeconds;

    public KafkaKieDmnPublishedEventPublisherAdapter(
        KafkaTemplate<String, String> kafkaTemplate,
        JsonMapper jsonMapper,
        @Value("${app.kafka.topics.kie-rules-published:plataforma-decisao.kie.rules.published.v1}") String topicName,
        @Value("${app.kafka.send-timeout-seconds:5}") long sendTimeoutSeconds
    ) {
        this.kafkaTemplate = kafkaTemplate;
        this.jsonMapper = jsonMapper;
        this.topicName = topicName;
        this.sendTimeoutSeconds = sendTimeoutSeconds;
    }

    @Override
    public void publish(KieDmnSnapshot snapshot, String correlationId) {
        String effectiveCorrelationId = (correlationId == null || correlationId.isBlank())
            ? snapshot.publicationDispatch().eventId()
            : correlationId.trim();

        KieDmnPublishedEventEnvelope envelope = KieDmnPublishedEventEnvelope.from(snapshot, effectiveCorrelationId);
        String payloadJson = jsonMapper.writeValueAsString(envelope);

        ProducerRecord<String, String> record = new ProducerRecord<>(
            topicName,
            snapshot.engineKey().value(),
            payloadJson
        );
        addUtf8Header(record, HEADER_EVENT_ID, envelope.eventId());
        addUtf8Header(record, HEADER_EVENT_TYPE, KieDmnPublishedEventEnvelope.EVENT_TYPE);
        addUtf8Header(record, HEADER_CORRELATION_ID, effectiveCorrelationId);
        addUtf8Header(record, HEADER_ENGINE_KEY, snapshot.engineKey().value());
        addUtf8Header(record, HEADER_ENGINE_TYPE, EngineType.APACHE_KIE_DMN.name());
        addUtf8Header(record, HEADER_CONTENT_TYPE, CONTENT_TYPE_JSON);

        try {
            kafkaTemplate.send(record).get(sendTimeoutSeconds, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(
                "Thread interrompida ao aguardar confirmação Kafka DMN para engineKey='%s'."
                    .formatted(snapshot.engineKey().value()),
                ex
            );
        } catch (ExecutionException | TimeoutException ex) {
            throw new IllegalStateException(
                "Falha ao publicar evento DMN no Kafka para engineKey='%s' versão %d: %s"
                    .formatted(snapshot.engineKey().value(), snapshot.versionNumber(), ex.getMessage()),
                ex
            );
        }
    }

    private static void addUtf8Header(ProducerRecord<String, String> record, String key, String value) {
        record.headers().add(key, value.getBytes(StandardCharsets.UTF_8));
    }
}
