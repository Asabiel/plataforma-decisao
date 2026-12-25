package com.plataformadecisao.controlplane.experiment.domain.exception;

/**
 * Exceções semânticas de domínio do módulo de experimentos Shadow Mode e Champion/Challenger (US-022, RN-023).
 */
public final class ExperimentExceptions {

    private ExperimentExceptions() {
    }

    public static class ExperimentNotFoundException extends RuntimeException {
        private final String code = "EXPERIMENT_NOT_FOUND";
        public ExperimentNotFoundException(String id) {
            super("Experimento '%s' não encontrado.".formatted(id));
        }
        public String getCode() { return code; }
    }

    public static class ExperimentAlreadyActiveException extends RuntimeException {
        private final String code = "EXPERIMENT_ALREADY_ACTIVE";
        public ExperimentAlreadyActiveException(String engineType, String engineKey) {
            super("Já existe um experimento ATIVO para %s/%s (RN-023). Encerre ou promova o experimento atual antes de criar outro.".formatted(engineType, engineKey));
        }
        public String getCode() { return code; }
    }

    public static class ActiveExperimentConflictException extends RuntimeException {
        private final String code = "ACTIVE_EXPERIMENT_CONFLICT";
        public ActiveExperimentConflictException(String engineType, String engineKey) {
            super("Publicação/rollback bloqueado: existe experimento ATIVO para %s/%s (RN-023). Encerre ou promova o experimento primeiro.".formatted(engineType, engineKey));
        }
        public String getCode() { return code; }
    }

    public static class InvalidExperimentConfigException extends RuntimeException {
        private final String code = "INVALID_EXPERIMENT_CONFIG";
        public InvalidExperimentConfigException(String message) {
            super(message);
        }
        public String getCode() { return code; }
    }

    public static class ExperimentInvalidStateException extends RuntimeException {
        private final String code = "INVALID_STATE";
        public ExperimentInvalidStateException(String message) {
            super(message);
        }
        public String getCode() { return code; }
    }

    public static class ExperimentConcurrencyException extends RuntimeException {
        private final String code = "OPTIMISTIC_LOCK_CONFLICT";
        public ExperimentConcurrencyException(String id) {
            super("Conflito de concorrência otimista ao atualizar o experimento '%s'.".formatted(id));
        }
        public String getCode() { return code; }
    }

    public static class ExperimentIdempotencyConflictException extends RuntimeException {
        private final String code = "IDEMPOTENCY_CONFLICT";
        public ExperimentIdempotencyConflictException(String key) {
            super("Chave de idempotência '%s' já utilizada com payload distinto.".formatted(key));
        }
        public String getCode() { return code; }
    }
}
