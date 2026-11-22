package com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

/**
 * Payload de entrada para criar ou atualizar o rascunho (.dmn) DMN ({@code PUT /api/v1/kie-engines/{engineKey}/draft}).
 */
public record SaveKieDmnDraftRequest(
    @NotBlank(message = "Conteúdo XML do modelo DMN é obrigatório.")
    String dmnXml,

    @Min(value = 0, message = "Versão de controle otimista deve ser >= 0.")
    Long version
) {
}
