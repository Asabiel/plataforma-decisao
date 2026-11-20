package com.plataformadecisao.controlplane.engine.domain.exception;

import java.util.List;

/**
 * Exceção lançada quando uma atualização de contrato entra em conflito com o rascunho ativo (RN-011).
 */
public class IncompatibleContractChangeException extends RuntimeException {

    public static final String ERROR_CODE = "RN-011";

    private final List<Violation> violations;

    public IncompatibleContractChangeException(String engineKey, List<Violation> violations) {
        super("Alteração incompatível no contrato do motor '%s' em relação ao rascunho ativo (RN-011)."
            .formatted(engineKey));
        this.violations = violations == null ? List.of() : List.copyOf(violations);
    }

    public String getCode() {
        return ERROR_CODE;
    }

    public List<Violation> getViolations() {
        return violations;
    }

    /**
     * Detalhe de campo afetado pela incompatibilidade entre o novo contrato e o rascunho ativo.
     */
    public record Violation(String field, String message) {
    }
}
