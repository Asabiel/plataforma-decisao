package com.plataformadecisao.kieruntime.evaluation.domain.model;

import com.plataformadecisao.core.engine.EngineKey;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Identidade imutável da instância isolada do {@code kie-engine-runtime},
 * validando {@code ENGINE_KEY} no startup (RN-001 fail-fast).
 */
public record KieRuntimeIdentity(
    EngineKey configuredEngineKey,
    String instanceId,
    Instant startedAt
) {

    public static final String ENGINE_TYPE = "APACHE_KIE_DMN";
    public static final int MAX_INSTANCE_ID_LENGTH = 120;

    public KieRuntimeIdentity {
        Objects.requireNonNull(configuredEngineKey, "configuredEngineKey é obrigatório.");
        if (instanceId == null || instanceId.isBlank()) {
            throw new IllegalArgumentException("instanceId é obrigatório.");
        }
        String normalized = instanceId.trim();
        if (normalized.length() > MAX_INSTANCE_ID_LENGTH) {
            throw new IllegalArgumentException(
                "instanceId excede o limite máximo de %d caracteres.".formatted(MAX_INSTANCE_ID_LENGTH)
            );
        }
        instanceId = normalized;
        Objects.requireNonNull(startedAt, "startedAt é obrigatório.");
    }

    public static KieRuntimeIdentity create(String rawEngineKey, String rawInstanceId, Instant startedAt) {
        EngineKey engineKey = new EngineKey(rawEngineKey);
        String resolvedInstanceId = (rawInstanceId == null || rawInstanceId.isBlank())
            ? engineKey.value() + "-" + UUID.randomUUID().toString().substring(0, 8)
            : rawInstanceId.trim();
        return new KieRuntimeIdentity(engineKey, resolvedInstanceId, startedAt);
    }
}
