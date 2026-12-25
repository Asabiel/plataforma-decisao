package com.plataformadecisao.controlplane.promotion.domain.exception;

public final class PromotionExceptions {

    private PromotionExceptions() {
    }

    public static class InvalidBundleSignatureException extends RuntimeException {
        private final String code = "SIGNATURE_INVALID";
        public InvalidBundleSignatureException(String message) { super(message); }
        public String getCode() { return code; }
    }

    public static class BundleChecksumMismatchException extends RuntimeException {
        private final String code = "CHECKSUM_MISMATCH";
        public BundleChecksumMismatchException(String message) { super(message); }
        public String getCode() { return code; }
    }

    public static class MissingBundleDependencyException extends RuntimeException {
        private final String code = "MISSING_BUNDLE_DEPENDENCY";
        public MissingBundleDependencyException(String message) { super(message); }
        public String getCode() { return code; }
    }

    public static class PromotionBundleNotFoundException extends RuntimeException {
        private final String code = "PROMOTION_BUNDLE_NOT_FOUND";
        public PromotionBundleNotFoundException(String message) { super(message); }
        public String getCode() { return code; }
    }
}
