package com.plataformadecisao.controlplane.topology.domain.model;

import com.plataformadecisao.core.engine.EngineKey;
import java.time.Instant;
import java.util.Objects;

/**
 * Registro persistido do último heartbeat válido recebido de uma instância de {@code engine-runtime}.
 */
public record RuntimeInstanceRecord(
    String id,
    EngineKey engineKey,
    String instanceId,
    Integer activeVersion,
    Instant startedAt,
    Instant lastHeartbeatAt,
    String hostAddress
) {

    public static final int MAX_INSTANCE_ID_LENGTH = 120;

    public RuntimeInstanceRecord {
        Objects.requireNonNull(engineKey, "O engineKey da instância é obrigatório.");
        if (instanceId == null || instanceId.isBlank()) {
            throw new IllegalArgumentException("O instanceId da instância é obrigatório.");
        }
        instanceId = instanceId.trim();
        if (instanceId.length() > MAX_INSTANCE_ID_LENGTH) {
            throw new IllegalArgumentException(
                "O instanceId deve ter no máximo %d caracteres.".formatted(MAX_INSTANCE_ID_LENGTH)
            );
        }
        if (activeVersion != null && activeVersion < 1) {
            throw new IllegalArgumentException("A activeVersion da instância deve ser >= 1 quando informada.");
        }
        Objects.requireNonNull(startedAt, "O instante startedAt é obrigatório.");
        Objects.requireNonNull(lastHeartbeatAt, "O instante lastHeartbeatAt é obrigatório.");
        hostAddress = (hostAddress == null || hostAddress.isBlank()) ? null : hostAddress.trim();
        id = (id == null || id.isBlank()) ? compositeId(engineKey, instanceId) : id.trim();
    }

    public static String compositeId(EngineKey engineKey, String instanceId) {
        return engineKey.value() + ":" + instanceId.trim();
    }

    public static RuntimeInstanceRecord fromHeartbeat(
        EngineKey engineKey,
        String instanceId,
        Integer activeVersion,
        Instant startedAt,
        Instant lastHeartbeatAt,
        String hostAddress
    ) {
        return new RuntimeInstanceRecord(
            compositeId(engineKey, instanceId),
            engineKey,
            instanceId,
            activeVersion,
            startedAt,
            lastHeartbeatAt,
            hostAddress
        );
    }
}
