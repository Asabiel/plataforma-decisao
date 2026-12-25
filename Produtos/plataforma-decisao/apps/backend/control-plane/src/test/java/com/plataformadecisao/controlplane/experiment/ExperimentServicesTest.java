package com.plataformadecisao.controlplane.experiment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.plataformadecisao.controlplane.engine.domain.exception.EngineNotFoundException;
import com.plataformadecisao.controlplane.experiment.application.service.ExperimentManagementService;
import com.plataformadecisao.controlplane.experiment.application.service.ExperimentManagementService.CreateExperimentCommand;
import com.plataformadecisao.controlplane.experiment.application.service.ExperimentPolicyOutboxRelay;
import com.plataformadecisao.controlplane.experiment.domain.exception.ExperimentExceptions.ExperimentAlreadyActiveException;
import com.plataformadecisao.controlplane.experiment.domain.exception.ExperimentExceptions.ExperimentConcurrencyException;
import com.plataformadecisao.controlplane.experiment.domain.exception.ExperimentExceptions.ExperimentInvalidStateException;
import com.plataformadecisao.controlplane.experiment.domain.exception.ExperimentExceptions.ExperimentNotFoundException;
import com.plataformadecisao.controlplane.experiment.domain.exception.ExperimentExceptions.InvalidExperimentConfigException;
import com.plataformadecisao.controlplane.experiment.domain.model.Experiment;
import com.plataformadecisao.controlplane.experiment.domain.model.ExperimentDispatch;
import com.plataformadecisao.controlplane.experiment.domain.port.out.ExperimentEnginePort;
import com.plataformadecisao.controlplane.experiment.domain.port.out.ExperimentPolicyPublisherPort;
import com.plataformadecisao.controlplane.experiment.domain.port.out.ExperimentRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnPublishedSnapshotNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineNotFoundException;
import com.plataformadecisao.controlplane.sandbox.domain.exception.PublishedSnapshotNotFoundException;
import com.plataformadecisao.core.experiment.ExperimentMode;
import com.plataformadecisao.core.experiment.ExperimentStatus;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class ExperimentServicesTest {

    private static final Instant NOW = Instant.parse("2026-12-25T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    @Test
    void deveCriarAtualizarPromoverEEncerrarExperimento() {
        ExperimentRepositoryPort repo = mock(ExperimentRepositoryPort.class);
        ExperimentEnginePort enginePort = mock(ExperimentEnginePort.class);
        ExperimentPolicyPublisherPort publisher = mock(ExperimentPolicyPublisherPort.class);
        ExperimentPolicyOutboxRelay relay = new ExperimentPolicyOutboxRelay(
            repo, publisher, CLOCK, Duration.ofSeconds(10), Duration.ofSeconds(30), 3, 10, "node-1"
        );
        AtomicInteger seq = new AtomicInteger();
        ExperimentManagementService svc = new ExperimentManagementService(repo, enginePort, relay, CLOCK, () -> "id-" + seq.incrementAndGet());

        when(enginePort.engineExists("NATIVE", "credito")).thenReturn(true);
        when(enginePort.versionExists("NATIVE", "credito", 1)).thenReturn(true);
        when(enginePort.versionExists("NATIVE", "credito", 2)).thenReturn(true);
        when(enginePort.isFourEyesRequired("NATIVE", "credito")).thenReturn(true);
        when(repo.findActive("NATIVE", "credito")).thenReturn(Optional.empty());
        when(repo.insert(any())).thenAnswer(inv -> inv.getArgument(0));
        when(repo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        assertThat(svc.hasActiveExperiment("NATIVE", "credito")).isFalse();
        assertThat(svc.isFourEyesRequired("NATIVE", "credito")).isTrue();

        Experiment created = svc.create(
            new CreateExperimentCommand("NATIVE", "credito", ExperimentMode.SPLIT, 1, 2, 10, " clienteId "),
            " alice ", "  ", "corr-1"
        );
        assertThat(created.status()).isEqualTo(ExperimentStatus.ACTIVE);
        assertThat(created.routingKeyField()).isEqualTo("clienteId");
        assertThat(created.createdBy()).isEqualTo("alice");
        assertThat(created.approvedBy()).isNull();
        assertThat(created.dispatch().status()).isEqualTo(ExperimentDispatch.SENT);
        verify(publisher).publish(any(), eq("corr-1"));

        // getActive, list, listDivergences, hasActiveExperiment
        when(repo.findActive("NATIVE", "credito")).thenReturn(Optional.of(created));
        when(repo.countComparisons(created.id(), null)).thenReturn(10L);
        when(repo.countDivergences(created.id())).thenReturn(2L);
        when(repo.findByEngine("NATIVE", "credito", 0, 100)).thenReturn(List.of(created));
        when(repo.countByEngine("NATIVE", "credito")).thenReturn(1L);
        assertThat(svc.hasActiveExperiment("NATIVE", "credito")).isTrue();
        var active = svc.getActive("NATIVE", "credito").orElseThrow();
        assertThat(active.totalComparisons()).isEqualTo(10L);
        assertThat(active.divergentCount()).isEqualTo(2L);
        var page = svc.list("NATIVE", "credito", -1, 500);
        assertThat(page.totalPages()).isEqualTo(1);
        assertThat(page.items()).hasSize(1);

        // Conflito quando já há experimento ativo
        assertThatThrownBy(() -> svc.validateCreation(
            new CreateExperimentCommand("NATIVE", "credito", ExperimentMode.SHADOW, 1, 2, 0, null)
        )).isInstanceOf(ExperimentAlreadyActiveException.class);

        // Ajuste percentual e controle otimista (bordas 1 e 99)
        Experiment withVer = new Experiment(
            created.id(), created.engineType(), created.engineKey(), created.mode(), created.status(),
            1, 2, 10, "clienteId", 1L, created.dispatch(), "alice", null, null, null, NOW, null, 0L
        );
        when(repo.findById(created.id())).thenReturn(Optional.of(withVer));
        when(repo.findComparisons(created.id(), true, 0, 100)).thenReturn(List.of(
            new com.plataformadecisao.controlplane.experiment.domain.model.ShadowComparison(
                "sc-1", created.id(), "NATIVE", "credito", "d1", 1, 2, true,
                java.util.Map.of(), java.util.Map.of(), List.of("decisao"), 1.0, 1.2, NOW
            )
        ));
        when(repo.countComparisons(created.id(), true)).thenReturn(1L);
        var divs = svc.listDivergences("NATIVE", "credito", created.id(), true, -1, 500);
        assertThat(divs.totalElements()).isEqualTo(1L);
        assertThat(divs.totalPages()).isEqualTo(1);
        assertThatThrownBy(() -> svc.requireByEngine("APACHE_KIE_DMN", "credito", created.id())).isInstanceOf(ExperimentNotFoundException.class);
        assertThatThrownBy(() -> svc.requireByEngine("NATIVE", "outro", created.id())).isInstanceOf(ExperimentNotFoundException.class);
        assertThatThrownBy(() -> svc.requireByEngine("NATIVE", "credito", "absent")).isInstanceOf(ExperimentNotFoundException.class);
        assertThatThrownBy(() -> svc.updatePercentage("NATIVE", "credito", created.id(), 25, 1L, "c"))
            .isInstanceOf(ExperimentConcurrencyException.class);
        assertThatThrownBy(() -> svc.updatePercentage("NATIVE", "credito", created.id(), 0, 0L, "c"))
            .isInstanceOf(InvalidExperimentConfigException.class);
        assertThatThrownBy(() -> svc.updatePercentage("NATIVE", "credito", created.id(), 100, 0L, "c"))
            .isInstanceOf(InvalidExperimentConfigException.class);
        assertThat(svc.updatePercentage("NATIVE", "credito", created.id(), 1, 0L, "c").challengerPercentage()).isEqualTo(1);
        assertThat(svc.updatePercentage("NATIVE", "credito", created.id(), 99, 0L, "c").challengerPercentage()).isEqualTo(99);
        Experiment updated = svc.updatePercentage("NATIVE", "credito", created.id(), 25, 0L, "c");
        assertThat(updated.challengerPercentage()).isEqualTo(25);
        assertThat(updated.policyVersion()).isEqualTo(2L);

        // Stop ativo incrementa policyVersion
        Experiment stopped = svc.stop("NATIVE", "credito", created.id(), "manual", "cs");
        assertThat(stopped.status()).isEqualTo(ExperimentStatus.STOPPED);
        assertThat(stopped.challengerPercentage()).isZero();
        assertThat(stopped.policyVersion()).isEqualTo(2L);

        // Promoção incrementa policyVersion
        when(repo.findById(created.id())).thenReturn(Optional.of(withVer));
        when(enginePort.promoteVersion("NATIVE", "credito", 2, created.id(), "ok", "alice", "bob", "c2")).thenReturn(3);
        Experiment promoted = svc.promote("NATIVE", "credito", created.id(), "ok", "alice", "bob", "c2");
        assertThat(promoted.status()).isEqualTo(ExperimentStatus.PROMOTED);
        assertThat(promoted.promotedVersionNumber()).isEqualTo(3);
        assertThat(promoted.policyVersion()).isEqualTo(2L);

        // ExperimentDispatch bordas (attempts vs maxAttempts, erro nulo/500/501)
        ExperimentDispatch d0 = ExperimentDispatch.pending("evt-x");
        ExperimentDispatch d1 = d0.markFailed(NOW, null, 2);
        assertThat(d1.status()).isEqualTo(ExperimentDispatch.PENDING);
        assertThat(d1.lastError()).isNull();
        ExperimentDispatch d500 = d0.markFailed(NOW, "a".repeat(500), 1);
        assertThat(d500.status()).isEqualTo(ExperimentDispatch.FAILED);
        assertThat(d500.lastError()).hasSize(500);
        ExperimentDispatch d501 = d0.markFailed(NOW, "b".repeat(501), 2);
        assertThat(d501.status()).isEqualTo(ExperimentDispatch.PENDING);
        assertThat(d501.lastError()).hasSize(500);
        assertThat(d1.markFailed(NOW, "err2", 2).status()).isEqualTo(ExperimentDispatch.FAILED);

        // Validações borda em validateCreation: SHADOW com challengerPercentage == null -> 0 válido; SPLIT 1 e 99 válidos
        when(repo.findActive("NATIVE", "credito")).thenReturn(Optional.empty());
        assertThat(svc.create(new CreateExperimentCommand("NATIVE", "credito", ExperimentMode.SHADOW, 1, 2, null, null), "a", null, "c").challengerPercentage()).isZero();
        svc.validateCreation(new CreateExperimentCommand("NATIVE", "credito", ExperimentMode.SPLIT, 1, 2, 1, null));
        svc.validateCreation(new CreateExperimentCommand("NATIVE", "credito", ExperimentMode.SPLIT, 1, 2, 99, null));

        // getActive/list/create devem falhar se motor não existir
        when(enginePort.engineExists("NATIVE", "ghost")).thenReturn(false);
        assertThatThrownBy(() -> svc.getActive("NATIVE", "ghost")).isInstanceOf(EngineNotFoundException.class);
        assertThatThrownBy(() -> svc.list("NATIVE", "ghost", 0, 10)).isInstanceOf(EngineNotFoundException.class);
        when(enginePort.isFourEyesRequired("NATIVE", "ghost")).thenReturn(false);
        assertThat(svc.isFourEyesRequired("NATIVE", "ghost")).isFalse();

        when(repo.findById(created.id())).thenReturn(Optional.of(promoted));
        assertThatThrownBy(() -> svc.promote("NATIVE", "credito", created.id(), "ok", "alice", "bob", "c3"))
            .isInstanceOf(ExperimentInvalidStateException.class);
        assertThatThrownBy(() -> svc.updatePercentage("NATIVE", "credito", created.id(), 20, 0L, "c"))
            .isInstanceOf(ExperimentInvalidStateException.class);
        assertThat(svc.stop("NATIVE", "credito", created.id(), "noop", "c4").status()).isEqualTo(ExperimentStatus.PROMOTED);
    }

    @Test
    void deveValidarRegrasDeConfiguracaoEExistenciaNativoEKie() {
        ExperimentRepositoryPort repo = mock(ExperimentRepositoryPort.class);
        ExperimentEnginePort enginePort = mock(ExperimentEnginePort.class);
        ExperimentPolicyOutboxRelay relay = mock(ExperimentPolicyOutboxRelay.class);
        ExperimentManagementService svc = new ExperimentManagementService(repo, enginePort, relay, CLOCK, () -> "id-1");

        // Motor inexistente
        assertThatThrownBy(() -> svc.validateCreation(new CreateExperimentCommand("NATIVE", "c", ExperimentMode.SHADOW, 1, 2, 0, null)))
            .isInstanceOf(EngineNotFoundException.class);
        assertThatThrownBy(() -> svc.validateCreation(new CreateExperimentCommand("APACHE_KIE_DMN", "c", ExperimentMode.SHADOW, 1, 2, 0, null)))
            .isInstanceOf(KieEngineNotFoundException.class);

        when(enginePort.engineExists("NATIVE", "c")).thenReturn(true);
        when(enginePort.engineExists("APACHE_KIE_DMN", "c")).thenReturn(true);
        when(repo.findActive(any(), any())).thenReturn(Optional.empty());

        // Configurações inválidas
        assertThatThrownBy(() -> svc.validateCreation(new CreateExperimentCommand("NATIVE", "c", null, 1, 2, 0, null)))
            .isInstanceOf(InvalidExperimentConfigException.class);
        assertThatThrownBy(() -> svc.validateCreation(new CreateExperimentCommand("NATIVE", "c", ExperimentMode.SHADOW, 0, 2, 0, null)))
            .isInstanceOf(InvalidExperimentConfigException.class);
        assertThatThrownBy(() -> svc.validateCreation(new CreateExperimentCommand("NATIVE", "c", ExperimentMode.SHADOW, 1, 0, 0, null)))
            .isInstanceOf(InvalidExperimentConfigException.class);
        assertThatThrownBy(() -> svc.validateCreation(new CreateExperimentCommand("NATIVE", "c", ExperimentMode.SHADOW, 1, 1, 0, null)))
            .isInstanceOf(InvalidExperimentConfigException.class);
        assertThatThrownBy(() -> svc.validateCreation(new CreateExperimentCommand("NATIVE", "c", ExperimentMode.SPLIT, 1, 2, 0, null)))
            .isInstanceOf(InvalidExperimentConfigException.class);
        assertThatThrownBy(() -> svc.validateCreation(new CreateExperimentCommand("NATIVE", "c", ExperimentMode.SPLIT, 1, 2, 100, null)))
            .isInstanceOf(InvalidExperimentConfigException.class);
        assertThatThrownBy(() -> svc.validateCreation(new CreateExperimentCommand("NATIVE", "c", ExperimentMode.SHADOW, 1, 2, 10, null)))
            .isInstanceOf(InvalidExperimentConfigException.class);

        // Versão ausente
        assertThatThrownBy(() -> svc.validateCreation(new CreateExperimentCommand("NATIVE", "c", ExperimentMode.SHADOW, 1, 2, 0, null)))
            .isInstanceOf(PublishedSnapshotNotFoundException.class);
        assertThatThrownBy(() -> svc.validateCreation(new CreateExperimentCommand("APACHE_KIE_DMN", "c", ExperimentMode.SHADOW, 1, 2, 0, null)))
            .isInstanceOf(KieDmnPublishedSnapshotNotFoundException.class);

        // SHADOW não permite updatePercentage
        Experiment shadow = new Experiment(
            "sh-1", "NATIVE", "c", ExperimentMode.SHADOW, ExperimentStatus.ACTIVE,
            1, 2, 0, null, 1L, ExperimentDispatch.pending("e1"), "alice", null, null, null, NOW, null, 0L
        );
        when(repo.findById("sh-1")).thenReturn(Optional.of(shadow));
        assertThatThrownBy(() -> svc.updatePercentage("NATIVE", "c", "sh-1", 20, 0L, "c"))
            .isInstanceOf(InvalidExperimentConfigException.class);
    }

    @Test
    void deveLidarComFalhaDePublicacaoERelayComClaim() {
        ExperimentRepositoryPort repo = mock(ExperimentRepositoryPort.class);
        ExperimentPolicyPublisherPort publisher = mock(ExperimentPolicyPublisherPort.class);
        ExperimentPolicyOutboxRelay relay = new ExperimentPolicyOutboxRelay(
            repo, publisher, CLOCK, Duration.ofSeconds(10), Duration.ofSeconds(30), 2, 10, " "
        );
        Experiment exp = new Experiment(
            "exp-1", "NATIVE", "credito", ExperimentMode.SHADOW, ExperimentStatus.ACTIVE,
            1, 2, 0, null, 1L, ExperimentDispatch.pending("evt-1"), "alice", null, null, null, NOW, null, 0L
        );
        doThrow(new IllegalStateException("kafka down")).when(publisher).publish(any(), any());
        when(repo.claimPendingForRelay(any(), any(), eq("control-plane"), eq(10))).thenReturn(List.of(exp));

        assertThat(relay.relayPending()).isZero();
        verify(repo).markDispatchFailed(eq("exp-1"), eq(1), eq(NOW), eq("kafka down"), eq(2));

        // Sucesso no relay
        ExperimentPolicyPublisherPort okPub = mock(ExperimentPolicyPublisherPort.class);
        ExperimentPolicyOutboxRelay okRelay = new ExperimentPolicyOutboxRelay(
            repo, okPub, CLOCK, Duration.ofSeconds(10), Duration.ofSeconds(30), 2, 10, "node-1"
        );
        when(repo.claimPendingForRelay(any(), any(), eq("node-1"), eq(10))).thenReturn(List.of(exp));
        assertThat(okRelay.relayPending()).isEqualTo(1);
        verify(okPub).publish(exp, "evt-1");
        verify(repo).markDispatchSent("exp-1", 1, NOW);
    }
}
