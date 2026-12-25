package com.plataformadecisao.controlplane.engine.domain.model;

/**
 * Políticas configuráveis de qualidade e governança para motores nativos e Apache KIE DMN
 * (US-019 RN-020, US-020 RN-021, US-021 RN-022).
 */
public record EnginePolicies(
    StaticAnalysisPolicy staticAnalysisPolicy,
    RegressionGatePolicy regressionGatePolicy,
    GovernancePolicy governancePolicy
) {
    public EnginePolicies {
        staticAnalysisPolicy = staticAnalysisPolicy == null ? StaticAnalysisPolicy.DEFAULT : staticAnalysisPolicy;
        regressionGatePolicy = regressionGatePolicy == null ? RegressionGatePolicy.DEFAULT : regressionGatePolicy;
        governancePolicy = governancePolicy == null ? GovernancePolicy.DEFAULT : governancePolicy;
    }

    public static final EnginePolicies DEFAULT = new EnginePolicies(
        StaticAnalysisPolicy.DEFAULT,
        RegressionGatePolicy.DEFAULT,
        GovernancePolicy.DEFAULT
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
