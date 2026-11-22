package com.plataformadecisao.controlplane.kiedmn.domain.model;

import java.util.List;

/**
 * Resultado individual de uma decisão avaliada no DRD DMN (CA-03).
 */
public record KieDmnDecisionResult(
    String decisionId,
    String decisionName,
    String status,
    Object result,
    List<String> messages
) {

    public KieDmnDecisionResult {
        messages = messages == null ? List.of() : List.copyOf(messages);
    }
}
