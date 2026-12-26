package com.plataformadecisao.runtime.async.adapter.in.messaging;

import com.plataformadecisao.runtime.async.application.service.AsyncEvaluationService;
import com.plataformadecisao.runtime.async.domain.model.AsyncEvaluationCommand;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;

@Component
public class AsyncEvaluationKafkaListener {

    private static final Logger log = LoggerFactory.getLogger(AsyncEvaluationKafkaListener.class);
    private final AsyncEvaluationService asyncService;
    private final JsonMapper jsonMapper;

    public AsyncEvaluationKafkaListener(AsyncEvaluationService asyncService, JsonMapper jsonMapper) {
        this.asyncService = asyncService;
        this.jsonMapper = jsonMapper;
    }

    @KafkaListener(
            concurrency = "${app.async-evaluation.concurrency:${spring.kafka.listener.concurrency:1}}",
            topics = "${app.kafka.topics.decisions-input:plataforma-decisao.decisions.input.v1}",
            groupId = "${app.async-evaluation.group-id:plataforma-decisao.async-eval.NATIVE.${app.runtime.engine-key:local}}",
            autoStartup = "${app.async-evaluation.enabled:false}"
    )
    public void onMessage(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            throw new IllegalArgumentException("Mensagem Kafka de avaliação assíncrona vazia.");
        }
        JsonNode root = jsonMapper.readTree(rawJson);
        JsonNode payload = root.has("payload") ? root.get("payload") : root;
        Map<String, Object> input = payload.has("input") && payload.get("input").isObject()
                ? jsonMapper.convertValue(payload.get("input"), new TypeReference<Map<String, Object>>() {})
                : Map.of();
        AsyncEvaluationCommand cmd = new AsyncEvaluationCommand(
                textOrNull(root, "eventId"),
                textOrNull(root, "aggregateId"),
                textOrNull(root, "correlationId"),
                textOrNull(payload, "engineType"),
                textOrNull(payload, "engineKey"),
                textOrNull(payload, "routingKey"),
                textOrNull(payload, "replyTopic"),
                input
        );
        boolean processed = asyncService.process(cmd);
        log.debug("Avaliação assíncrona Kafka: eventId={}, processed={}", cmd.eventId(), processed);
    }

    private static String textOrNull(JsonNode node, String field) {
        if (node == null || !node.has(field) || node.get(field).isNull()) {
            return null;
        }
        return node.get(field).asString();
    }
}
