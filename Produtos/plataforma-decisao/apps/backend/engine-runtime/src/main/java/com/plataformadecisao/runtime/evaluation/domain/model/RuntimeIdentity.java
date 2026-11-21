package com.plataformadecisao.runtime.evaluation.domain.model;

import com.plataformadecisao.core.engine.EngineKey;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Identidade imutável da instância isolada de runtime ({@code ENGINE_KEY} + {@code INSTANCE_ID}).
 */
public record RuntimeIdentity(
    EngineKey configuredEngineKey,
    String instanceId,
    Instant startedAt
) {

    public static final int MAX_INSTANCE_ID_LENGTH = 120;

    public RuntimeIdentity {
        Objects.requireNonNull(configuredEngineKey, "O ENGINE_KEY da instância é obrigatório.");
        if (instanceId == null || instanceId.isBlank()) {
            throw new IllegalArgumentException("O INSTANCE_ID da instância não pode ser vazio.");
        }
        instanceId = instanceId.trim();
        if (instanceId.length() > MAX_INSTANCE_ID_LENGTH) {
            throw new IllegalArgumentException(
                "O INSTANCE_ID deve ter no máximo %d caracteres.".formatted(MAX_INSTANCE_ID_LENGTH)
            );
        }
        Objects.requireNonNull(startedAt, "O instante startedAt da instância é obrigatório.");
    }

    public static RuntimeIdentity create(String rawEngineKey, String rawInstanceId, Instant startedAt) {
        EngineKey engineKey = new EngineKey(rawEngineKey);
        String resolvedInstanceId = (rawInstanceId == null || rawInstanceId.isBlank())
            ? engineKey.value() + "-" + UUID.randomUUID().toString().substring(0, 8)
            : rawInstanceId.trim();
        return new RuntimeIdentity(engineKey, resolvedInstanceId, startedAt);
    }
}
