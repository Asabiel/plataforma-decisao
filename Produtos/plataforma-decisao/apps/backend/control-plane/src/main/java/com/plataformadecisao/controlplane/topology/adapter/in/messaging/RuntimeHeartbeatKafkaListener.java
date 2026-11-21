package com.plataformadecisao.controlplane.topology.adapter.in.messaging;

import com.plataformadecisao.controlplane.topology.domain.port.in.RecordHeartbeatUseCase;
import com.plataformadecisao.controlplane.topology.domain.port.in.RecordHeartbeatUseCase.RecordHeartbeatCommand;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Consumidor Kafka responsável por registrar os heartbeats das instâncias em {@code runtime_instances} (CA-02).
 */
@Component
public class RuntimeHeartbeatKafkaListener {

    private final HeartbeatJsonMapper heartbeatJsonMapper;
    private final RecordHeartbeatUseCase recordHeartbeatUseCase;

    public RuntimeHeartbeatKafkaListener(
        HeartbeatJsonMapper heartbeatJsonMapper,
        RecordHeartbeatUseCase recordHeartbeatUseCase
    ) {
        this.heartbeatJsonMapper = heartbeatJsonMapper;
        this.recordHeartbeatUseCase = recordHeartbeatUseCase;
    }

    @KafkaListener(
        topics = "${app.kafka.topics.runtime-heartbeat:plataforma-decisao.runtime.heartbeat.v1}",
        groupId = "${app.topology.consumer.group-id:plataforma-decisao.control-plane.topology}",
        autoStartup = "${app.topology.consumer.auto-startup:true}"
    )
    public void onHeartbeat(ConsumerRecord<String, String> record) {
        RecordHeartbeatCommand command = heartbeatJsonMapper.fromEnvelopeJson(record.value());
        recordHeartbeatUseCase.record(command);
    }
}
