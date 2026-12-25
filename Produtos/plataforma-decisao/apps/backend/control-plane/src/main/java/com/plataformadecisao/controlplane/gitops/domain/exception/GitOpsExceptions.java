package com.plataformadecisao.controlplane.gitops.domain.exception;

public final class GitOpsExceptions {

    private GitOpsExceptions() {
    }

    public static class GitOpsConfigNotFoundException extends RuntimeException {
        private final String code = "GITOPS_CONFIG_NOT_FOUND";
        public GitOpsConfigNotFoundException(String message) { super(message); }
        public String getCode() { return code; }
    }

    public static class InvalidWebhookSignatureException extends RuntimeException {
        private final String code = "INVALID_WEBHOOK_SIGNATURE";
        public InvalidWebhookSignatureException(String message) { super(message); }
        public String getCode() { return code; }
    }

    public static class InvalidGitOpsConfigException extends RuntimeException {
        private final String code = "INVALID_GITOPS_CONFIG";
        public InvalidGitOpsConfigException(String message) { super(message); }
        public String getCode() { return code; }
    }
}
