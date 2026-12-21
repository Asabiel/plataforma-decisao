package com.plataformadecisao.kieruntime.evaluation.domain.port.out;

import com.plataformadecisao.kieruntime.evaluation.domain.model.CompiledKieSnapshot;
import java.util.Optional;

/**
 * Porta de armazenamento lock-free em memória para o snapshot DMN pré-compilado ativo e deduplicação por {@code eventId}.
 */
public interface CompiledKieSnapshotStorePort {

    Optional<CompiledKieSnapshot> current();

    boolean containsEventId(String eventId);

    boolean tryApplyMonotonic(CompiledKieSnapshot candidate, String eventId);
}
