package com.plataformadecisao.controlplane.engine.adapter.in.web.dto;

import com.plataformadecisao.controlplane.engine.domain.model.EnginePolicies;
import com.plataformadecisao.controlplane.engine.domain.model.EnginePolicies.GovernancePolicy;
import com.plataformadecisao.controlplane.engine.domain.model.EnginePolicies.RegressionGatePolicy;
import com.plataformadecisao.controlplane.engine.domain.model.EnginePolicies.StaticAnalysisPolicy;
import com.plataformadecisao.core.analytics.DriftPolicy;
import com.plataformadecisao.core.audit.AuditPolicy;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Payload de entrada para atualização de metadados, contrato e políticas do motor ({@code PUT /api/v1/engines/{engineKey}}).
 */
public record UpdateEngineRequest(
    @NotBlank(message = "Nome do motor é obrigatório.")
    @Size(min = 3, max = 100, message = "Nome do motor deve possuir entre 3 e 100 caracteres.")
    String name,

    @Size(max = 500, message = "Descrição do motor não pode exceder 500 caracteres.")
    String description,

    @NotNull(message = "inputFields é obrigatório.")
    List<@Valid InputFieldRequest> inputFields,

    @NotNull(message = "outputFields é obrigatório.")
    List<@Valid OutputFieldRequest> outputFields,

    @NotNull(message = "version é obrigatória para controle otimista.")
    @Min(value = 0, message = "version deve ser >= 0.")
    Long version,

    StaticAnalysisPolicy staticAnalysisPolicy,
    RegressionGatePolicy regressionGatePolicy,
    GovernancePolicy governancePolicy,
    AuditPolicy auditPolicy,
    DriftPolicy driftPolicy
) {
    public UpdateEngineRequest(
        String name,
        String description,
        List<InputFieldRequest> inputFields,
        List<OutputFieldRequest> outputFields,
        Long version
    ) {
        this(name, description, inputFields, outputFields, version, null, null, null, null, null);
    }

    public UpdateEngineRequest(
        String name,
        String description,
        List<InputFieldRequest> inputFields,
        List<OutputFieldRequest> outputFields,
        Long version,
        StaticAnalysisPolicy staticAnalysisPolicy,
        RegressionGatePolicy regressionGatePolicy,
        GovernancePolicy governancePolicy
    ) {
        this(name, description, inputFields, outputFields, version, staticAnalysisPolicy, regressionGatePolicy, governancePolicy, null, null);
    }

    public UpdateEngineRequest(
        String name,
        String description,
        List<InputFieldRequest> inputFields,
        List<OutputFieldRequest> outputFields,
        Long version,
        StaticAnalysisPolicy staticAnalysisPolicy,
        RegressionGatePolicy regressionGatePolicy,
        GovernancePolicy governancePolicy,
        AuditPolicy auditPolicy
    ) {
        this(name, description, inputFields, outputFields, version, staticAnalysisPolicy, regressionGatePolicy, governancePolicy, auditPolicy, null);
    }

    public EnginePolicies toPoliciesOrNull() {
        if (staticAnalysisPolicy == null && regressionGatePolicy == null && governancePolicy == null && auditPolicy == null && driftPolicy == null) {
            return null;
        }
        return new EnginePolicies(staticAnalysisPolicy, regressionGatePolicy, governancePolicy, auditPolicy, driftPolicy);
    }
}
