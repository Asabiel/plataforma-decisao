package com.plataformadecisao.controlplane.topology.application.service;

import com.plataformadecisao.controlplane.topology.domain.model.RuntimeInstanceRecord;
import com.plataformadecisao.controlplane.topology.domain.port.in.RecordHeartbeatUseCase;
import com.plataformadecisao.controlplane.topology.domain.port.out.RuntimeInstanceRepositoryPort;
import com.plataformadecisao.core.engine.EngineKey;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Orquestra a validação e persistência monotônica idempotente dos heartbeats recebidos (CA-02).
 */
public class HeartbeatIngestionService implements RecordHeartbeatUseCase {

    private static final Logger log = LoggerFactory.getLogger(HeartbeatIngestionService.class);

    private final RuntimeInstanceRepositoryPort repositoryPort;

    public HeartbeatIngestionService(RuntimeInstanceRepositoryPort repositoryPort) {
        this.repositoryPort = Objects.requireNonNull(repositoryPort);
    }

    @Override
    public boolean record(RecordHeartbeatCommand command) {
        Objects.requireNonNull(command, "RecordHeartbeatCommand não pode ser nulo.");
        EngineKey engineKey = new EngineKey(command.engineKey());
        RuntimeInstanceRecord record = RuntimeInstanceRecord.fromHeartbeat(
            engineKey,
            command.instanceId(),
            command.activeVersion(),
            command.startedAt(),
            command.timestamp(),
            command.hostAddress()
        );
        boolean applied = repositoryPort.upsertMonotonic(record);
        if (applied) {
            log.debug(
                "Heartbeat registrado: engineKey={}, instanceId={}, activeVersion={}, timestamp={}",
                record.engineKey().value(),
                record.instanceId(),
                record.activeVersion(),
                record.lastHeartbeatAt()
            );
        } else {
            log.debug(
                "Heartbeat atrasado/duplicado descartado monotonicamente: engineKey={}, instanceId={}, timestamp={}",
                record.engineKey().value(),
                record.instanceId(),
                record.lastHeartbeatAt()
            );
        }
        return applied;
    }
}
