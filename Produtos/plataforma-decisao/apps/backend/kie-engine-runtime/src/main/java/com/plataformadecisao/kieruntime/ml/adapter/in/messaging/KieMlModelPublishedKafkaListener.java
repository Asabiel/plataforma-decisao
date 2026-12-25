package com.plataformadecisao.kieruntime.ml.adapter.in.messaging;

import com.plataformadecisao.kieruntime.ml.application.service.KieMlModelExecutionService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
public class KieMlModelPublishedKafkaListener {

    private final KieMlModelExecutionService mlService;
    private final JsonMapper jsonMapper;
    private final String configuredTenantId;

    public KieMlModelPublishedKafkaListener(
        KieMlModelExecutionService mlService,
        JsonMapper jsonMapper,
        @Value("${app.runtime.tenant-id:default}") String configuredTenantId
    ) {
        this.mlService = mlService;
        this.jsonMapper = jsonMapper;
        this.configuredTenantId = (configuredTenantId == null || configuredTenantId.isBlank()) ? "default" : configuredTenantId.trim();
    }

    @KafkaListener(
        topics = "${app.kafka.topics.ml-models-published:plataforma-decisao.ml.models.published.v1}",
        groupId = "${spring.application.name}-${app.runtime.engine-key:default}-ml",
        autoStartup = "${app.ml.listener.auto-startup:false}"
    )
    public void onModelPublished(String payload) {
        try {
            JsonNode node = jsonMapper.readTree(payload);
            String tenantId = node.path("tenantId").asText("default");
            if (!configuredTenantId.equals(tenantId)) {
                return;
            }
            mlService.refreshFromControlPlane();
        } catch (Exception ignored) {
            // Falha transitória não derruba o runtime (RN-008)
        }
    }
}
