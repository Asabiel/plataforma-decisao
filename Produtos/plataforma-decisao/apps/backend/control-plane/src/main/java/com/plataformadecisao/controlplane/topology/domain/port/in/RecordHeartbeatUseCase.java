package com.plataformadecisao.controlplane.topology.domain.port.in;

import com.plataformadecisao.controlplane.topology.domain.model.TopologyEngineType;
import java.time.Instant;

/**
 * Caso de uso para ingestão idempotente de heartbeats emitidos pelas instâncias isoladas.
 */
public interface RecordHeartbeatUseCase {

    boolean record(RecordHeartbeatCommand command);

    record RecordHeartbeatCommand(
        TopologyEngineType engineType,
        String engineKey,
        String instanceId,
        Integer activeVersion,
        Instant startedAt,
        Instant timestamp,
        String hostAddress
    ) {

        public RecordHeartbeatCommand(
            String engineKey,
            String instanceId,
            Integer activeVersion,
            Instant startedAt,
            Instant timestamp,
            String hostAddress
        ) {
            this(TopologyEngineType.NATIVE, engineKey, instanceId, activeVersion, startedAt, timestamp, hostAddress);
        }
    }
}
