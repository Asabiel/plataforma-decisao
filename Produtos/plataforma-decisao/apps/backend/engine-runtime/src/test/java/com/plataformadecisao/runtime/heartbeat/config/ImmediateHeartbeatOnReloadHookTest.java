package com.plataformadecisao.runtime.heartbeat.config;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.plataformadecisao.runtime.evaluation.RuntimeTestFixtures;
import com.plataformadecisao.runtime.evaluation.domain.port.out.SnapshotActivatedHookPort;
import com.plataformadecisao.runtime.heartbeat.domain.port.in.EmitHeartbeatUseCase;
import org.junit.jupiter.api.Test;

class ImmediateHeartbeatOnReloadHookTest {

    @Test
    void shouldTriggerImmediateHeartbeatEmissionWhenSnapshotIsActivated() {
        EmitHeartbeatUseCase useCase = mock(EmitHeartbeatUseCase.class);
        HeartbeatBeanConfig config = new HeartbeatBeanConfig();
        SnapshotActivatedHookPort hook = config.immediateHeartbeatOnReloadHook(useCase);

        hook.onSnapshotActivated(RuntimeTestFixtures.activeCreditSnapshot(3));

        verify(useCase).emit();
    }
}
