package com.plataformadecisao.kieruntime.evaluation.domain.exception;

/**
 * Lançada quando o checksum SHA-256 calculado sobre {@code dmnXml} diverge do informado no evento/snapshot.
 */
public class KieSnapshotIntegrityException extends RuntimeException {

    public static final String ERROR_CODE = "SNAPSHOT_INTEGRITY_ERROR";

    public KieSnapshotIntegrityException(String engineKey, int versionNumber, String expected, String actual) {
        super("Checksum SHA-256 divergente para engineKey='%s' versão %d (esperado=%s, calculado=%s)."
            .formatted(engineKey, versionNumber, expected, actual));
    }

    public String getCode() {
        return ERROR_CODE;
    }
}
