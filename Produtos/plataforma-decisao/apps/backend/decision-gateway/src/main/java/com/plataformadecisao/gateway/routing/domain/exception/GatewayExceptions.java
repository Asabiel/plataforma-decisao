package com.plataformadecisao.gateway.routing.domain.exception;

public final class GatewayExceptions {

    private GatewayExceptions() {}

    public static class GatewayException extends RuntimeException {
        private final String code;

        public GatewayException(String code, String message) {
            super(message);
            this.code = code;
        }

        public GatewayException(String code, String message, Throwable cause) {
            super(message, cause);
            this.code = code;
        }

        public String getCode() {
            return code;
        }
    }

    public static class InvalidRequestException extends GatewayException {
        public InvalidRequestException(String message) {
            super("INVALID_REQUEST", message);
        }
    }

    public static class PayloadTooLargeException extends GatewayException {
        public PayloadTooLargeException(String message) {
            super("PAYLOAD_TOO_LARGE", message);
        }
    }

    public static class RouteNotFoundException extends GatewayException {
        public RouteNotFoundException(String message) {
            super("GATEWAY_ROUTE_NOT_FOUND", message);
        }
    }

    public static class RateLimitedException extends GatewayException {
        public RateLimitedException(String message) {
            super("RATE_LIMITED", message);
        }
    }

    public static class CircuitOpenException extends GatewayException {
        public CircuitOpenException(String message) {
            super("CIRCUIT_OPEN", message);
        }
    }

    public static class GatewayTimeoutException extends GatewayException {
        public GatewayTimeoutException(String message, Throwable cause) {
            super("GATEWAY_TIMEOUT", message, cause);
        }
    }

    public static class UpstreamBadGatewayException extends GatewayException {
        public UpstreamBadGatewayException(String message, Throwable cause) {
            super("UPSTREAM_BAD_GATEWAY", message, cause);
        }
    }
}
