package com.plataformadecisao.kieruntime.enrichment.adapter.in.messaging;

import com.plataformadecisao.core.enrichment.ConnectorDefinition;
import com.plataformadecisao.kieruntime.enrichment.application.service.KieEnrichmentService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
public class KieConnectorUpdatedKafkaListener {

    private static final Logger log = LoggerFactory.getLogger(KieConnectorUpdatedKafkaListener.class);
    private final KieEnrichmentService enrichmentService;
    private final JsonMapper jsonMapper;

    public KieConnectorUpdatedKafkaListener(KieEnrichmentService enrichmentService, JsonMapper jsonMapper) {
        this.enrichmentService = enrichmentService;
        this.jsonMapper = jsonMapper;
    }

    @KafkaListener(
            topics = "${app.kafka.topics.connectors-updated:plataforma-decisao.connectors.updated.v1}",
            groupId = "${app.kafka.consumer.group-prefix:plataforma-decisao.kie-engine-runtime}.connectors.${app.runtime.engine-key:local}.${app.runtime.instance-id:local}",
            autoStartup = "${app.enrichment.consumer.auto-startup:false}"
    )
    public void onMessage(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            return;
        }
        JsonNode root = jsonMapper.readTree(rawJson);
        if (root.has("deleted") && root.get("deleted").asBoolean()) {
            String key = root.has("aggregateId") ? root.get("aggregateId").asString() : null;
            if (key != null && !key.isBlank()) {
                enrichmentService.removeDefinition(key);
                log.info("Conector KIE removido do cache: {}", key);
            }
            return;
        }
        JsonNode payload = root.has("payload") ? root.get("payload") : root;
        ConnectorDefinition def = jsonMapper.treeToValue(payload, ConnectorDefinition.class);
        enrichmentService.upsertDefinition(def);
        log.info("Conector KIE atualizado no cache: {} v{}", def.connectorKey(), def.configVersion());
    }
}
