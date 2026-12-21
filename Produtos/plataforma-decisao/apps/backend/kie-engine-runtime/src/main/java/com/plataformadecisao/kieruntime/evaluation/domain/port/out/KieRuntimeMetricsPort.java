package com.plataformadecisao.kieruntime.evaluation.domain.port.out;

import com.plataformadecisao.kieruntime.evaluation.domain.model.SnapshotApplyResult;

/**
 * Porta de métricas operacionais (avaliações, latência, tempo de compilação e desfecho de reloads).
 */
public interface KieRuntimeMetricsPort {

    KieRuntimeMetricsPort NOOP = new KieRuntimeMetricsPort() {
        @Override
        public void recordEvaluation(String engineKey, boolean hasErrors, long durationMicros) {
        }

        @Override
        public void recordCompilation(String engineKey, long durationMicros) {
        }

        @Override
        public void recordReloadOutcome(String engineKey, SnapshotApplyResult outcome) {
        }
    };

    void recordEvaluation(String engineKey, boolean hasErrors, long durationMicros);

    void recordCompilation(String engineKey, long durationMicros);

    void recordReloadOutcome(String engineKey, SnapshotApplyResult outcome);
}
