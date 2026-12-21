package com.plataformadecisao.kieruntime.heartbeat.domain.model;

import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieRuntimeIdentity;
import java.time.Instant;
import java.util.Objects;

/**
 * Evento de presença (heartbeat) emitido periodicamente e após hot-reload pelo {@code kie-engine-runtime} (RN-016).
 */
public record KieRuntimeHeartbeat(
    String engineType,
    EngineKey engineKey,
    String instanceId,
    Integer activeVersion,
    Instant startedAt,
    Instant timestamp,
    String hostAddress,
    Double compilationTimeMs
) {

    public static final int MAX_INSTANCE_ID_LENGTH = 120;

    public KieRuntimeHeartbeat {
        if (engineType == null || engineType.isBlank()) {
            engineType = KieRuntimeIdentity.ENGINE_TYPE;
        }
        Objects.requireNonNull(engineKey, "engineKey é obrigatório.");
        if (instanceId == null || instanceId.isBlank()) {
            throw new IllegalArgumentException("instanceId é obrigatório.");
        }
        instanceId = instanceId.trim();
        if (instanceId.length() > MAX_INSTANCE_ID_LENGTH) {
            throw new IllegalArgumentException(
                "instanceId excede o limite de %d caracteres.".formatted(MAX_INSTANCE_ID_LENGTH)
            );
        }
        if (activeVersion != null && activeVersion < 1) {
            throw new IllegalArgumentException("activeVersion deve ser >= 1 quando informada.");
        }
        Objects.requireNonNull(startedAt, "startedAt é obrigatório.");
        Objects.requireNonNull(timestamp, "timestamp é obrigatório.");
        hostAddress = (hostAddress == null || hostAddress.isBlank()) ? null : hostAddress.trim();
        if (compilationTimeMs != null && compilationTimeMs < 0.0) {
            throw new IllegalArgumentException("compilationTimeMs não pode ser negativo.");
        }
    }

    public String partitionKey() {
        return engineType + ":" + engineKey.value() + ":" + instanceId;
    }
}
