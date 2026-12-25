package com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto;

import com.plataformadecisao.controlplane.engine.domain.model.EnginePolicies.GovernancePolicy;
import com.plataformadecisao.controlplane.engine.domain.model.EnginePolicies.RegressionGatePolicy;
import com.plataformadecisao.controlplane.engine.domain.model.EnginePolicies.StaticAnalysisPolicy;
import com.plataformadecisao.core.analytics.DriftPolicy;
import com.plataformadecisao.core.audit.AuditPolicy;
import java.time.Instant;

/**
 * Representação completa de um motor Apache KIE DMN retornada pela API REST.
 */
public record KieEngineResponse(
    String id,
    String engineKey,
    String engineType,
    String name,
    String description,
    String modelNamespace,
    String modelName,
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
    public KieEngineResponse(
        String id,
        String engineKey,
        String engineType,
        String name,
        String description,
        String modelNamespace,
        String modelName,
        Integer latestPublishedVersion,
        Long version,
        Instant createdAt,
        Instant updatedAt
    ) {
        this(id, engineKey, engineType, name, description, modelNamespace, modelName, latestPublishedVersion, version, createdAt, updatedAt,
            StaticAnalysisPolicy.DEFAULT, RegressionGatePolicy.DEFAULT, GovernancePolicy.DEFAULT, AuditPolicy.DEFAULT, DriftPolicy.defaultPolicy());
    }

    public KieEngineResponse(
        String id,
        String engineKey,
        String engineType,
        String name,
        String description,
        String modelNamespace,
        String modelName,
        Integer latestPublishedVersion,
        Long version,
        Instant createdAt,
        Instant updatedAt,
        StaticAnalysisPolicy staticAnalysisPolicy,
        RegressionGatePolicy regressionGatePolicy,
        GovernancePolicy governancePolicy
    ) {
        this(id, engineKey, engineType, name, description, modelNamespace, modelName, latestPublishedVersion, version, createdAt, updatedAt,
            staticAnalysisPolicy, regressionGatePolicy, governancePolicy, AuditPolicy.DEFAULT, DriftPolicy.defaultPolicy());
    }

    public KieEngineResponse(
        String id,
        String engineKey,
        String engineType,
        String name,
        String description,
        String modelNamespace,
        String modelName,
        Integer latestPublishedVersion,
        Long version,
        Instant createdAt,
        Instant updatedAt,
        StaticAnalysisPolicy staticAnalysisPolicy,
        RegressionGatePolicy regressionGatePolicy,
        GovernancePolicy governancePolicy,
        AuditPolicy auditPolicy
    ) {
        this(id, engineKey, engineType, name, description, modelNamespace, modelName, latestPublishedVersion, version, createdAt, updatedAt,
            staticAnalysisPolicy, regressionGatePolicy, governancePolicy, auditPolicy, DriftPolicy.defaultPolicy());
    }
}
