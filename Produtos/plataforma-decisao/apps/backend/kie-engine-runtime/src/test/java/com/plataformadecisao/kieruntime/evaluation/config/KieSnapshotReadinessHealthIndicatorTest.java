package com.plataformadecisao.kieruntime.evaluation.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.kieruntime.evaluation.KieRuntimeTestFixtures;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieRuntimeIdentity;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieRuntimeState;
import com.plataformadecisao.kieruntime.evaluation.domain.port.in.GetKieRuntimeInfoUseCase;
import org.junit.jupiter.api.Test;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.Status;

class KieSnapshotReadinessHealthIndicatorTest {

    @Test
    void shouldReturnOutOfServiceBeforeBootstrapWhenSnapshotRequired() {
        GetKieRuntimeInfoUseCase infoUseCase = mock(GetKieRuntimeInfoUseCase.class);
        KieRuntimeStartupBootstrap bootstrap = mock(KieRuntimeStartupBootstrap.class);
        when(infoUseCase.getInfo()).thenReturn(unloadedState());
        when(bootstrap.isBootstrapCompleted()).thenReturn(false);

        KieSnapshotReadinessHealthIndicator indicator = new KieSnapshotReadinessHealthIndicator(infoUseCase, bootstrap, true);
        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.OUT_OF_SERVICE);
        assertThat(health.getDetails()).containsEntry("snapshotLoaded", false);
        assertThat(health.getDetails()).containsEntry("bootstrapCompleted", false);
        assertThat(health.getDetails()).containsEntry("requireSnapshot", true);
        assertThat(health.getDetails()).containsEntry("engineType", "APACHE_KIE_DMN");
    }

    @Test
    void shouldReturnOutOfServiceAfterBootstrapWithoutSnapshotWhenRequired() {
        GetKieRuntimeInfoUseCase infoUseCase = mock(GetKieRuntimeInfoUseCase.class);
        KieRuntimeStartupBootstrap bootstrap = mock(KieRuntimeStartupBootstrap.class);
        when(infoUseCase.getInfo()).thenReturn(unloadedState());
        when(bootstrap.isBootstrapCompleted()).thenReturn(true);

        KieSnapshotReadinessHealthIndicator indicator = new KieSnapshotReadinessHealthIndicator(infoUseCase, bootstrap, true);
        assertThat(indicator.health().getStatus()).isEqualTo(Status.OUT_OF_SERVICE);
    }

    @Test
    void shouldReturnUpWhenSnapshotIsLoaded() {
        GetKieRuntimeInfoUseCase infoUseCase = mock(GetKieRuntimeInfoUseCase.class);
        KieRuntimeStartupBootstrap bootstrap = mock(KieRuntimeStartupBootstrap.class);
        when(infoUseCase.getInfo()).thenReturn(new KieRuntimeState(
            new EngineKey(KieRuntimeTestFixtures.ENGINE_KEY),
            KieRuntimeIdentity.ENGINE_TYPE,
            "kie-credito-1",
            true,
            2,
            "abc",
            KieRuntimeTestFixtures.MODEL_NAMESPACE,
            KieRuntimeTestFixtures.MODEL_NAME,
            3,
            45.2,
            KieRuntimeTestFixtures.NOW,
            KieRuntimeTestFixtures.NOW.minusSeconds(30),
            15L,
            "node-1",
            "ns-1"
        ));
        when(bootstrap.isBootstrapCompleted()).thenReturn(true);

        KieSnapshotReadinessHealthIndicator indicator = new KieSnapshotReadinessHealthIndicator(infoUseCase, bootstrap, true);
        assertThat(indicator.health().getStatus()).isEqualTo(Status.UP);
    }

    @Test
    void shouldReturnUpAfterBootstrapWithoutSnapshotWhenNotRequired() {
        GetKieRuntimeInfoUseCase infoUseCase = mock(GetKieRuntimeInfoUseCase.class);
        KieRuntimeStartupBootstrap bootstrap = mock(KieRuntimeStartupBootstrap.class);
        when(infoUseCase.getInfo()).thenReturn(unloadedState());
        when(bootstrap.isBootstrapCompleted()).thenReturn(true);

        KieSnapshotReadinessHealthIndicator indicator = new KieSnapshotReadinessHealthIndicator(infoUseCase, bootstrap, false);
        assertThat(indicator.health().getStatus()).isEqualTo(Status.UP);
    }

    private static KieRuntimeState unloadedState() {
        return new KieRuntimeState(
            new EngineKey(KieRuntimeTestFixtures.ENGINE_KEY),
            KieRuntimeIdentity.ENGINE_TYPE,
            "kie-credito-1",
            false,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            KieRuntimeTestFixtures.NOW.minusSeconds(30),
            0L,
            "node-1",
            "ns-1"
        );
    }
}
