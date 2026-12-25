package com.plataformadecisao.controlplane.mlregistry.domain.exception;

/**
 * Exceções de domínio do Model Registry (US-028, RN-029).
 */
public final class MlRegistryExceptions {

    private MlRegistryExceptions() {
    }

    public static class MlModelNotFoundException extends RuntimeException {
        private final String code = "ML_MODEL_NOT_FOUND";
        public MlModelNotFoundException(String message) { super(message); }
        public String getCode() { return code; }
    }

    public static class MlModelAlreadyExistsException extends RuntimeException {
        private final String code = "ML_MODEL_ALREADY_EXISTS";
        public MlModelAlreadyExistsException(String modelKey) { super("Modelo ML já cadastrado: " + modelKey); }
        public String getCode() { return code; }
    }

    public static class MlModelInUseException extends RuntimeException {
        private final String code = "ML_MODEL_IN_USE";
        public MlModelInUseException(String modelKey) { super("Modelo ML está vinculado a um ou mais motores ativos: " + modelKey); }
        public String getCode() { return code; }
    }

    public static class MlArtifactTooLargeException extends RuntimeException {
        private final String code = "MODEL_ARTIFACT_TOO_LARGE";
        public MlArtifactTooLargeException(String message) { super(message); }
        public String getCode() { return code; }
    }

    public static class InvalidMlArtifactException extends RuntimeException {
        private final String code = "INVALID_ML_ARTIFACT";
        public InvalidMlArtifactException(String message) { super(message); }
        public String getCode() { return code; }
    }

    public static class InvalidMlBindingException extends RuntimeException {
        private final String code = "INVALID_ML_BINDING";
        public InvalidMlBindingException(String message) { super(message); }
        public String getCode() { return code; }
    }
}
