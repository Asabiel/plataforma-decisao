package com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto;

import java.util.List;

/**
 * DTO de saída individual por decisão DMN do DRD na simulação do Sandbox.
 */
public record KieDmnDecisionResultResponse(
    String decisionId,
    String decisionName,
    String status,
    Object result,
    List<String> messages
) {
}
