package com.plataformadecisao.kieruntime.evaluation.domain.port.out;

/**
 * Porta de saída para contabilizar avaliações DMN síncronas concluídas em janela móvel (RN-017).
 */
public interface KieExecutionRateTrackerPort {

    KieExecutionRateTrackerPort NOOP = new KieExecutionRateTrackerPort() {
        @Override
        public void recordExecution() {
            // noop
        }

        @Override
        public long countExecutionsLastMinute() {
            return 0L;
        }
    };

    void recordExecution();

    long countExecutionsLastMinute();
}
