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
    Double compilationTimeMs,
    long executionsLastMinute,
    String lifecycleState,
    String nodeName,
    String podNamespace,
    String tenantId
) {

    public static final int MAX_INSTANCE_ID_LENGTH = 120;
    public static final String LIFECYCLE_RUNNING = "RUNNING";
    public static final String LIFECYCLE_SHUTDOWN = "SHUTDOWN";

    public KieRuntimeHeartbeat(
        String engineType,
        EngineKey engineKey,
        String instanceId,
        Integer activeVersion,
        Instant startedAt,
        Instant timestamp,
        String hostAddress,
        Double compilationTimeMs
    ) {
        this(
            engineType, engineKey, instanceId, activeVersion, startedAt, timestamp,
            hostAddress, compilationTimeMs, 0L, LIFECYCLE_RUNNING, null, null, "default"
        );
    }

    public KieRuntimeHeartbeat(
        String engineType,
        EngineKey engineKey,
        String instanceId,
        Integer activeVersion,
        Instant startedAt,
        Instant timestamp,
        String hostAddress,
        Double compilationTimeMs,
        long executionsLastMinute,
        String lifecycleState,
        String nodeName,
        String podNamespace
    ) {
        this(
            engineType, engineKey, instanceId, activeVersion, startedAt, timestamp,
            hostAddress, compilationTimeMs, executionsLastMinute, lifecycleState, nodeName, podNamespace, "default"
        );
    }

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
        if (executionsLastMinute < 0L) {
            throw new IllegalArgumentException("executionsLastMinute não pode ser negativo.");
        }
        lifecycleState = (lifecycleState == null || lifecycleState.isBlank()) ? LIFECYCLE_RUNNING : lifecycleState.trim().toUpperCase();
        if (!LIFECYCLE_RUNNING.equals(lifecycleState) && !LIFECYCLE_SHUTDOWN.equals(lifecycleState)) {
            throw new IllegalArgumentException("lifecycleState inválido: " + lifecycleState);
        }
        nodeName = (nodeName == null || nodeName.isBlank()) ? null : nodeName.trim();
        podNamespace = (podNamespace == null || podNamespace.isBlank()) ? null : podNamespace.trim();
        tenantId = (tenantId == null || tenantId.isBlank()) ? "default" : tenantId.trim();
    }

    public String partitionKey() {
        return engineType + ":" + engineKey.value() + ":" + instanceId;
    }
}
