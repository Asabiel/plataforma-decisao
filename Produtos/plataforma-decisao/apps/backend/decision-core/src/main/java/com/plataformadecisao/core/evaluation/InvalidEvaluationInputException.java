package com.plataformadecisao.core.evaluation;

import java.util.List;

/**
 * Exceção lançada quando o payload de entrada da simulação ou execução viola o {@code EngineContract}.
 */
public class InvalidEvaluationInputException extends RuntimeException {

    public static final String CODE = "INVALID_EVALUATION_INPUT";

    private final List<InputViolation> violations;

    public InvalidEvaluationInputException(String message, List<InputViolation> violations) {
        super(message);
        this.violations = violations == null ? List.of() : List.copyOf(violations);
    }

    public String getCode() {
        return CODE;
    }

    public List<InputViolation> getViolations() {
        return violations;
    }
}
