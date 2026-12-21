package com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Payload REST de entrada para publicação de rascunho DMN em snapshot imutável (US-012).
 */
public record PublishKieDmnRequest(
    @NotNull(message = "A versão esperada do rascunho (expectedDraftVersion) é obrigatória.")
    @Min(value = 0, message = "A versão esperada do rascunho deve ser >= 0.")
    Long expectedDraftVersion,

    @Size(max = 500, message = "Notas da versão devem ter no máximo 500 caracteres.")
    String releaseNotes
) {
}
