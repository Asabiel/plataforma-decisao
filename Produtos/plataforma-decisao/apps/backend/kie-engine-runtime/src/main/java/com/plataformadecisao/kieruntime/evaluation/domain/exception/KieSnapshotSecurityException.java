package com.plataformadecisao.kieruntime.evaluation.domain.exception;

/**
 * Lançada quando o XML DMN viola restrições de segurança (tamanho > 512 KB ou declaração DOCTYPE/XXE) (RN-014).
 */
public class KieSnapshotSecurityException extends RuntimeException {

    public static final String ERROR_CODE = "DMN_SECURITY_VIOLATION";

    public KieSnapshotSecurityException(String message) {
        super(message);
    }

    public String getCode() {
        return ERROR_CODE;
    }
}
