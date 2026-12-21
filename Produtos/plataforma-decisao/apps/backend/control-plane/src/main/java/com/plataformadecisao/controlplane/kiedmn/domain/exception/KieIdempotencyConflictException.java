package com.plataformadecisao.controlplane.kiedmn.domain.exception;

/**
 * Exceção lançada quando uma {@code Idempotency-Key} DMN já registrada é reutilizada com payload divergente.
 */
public class KieIdempotencyConflictException extends RuntimeException {

    public static final String ERROR_CODE = "IDEMPOTENCY_CONFLICT";

    public KieIdempotencyConflictException(String engineKey, String idempotencyKey) {
        super(
            "Conflito de idempotência ao publicar motor DMN '%s': Idempotency-Key '%s' já utilizada com outro payload."
                .formatted(engineKey, idempotencyKey)
        );
    }

    public String getCode() {
        return ERROR_CODE;
    }
}
