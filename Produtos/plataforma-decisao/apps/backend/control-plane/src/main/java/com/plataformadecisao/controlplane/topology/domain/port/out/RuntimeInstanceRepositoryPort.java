package com.plataformadecisao.controlplane.topology.domain.port.out;

import com.plataformadecisao.controlplane.topology.domain.model.RuntimeInstanceRecord;
import com.plataformadecisao.controlplane.topology.domain.model.TopologyEngineType;
import com.plataformadecisao.core.engine.EngineKey;
import java.time.Instant;
import java.util.List;

/**
 * Porta de saída para persistência monotônica das instâncias ativas observadas via heartbeat.
 */
public interface RuntimeInstanceRepositoryPort {

    boolean upsertMonotonic(RuntimeInstanceRecord record);

    default boolean deleteIfNotNewer(String id, Instant shutdownTimestamp) {
        return false;
    }

    List<RuntimeInstanceRecord> findAll();

    List<RuntimeInstanceRecord> findByEngineTypeAndKey(TopologyEngineType engineType, EngineKey engineKey);
}
