package com.plataformadecisao.controlplane.audit.domain.exception;

/**
 * Exceções de domínio da trilha de auditoria e Decision Trace (US-024, RN-025).
 */
public final class AuditExceptions {

    private AuditExceptions() {
    }

    public static class AuditRecordNotFoundException extends RuntimeException {
        private final String code = "AUDIT_RECORD_NOT_FOUND";
        public AuditRecordNotFoundException(String decisionId) {
            super("Registro de auditoria '%s' não encontrado.".formatted(decisionId));
        }
        public String getCode() { return code; }
    }

    public static class InvalidAuditQueryException extends RuntimeException {
        private final String code = "INVALID_AUDIT_QUERY";
        public InvalidAuditQueryException(String message) {
            super(message);
        }
        public String getCode() { return code; }
    }

    public static class InvalidAuditPolicyException extends RuntimeException {
        private final String code = "INVALID_AUDIT_POLICY";
        public InvalidAuditPolicyException(String message) {
            super(message);
        }
        public String getCode() { return code; }
    }
}
