package com.plataformadecisao.runtime.enrichment.adapter.in.messaging;

import com.plataformadecisao.core.enrichment.ConnectorDefinition;
import com.plataformadecisao.runtime.enrichment.application.service.EnrichmentService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
public class ConnectorUpdatedKafkaListener {

    private static final Logger log = LoggerFactory.getLogger(ConnectorUpdatedKafkaListener.class);
    private final EnrichmentService enrichmentService;
    private final JsonMapper jsonMapper;

    public ConnectorUpdatedKafkaListener(EnrichmentService enrichmentService, JsonMapper jsonMapper) {
        this.enrichmentService = enrichmentService;
        this.jsonMapper = jsonMapper;
    }

    @KafkaListener(
            topics = "${app.kafka.topics.connectors-updated:plataforma-decisao.connectors.updated.v1}",
            groupId = "${app.kafka.consumer.group-prefix:plataforma-decisao.engine-runtime}.connectors.${app.runtime.engine-key:local}.${app.runtime.instance-id:local}",
            autoStartup = "${app.enrichment.consumer.auto-startup:false}"
    )
    public void onMessage(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            return;
        }
        JsonNode root = jsonMapper.readTree(rawJson);
        boolean deleted = root.has("deleted") && root.get("deleted").asBoolean();
        if (deleted) {
            String key = root.has("aggregateId") ? root.get("aggregateId").asString() : null;
            if (key != null && !key.isBlank()) {
                enrichmentService.removeDefinition(key);
                log.info("Conector removido do cache em memória: {}", key);
            }
            return;
        }
        JsonNode payload = root.has("payload") ? root.get("payload") : root;
        ConnectorDefinition def = jsonMapper.treeToValue(payload, ConnectorDefinition.class);
        enrichmentService.upsertDefinition(def);
        log.info("Conector atualizado no cache em memória: {} v{}", def.connectorKey(), def.configVersion());
    }
}
