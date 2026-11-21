package com.plataformadecisao.runtime.evaluation.domain.port.out;

/**
 * Porta de observabilidade desacoplada de Micrometer para métricas do {@code engine-runtime}.
 */
public interface RuntimeMetricsPort {

    RuntimeMetricsPort NOOP = new RuntimeMetricsPort() {
        @Override
        public void recordEvaluation(String engineKey, boolean matched, boolean fallbackApplied, long durationMicros) {
        }

        @Override
        public void onActiveVersionChanged(String engineKey, String instanceId, int versionNumber) {
        }
    };

    void recordEvaluation(String engineKey, boolean matched, boolean fallbackApplied, long durationMicros);

    void onActiveVersionChanged(String engineKey, String instanceId, int versionNumber);
}
