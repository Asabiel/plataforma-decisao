package com.plataformadecisao.controlplane.connector.domain.exception;

public final class ConnectorExceptions {

    private ConnectorExceptions() {}

    public static class ConnectorNotFoundException extends RuntimeException {
        private final String code = "CONNECTOR_NOT_FOUND";
        public ConnectorNotFoundException(String message) { super(message); }
        public String getCode() { return code; }
    }

    public static class ConnectorAlreadyExistsException extends RuntimeException {
        private final String code = "CONNECTOR_ALREADY_EXISTS";
        public ConnectorAlreadyExistsException(String message) { super(message); }
        public String getCode() { return code; }
    }

    public static class ConnectorConcurrencyException extends RuntimeException {
        private final String code = "OPTIMISTIC_LOCK_CONFLICT";
        public ConnectorConcurrencyException(String message) { super(message); }
        public String getCode() { return code; }
    }

    public static class ConnectorInUseException extends RuntimeException {
        private final String code = "CONNECTOR_IN_USE";
        public ConnectorInUseException(String message) { super(message); }
        public String getCode() { return code; }
    }

    public static class SsrfPolicyViolationException extends RuntimeException {
        private final String code = "SSRF_POLICY_VIOLATION";
        public SsrfPolicyViolationException(String message) { super(message); }
        public String getCode() { return code; }
    }

    public static class InvalidConnectorException extends RuntimeException {
        private final String code = "INVALID_CONNECTOR";
        public InvalidConnectorException(String message) { super(message); }
        public String getCode() { return code; }
    }

    public static class InvalidBindingException extends RuntimeException {
        private final String code = "INVALID_BINDING";
        public InvalidBindingException(String message) { super(message); }
        public String getCode() { return code; }
    }
}
