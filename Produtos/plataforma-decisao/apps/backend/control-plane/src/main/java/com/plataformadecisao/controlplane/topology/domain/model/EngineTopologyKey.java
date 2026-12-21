package com.plataformadecisao.controlplane.topology.domain.model;

import java.util.Objects;

/**
 * Chave composta de agrupamento na topologia eliminando colisão entre motores homônimos {@code NATIVE} e
 * {@code APACHE_KIE_DMN} (RN-016).
 */
public record EngineTopologyKey(
    TopologyEngineType engineType,
    String engineKey
) implements Comparable<EngineTopologyKey> {

    public EngineTopologyKey {
        Objects.requireNonNull(engineType, "engineType é obrigatório.");
        if (engineKey == null || engineKey.isBlank()) {
            throw new IllegalArgumentException("engineKey é obrigatório.");
        }
        engineKey = engineKey.trim();
    }

    @Override
    public int compareTo(EngineTopologyKey other) {
        int keyOrder = this.engineKey.compareTo(other.engineKey);
        return keyOrder != 0 ? keyOrder : this.engineType.name().compareTo(other.engineType.name());
    }
}
