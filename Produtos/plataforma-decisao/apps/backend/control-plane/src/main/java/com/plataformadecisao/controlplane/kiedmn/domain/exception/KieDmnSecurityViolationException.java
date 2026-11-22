package com.plataformadecisao.controlplane.kiedmn.domain.exception;

/**
 * Exceção lançada quando o XML enviado contém construções proibidas de XXE/DOCTYPE (RN-014).
 */
public class KieDmnSecurityViolationException extends RuntimeException {

    public static final String ERROR_CODE = "DMN_SECURITY_VIOLATION";

    public KieDmnSecurityViolationException(String detail) {
        super(detail);
    }

    public String getCode() {
        return ERROR_CODE;
    }
}
