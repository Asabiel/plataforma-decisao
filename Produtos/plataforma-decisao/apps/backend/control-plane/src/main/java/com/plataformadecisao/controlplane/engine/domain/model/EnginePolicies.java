package com.plataformadecisao.controlplane.engine.domain.model;

import com.plataformadecisao.core.audit.AuditPolicy;

/**
 * Políticas configuráveis de qualidade, governança e auditoria LGPD para motores nativos e Apache KIE DMN
 * (US-019 RN-020, US-020 RN-021, US-021 RN-022, US-024 RN-025).
 */
public record EnginePolicies(
    StaticAnalysisPolicy staticAnalysisPolicy,
    RegressionGatePolicy regressionGatePolicy,
    GovernancePolicy governancePolicy,
    AuditPolicy auditPolicy
) {
    public EnginePolicies(
        StaticAnalysisPolicy staticAnalysisPolicy,
        RegressionGatePolicy regressionGatePolicy,
        GovernancePolicy governancePolicy
    ) {
        this(staticAnalysisPolicy, regressionGatePolicy, governancePolicy, AuditPolicy.DEFAULT);
    }

    public EnginePolicies {
        staticAnalysisPolicy = staticAnalysisPolicy == null ? StaticAnalysisPolicy.DEFAULT : staticAnalysisPolicy;
        regressionGatePolicy = regressionGatePolicy == null ? RegressionGatePolicy.DEFAULT : regressionGatePolicy;
        governancePolicy = governancePolicy == null ? GovernancePolicy.DEFAULT : governancePolicy;
        auditPolicy = auditPolicy == null ? AuditPolicy.DEFAULT : auditPolicy;
    }

    public static final EnginePolicies DEFAULT = new EnginePolicies(
        StaticAnalysisPolicy.DEFAULT,
        RegressionGatePolicy.DEFAULT,
        GovernancePolicy.DEFAULT,
        AuditPolicy.DEFAULT
    );

    public record StaticAnalysisPolicy(boolean blockOnErrors) {
        public static final StaticAnalysisPolicy DEFAULT = new StaticAnalysisPolicy(false);
    }

    public record RegressionGatePolicy(boolean enabled) {
        public static final RegressionGatePolicy DEFAULT = new RegressionGatePolicy(false);
    }

    public record GovernancePolicy(boolean fourEyesRequired) {
        public static final GovernancePolicy DEFAULT = new GovernancePolicy(false);
    }
}
