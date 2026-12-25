package com.plataformadecisao.controlplane.experiment.adapter.in.messaging;

import com.plataformadecisao.controlplane.experiment.domain.model.ShadowComparison;
import com.plataformadecisao.controlplane.experiment.domain.port.out.ExperimentRepositoryPort;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
public class ShadowComparisonKafkaListener {

    private static final Logger log = LoggerFactory.getLogger(ShadowComparisonKafkaListener.class);

    private final ExperimentRepositoryPort repository;
    private final JsonMapper jsonMapper;

    public ShadowComparisonKafkaListener(ExperimentRepositoryPort repository, JsonMapper jsonMapper) {
        this.repository = repository;
        this.jsonMapper = jsonMapper;
    }

    @KafkaListener(
        topics = "${app.kafka.topics.experiments-shadow:plataforma-decisao.experiments.shadow.v1}",
        groupId = "${app.experiment.shadow-consumer.group-id:plataforma-decisao.control-plane.shadow}",
        autoStartup = "${app.experiment.shadow-consumer.auto-startup:true}"
    )
    public void onMessage(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            return;
        }
        JsonNode root = jsonMapper.readTree(rawJson);
        JsonNode p = root.has("payload") ? root.get("payload") : root;
        Map<String, Object> champSum = p.has("championSummary") && !p.get("championSummary").isNull()
            ? jsonMapper.convertValue(p.get("championSummary"), new TypeReference<Map<String, Object>>() {}) : Map.of();
        Map<String, Object> challSum = p.has("challengerSummary") && !p.get("challengerSummary").isNull()
            ? jsonMapper.convertValue(p.get("challengerSummary"), new TypeReference<Map<String, Object>>() {}) : Map.of();
        List<String> diffFields = p.has("diffFields") && p.get("diffFields").isArray()
            ? jsonMapper.convertValue(p.get("diffFields"), new TypeReference<List<String>>() {}) : List.of();
        Instant occurredAt = p.has("occurredAt") && !p.get("occurredAt").isNull()
            ? Instant.parse(p.get("occurredAt").asString()) : Instant.now();

        ShadowComparison comp = new ShadowComparison(
            p.get("comparisonId").asString(),
            p.get("experimentId").asString(),
            p.get("engineType").asString(),
            p.get("engineKey").asString(),
            p.has("decisionId") && !p.get("decisionId").isNull() ? p.get("decisionId").asString() : null,
            p.get("championVersion").asInt(),
            p.get("challengerVersion").asInt(),
            p.has("divergent") && p.get("divergent").asBoolean(),
            champSum,
            challSum,
            diffFields,
            p.has("championTimeMs") ? p.get("championTimeMs").asDouble() : 0.0,
            p.has("challengerTimeMs") ? p.get("challengerTimeMs").asDouble() : 0.0,
            occurredAt
        );
        boolean inserted = repository.saveComparisonIfAbsent(comp);
        log.debug("Comparação shadow processada: id={}, inserted={}", comp.id(), inserted);
    }
}
