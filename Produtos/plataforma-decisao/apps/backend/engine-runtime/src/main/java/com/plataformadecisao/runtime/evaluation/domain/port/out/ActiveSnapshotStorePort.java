package com.plataformadecisao.runtime.evaluation.domain.port.out;

import com.plataformadecisao.runtime.evaluation.domain.model.ActiveRuleSnapshot;
import java.util.Optional;

/**
 * Porta de armazenamento atômico em memória (sem banco de dados) do snapshot ativo e cache LRU de {@code eventId}.
 */
public interface ActiveSnapshotStorePort {

    Optional<ActiveRuleSnapshot> current();

    boolean containsEventId(String eventId);

    boolean tryApplyMonotonic(ActiveRuleSnapshot candidate, String eventId);
}
