package com.plataformadecisao.controlplane.publication.domain.exception;

/**
 * Exceção lançada quando uma {@code Idempotency-Key} já registrada é reutilizada com payload divergente.
 */
public class IdempotencyConflictException extends RuntimeException {

    public static final String ERROR_CODE = "IDEMPOTENCY_CONFLICT";

    public IdempotencyConflictException(String engineKey, String idempotencyKey) {
        super(
            "Conflito de idempotência ao publicar o motor '%s': Idempotency-Key '%s' já utilizada com outro payload."
                .formatted(engineKey, idempotencyKey)
        );
    }

    public String getCode() {
        return ERROR_CODE;
    }
}
