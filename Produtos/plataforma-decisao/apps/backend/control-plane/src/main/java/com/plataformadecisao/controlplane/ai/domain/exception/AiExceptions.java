package com.plataformadecisao.controlplane.ai.domain.exception;

public final class AiExceptions {

    private AiExceptions() {
    }

    public static class AiProviderDisabledException extends RuntimeException {
        private final String code = "AI_PROVIDER_DISABLED";
        public AiProviderDisabledException(String message) { super(message); }
        public String getCode() { return code; }
    }

    public static class AiRateLimitExceededException extends RuntimeException {
        private final String code = "AI_RATE_LIMIT_EXCEEDED";
        public AiRateLimitExceededException(String message) { super(message); }
        public String getCode() { return code; }
    }

    public static class AiProviderUnavailableException extends RuntimeException {
        private final String code = "AI_PROVIDER_UNAVAILABLE";
        public AiProviderUnavailableException(String message) { super(message); }
        public String getCode() { return code; }
    }

    public static class InvalidCounterfactualRequestException extends RuntimeException {
        private final String code = "INVALID_COUNTERFACTUAL_REQUEST";
        public InvalidCounterfactualRequestException(String message) { super(message); }
        public String getCode() { return code; }
    }
}
