package com.plataformadecisao.controlplane.analytics.adapter.in.messaging;

import com.plataformadecisao.controlplane.analytics.application.service.AnalyticsIngestionService;
import com.plataformadecisao.core.audit.DecisionAuditRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Consumidor independente em {@code decisions.audit.v1} para rollups analíticos (US-026, RN-027).
 */
@Component
public class DecisionAnalyticsKafkaListener {

    private static final Logger log = LoggerFactory.getLogger(DecisionAnalyticsKafkaListener.class);

    private final AnalyticsIngestionService ingestionService;
    private final JsonMapper jsonMapper;

    public DecisionAnalyticsKafkaListener(AnalyticsIngestionService ingestionService, JsonMapper jsonMapper) {
        this.ingestionService = ingestionService;
        this.jsonMapper = jsonMapper;
    }

    @KafkaListener(
            topics = "${app.kafka.topics.decisions-audit:plataforma-decisao.decisions.audit.v1}",
            groupId = "${app.analytics.consumer.group-id:plataforma-decisao.control-plane.analytics}",
            autoStartup = "${app.analytics.consumer.auto-startup:true}"
    )
    public void onMessage(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            return;
        }
        JsonNode root = jsonMapper.readTree(rawJson);
        JsonNode payload = root.has("payload") ? root.get("payload") : root;
        String correlationId = root.has("correlationId") && !root.get("correlationId").isNull()
                ? root.get("correlationId").asString()
                : textOrNull(payload, "correlationId");

        Map<String, Object> inputMasked = payload.has("inputMasked") && !payload.get("inputMasked").isNull()
                ? jsonMapper.convertValue(payload.get("inputMasked"), new TypeReference<Map<String, Object>>() {})
                : Map.of();
        Map<String, Object> outputMasked = payload.has("outputMasked") && !payload.get("outputMasked").isNull()
                ? jsonMapper.convertValue(payload.get("outputMasked"), new TypeReference<Map<String, Object>>() {})
                : Map.of();
        List<Map<String, Object>> trace = payload.has("trace") && payload.get("trace").isArray()
                ? jsonMapper.convertValue(payload.get("trace"), new TypeReference<List<Map<String, Object>>>() {})
                : List.of();
        Instant evaluatedAt = payload.has("evaluatedAt") && !payload.get("evaluatedAt").isNull()
                ? Instant.parse(payload.get("evaluatedAt").asString())
                : Instant.now();

        DecisionAuditRecord record = new DecisionAuditRecord(
                textOrNull(payload, "decisionId"),
                correlationId,
                textOrNull(payload, "engineType"),
                textOrNull(payload, "engineKey"),
                payload.has("ruleVersion") ? payload.get("ruleVersion").asInt() : 1,
                textOrNull(payload, "variant"),
                textOrNull(payload, "instanceId"),
                payload.has("matched") && payload.get("matched").asBoolean(),
                textOrNull(payload, "appliedRuleId"),
                payload.has("hasErrors") && payload.get("hasErrors").asBoolean(),
                payload.has("evaluationTimeMs") ? payload.get("evaluationTimeMs").asDouble() : 0.0,
                inputMasked,
                outputMasked,
                trace,
                evaluatedAt
        );
        boolean applied = ingestionService.ingest(record);
        log.debug("Rollup analítico processado: decisionId={}, applied={}", record.decisionId(), applied);
    }

    private static String textOrNull(JsonNode node, String field) {
        if (node == null || !node.has(field) || node.get(field).isNull()) {
            return null;
        }
        return node.get(field).asString();
    }
}
