package com.plataformadecisao.controlplane.topology.domain.port.in;

import java.time.Instant;

/**
 * Caso de uso para ingestão idempotente de heartbeats emitidos pelas instâncias isoladas.
 */
public interface RecordHeartbeatUseCase {

    boolean record(RecordHeartbeatCommand command);

    record RecordHeartbeatCommand(
        String engineKey,
        String instanceId,
        Integer activeVersion,
        Instant startedAt,
        Instant timestamp,
        String hostAddress
    ) {
    }
}
