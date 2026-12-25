package com.plataformadecisao.controlplane.governance.domain.exception;

/**
 * Exceções de domínio de governança, RBAC e aprovação 4-olhos (US-021, RN-022).
 */
public final class GovernanceExceptions {

    private GovernanceExceptions() {
    }

    public static class SelfApprovalForbiddenException extends RuntimeException {
        public SelfApprovalForbiddenException(String actorId) {
            super("Autoaprovação proibida: o usuário '%s' não pode aprovar a própria solicitação (RN-022).".formatted(actorId));
        }

        public String getCode() {
            return "SELF_APPROVAL_FORBIDDEN";
        }
    }

    public static class ChangeRequestStaleException extends RuntimeException {
        public ChangeRequestStaleException(String id) {
            super("A solicitação '%s' está desatualizada em relação ao rascunho/versão atual do motor.".formatted(id));
        }

        public String getCode() {
            return "CHANGE_REQUEST_STALE";
        }
    }

    public static class ChangeRequestInvalidStateException extends RuntimeException {
        public ChangeRequestInvalidStateException(String id, String status) {
            super("Operação inválida para a solicitação '%s' no estado '%s'.".formatted(id, status));
        }

        public String getCode() {
            return "INVALID_STATE";
        }
    }

    public static class ChangeRequestNotFoundException extends RuntimeException {
        public ChangeRequestNotFoundException(String id) {
            super("Solicitação de mudança '%s' não encontrada.".formatted(id));
        }

        public String getCode() {
            return "CHANGE_REQUEST_NOT_FOUND";
        }
    }

    public static class GovernanceForbiddenException extends RuntimeException {
        public GovernanceForbiddenException(String message) {
            super(message);
        }

        public String getCode() {
            return "FORBIDDEN";
        }
    }
}
