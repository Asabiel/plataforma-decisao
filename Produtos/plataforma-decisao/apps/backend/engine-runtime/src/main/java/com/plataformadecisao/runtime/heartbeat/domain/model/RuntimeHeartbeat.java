package com.plataformadecisao.runtime.heartbeat.domain.model;

import com.plataformadecisao.core.engine.EngineKey;
import java.time.Instant;
import java.util.Objects;

/**
 * Evento de presença emitido periodicamente e após hot-reload pelo {@code engine-runtime} (RN-010).
 */
public record RuntimeHeartbeat(
    EngineKey engineKey,
    String instanceId,
    Integer activeVersion,
    Instant startedAt,
    Instant timestamp,
    String hostAddress
) {

    public static final int MAX_INSTANCE_ID_LENGTH = 120;

    public RuntimeHeartbeat {
        Objects.requireNonNull(engineKey, "O engineKey do heartbeat é obrigatório.");
        if (instanceId == null || instanceId.isBlank()) {
            throw new IllegalArgumentException("O instanceId do heartbeat não pode ser vazio.");
        }
        instanceId = instanceId.trim();
        if (instanceId.length() > MAX_INSTANCE_ID_LENGTH) {
            throw new IllegalArgumentException(
                "O instanceId do heartbeat deve ter no máximo %d caracteres.".formatted(MAX_INSTANCE_ID_LENGTH)
            );
        }
        if (activeVersion != null && activeVersion < 1) {
            throw new IllegalArgumentException("A activeVersion do heartbeat deve ser >= 1 quando informada.");
        }
        Objects.requireNonNull(startedAt, "O instante startedAt do heartbeat é obrigatório.");
        Objects.requireNonNull(timestamp, "O instante timestamp do heartbeat é obrigatório.");
        hostAddress = (hostAddress == null || hostAddress.isBlank()) ? null : hostAddress.trim();
    }

    public String partitionKey() {
        return engineKey.value() + ":" + instanceId;
    }
}
