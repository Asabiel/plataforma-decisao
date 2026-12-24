package com.plataformadecisao.controlplane.topology.domain.model;

import com.plataformadecisao.core.engine.EngineKey;
import java.time.Instant;
import java.util.Objects;

/**
 * Registro persistido do último heartbeat válido recebido de uma instância isolada ({@code NATIVE} ou {@code APACHE_KIE_DMN}).
 */
public record RuntimeInstanceRecord(
    String id,
    TopologyEngineType engineType,
    EngineKey engineKey,
    String instanceId,
    Integer activeVersion,
    Instant startedAt,
    Instant lastHeartbeatAt,
    String hostAddress,
    long executionsLastMinute,
    String nodeName,
    String podNamespace
) {

    public static final int MAX_INSTANCE_ID_LENGTH = 120;

    public RuntimeInstanceRecord(
        String id,
        TopologyEngineType engineType,
        EngineKey engineKey,
        String instanceId,
        Integer activeVersion,
        Instant startedAt,
        Instant lastHeartbeatAt,
        String hostAddress
    ) {
        this(id, engineType, engineKey, instanceId, activeVersion, startedAt, lastHeartbeatAt, hostAddress, 0L, null, null);
    }

    public RuntimeInstanceRecord {
        engineType = engineType == null ? TopologyEngineType.NATIVE : engineType;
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
        if (executionsLastMinute < 0L) {
            executionsLastMinute = 0L;
        }
        nodeName = (nodeName == null || nodeName.isBlank()) ? null : nodeName.trim();
        podNamespace = (podNamespace == null || podNamespace.isBlank()) ? null : podNamespace.trim();
        id = (id == null || id.isBlank()) ? compositeId(engineType, engineKey, instanceId) : id.trim();
    }

    public static String compositeId(TopologyEngineType engineType, EngineKey engineKey, String instanceId) {
        TopologyEngineType effectiveType = engineType == null ? TopologyEngineType.NATIVE : engineType;
        return effectiveType.name() + ":" + engineKey.value() + ":" + instanceId.trim();
    }

    public static RuntimeInstanceRecord fromHeartbeat(
        TopologyEngineType engineType,
        EngineKey engineKey,
        String instanceId,
        Integer activeVersion,
        Instant startedAt,
        Instant lastHeartbeatAt,
        String hostAddress,
        long executionsLastMinute,
        String nodeName,
        String podNamespace
    ) {
        TopologyEngineType effectiveType = engineType == null ? TopologyEngineType.NATIVE : engineType;
        return new RuntimeInstanceRecord(
            compositeId(effectiveType, engineKey, instanceId),
            effectiveType,
            engineKey,
            instanceId,
            activeVersion,
            startedAt,
            lastHeartbeatAt,
            hostAddress,
            executionsLastMinute,
            nodeName,
            podNamespace
        );
    }

    public static RuntimeInstanceRecord fromHeartbeat(
        TopologyEngineType engineType,
        EngineKey engineKey,
        String instanceId,
        Integer activeVersion,
        Instant startedAt,
        Instant lastHeartbeatAt,
        String hostAddress
    ) {
        return fromHeartbeat(engineType, engineKey, instanceId, activeVersion, startedAt, lastHeartbeatAt, hostAddress, 0L, null, null);
    }

    public static RuntimeInstanceRecord fromHeartbeat(
        EngineKey engineKey,
        String instanceId,
        Integer activeVersion,
        Instant startedAt,
        Instant lastHeartbeatAt,
        String hostAddress
    ) {
        return fromHeartbeat(TopologyEngineType.NATIVE, engineKey, instanceId, activeVersion, startedAt, lastHeartbeatAt, hostAddress);
    }
}
