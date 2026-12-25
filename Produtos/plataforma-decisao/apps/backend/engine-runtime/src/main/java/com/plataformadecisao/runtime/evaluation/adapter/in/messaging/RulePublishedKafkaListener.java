package com.plataformadecisao.runtime.evaluation.adapter.in.messaging;

import com.plataformadecisao.runtime.evaluation.adapter.support.SnapshotJsonMapper;
import com.plataformadecisao.runtime.evaluation.domain.model.IncomingRuleSnapshot;
import com.plataformadecisao.runtime.evaluation.domain.port.in.ApplyPublishedSnapshotUseCase;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Consumidor Kafka fan-out para hot-reload de regras em memória sem reinício de container (RN-007).
 */
@Component
public class RulePublishedKafkaListener {

    private final ApplyPublishedSnapshotUseCase applySnapshotUseCase;
    private final SnapshotJsonMapper snapshotJsonMapper;

    @Value("${app.runtime.tenant-id:default}")
    private String configuredTenantId = "default";

    public RulePublishedKafkaListener(
        ApplyPublishedSnapshotUseCase applySnapshotUseCase,
        SnapshotJsonMapper snapshotJsonMapper
    ) {
        this.applySnapshotUseCase = applySnapshotUseCase;
        this.snapshotJsonMapper = snapshotJsonMapper;
    }

    @KafkaListener(
        topics = "${app.kafka.topics.rules-published:plataforma-decisao.rules.published.v1}",
        groupId = "#{@runtimeKafkaGroupId}",
        autoStartup = "${app.kafka.consumer.auto-startup:true}"
    )
    public void onRulePublished(ConsumerRecord<String, String> record) {
        if (!matchesConfiguredTenant(record.value(), configuredTenantId)) {
            return;
        }
        IncomingRuleSnapshot snapshot = snapshotJsonMapper.fromKafkaEnvelopeJson(record.value());
        applySnapshotUseCase.apply(snapshot);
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
