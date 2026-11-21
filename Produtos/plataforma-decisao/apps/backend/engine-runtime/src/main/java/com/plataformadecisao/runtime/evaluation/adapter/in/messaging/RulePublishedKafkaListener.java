package com.plataformadecisao.runtime.evaluation.adapter.in.messaging;

import com.plataformadecisao.runtime.evaluation.adapter.support.SnapshotJsonMapper;
import com.plataformadecisao.runtime.evaluation.domain.model.IncomingRuleSnapshot;
import com.plataformadecisao.runtime.evaluation.domain.port.in.ApplyPublishedSnapshotUseCase;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Consumidor Kafka fan-out para hot-reload de regras em memória sem reinício de container (RN-007).
 */
@Component
public class RulePublishedKafkaListener {

    private final ApplyPublishedSnapshotUseCase applySnapshotUseCase;
    private final SnapshotJsonMapper snapshotJsonMapper;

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
        IncomingRuleSnapshot snapshot = snapshotJsonMapper.fromKafkaEnvelopeJson(record.value());
        applySnapshotUseCase.apply(snapshot);
    }
}
