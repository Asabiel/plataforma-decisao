package com.plataformadecisao.controlplane.tenant.domain.exception;

/**
 * Exceções de domínio para multi-tenancy lógico (US-030, RN-031).
 */
public final class TenantExceptions {

    private TenantExceptions() {
    }

    public static class TenantNotFoundException extends RuntimeException {
        private final String code = "TENANT_NOT_FOUND";

        public TenantNotFoundException(String tenantId) {
            super("Tenant não encontrado: " + tenantId);
        }

        public String getCode() {
            return code;
        }
    }

    public static class TenantAlreadyExistsException extends RuntimeException {
        private final String code = "TENANT_ALREADY_EXISTS";

        public TenantAlreadyExistsException(String tenantId) {
            super("Tenant já cadastrado: " + tenantId);
        }

        public String getCode() {
            return code;
        }
    }

    public static class TenantAccessDeniedException extends RuntimeException {
        private final String code = "TENANT_ACCESS_DENIED";

        public TenantAccessDeniedException(String message) {
            super(message);
        }

        public String getCode() {
            return code;
        }
    }

    public static class InvalidTenantException extends RuntimeException {
        private final String code = "INVALID_TENANT_ID";

        public InvalidTenantException(String message) {
            super(message);
        }

        public String getCode() {
            return code;
        }
    }
}
