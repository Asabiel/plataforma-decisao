package com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto;

import com.plataformadecisao.controlplane.engine.domain.model.EnginePolicies;
import com.plataformadecisao.controlplane.engine.domain.model.EnginePolicies.GovernancePolicy;
import com.plataformadecisao.controlplane.engine.domain.model.EnginePolicies.RegressionGatePolicy;
import com.plataformadecisao.controlplane.engine.domain.model.EnginePolicies.StaticAnalysisPolicy;
import com.plataformadecisao.core.analytics.DriftPolicy;
import com.plataformadecisao.core.audit.AuditPolicy;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Payload de entrada para atualização de metadados e políticas de um motor Apache KIE DMN ({@code PUT /api/v1/kie-engines/{engineKey}}).
 */
public record UpdateKieEngineRequest(
    @NotBlank(message = "Nome do motor DMN é obrigatório.")
    @Size(min = 3, max = 100, message = "Nome do motor DMN deve possuir entre 3 e 100 caracteres.")
    String name,

    @Size(max = 500, message = "Descrição do motor DMN não pode exceder 500 caracteres.")
    String description,

    @NotBlank(message = "Namespace do modelo DMN é obrigatório.")
    @Size(max = 255, message = "Namespace do modelo DMN não pode exceder 255 caracteres.")
    String modelNamespace,

    @NotBlank(message = "Nome do modelo DMN é obrigatório.")
    @Size(min = 1, max = 120, message = "Nome do modelo DMN deve possuir entre 1 e 120 caracteres.")
    String modelName,

    @NotNull(message = "Versão de controle otimista é obrigatória.")
    @Min(value = 0, message = "Versão de controle otimista deve ser >= 0.")
    Long version,

    StaticAnalysisPolicy staticAnalysisPolicy,
    RegressionGatePolicy regressionGatePolicy,
    GovernancePolicy governancePolicy,
    AuditPolicy auditPolicy,
    DriftPolicy driftPolicy
) {
    public UpdateKieEngineRequest(
        String name,
        String description,
        String modelNamespace,
        String modelName,
        Long version
    ) {
        this(name, description, modelNamespace, modelName, version, null, null, null, null, null);
    }

    public UpdateKieEngineRequest(
        String name,
        String description,
        String modelNamespace,
        String modelName,
        Long version,
        StaticAnalysisPolicy staticAnalysisPolicy,
        RegressionGatePolicy regressionGatePolicy,
        GovernancePolicy governancePolicy
    ) {
        this(name, description, modelNamespace, modelName, version, staticAnalysisPolicy, regressionGatePolicy, governancePolicy, null, null);
    }

    public UpdateKieEngineRequest(
        String name,
        String description,
        String modelNamespace,
        String modelName,
        Long version,
        StaticAnalysisPolicy staticAnalysisPolicy,
        RegressionGatePolicy regressionGatePolicy,
        GovernancePolicy governancePolicy,
        AuditPolicy auditPolicy
    ) {
        this(name, description, modelNamespace, modelName, version, staticAnalysisPolicy, regressionGatePolicy, governancePolicy, auditPolicy, null);
    }

    public EnginePolicies toPoliciesOrNull() {
        if (staticAnalysisPolicy == null && regressionGatePolicy == null && governancePolicy == null && auditPolicy == null && driftPolicy == null) {
            return null;
        }
        return new EnginePolicies(staticAnalysisPolicy, regressionGatePolicy, governancePolicy, auditPolicy, driftPolicy);
    }
}
