package com.plataformadecisao.controlplane.kiedmn.domain.exception;

/**
 * Exceção lançada quando o payload .dmn excede o limite de segurança de 512 KB (RN-014).
 */
public class KieDmnPayloadTooLargeException extends RuntimeException {

    public static final String ERROR_CODE = "DMN_PAYLOAD_TOO_LARGE";

    private final int actualBytes;
    private final int maxBytes;

    public KieDmnPayloadTooLargeException(int actualBytes, int maxBytes) {
        super("Payload .dmn (%d bytes) excede o limite máximo permitido de %d bytes (512 KB) (RN-014)."
            .formatted(actualBytes, maxBytes));
        this.actualBytes = actualBytes;
        this.maxBytes = maxBytes;
    }

    public String getCode() {
        return ERROR_CODE;
    }

    public int getActualBytes() {
        return actualBytes;
    }

    public int getMaxBytes() {
        return maxBytes;
    }
}
