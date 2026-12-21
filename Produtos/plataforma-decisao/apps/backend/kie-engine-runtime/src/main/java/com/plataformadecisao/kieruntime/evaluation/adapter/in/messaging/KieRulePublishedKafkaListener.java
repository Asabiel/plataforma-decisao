package com.plataformadecisao.kieruntime.evaluation.adapter.in.messaging;

import com.plataformadecisao.kieruntime.evaluation.domain.model.KieDmnSnapshotCandidate;
import com.plataformadecisao.kieruntime.evaluation.domain.port.in.ApplyKieSnapshotUseCase;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Consumidor Kafka fan-out para hot-reload de snapshots DMN pré-compilados em memória (RN-007, RN-015).
 */
@Component
public class KieRulePublishedKafkaListener {

    private final ApplyKieSnapshotUseCase applySnapshotUseCase;
    private final KieRulePublishedJsonMapper jsonMapper;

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
        KieDmnSnapshotCandidate candidate = jsonMapper.fromKafkaEnvelopeJson(record.value());
        applySnapshotUseCase.apply(candidate);
    }
}
