package com.plataformadecisao.runtime.evaluation.domain.port.out;

import com.plataformadecisao.runtime.evaluation.domain.model.ActiveRuleSnapshot;

/**
 * Ponto de extensão acionado imediatamente após troca de versão em memória (usado para heartbeat na US-006).
 */
@FunctionalInterface
public interface SnapshotActivatedHookPort {

    SnapshotActivatedHookPort NOOP = snapshot -> {
    };

    void onSnapshotActivated(ActiveRuleSnapshot snapshot);
}
