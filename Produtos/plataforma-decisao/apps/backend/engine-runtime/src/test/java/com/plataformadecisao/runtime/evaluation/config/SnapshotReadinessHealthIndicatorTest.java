package com.plataformadecisao.runtime.evaluation.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.plataformadecisao.runtime.evaluation.RuntimeTestFixtures;
import com.plataformadecisao.runtime.evaluation.domain.model.RuntimeState;
import com.plataformadecisao.runtime.evaluation.domain.port.in.GetRuntimeStateUseCase;
import org.junit.jupiter.api.Test;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.Status;

class SnapshotReadinessHealthIndicatorTest {

    @Test
    void shouldReturnOutOfServiceBeforeBootstrapWhenSnapshotRequired() {
        GetRuntimeStateUseCase stateUseCase = mock(GetRuntimeStateUseCase.class);
        RuntimeStartupBootstrap bootstrap = mock(RuntimeStartupBootstrap.class);
        when(stateUseCase.getState()).thenReturn(unloadedState());
        when(bootstrap.isBootstrapCompleted()).thenReturn(false);

        SnapshotReadinessHealthIndicator indicator = new SnapshotReadinessHealthIndicator(stateUseCase, bootstrap, true);
        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.OUT_OF_SERVICE);
        assertThat(health.getDetails()).containsEntry("snapshotLoaded", false);
        assertThat(health.getDetails()).containsEntry("bootstrapCompleted", false);
        assertThat(health.getDetails()).containsEntry("requireSnapshot", true);
    }

    @Test
    void shouldReturnOutOfServiceAfterBootstrapWithoutSnapshotWhenRequired() {
        GetRuntimeStateUseCase stateUseCase = mock(GetRuntimeStateUseCase.class);
        RuntimeStartupBootstrap bootstrap = mock(RuntimeStartupBootstrap.class);
        when(stateUseCase.getState()).thenReturn(unloadedState());
        when(bootstrap.isBootstrapCompleted()).thenReturn(true);

        SnapshotReadinessHealthIndicator indicator = new SnapshotReadinessHealthIndicator(stateUseCase, bootstrap, true);
        assertThat(indicator.health().getStatus()).isEqualTo(Status.OUT_OF_SERVICE);
    }

    @Test
    void shouldReturnUpWhenSnapshotIsLoaded() {
        GetRuntimeStateUseCase stateUseCase = mock(GetRuntimeStateUseCase.class);
        RuntimeStartupBootstrap bootstrap = mock(RuntimeStartupBootstrap.class);
        when(stateUseCase.getState()).thenReturn(new RuntimeState(
            RuntimeTestFixtures.creditIdentity().configuredEngineKey(),
            "credito-1",
            true,
            2,
            "abc",
            RuntimeTestFixtures.FIXED_LOADED_AT,
            RuntimeTestFixtures.FIXED_STARTED_AT,
            10L,
            "node-1",
            "ns-1"
        ));
        when(bootstrap.isBootstrapCompleted()).thenReturn(true);

        SnapshotReadinessHealthIndicator indicator = new SnapshotReadinessHealthIndicator(stateUseCase, bootstrap, true);
        assertThat(indicator.health().getStatus()).isEqualTo(Status.UP);
    }

    @Test
    void shouldReturnUpAfterBootstrapWithoutSnapshotWhenNotRequired() {
        GetRuntimeStateUseCase stateUseCase = mock(GetRuntimeStateUseCase.class);
        RuntimeStartupBootstrap bootstrap = mock(RuntimeStartupBootstrap.class);
        when(stateUseCase.getState()).thenReturn(unloadedState());
        when(bootstrap.isBootstrapCompleted()).thenReturn(true);

        SnapshotReadinessHealthIndicator indicator = new SnapshotReadinessHealthIndicator(stateUseCase, bootstrap, false);
        assertThat(indicator.health().getStatus()).isEqualTo(Status.UP);
    }

    private static RuntimeState unloadedState() {
        return new RuntimeState(
            RuntimeTestFixtures.creditIdentity().configuredEngineKey(),
            "credito-1",
            false,
            null,
            null,
            null,
            RuntimeTestFixtures.FIXED_STARTED_AT,
            0L,
            "node-1",
            "ns-1"
        );
    }
}
