package com.plataformadecisao.kieruntime.evaluation.adapter.in.messaging;

import com.plataformadecisao.kieruntime.evaluation.domain.model.KieDmnSnapshotCandidate;
import com.plataformadecisao.kieruntime.evaluation.domain.port.in.ApplyKieSnapshotUseCase;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Consumidor Kafka fan-out para hot-reload de snapshots DMN pré-compilados em memória (RN-007, RN-015).
 */
@Component
public class KieRulePublishedKafkaListener {

    private final ApplyKieSnapshotUseCase applySnapshotUseCase;
    private final KieRulePublishedJsonMapper jsonMapper;

    @Value("${app.runtime.tenant-id:default}")
    private String configuredTenantId = "default";

    public KieRulePublishedKafkaListener(
        ApplyKieSnapshotUseCase applySnapshotUseCase,
        KieRulePublishedJsonMapper jsonMapper
    ) {
        this.applySnapshotUseCase = applySnapshotUseCase;
        this.jsonMapper = jsonMapper;
    }

    @KafkaListener(
        topics = "${app.kafka.topics.kie-rules-published:plataforma-decisao.kie.rules.published.v1}",
        groupId = "#{@kieRuntimeKafkaGroupId}",
        autoStartup = "${app.kafka.consumer.auto-startup:true}"
    )
    public void onKieRulePublished(ConsumerRecord<String, String> record) {
        if (!matchesConfiguredTenant(record.value(), configuredTenantId)) {
            return;
        }
        KieDmnSnapshotCandidate candidate = jsonMapper.fromKafkaEnvelopeJson(record.value());
        applySnapshotUseCase.apply(candidate);
    }

    static boolean matchesConfiguredTenant(String json, String expectedTenant) {
        if (json == null || expectedTenant == null || expectedTenant.isBlank()) {
            return true;
        }
        int idx = json.indexOf("\"tenantId\"");
        if (idx < 0) {
            return "default".equals(expectedTenant.trim());
        }
        int colon = json.indexOf(':', idx);
        int q1 = json.indexOf('"', colon + 1);
        int q2 = q1 < 0 ? -1 : json.indexOf('"', q1 + 1);
        if (q1 < 0 || q2 < 0) {
            return true;
        }
        String found = json.substring(q1 + 1, q2).trim();
        return found.isEmpty() ? "default".equals(expectedTenant.trim()) : expectedTenant.trim().equals(found);
    }
}
