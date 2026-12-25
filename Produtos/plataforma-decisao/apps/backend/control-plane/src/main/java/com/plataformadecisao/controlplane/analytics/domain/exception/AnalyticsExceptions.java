package com.plataformadecisao.controlplane.analytics.domain.exception;

public final class AnalyticsExceptions {

    private AnalyticsExceptions() {}

    public static class InvalidDriftPolicyException extends RuntimeException {
        private final String code = "INVALID_DRIFT_POLICY";

        public InvalidDriftPolicyException(String message) {
            super(message);
        }

        public String getCode() {
            return code;
        }
    }

    public static class InvalidAnalyticsQueryException extends RuntimeException {
        private final String code = "INVALID_ANALYTICS_QUERY";

        public InvalidAnalyticsQueryException(String message) {
            super(message);
        }

        public String getCode() {
            return code;
        }
    }

    public static class DriftAlertNotFoundException extends RuntimeException {
        private final String code = "DRIFT_ALERT_NOT_FOUND";

        public DriftAlertNotFoundException(String message) {
            super(message);
        }

        public String getCode() {
            return code;
        }
    }

    public static class DriftAlertInvalidStateException extends RuntimeException {
        private final String code = "INVALID_STATE";

        public DriftAlertInvalidStateException(String message) {
            super(message);
        }

        public String getCode() {
            return code;
        }
    }
}
