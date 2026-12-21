package com.plataformadecisao.controlplane.kiedmn.domain.model;

import java.util.Objects;

/**
 * Resultado da operação de publicação DMN indicando se houve criação nova ou replay idempotente.
 */
public record PublishKieDmnResult(
    KieDmnSnapshot snapshot,
    boolean replayed
) {

    public PublishKieDmnResult {
        Objects.requireNonNull(snapshot, "snapshot é obrigatório.");
    }
}
