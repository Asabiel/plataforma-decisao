package com.plataformadecisao.controlplane.engine.adapter.in.web.dto;

import com.plataformadecisao.controlplane.engine.domain.model.EnginePolicies.GovernancePolicy;
import com.plataformadecisao.controlplane.engine.domain.model.EnginePolicies.RegressionGatePolicy;
import com.plataformadecisao.controlplane.engine.domain.model.EnginePolicies.StaticAnalysisPolicy;
import com.plataformadecisao.core.analytics.DriftPolicy;
import com.plataformadecisao.core.audit.AuditPolicy;
import java.time.Instant;
import java.util.List;

/**
 * Representação completa de um motor de decisão retornada pela API REST.
 */
public record EngineResponse(
    String id,
    String engineKey,
    String name,
    String description,
    List<InputFieldResponse> inputFields,
    List<OutputFieldResponse> outputFields,
    Integer latestPublishedVersion,
    Long version,
    Instant createdAt,
    Instant updatedAt,
    StaticAnalysisPolicy staticAnalysisPolicy,
    RegressionGatePolicy regressionGatePolicy,
    GovernancePolicy governancePolicy,
    AuditPolicy auditPolicy,
    DriftPolicy driftPolicy
) {
    public EngineResponse(
        String id,
        String engineKey,
        String name,
        String description,
        List<InputFieldResponse> inputFields,
        List<OutputFieldResponse> outputFields,
        Integer latestPublishedVersion,
        Long version,
        Instant createdAt,
        Instant updatedAt
    ) {
        this(id, engineKey, name, description, inputFields, outputFields, latestPublishedVersion, version, createdAt, updatedAt,
            StaticAnalysisPolicy.DEFAULT, RegressionGatePolicy.DEFAULT, GovernancePolicy.DEFAULT, AuditPolicy.DEFAULT, DriftPolicy.defaultPolicy());
    }

    public EngineResponse(
        String id,
        String engineKey,
        String name,
        String description,
        List<InputFieldResponse> inputFields,
        List<OutputFieldResponse> outputFields,
        Integer latestPublishedVersion,
        Long version,
        Instant createdAt,
        Instant updatedAt,
        StaticAnalysisPolicy staticAnalysisPolicy,
        RegressionGatePolicy regressionGatePolicy,
        GovernancePolicy governancePolicy
    ) {
        this(id, engineKey, name, description, inputFields, outputFields, latestPublishedVersion, version, createdAt, updatedAt,
            staticAnalysisPolicy, regressionGatePolicy, governancePolicy, AuditPolicy.DEFAULT, DriftPolicy.defaultPolicy());
    }

    public EngineResponse(
        String id,
        String engineKey,
        String name,
        String description,
        List<InputFieldResponse> inputFields,
        List<OutputFieldResponse> outputFields,
        Integer latestPublishedVersion,
        Long version,
        Instant createdAt,
        Instant updatedAt,
        StaticAnalysisPolicy staticAnalysisPolicy,
        RegressionGatePolicy regressionGatePolicy,
        GovernancePolicy governancePolicy,
        AuditPolicy auditPolicy
    ) {
        this(id, engineKey, name, description, inputFields, outputFields, latestPublishedVersion, version, createdAt, updatedAt,
            staticAnalysisPolicy, regressionGatePolicy, governancePolicy, auditPolicy, DriftPolicy.defaultPolicy());
    }
}
