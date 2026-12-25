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
    String hostAddress,
    long executionsLastMinute,
    String lifecycleState,
    String nodeName,
    String podNamespace,
    String tenantId
) {

    public static final int MAX_INSTANCE_ID_LENGTH = 120;
    public static final String LIFECYCLE_RUNNING = "RUNNING";
    public static final String LIFECYCLE_SHUTDOWN = "SHUTDOWN";

    public RuntimeHeartbeat(
        EngineKey engineKey,
        String instanceId,
        Integer activeVersion,
        Instant startedAt,
        Instant timestamp,
        String hostAddress
    ) {
        this(engineKey, instanceId, activeVersion, startedAt, timestamp, hostAddress, 0L, LIFECYCLE_RUNNING, null, null, "default");
    }

    public RuntimeHeartbeat(
        EngineKey engineKey,
        String instanceId,
        Integer activeVersion,
        Instant startedAt,
        Instant timestamp,
        String hostAddress,
        long executionsLastMinute,
        String lifecycleState,
        String nodeName,
        String podNamespace
    ) {
        this(engineKey, instanceId, activeVersion, startedAt, timestamp, hostAddress, executionsLastMinute, lifecycleState, nodeName, podNamespace, "default");
    }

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
        return engineKey.value() + ":" + instanceId;
    }
}
