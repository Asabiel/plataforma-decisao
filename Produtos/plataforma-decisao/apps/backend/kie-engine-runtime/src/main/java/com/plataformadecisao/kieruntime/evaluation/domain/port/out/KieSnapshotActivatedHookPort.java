package com.plataformadecisao.kieruntime.evaluation.domain.port.out;

import com.plataformadecisao.kieruntime.evaluation.domain.model.CompiledKieSnapshotMetadata;

/**
 * Gancho disparado imediatamente após a ativação atômica de um novo snapshot DMN em memória.
 * Implementação padrão no-op pronta para acoplar a emissão imediata de heartbeat na US-014.
 */
@FunctionalInterface
public interface KieSnapshotActivatedHookPort {

    KieSnapshotActivatedHookPort NOOP = metadata -> {
    };

    void onSnapshotActivated(CompiledKieSnapshotMetadata metadata);
}
