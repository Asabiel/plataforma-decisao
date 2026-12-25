package com.plataformadecisao.controlplane.mlregistry.adapter.out.messaging;

import com.plataformadecisao.controlplane.mlregistry.domain.model.MlModelOutboxEvent;
import com.plataformadecisao.controlplane.mlregistry.domain.port.out.MlRegistryPorts.MlModelEventPublisherPort;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
public class KafkaMlModelEventPublisherAdapter implements MlModelEventPublisherPort {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final JsonMapper jsonMapper;
    private final String topic;

    public KafkaMlModelEventPublisherAdapter(
        KafkaTemplate<String, String> kafkaTemplate,
        JsonMapper jsonMapper,
        @Value("${app.kafka.topics.ml-models-published:plataforma-decisao.ml.models.published.v1}") String topic
    ) {
        this.kafkaTemplate = kafkaTemplate;
        this.jsonMapper = jsonMapper;
        this.topic = topic;
    }

    @Override
    public void publish(MlModelOutboxEvent event) {
        String payload = jsonMapper.writeValueAsString(Map.of(
            "tenantId", event.tenantId(),
            "modelKey", event.modelKey(),
            "versionNumber", event.versionNumber(),
            "format", event.format().name(),
            "checksumSha256", event.checksumSha256(),
            "sizeBytes", event.sizeBytes(),
            "artifactPath", "/api/v1/ml-models/" + event.modelKey() + "/versions/" + event.versionNumber() + "/artifact"
        ));
        kafkaTemplate.send(topic, event.tenantId() + ":" + event.modelKey(), payload);
    }
}
