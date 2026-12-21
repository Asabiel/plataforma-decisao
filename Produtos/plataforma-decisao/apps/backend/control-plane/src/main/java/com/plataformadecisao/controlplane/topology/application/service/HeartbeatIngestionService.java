package com.plataformadecisao.controlplane.topology.application.service;

import com.plataformadecisao.controlplane.topology.domain.model.RuntimeInstanceRecord;
import com.plataformadecisao.controlplane.topology.domain.model.TopologyEngineType;
import com.plataformadecisao.controlplane.topology.domain.port.in.RecordHeartbeatUseCase;
import com.plataformadecisao.controlplane.topology.domain.port.out.RuntimeInstanceRepositoryPort;
import com.plataformadecisao.core.engine.EngineKey;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Orquestra a validação e persistência monotônica idempotente dos heartbeats recebidos (RN-016).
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
        TopologyEngineType engineType = command.engineType() == null
            ? TopologyEngineType.NATIVE
            : command.engineType();
        EngineKey engineKey = new EngineKey(command.engineKey());
        RuntimeInstanceRecord record = RuntimeInstanceRecord.fromHeartbeat(
            engineType,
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
                "Heartbeat registrado: engineType={}, engineKey={}, instanceId={}, activeVersion={}, timestamp={}",
                record.engineType(),
                record.engineKey().value(),
                record.instanceId(),
                record.activeVersion(),
                record.lastHeartbeatAt()
            );
        } else {
            log.debug(
                "Heartbeat atrasado/duplicado descartado monotonicamente: engineType={}, engineKey={}, instanceId={}, timestamp={}",
                record.engineType(),
                record.engineKey().value(),
                record.instanceId(),
                record.lastHeartbeatAt()
            );
        }
        return applied;
    }
}
