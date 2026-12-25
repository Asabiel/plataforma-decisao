package com.plataformadecisao.controlplane.backtest.domain.exception;

/**
 * Exceções de domínio do módulo de backtesting em lote (US-023, RN-024).
 */
public final class BacktestExceptions {

    private BacktestExceptions() {
    }

    public static class BacktestNotFoundException extends RuntimeException {
        private final String code = "BACKTEST_NOT_FOUND";
        public BacktestNotFoundException(String jobId) {
            super("Job de backtesting '%s' não encontrado.".formatted(jobId));
        }
        public String getCode() { return code; }
    }

    public static class BacktestFileTooLargeException extends RuntimeException {
        private final String code = "BACKTEST_FILE_TOO_LARGE";
        public BacktestFileTooLargeException(long maxBytes) {
            super("Arquivo de backtesting excede o limite máximo de %d bytes (RN-024).".formatted(maxBytes));
        }
        public String getCode() { return code; }
    }

    public static class BacktestRowLimitExceededException extends RuntimeException {
        private final String code = "BACKTEST_ROW_LIMIT_EXCEEDED";
        public BacktestRowLimitExceededException(int maxRows) {
            super("Lote de backtesting excede o limite máximo de %d registros (RN-024).".formatted(maxRows));
        }
        public String getCode() { return code; }
    }

    public static class InvalidBacktestConfigException extends RuntimeException {
        private final String code = "INVALID_BACKTEST_CONFIG";
        public InvalidBacktestConfigException(String message) {
            super(message);
        }
        public String getCode() { return code; }
    }

    public static class BacktestInvalidStateException extends RuntimeException {
        private final String code;
        public BacktestInvalidStateException(String code, String message) {
            super(message);
            this.code = code;
        }
        public String getCode() { return code; }
    }
}
