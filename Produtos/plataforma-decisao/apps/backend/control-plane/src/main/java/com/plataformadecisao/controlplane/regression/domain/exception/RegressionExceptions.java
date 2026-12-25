package com.plataformadecisao.controlplane.regression.domain.exception;

/**
 * Exceções de domínio do contexto {@code regression} (US-020, RN-021).
 */
public final class RegressionExceptions {

    private RegressionExceptions() {
    }

    public static class RegressionGateFailedException extends RuntimeException {
        private static final String CODE = "REGRESSION_GATE_FAILED";

        public RegressionGateFailedException(String message) {
            super(message);
        }

        public String getCode() {
            return CODE;
        }
    }

    public static class ScenarioNotFoundException extends RuntimeException {
        public ScenarioNotFoundException(String scenarioId) {
            super("Cenário de teste '%s' não encontrado.".formatted(scenarioId));
        }

        public String getCode() {
            return "SCENARIO_NOT_FOUND";
        }
    }

    public static class DuplicateScenarioNameException extends RuntimeException {
        public DuplicateScenarioNameException(String name) {
            super("Já existe cenário de teste com o nome '%s' para este motor.".formatted(name));
        }

        public String getCode() {
            return "DUPLICATE_SCENARIO_NAME";
        }
    }

    public static class ScenarioConcurrencyException extends RuntimeException {
        public ScenarioConcurrencyException(String scenarioId) {
            super("Conflito de concorrência otimista ao atualizar o cenário '%s'.".formatted(scenarioId));
        }

        public String getCode() {
            return "OPTIMISTIC_LOCK_CONFLICT";
        }
    }

    public static class InvalidScenarioException extends RuntimeException {
        private final String code;

        public InvalidScenarioException(String code, String message) {
            super(message);
            this.code = code;
        }

        public String getCode() {
            return code;
        }
    }
}
