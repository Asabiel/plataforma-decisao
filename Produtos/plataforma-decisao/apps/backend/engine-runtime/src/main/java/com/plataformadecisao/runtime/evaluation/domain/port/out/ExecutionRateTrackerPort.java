package com.plataformadecisao.runtime.evaluation.domain.port.out;

/**
 * Porta de saída para contabilizar avaliações síncronas concluídas em janela móvel (RN-017).
 */
public interface ExecutionRateTrackerPort {

    ExecutionRateTrackerPort NOOP = new ExecutionRateTrackerPort() {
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
