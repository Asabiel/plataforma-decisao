package com.plataformadecisao.kieruntime.evaluation.domain.exception;

import java.util.List;

/**
 * Lançada quando o XML DMN não pode ser interpretado ou apresenta erros estruturais/FEEL na pré-compilação (RN-014).
 */
public class KieSnapshotCompilationException extends RuntimeException {

    public static final String ERROR_CODE = "INVALID_DMN_MODEL";

    private final List<String> diagnostics;

    public KieSnapshotCompilationException(String message, List<String> diagnostics) {
        super(message);
        this.diagnostics = diagnostics == null ? List.of() : List.copyOf(diagnostics);
    }

    public String getCode() {
        return ERROR_CODE;
    }

    public List<String> getDiagnostics() {
        return diagnostics;
    }
}
