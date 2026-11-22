package com.plataformadecisao.controlplane.kiedmn.domain.port.out;

import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnModelSummary;

/**
 * Porta de saída para validação anti-XXE, compilação DMN e extração de metadados estruturais do modelo.
 */
public interface DmnModelValidatorPort {

    KieDmnModelSummary validateAndExtractSummary(String dmnXml);
}
