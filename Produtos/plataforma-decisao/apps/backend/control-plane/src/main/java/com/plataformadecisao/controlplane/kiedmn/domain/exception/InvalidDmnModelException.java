package com.plataformadecisao.controlplane.kiedmn.domain.exception;

import java.util.List;

/**
 * Exceção lançada quando o XML .dmn possui sintaxe inválida, nenhuma decisão definida ou falhas de compilação DMN.
 */
public class InvalidDmnModelException extends RuntimeException {

    public static final String ERROR_CODE = "INVALID_DMN_MODEL";

    private final List<String> diagnostics;

    public InvalidDmnModelException(String message, List<String> diagnostics) {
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
