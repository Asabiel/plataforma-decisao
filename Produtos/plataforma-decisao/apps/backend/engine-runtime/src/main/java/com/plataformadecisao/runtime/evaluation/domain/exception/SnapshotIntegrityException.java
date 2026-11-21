package com.plataformadecisao.runtime.evaluation.domain.exception;

/**
 * Exceção permanente lançada quando o checksum SHA-256 do snapshot recebido diverge do esperado.
 */
public class SnapshotIntegrityException extends RuntimeException {

    public static final String ERROR_CODE = "SNAPSHOT_INTEGRITY_ERROR";

    public SnapshotIntegrityException(String engineKey, int versionNumber, String expected, String actual) {
        super(
            "Checksum SHA-256 inválido para motor '%s' versão %d: esperado=%s, calculado=%s."
                .formatted(engineKey, versionNumber, expected, actual)
        );
    }

    public String getCode() {
        return ERROR_CODE;
    }
}
