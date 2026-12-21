package com.plataformadecisao.kieruntime.evaluation.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.publication.DmnSnapshotChecksum;
import com.plataformadecisao.kieruntime.evaluation.KieRuntimeTestFixtures;
import com.plataformadecisao.kieruntime.evaluation.domain.exception.KieSnapshotCompilationException;
import com.plataformadecisao.kieruntime.evaluation.domain.exception.KieSnapshotIntegrityException;
import com.plataformadecisao.kieruntime.evaluation.domain.exception.KieSnapshotSecurityException;
import com.plataformadecisao.kieruntime.evaluation.domain.model.CompiledKieSnapshot;
import com.plataformadecisao.kieruntime.evaluation.domain.model.CompiledKieSnapshotMetadata;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieDmnSnapshotCandidate;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieRuntimeIdentity;
import com.plataformadecisao.kieruntime.evaluation.domain.model.SnapshotApplyResult;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.CompiledKieSnapshotStorePort;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.KieDmnCompilerPort;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.KieRuntimeMetricsPort;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.KieSnapshotActivatedHookPort;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class KieSnapshotLifecycleServiceTest {

    private KieRuntimeIdentity identity;
    private CompiledKieSnapshotStorePort snapshotStore;
    private KieDmnCompilerPort compilerPort;
    private KieSnapshotActivatedHookPort activatedHook;
    private KieRuntimeMetricsPort metricsPort;
    private KieSnapshotLifecycleService service;

    @BeforeEach
    void setUp() {
        identity = KieRuntimeIdentity.create(KieRuntimeTestFixtures.ENGINE_KEY, "kie-1", KieRuntimeTestFixtures.NOW);
        snapshotStore = mock(CompiledKieSnapshotStorePort.class);
        compilerPort = mock(KieDmnCompilerPort.class);
        activatedHook = mock(KieSnapshotActivatedHookPort.class);
        metricsPort = mock(KieRuntimeMetricsPort.class);
        Clock clock = Clock.fixed(KieRuntimeTestFixtures.NOW, ZoneOffset.UTC);
        service = new KieSnapshotLifecycleService(identity, snapshotStore, compilerPort, activatedHook, metricsPort, clock);
    }

    private static CompiledKieSnapshot fakeCompiled(int version, double compilationTimeMs) {
        CompiledKieSnapshotMetadata meta = new CompiledKieSnapshotMetadata(
            new EngineKey(KieRuntimeTestFixtures.ENGINE_KEY),
            KieRuntimeIdentity.ENGINE_TYPE,
            version,
            "sha-" + version,
            KieRuntimeTestFixtures.MODEL_NAMESPACE,
            KieRuntimeTestFixtures.MODEL_NAME,
            List.of("DecisaoFinal", "PontuacaoParcial"),
            compilationTimeMs,
            KieRuntimeTestFixtures.NOW
        );
        return () -> meta;
    }

    @Test
    @DisplayName("CT-06 / CT-03: Deve validar SHA-256, pré-compilar, registrar métricas e acionar hook ao aplicar")
    void deveValidarPreCompilarEAtivarSnapshot() {
        String xml = KieRuntimeTestFixtures.drdScorecardDmn(700);
        KieDmnSnapshotCandidate candidate = KieRuntimeTestFixtures.candidate("evt-1", KieRuntimeTestFixtures.ENGINE_KEY, 1, xml);
        CompiledKieSnapshot compiled = fakeCompiled(1, 12.34);

        when(snapshotStore.containsEventId("evt-1")).thenReturn(false);
        when(snapshotStore.current()).thenReturn(Optional.empty());
        when(compilerPort.compile(candidate, KieRuntimeTestFixtures.NOW)).thenReturn(compiled);
        when(snapshotStore.tryApplyMonotonic(compiled, "evt-1")).thenReturn(true);

        SnapshotApplyResult result = service.apply(candidate);

        assertThat(result).isEqualTo(SnapshotApplyResult.APPLIED);
        verify(metricsPort).recordCompilation(KieRuntimeTestFixtures.ENGINE_KEY, 12340L);
        verify(metricsPort).recordReloadOutcome(KieRuntimeTestFixtures.ENGINE_KEY, SnapshotApplyResult.APPLIED);
        verify(activatedHook).onSnapshotActivated(compiled.metadata());
    }

    @Test
    @DisplayName("CT-07: Deve ignorar evento de outro ENGINE_KEY sem compilar nem acionar hook (RN-007)")
    void deveIgnorarOutroEngineKey() {
        String xml = KieRuntimeTestFixtures.drdScorecardDmn(700);
        KieDmnSnapshotCandidate other = KieRuntimeTestFixtures.candidate("evt-x", KieRuntimeTestFixtures.OTHER_ENGINE_KEY, 5, xml);

        SnapshotApplyResult result = service.apply(other);

        assertThat(result).isEqualTo(SnapshotApplyResult.IGNORED_OTHER_ENGINE);
        verify(compilerPort, never()).compile(any(), any());
        verify(metricsPort).recordReloadOutcome(KieRuntimeTestFixtures.ENGINE_KEY, SnapshotApplyResult.IGNORED_OTHER_ENGINE);
        verify(activatedHook, never()).onSnapshotActivated(any());
    }

    @Test
    @DisplayName("CT-07: Deve ignorar eventId duplicado sem recompilar")
    void deveIgnorarEventIdDuplicado() {
        String xml = KieRuntimeTestFixtures.drdScorecardDmn(700);
        KieDmnSnapshotCandidate duplicate = KieRuntimeTestFixtures.candidate("evt-dup", KieRuntimeTestFixtures.ENGINE_KEY, 2, xml);
        when(snapshotStore.containsEventId("evt-dup")).thenReturn(true);

        SnapshotApplyResult result = service.apply(duplicate);

        assertThat(result).isEqualTo(SnapshotApplyResult.IGNORED_DUPLICATE_EVENT);
        verify(compilerPort, never()).compile(any(), any());
        verify(metricsPort).recordReloadOutcome(KieRuntimeTestFixtures.ENGINE_KEY, SnapshotApplyResult.IGNORED_DUPLICATE_EVENT);
    }

    @Test
    @DisplayName("CT-06: Deve descartar versão obsoleta antes e durante CAS monotônico")
    void deveDescartarVersaoObsoletaAntesEDuranteCas() {
        String xml = KieRuntimeTestFixtures.drdScorecardDmn(700);
        KieDmnSnapshotCandidate stale = KieRuntimeTestFixtures.candidate("evt-stale", KieRuntimeTestFixtures.ENGINE_KEY, 2, xml);
        when(snapshotStore.current()).thenReturn(Optional.of(fakeCompiled(2, 5.0)));

        SnapshotApplyResult preCheck = service.apply(stale);
        assertThat(preCheck).isEqualTo(SnapshotApplyResult.IGNORED_STALE_VERSION);
        verify(compilerPort, never()).compile(any(), any());

        KieDmnSnapshotCandidate racing = KieRuntimeTestFixtures.candidate("evt-race", KieRuntimeTestFixtures.ENGINE_KEY, 3, xml);
        CompiledKieSnapshot compiled = fakeCompiled(3, 0.0);
        when(snapshotStore.current()).thenReturn(Optional.of(fakeCompiled(2, 5.0)));
        when(compilerPort.compile(racing, KieRuntimeTestFixtures.NOW)).thenReturn(compiled);
        when(snapshotStore.tryApplyMonotonic(compiled, "evt-race")).thenReturn(false);

        SnapshotApplyResult casLost = service.apply(racing);
        assertThat(casLost).isEqualTo(SnapshotApplyResult.IGNORED_STALE_VERSION);
        verify(metricsPort).recordCompilation(KieRuntimeTestFixtures.ENGINE_KEY, 1L);
        verify(activatedHook, never()).onSnapshotActivated(any());
    }

    @Test
    @DisplayName("CT-08: Deve rejeitar SHA-256 divergente e propagar erro de segurança/compilação sem alterar snapshot ativo")
    void deveRejeitarChecksumDivergenteEErrosDeCompilacao() {
        String xml = KieRuntimeTestFixtures.drdScorecardDmn(700);
        KieDmnSnapshotCandidate tampered = new KieDmnSnapshotCandidate(
            "evt-bad",
            new EngineKey(KieRuntimeTestFixtures.ENGINE_KEY),
            2,
            xml,
            "0".repeat(64),
            KieRuntimeTestFixtures.NOW
        );
        when(snapshotStore.current()).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.apply(tampered))
            .isInstanceOf(KieSnapshotIntegrityException.class);
        verify(compilerPort, never()).compile(any(), any());
        verify(snapshotStore, never()).tryApplyMonotonic(any(), any());

        KieDmnSnapshotCandidate validSha = new KieDmnSnapshotCandidate(
            null,
            new EngineKey(KieRuntimeTestFixtures.ENGINE_KEY),
            2,
            xml,
            DmnSnapshotChecksum.computeSha256(xml).toUpperCase(),
            KieRuntimeTestFixtures.NOW
        );
        when(compilerPort.compile(validSha, KieRuntimeTestFixtures.NOW))
            .thenThrow(new KieSnapshotSecurityException("XXE"));

        assertThatThrownBy(() -> service.apply(validSha))
            .isInstanceOf(KieSnapshotSecurityException.class);
        verify(snapshotStore, never()).tryApplyMonotonic(any(), any());

        doThrow(new KieSnapshotCompilationException("FEEL", List.of("erro")))
            .when(compilerPort).compile(validSha, KieRuntimeTestFixtures.NOW);
        assertThatThrownBy(() -> service.apply(validSha))
            .isInstanceOf(KieSnapshotCompilationException.class);
        verify(metricsPort, never()).recordCompilation(eq(KieRuntimeTestFixtures.ENGINE_KEY), anyLong());
    }
}
