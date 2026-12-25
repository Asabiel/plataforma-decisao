package com.plataformadecisao.controlplane.governance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.plataformadecisao.controlplane.analysis.domain.exception.StaticAnalysisBlockedException;
import com.plataformadecisao.controlplane.engine.domain.model.EnginePolicies;
import com.plataformadecisao.controlplane.engine.domain.model.EnginePolicies.GovernancePolicy;
import com.plataformadecisao.controlplane.engine.domain.model.EnginePolicies.RegressionGatePolicy;
import com.plataformadecisao.controlplane.engine.domain.model.EnginePolicies.StaticAnalysisPolicy;
import com.plataformadecisao.controlplane.governance.domain.exception.GovernanceExceptions.ChangeRequestInvalidStateException;
import com.plataformadecisao.controlplane.governance.domain.exception.GovernanceExceptions.ChangeRequestNotFoundException;
import com.plataformadecisao.controlplane.governance.domain.exception.GovernanceExceptions.ChangeRequestStaleException;
import com.plataformadecisao.controlplane.governance.domain.exception.GovernanceExceptions.GovernanceForbiddenException;
import com.plataformadecisao.controlplane.governance.domain.exception.GovernanceExceptions.SelfApprovalForbiddenException;
import com.plataformadecisao.controlplane.governance.domain.model.ActorPrincipal;
import com.plataformadecisao.controlplane.governance.domain.model.ChangeRequest;
import com.plataformadecisao.controlplane.governance.domain.model.ChangeRequestStatus;
import com.plataformadecisao.controlplane.governance.domain.model.ChangeRequestType;
import com.plataformadecisao.controlplane.governance.domain.model.PlatformRole;
import com.plataformadecisao.controlplane.publication.domain.exception.RollbackSameVersionException;
import com.plataformadecisao.controlplane.regression.domain.exception.RegressionExceptions.DuplicateScenarioNameException;
import com.plataformadecisao.controlplane.regression.domain.exception.RegressionExceptions.InvalidScenarioException;
import com.plataformadecisao.controlplane.regression.domain.exception.RegressionExceptions.RegressionGateFailedException;
import com.plataformadecisao.controlplane.regression.domain.exception.RegressionExceptions.ScenarioConcurrencyException;
import com.plataformadecisao.controlplane.regression.domain.exception.RegressionExceptions.ScenarioNotFoundException;
import com.plataformadecisao.controlplane.regression.domain.model.TestScenario;
import com.plataformadecisao.controlplane.regression.domain.model.TestScenarioRunResult;
import com.plataformadecisao.controlplane.regression.domain.model.TestSuiteRun;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class Onda1DomainModelsTest {

    private static final Instant NOW = Instant.parse("2026-12-24T12:00:00Z");

    @Test
    @DisplayName("ActorPrincipal deve normalizar campos, tratar roles nulos e aplicar precedência de ADMIN")
    void actorPrincipalEdgeCases() {
        assertThatThrownBy(() -> new ActorPrincipal("   ", "Ana", Set.of()))
            .isInstanceOf(IllegalArgumentException.class);

        ActorPrincipal minimal = new ActorPrincipal("  ana ", "   ", null);
        assertThat(minimal.actorId()).isEqualTo("ana");
        assertThat(minimal.displayName()).isEqualTo("ana");
        assertThat(minimal.roles()).isEmpty();
        assertThat(minimal.hasRole(PlatformRole.AUTHOR)).isFalse();

        ActorPrincipal admin = new ActorPrincipal("root", "Root", Set.of(PlatformRole.ADMIN));
        assertThat(admin.hasRole(PlatformRole.APPROVER)).isTrue();
        assertThat(admin.hasRole(PlatformRole.VIEWER)).isTrue();

        ActorPrincipal viewer = new ActorPrincipal("v1", "Viewer", Set.of(PlatformRole.VIEWER));
        assertThat(viewer.hasRole(PlatformRole.VIEWER)).isTrue();
        assertThat(viewer.hasRole(PlatformRole.OPERATOR)).isFalse();
    }

    @Test
    @DisplayName("ChangeRequest deve normalizar defaults e transitar estados corretamente")
    void changeRequestTransitions() {
        ChangeRequest cr = new ChangeRequest(
            "cr-1", "NATIVE", "k1", ChangeRequestType.PUBLISH_NATIVE, ChangeRequestStatus.PENDING_APPROVAL,
            "alice", "   ", null, null, 1L, "sha", null, null, null, null, "motivo", null, null, null, 0L, NOW, null
        );
        assertThat(cr.requesterName()).isEqualTo("alice");
        assertThat(cr.payloadSnapshot()).isEmpty();
        assertThat(cr.isPending()).isTrue();

        ActorPrincipal bob = new ActorPrincipal("bob", "Bob", Set.of(PlatformRole.APPROVER));
        ChangeRequest exec = cr.markExecuted(bob, "ok", 2, NOW);
        assertThat(exec.status()).isEqualTo(ChangeRequestStatus.EXECUTED);
        assertThat(exec.isPending()).isFalse();
        assertThat(exec.resultVersionNumber()).isEqualTo(2);

        ChangeRequest rej = cr.markRejected(bob, "sem teste", NOW);
        assertThat(rej.status()).isEqualTo(ChangeRequestStatus.REJECTED);

        ChangeRequest failed = cr.markFailed(bob, "tentativa", "erro kafka", NOW);
        assertThat(failed.status()).isEqualTo(ChangeRequestStatus.FAILED);
        assertThat(failed.failureReason()).isEqualTo("erro kafka");

        ChangeRequest cancelled = cr.markCancelled(NOW);
        assertThat(cancelled.status()).isEqualTo(ChangeRequestStatus.CANCELLED);
    }

    @Test
    @DisplayName("EnginePolicies deve aplicar defaults quando subpolíticas forem nulas")
    void enginePoliciesDefaults() {
        EnginePolicies p = new EnginePolicies(null, null, null);
        assertThat(p.staticAnalysisPolicy()).isEqualTo(StaticAnalysisPolicy.DEFAULT);
        assertThat(p.regressionGatePolicy()).isEqualTo(RegressionGatePolicy.DEFAULT);
        assertThat(p.governancePolicy()).isEqualTo(GovernancePolicy.DEFAULT);
    }

    @Test
    @DisplayName("Modelos de regressão devem normalizar coleções nulas e validar satisfiesGate")
    void regressionModels() {
        TestScenario sc = new TestScenario(
            "s1", "NATIVE", "k1", "Cenário", null, null, null, null, true, null, null, null, NOW, NOW
        );
        assertThat(sc.input()).isEmpty();
        assertThat(sc.expectedOutput()).isEmpty();
        assertThat(sc.sourceFormat()).isEqualTo("MANUAL");

        TestScenarioRunResult res = new TestScenarioRunResult(
            "s1", "Cenário", true, true, null, null, null, null
        );
        assertThat(res.expectedOutput()).isEmpty();
        assertThat(res.actualOutput()).isEmpty();
        assertThat(res.fieldDiffs()).isEmpty();

        TestSuiteRun passed = new TestSuiteRun(
            "r1", "NATIVE", "k1", "DRAFT", 1, "sha-ok", TestSuiteRun.STATUS_PASSED, 1, 1, 0, 10L, null, "ana", NOW
        );
        assertThat(passed.results()).isEmpty();
        assertThat(passed.satisfiesGate("sha-ok")).isTrue();
        assertThat(passed.satisfiesGate("sha-other")).isFalse();

        TestSuiteRun emptyPassed = new TestSuiteRun(
            "r2", "NATIVE", "k1", "DRAFT", 1, "sha-ok", TestSuiteRun.STATUS_PASSED, 0, 0, 0, 10L, List.of(), "ana", NOW
        );
        assertThat(emptyPassed.satisfiesGate("sha-ok")).isFalse();

        TestSuiteRun failed = new TestSuiteRun(
            "r3", "NATIVE", "k1", "DRAFT", 1, "sha-ok", TestSuiteRun.STATUS_FAILED, 1, 0, 1, 10L, List.of(res), "ana", NOW
        );
        assertThat(failed.satisfiesGate("sha-ok")).isFalse();
    }

    @Test
    @DisplayName("Exceções Onda 1 devem expor códigos de erro estáveis")
    void exceptionCodes() {
        assertThat(new StaticAnalysisBlockedException("k", null).getCode()).isEqualTo("STATIC_ANALYSIS_BLOCKED");
        assertThat(new RollbackSameVersionException("k", 1).getCode()).isEqualTo("ROLLBACK_SAME_VERSION");
        assertThat(new DuplicateScenarioNameException("n").getCode()).isEqualTo("DUPLICATE_SCENARIO_NAME");
        assertThat(new InvalidScenarioException("C", "m").getCode()).isEqualTo("C");
        assertThat(new ScenarioConcurrencyException("s1").getCode()).isEqualTo("OPTIMISTIC_LOCK_CONFLICT");
        assertThat(new ScenarioNotFoundException("s1").getCode()).isEqualTo("SCENARIO_NOT_FOUND");
        assertThat(new RegressionGateFailedException("fail").getCode()).isEqualTo("REGRESSION_GATE_FAILED");
        assertThat(new ChangeRequestNotFoundException("c1").getCode()).isEqualTo("CHANGE_REQUEST_NOT_FOUND");
        assertThat(new ChangeRequestInvalidStateException("c1", "EXECUTED").getCode()).isEqualTo("INVALID_STATE");
        assertThat(new ChangeRequestStaleException("c1").getCode()).isEqualTo("CHANGE_REQUEST_STALE");
        assertThat(new SelfApprovalForbiddenException("a").getCode()).isEqualTo("SELF_APPROVAL_FORBIDDEN");
        assertThat(new GovernanceForbiddenException("f").getCode()).isEqualTo("FORBIDDEN");
    }
}
