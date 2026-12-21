package com.plataformadecisao.kieruntime.evaluation.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.plataformadecisao.kieruntime.evaluation.KieRuntimeTestFixtures;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieDmnSnapshotCandidate;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieRuntimeIdentity;
import com.plataformadecisao.kieruntime.evaluation.domain.port.in.ApplyKieSnapshotUseCase;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.CompiledKieSnapshotStorePort;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.ControlPlaneKieSnapshotClientPort;
import java.time.Duration;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class KieRuntimeStartupBootstrapTest {

    @Test
    @DisplayName("CT-03: Deve aplicar snapshot retornado no bootstrap e concluir sem erro quando vazio")
    void deveExecutarBootstrapComSucessoEVazio() {
        KieRuntimeIdentity identity = KieRuntimeIdentity.create(KieRuntimeTestFixtures.ENGINE_KEY, "kie-1", KieRuntimeTestFixtures.NOW);
        ControlPlaneKieSnapshotClientPort client = mock(ControlPlaneKieSnapshotClientPort.class);
        ApplyKieSnapshotUseCase apply = mock(ApplyKieSnapshotUseCase.class);
        CompiledKieSnapshotStorePort store = mock(CompiledKieSnapshotStorePort.class);
        KieDmnSnapshotCandidate candidate = KieRuntimeTestFixtures.candidate(
            null, KieRuntimeTestFixtures.ENGINE_KEY, 1, KieRuntimeTestFixtures.drdScorecardDmn(700)
        );

        when(store.current()).thenReturn(Optional.empty());
        when(client.fetchLatestSnapshot(identity.configuredEngineKey())).thenReturn(Optional.of(candidate));

        KieRuntimeStartupBootstrap bootstrap = new KieRuntimeStartupBootstrap(identity, client, apply, store, true, 100);
        try {
            assertThat(bootstrap.attemptBootstrap()).isTrue();
            verify(apply).apply(candidate);
        } finally {
            bootstrap.shutdown();
        }

        ControlPlaneKieSnapshotClientPort emptyClient = mock(ControlPlaneKieSnapshotClientPort.class);
        ApplyKieSnapshotUseCase emptyApply = mock(ApplyKieSnapshotUseCase.class);
        when(emptyClient.fetchLatestSnapshot(identity.configuredEngineKey())).thenReturn(Optional.empty());
        KieRuntimeStartupBootstrap emptyBootstrap = new KieRuntimeStartupBootstrap(identity, emptyClient, emptyApply, store, true, 100);
        try {
            assertThat(emptyBootstrap.attemptBootstrap()).isTrue();
            verify(emptyApply, never()).apply(any());
        } finally {
            emptyBootstrap.shutdown();
        }
    }

    @Test
    @DisplayName("CT-03: Deve agendar retentativa automática quando Control Plane estiver offline")
    void deveRetentarQuandoControlPlaneOffline() {
        KieRuntimeIdentity identity = KieRuntimeIdentity.create(KieRuntimeTestFixtures.ENGINE_KEY, "kie-1", KieRuntimeTestFixtures.NOW);
        ControlPlaneKieSnapshotClientPort client = mock(ControlPlaneKieSnapshotClientPort.class);
        ApplyKieSnapshotUseCase apply = mock(ApplyKieSnapshotUseCase.class);
        CompiledKieSnapshotStorePort store = mock(CompiledKieSnapshotStorePort.class);
        KieDmnSnapshotCandidate candidate = KieRuntimeTestFixtures.candidate(
            null, KieRuntimeTestFixtures.ENGINE_KEY, 1, KieRuntimeTestFixtures.drdScorecardDmn(700)
        );

        when(store.current()).thenReturn(Optional.empty());
        when(client.fetchLatestSnapshot(identity.configuredEngineKey()))
            .thenThrow(new RuntimeException("connection refused"))
            .thenReturn(Optional.of(candidate));

        KieRuntimeStartupBootstrap bootstrap = new KieRuntimeStartupBootstrap(identity, client, apply, store, true, 100);
        try {
            assertThat(bootstrap.attemptBootstrap()).isFalse();
            await().atMost(Duration.ofSeconds(3)).untilAsserted(() -> verify(apply).apply(candidate));
        } finally {
            bootstrap.shutdown();
        }
    }
}
